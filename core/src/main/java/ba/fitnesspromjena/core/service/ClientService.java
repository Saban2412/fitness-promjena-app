package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcMeasurementDao;
import ba.fitnesspromjena.core.dao.JdbcWorkoutOverviewDao;
import ba.fitnesspromjena.core.model.ProgressReport;
import java.time.LocalDate;
import ba.fitnesspromjena.core.model.Measurements;
import ba.fitnesspromjena.core.dao.JdbcQuestionnaireDao;
import ba.fitnesspromjena.core.dao.JdbcWorkoutStatusDao;
import ba.fitnesspromjena.core.model.Questionnaire;
import ba.fitnesspromjena.core.model.ClientSummary;
import ba.fitnesspromjena.core.model.ClientBlock;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.dao.JdbcClientBlockDao;
import java.time.Instant;
import ba.fitnesspromjena.core.model.ClientProfile;
import java.util.List;

import ba.fitnesspromjena.core.dao.JdbcClientDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.User;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.util.TransactionManager;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

public final class ClientService {
    private static final Duration LIFETIME = Duration.ofHours(24);
    private static final int MAX_ATTEMPTS = 5;
    private final TransactionManager transactions;
    private final UserDao users;
    private final AccountService accounts;
    private final JdbcClientDao clients = new JdbcClientDao();
    private final Clock clock;
    private final JdbcClientBlockDao blocks = new JdbcClientBlockDao();

    public ClientService(TransactionManager transactions, UserDao users, AccountService accounts) {
        this(transactions, users, accounts, Clock.systemUTC());
    }

    ClientService(TransactionManager transactions, UserDao users, AccountService accounts, Clock clock) {
        this.transactions = transactions;
        this.users = users;
        this.accounts = accounts;
        this.clock = clock.withZone(ZoneOffset.UTC);
    }

    public List<ClientSummary> search(AuthenticatedUser actor, String term) throws SQLException {
        long owner = AccessPolicy.require(actor, AccessPolicy.Action.VIEW_CLIENTS).id();
        String query = term == null ? "" : term.strip().replaceAll("\\s+", " ");
        return transactions.execute(c -> {
            requireTrainer(c, owner);
            var time = accounts.utcNow();
            blocks.clearExpired(c, owner, time);
            return clients.search(c, owner, query, time);
        });
    }

    public Optional<ClientProfile> profile(AuthenticatedUser actor, long clientId) throws SQLException {
        long owner = AccessPolicy.require(actor, AccessPolicy.Action.VIEW_CLIENTS).id();
        return transactions.execute(c -> {
            requireTrainer(c, owner);
            return clients.profile(c, owner, clientId, accounts.utcNow());
        });
    }

    public Optional<ClientBlock.Overview> access(AuthenticatedUser actor, long client) throws SQLException {
        long owner = AccessPolicy.require(actor, AccessPolicy.Action.MANAGE_CLIENT_ACCESS).id();
        return transactions.execute(c -> {
            requireTrainer(c, owner);
            var time = accounts.utcNow();
            var data = clients.profile(c, owner, client, time);
            if (data.isEmpty()) return Optional.empty();
            return Optional.of(new ClientBlock.Overview(data.get(), blocks.history(c, owner, client),
                    time, blocks.running(c, owner, client)));
        });
    }

    public enum AccessOutcome { BLOCKED, RELEASED, UNAVAILABLE, INVALID_DEADLINE, CONFIRM_STOP }
    public record AccessResult(AccessOutcome outcome, int stopped) {}

    public AccessResult block(AuthenticatedUser actor, long client, Instant deadline, String reason,
                              boolean confirmStop) throws SQLException {
        long owner = AccessPolicy.require(actor, AccessPolicy.Action.MANAGE_CLIENT_ACCESS).id();
        String note = ClientBlock.normalize(reason);
        if (deadline != null && (deadline.isBefore(Instant.EPOCH)
                || deadline.isAfter(Instant.parse("9999-12-31T23:59:59.999Z"))))
            return new AccessResult(AccessOutcome.INVALID_DEADLINE, 0);
        var until = deadline == null ? null : LocalDateTime.ofInstant(deadline, ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.MILLIS);
        return transactions.execute(c -> {
            requireTrainer(c, owner);
            if (!blocks.lockOwned(c, owner, client)) return new AccessResult(AccessOutcome.UNAVAILABLE, 0);
            var time = accounts.utcNow();
            if (until != null && !until.isAfter(time)) return new AccessResult(AccessOutcome.INVALID_DEADLINE, 0);
            var profile = clients.profile(c, owner, client, time);
            if (profile.isEmpty() || profile.get().client().status() != UserStatus.ACTIVE)
                return new AccessResult(AccessOutcome.UNAVAILABLE, 0);
            int running = blocks.lockRunning(c, owner, client);
            if (running > 0 && !confirmStop) return new AccessResult(AccessOutcome.CONFIRM_STOP, running);
            int stopped = blocks.block(c, owner, client, time, until, note);
            if (stopped != running) throw new SQLException("Unexpected workout count while blocking");
            return new AccessResult(AccessOutcome.BLOCKED, stopped);
        });
    }

