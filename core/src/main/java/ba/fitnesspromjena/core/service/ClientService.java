package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.model.ClientSummary;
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
            return clients.search(c, owner, query);
        });
    }

    public Optional<ClientProfile> profile(AuthenticatedUser actor, long clientId) throws SQLException {
        long owner = AccessPolicy.require(actor, AccessPolicy.Action.VIEW_CLIENTS).id();
        return transactions.execute(c -> {
            requireTrainer(c, owner);
            return clients.profile(c, owner, clientId);
        });
    }

    public ClientInvitation createClient(AuthenticatedUser actor, String firstName, String lastName)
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

    public ClientInvitation reissue(AuthenticatedUser actor, long clientId) throws SQLException {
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
    public boolean activate(String code, String email, String password) throws SQLException {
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
}
