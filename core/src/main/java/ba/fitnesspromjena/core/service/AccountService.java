package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.User;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.util.TransactionManager;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class AccountService {

    private static final int MIN_LENGTH = 15;
    private static final int MAX_LENGTH = 128;

    private final TransactionManager transactions;
    private final UserDao users;
    private final PasswordHasher passwords = new PasswordHasher();
    private final Clock clock;

    private final String dummyHash =
            passwords.hash(UUID.randomUUID().toString());

    public AccountService(
            TransactionManager transactions,
            UserDao users
    ) {
        this(transactions, users, Clock.systemUTC());
    }

    AccountService(
            TransactionManager transactions,
            UserDao users,
            Clock clock
    ) {
        this.transactions = Objects.requireNonNull(transactions);
        this.users = Objects.requireNonNull(users);
        this.clock = Objects.requireNonNull(clock);
    }

    User preparePendingClient(String firstName, String lastName) {
        return new User(null, UserRole.CLIENT, name(firstName), name(lastName),
                null, null, null, UserStatus.PENDING, null, null, null, null);
    }

    User prepareAccount(
            UserRole role,
            String firstName,
            String lastName,
            String email,
            String password
    ) {

        String login = normalize(email);

        if (!validLogin(login)) {
            throw new IllegalArgumentException(
                    "Invalid email address."
            );
        }

        if (password == null
                || password.isBlank()
                || tooLong(password)
                || password.codePointCount(
                0,
                password.length()
        ) < MIN_LENGTH) {

            throw new IllegalArgumentException(
                    "Invalid password length or blank password."
            );
        }

        return new User(
                null,
                Objects.requireNonNull(role),
                name(firstName),
                name(lastName),
                login,
                null,
                passwords.hash(password),
                UserStatus.ACTIVE,
                null,
                null,
                null,
                null
        );
    }

    long insertAccount(
            Connection connection,
            User prepared
    ) throws SQLException {

        return users.insert(connection, prepared);
    }

    long createAccount(
            UserRole role,
            String firstName,
            String lastName,
            String email,
            String password
    ) throws SQLException {

        User prepared = prepareAccount(
                role,
                firstName,
                lastName,
                email,
                password
        );

        return transactions.execute(
                connection -> insertAccount(connection, prepared)
        );
    }

    public Optional<AuthenticatedUser> authenticate(
            String email,
            String password
    ) throws SQLException {

        String login = normalize(email);

        if (!validLogin(login)
                || password == null
                || password.isBlank()
                || tooLong(password)) {

            return Optional.empty();
        }

        Optional<User> found = transactions.execute(
                connection -> users.findByEmail(connection, login)
        );

        Optional<String> encoded = found
                .map(User::passwordHash)
                .filter(hash -> !hash.isBlank());

        boolean matched = passwords.matches(
                password,
                encoded.orElse(dummyHash)
        );

        if (!matched || encoded.isEmpty()) {
            return Optional.empty();
        }

        // A block or credential change may have happened during password verification.
        return transactions.execute(c -> users.findById(c, found.orElseThrow().id()))
                .filter(user -> login.equals(user.email()) && encoded.get().equals(user.passwordHash()))
                .filter(this::canSignIn)
                .map(user -> new AuthenticatedUser(user.id(), user.role()));
    }

    LocalDateTime utcNow() {
        return LocalDateTime.now(clock.withZone(java.time.ZoneOffset.UTC))
                .truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
    }

    boolean canSignIn(User user) {
        return user.status().effective(user.blockedUntil(), utcNow()) == UserStatus.ACTIVE;
    }

    private static String normalize(String email) {

        return email == null
                ? ""
                : email.strip().toLowerCase(Locale.ROOT);
    }

    private static boolean validLogin(String login) {

        int at = login.indexOf('@');

        return login.length() <= 255
                && at > 0
                && at == login.lastIndexOf('@')
                && at < login.length() - 1
                && login.codePoints()
                .noneMatch(Character::isWhitespace);
    }

    private static String name(String value) {

        if (value == null
                || value.isBlank()
                || value.strip().length() > 100) {

            throw new IllegalArgumentException(
                    "Invalid name."
            );
        }

        return value.strip();
    }

    private static boolean tooLong(String password) {

        return password.length() > MAX_LENGTH * 2
                || password.codePointCount(
                0,
                password.length()
        ) > MAX_LENGTH;
    }
    public String trainerDisplayName(
            AuthenticatedUser actor
    ) throws SQLException {

        AuthenticatedUser trainer =
                AccessPolicy.require(
                        actor,
                        AccessPolicy.Action.VIEW_TRAINER_HOME
                );

        return transactions.execute(connection -> {

            User account = users
                    .findById(connection, trainer.id())
                    .filter(user ->
                            user.role() == UserRole.TRAINER
                    )
                    .filter(this::canSignIn)
                    .orElseThrow(
                            AccessPolicy.AccessDeniedException::new
                    );

            return account.firstName()
                    + " "
                    + account.lastName();
        });
    }
}