    public AccessResult unblock(AuthenticatedUser actor, long client, long expectedBlock) throws SQLException {
        long owner = AccessPolicy.require(actor, AccessPolicy.Action.MANAGE_CLIENT_ACCESS).id();
        return transactions.execute(c -> {
            requireTrainer(c, owner);
            var unavailable = new AccessResult(AccessOutcome.UNAVAILABLE, 0);
            if (!blocks.lockOwned(c, owner, client)) return unavailable;
            var time = accounts.utcNow();
            var history = blocks.history(c, owner, client);
            if (history.isEmpty() || history.getFirst().id() != expectedBlock
                    || !blocks.release(c, owner, client, expectedBlock, time)) return unavailable;
            return new AccessResult(AccessOutcome.RELEASED, 0);
        });
    }

    public static String invitationEmail(String value) {
        return EmailActivationService.address(value);
    }

    public ClientInvitation createClient(AuthenticatedUser actor, String firstName, String lastName, String email)
            throws SQLException {
        var trainer = AccessPolicy.require(actor, AccessPolicy.Action.CREATE_CLIENT);
        var client = accounts.preparePendingClient(firstName, lastName);
        String mail = invitationEmail(email);
        return transactions.execute(c -> {
            requireTrainer(c, trainer.id());
            long id = accounts.insertAccount(c, client);
            clients.insert(c, id, trainer.id());
            clients.bindAddress(c, id, mail);
            return issuePin(c, id, mail, InvitationPin.generate());
        });
    }

    public ClientInvitation reissue(AuthenticatedUser actor, long id, String email) throws SQLException {
        var trainer = AccessPolicy.require(actor, AccessPolicy.Action.CREATE_CLIENT);
        String mail = invitationEmail(email);
        return transactions.execute(c -> {
            requireTrainer(c, trainer.id());
            clients.lockPending(c, id).filter(owner -> owner == trainer.id())
                    .orElseThrow(AccessPolicy.AccessDeniedException::new);
            var previous = clients.lockLatest(c, id).orElse(null);
            String old = users.findById(c, id).orElseThrow().email();
            if (!mail.equals(old)) clients.bindAddress(c, id, mail);
            var time = now();
            clients.expirePrevious(c, id, time);
            var emails = new ba.fitnesspromjena.core.dao.JdbcEmailVerificationDao();
            var last = emails.latest(c, id).orElse(null);
            if (last != null) emails.close(c, id, last.hash(), time);
            String pin;
            do {
                pin = InvitationPin.generate();
            } while (previous != null && old != null &&
                    InvitationPin.matches("invite:" + id + ":" + old, pin, previous.hash()));
            return issuePin(c, id, mail, pin);
        });
    }

    private ClientInvitation issuePin(Connection c, long id, String mail, String pin) throws SQLException {
        var expiry = now().plus(LIFETIME);
        clients.issue(c, id, InvitationPin.encode("invite:" + id + ":" + mail, pin), expiry);
        return new ClientInvitation(id, pin, expiry);
    }

    // Compatibility with package-local development seeds and pre-FP-50 test fixtures only.
    ClientInvitation createClient(AuthenticatedUser actor, String firstName, String lastName)
            throws SQLException {
        var trainer = AccessPolicy.require(actor, AccessPolicy.Action.CREATE_CLIENT);
        var client = accounts.preparePendingClient(firstName, lastName);
        return transactions.execute(c -> {
            requireTrainer(c, trainer.id());
            long id = accounts.insertAccount(c, client);
            clients.insert(c, id, trainer.id());
            return issue(c, id, now());
        });
    }

    ClientInvitation reissue(AuthenticatedUser actor, long clientId) throws SQLException {
        var trainer = AccessPolicy.require(actor, AccessPolicy.Action.CREATE_CLIENT);
        return transactions.execute(c -> {
            requireTrainer(c, trainer.id());
            clients.lockPending(c, clientId)
                    .filter(owner -> owner == trainer.id())
                    .orElseThrow(AccessPolicy.AccessDeniedException::new);
            var time = now();
            clients.expirePrevious(c, clientId, time);
            return issue(c, clientId, time);
        });
    }

    // A rejected code returns false. Validation and duplicate e-mail errors remain distinct.
    boolean activate(String code, String email, String password) throws SQLException {
        long id = ActivationCodes.clientId(code);
        if (id == 0) return false;

        // Commit the failed attempt even if the supplied code is wrong.
        Optional<User> pending = transactions.execute(c -> {
            if (clients.lockPending(c, id).isEmpty()) return Optional.empty();
            var token = clients.lockLatest(c, id).orElse(null);
            if (!usable(token, now())) return Optional.empty();
            if (!ActivationCodes.matches(code, token.hash())) {
                // A stale invitation must not exhaust its replacement.
                if (!clients.wasIssued(c, id, ActivationCodes.hash(code))) {
                    clients.failedAttempt(c, token.id());
                }
                return Optional.empty();
            }
            return users.findById(c, id);
        });
        if (pending.isEmpty()) return false;

        // Do not hold a row lock or a pool connection while computing Argon2id.
        var client = pending.orElseThrow();
        var prepared = accounts.prepareAccount(UserRole.CLIENT, client.firstName(), client.lastName(),
                email, password);

        // Recheck everything that could have changed while hashing, under fresh locks.
        return transactions.execute(c -> {
            if (clients.lockPending(c, id).isEmpty()) return false;
            var token = clients.lockLatest(c, id).orElse(null);
            var time = now();
            if (!usable(token, time) || !ActivationCodes.matches(code, token.hash())) return false;
            clients.consume(c, token.id(), time);
            clients.activate(c, id, prepared.email(), prepared.passwordHash());
            return true;
        });
    }

    private void requireTrainer(Connection c, long id) throws SQLException {
        if (!clients.lockTrainer(c, id)) throw new AccessPolicy.AccessDeniedException();
        users.findById(c, id).filter(accounts::canSignIn)
                .orElseThrow(AccessPolicy.AccessDeniedException::new);
    }

    private ClientInvitation issue(Connection c, long id, LocalDateTime time) throws SQLException {
        var code = ActivationCodes.issue(id);
        var expires = time.plus(LIFETIME);
        clients.issue(c, id, ActivationCodes.hash(code), expires);
        return new ClientInvitation(id, code, expires);
    }

    private boolean usable(JdbcClientDao.Token token, LocalDateTime time) {
        return token != null && token.usedAt() == null && token.expiresAt().isAfter(time)
                && token.attempts() < MAX_ATTEMPTS;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }

    private final JdbcQuestionnaireDao forms = new JdbcQuestionnaireDao();

    private long lockClient(Connection c, AuthenticatedUser actor) throws SQLException {
        long id = AccessPolicy.require(actor, AccessPolicy.Action.SUBMIT_QUESTIONNAIRE).id();
        if (!new JdbcWorkoutStatusDao().lockActor(c, id, UserRole.CLIENT)
                || users.findById(c, id).filter(accounts::canSignIn).isEmpty())
            throw new AccessPolicy.AccessDeniedException();
        return id;
    }

    public Questionnaire.Status questionnaireStatus(AuthenticatedUser actor) throws SQLException {
        return transactions.execute(c -> forms.latest(c, lockClient(c, actor)));
    }

    public Optional<Questionnaire.Status> submitQuestionnaire(AuthenticatedUser actor, long expected,
                                                             Questionnaire.Answers answers) throws SQLException {
        return transactions.execute(c -> {
            long client = lockClient(c, actor);
            var current = forms.latest(c, client);
            if (current.version() != expected) return Optional.empty();
            var now = accounts.utcNow();
            if (answers == null || !answers.birthDate().isBefore(now.toLocalDate())) throw new IllegalArgumentException();
            if (current.submittedAt() != null && !now.toInstant(ZoneOffset.UTC).isAfter(current.submittedAt()))
                now = LocalDateTime.ofInstant(current.submittedAt().plusMillis(1), ZoneOffset.UTC);
            forms.insert(c, client, answers, now);
            return Optional.of(forms.latest(c, client));
        });
    }

    public Optional<Questionnaire.Entry> questionnaire(AuthenticatedUser actor, long client) throws SQLException {
        long trainer = AccessPolicy.require(actor, AccessPolicy.Action.VIEW_CLIENTS).id();
        return transactions.execute(c -> {
            requireTrainer(c, trainer);
            return forms.find(c, trainer, client);
        });
    }

    public boolean reviewQuestionnaire(AuthenticatedUser actor, long client, long version) throws SQLException {
        long trainer = AccessPolicy.require(actor, AccessPolicy.Action.VIEW_CLIENTS).id();
        return transactions.execute(c -> {
            requireTrainer(c, trainer);
            return forms.review(c, trainer, client, version, accounts.utcNow());
        });
    }

    private final JdbcMeasurementDao measures = new JdbcMeasurementDao();

    public Measurements.Report measurements(AuthenticatedUser actor, long client) throws SQLException {
        return measurementReport(actor, client, null);
    }

    public Measurements.Report recordMeasurement(AuthenticatedUser actor, long client, Measurements.Input input)
            throws SQLException {
        if (input == null) throw new IllegalArgumentException();
        return measurementReport(actor, client, input);
    }

    private Measurements.Report measurementReport(AuthenticatedUser actor, long client, Measurements.Input input)
            throws SQLException {
        return transactions.execute(c -> {
            if (actor != null && actor.role() == UserRole.TRAINER) {
                long owner = AccessPolicy.require(actor, AccessPolicy.Action.TRAINER_MEASUREMENTS).id();
                requireTrainer(c, owner);
                if (!blocks.lockOwned(c, owner, client)) throw new AccessPolicy.AccessDeniedException();
            } else {
                long id = AccessPolicy.require(actor, AccessPolicy.Action.CLIENT_MEASUREMENTS).id();
                if (id != client || !new JdbcWorkoutStatusDao().lockActor(c, id, UserRole.CLIENT))
                    throw new AccessPolicy.AccessDeniedException();
            }
            if (users.findById(c, client).filter(accounts::canSignIn).isEmpty()) {
                if (actor.role() == UserRole.TRAINER) throw new IllegalStateException("Client unavailable");
                throw new AccessPolicy.AccessDeniedException();
            }
            var today = accounts.utcNow().atOffset(ZoneOffset.UTC).atZoneSameInstant(JdbcMeasurementDao.ZONE).toLocalDate();
            if (input != null) {
                input.validate(today);
                measures.insert(c, client, actor.id(), actor.role(), input);
            }
            return Measurements.report(today, measures.history(c, client));
        });
    }

    public Optional<ProgressReport> progressReport(AuthenticatedUser actor, long client,
                                                    LocalDate from, LocalDate to) throws SQLException {
        long trainer = AccessPolicy.require(actor, AccessPolicy.Action.EXPORT_PROGRESS).id();
        ProgressReport.validatePeriod(from, to);
        var start = from.atStartOfDay(ProgressReport.ZONE).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        var until = to.plusDays(1).atStartOfDay(ProgressReport.ZONE).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        return transactions.execute(c -> {
            requireTrainer(c, trainer);
            if (!blocks.lockOwned(c, trainer, client)) return Optional.empty();
            var now = accounts.utcNow();
            var profile = clients.profile(c, trainer, client, now);
            if (profile.isEmpty()) return Optional.empty();
            var owner = users.findById(c, trainer).orElseThrow(AccessPolicy.AccessDeniedException::new);
            var workouts = new JdbcWorkoutOverviewDao().forReport(c, trainer, client, start, until);
            var history = measures.history(c, client).stream()
                    .filter(e -> !e.data().date().isBefore(from) && !e.data().date().isAfter(to)).toList();
            return Optional.of(new ProgressReport(profile.get().client().fullName(),
                    owner.firstName() + " " + owner.lastName(), from, to, workouts,
                    Measurements.report(now.atOffset(ZoneOffset.UTC).atZoneSameInstant(ProgressReport.ZONE).toLocalDate(), history)));
        });
    }

    public NutritionService nutrition() {
        return new NutritionService(transactions, users, accounts, NutritionService.directory());
    }
}
