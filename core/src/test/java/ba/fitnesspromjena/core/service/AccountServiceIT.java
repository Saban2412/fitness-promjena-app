package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.exception.DuplicateEmailException;
import ba.fitnesspromjena.core.model.User;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountServiceIT extends MySqlIntegrationTest {
    private static final String PASSWORD = "Testna fraza broj 42!";
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), ZoneOffset.UTC);
    private final UserDao users = new JdbcUserDao();
    private final String login = uniqueEmail();
    private AccountService service;

    @BeforeEach
    void initAccounts() {
        service = new AccountService(transactionManager, users, CLOCK);
    }

    @Test
    void storesHashAndAuthenticatesWithNormalizedLogin() throws SQLException {
        long id = create("  " + login.toUpperCase(Locale.ROOT) + "  ", PASSWORD);
        User saved = transactionManager.execute(c -> users.findById(c, id).orElseThrow());
        assertEquals(login, saved.email());
        assertNotEquals(PASSWORD, saved.passwordHash());
        assertTrue(saved.passwordHash().startsWith("$argon2id$"));
        assertTrue(new PasswordHasher().matches(PASSWORD, saved.passwordHash()));
        assertEquals(new AuthenticatedUser(id, UserRole.TRAINER),
                service.authenticate(" " + login + " ", PASSWORD).orElseThrow());
    }

    @Test
    void rejectsWrongPasswordAndUnknownAccount() throws SQLException {
        create(login, PASSWORD);
        assertTrue(service.authenticate(login, PASSWORD + " ").isEmpty());
        assertTrue(service.authenticate("other-" + login, PASSWORD).isEmpty());
        assertTrue(service.authenticate(login, null).isEmpty());
    }

    @Test
    void duplicateCannotReplaceOriginalCredentials() throws SQLException {
        long id = create(login, PASSWORD);
        String other = "Druga testna lozinka!";
        assertThrows(DuplicateEmailException.class,
                () -> create(login.toUpperCase(Locale.ROOT), other));
        assertEquals(id, service.authenticate(login, PASSWORD).orElseThrow().id());
        assertTrue(service.authenticate(login, other).isEmpty());
        long count = transactionManager.execute(c -> {
            try (var query = c.prepareStatement("SELECT COUNT(*) FROM users WHERE email = ?")) {
                query.setString(1, login);
                try (var rows = query.executeQuery()) {
                    rows.next();
                    return rows.getLong(1);
                }
            }
        });
        assertEquals(1L, count);
    }

    @Test
    void rejectsInvalidInputBeforeWriting() throws SQLException {
        assertThrows(IllegalArgumentException.class, () -> create(login, "short"));
        assertThrows(IllegalArgumentException.class, () -> create(login, "x".repeat(129)));
        assertThrows(IllegalArgumentException.class, () -> create("bad-email", PASSWORD));
        assertThrows(IllegalArgumentException.class, () -> create(login, " ".repeat(16)));
        boolean missing = transactionManager.execute(c -> users.findByEmail(c, login).isEmpty());
        assertTrue(missing);
    }

    @Test
    void rejectsPendingEvenWithMatchingHash() throws SQLException {
        insertWithStatus(UserStatus.PENDING, null, true);
        assertTrue(service.authenticate(login, PASSWORD).isEmpty());
    }

    @Test
    void rejectsPendingWithoutHash() throws SQLException {
        insertWithStatus(UserStatus.PENDING, null, false);
        assertTrue(service.authenticate(login, PASSWORD).isEmpty());
    }

    @Test
    void rejectsPermanentBlock() throws SQLException {
        insertWithStatus(UserStatus.BLOCKED, null, true);
        assertTrue(service.authenticate(login, PASSWORD).isEmpty());
    }

    @Test
    void rejectsUnexpiredBlock() throws SQLException {
        insertWithStatus(UserStatus.BLOCKED, LocalDateTime.now(CLOCK).plusSeconds(1), true);
        assertTrue(service.authenticate(login, PASSWORD).isEmpty());
    }

    @Test
    void permitsLoginAtExpiry() throws SQLException {
        insertWithStatus(UserStatus.BLOCKED, LocalDateTime.now(CLOCK), true);
        assertTrue(service.authenticate(login, PASSWORD).isPresent());
    }

    @Test
    void participatesInOuterTransaction() throws SQLException {
        User prepared = service.prepareAccount(UserRole.TRAINER, "Test", "Trener", login, PASSWORD);
        IllegalStateException expected = new IllegalStateException("Simulated profile failure");
        assertSame(expected, assertThrows(IllegalStateException.class, () -> transactionManager.execute(c -> {
            service.insertAccount(c, prepared);
            throw expected;
        })));
        boolean missing = transactionManager.execute(c -> users.findByEmail(c, login).isEmpty());
        assertTrue(missing);
    }

    private long create(String email, String password) throws SQLException {
        return service.createAccount(UserRole.TRAINER, "Test", "Trener", email, password);
    }

    private void insertWithStatus(UserStatus status, LocalDateTime until, boolean withHash)
            throws SQLException {
        String hash = withHash ? new PasswordHasher().hash(PASSWORD) : null;
        User user = new User(null, UserRole.CLIENT, "Test", "Klijent", login, null,
                hash, status, until, null, null, null);
        transactionManager.execute(c -> users.insert(c, user));
    }
    @Test
    void trainerReadsOwnDisplayName() throws SQLException {

        create(login, PASSWORD);

        AuthenticatedUser actor = service
                .authenticate(login, PASSWORD)
                .orElseThrow();

        assertEquals(
                "Test Trener",
                service.trainerDisplayName(actor)
        );
    }
    @Test
    void clientCannotReadTrainerDisplayName()
            throws SQLException {

        service.createAccount(
                UserRole.CLIENT,
                "Test",
                "Klijent",
                login,
                PASSWORD
        );

        AuthenticatedUser actor = service
                .authenticate(login, PASSWORD)
                .orElseThrow();

        assertThrows(
                AccessPolicy.AccessDeniedException.class,
                () -> service.trainerDisplayName(actor)
        );
    }
    @Test
    void anonymousCallIsRejected() {

        assertThrows(
                AccessPolicy.AuthenticationRequiredException.class,
                () -> service.trainerDisplayName(null)
        );
    }
    @Test
    void staleRoleCannotOverrideDatabaseRole()
            throws SQLException {

        long id = service.createAccount(
                UserRole.CLIENT,
                "Test",
                "Klijent",
                login,
                PASSWORD
        );

        AuthenticatedUser stale =
                new AuthenticatedUser(
                        id,
                        UserRole.TRAINER
                );

        assertThrows(
                AccessPolicy.AccessDeniedException.class,
                () -> service.trainerDisplayName(stale)
        );
    }
    @Test
    void blockAfterLoginTakesEffectOnNextRead()
            throws SQLException {

        create(login, PASSWORD);

        AuthenticatedUser actor = service
                .authenticate(login, PASSWORD)
                .orElseThrow();

        transactionManager.execute(connection -> {

            try (var statement = connection.prepareStatement(
                    """
                    UPDATE users
                    SET status = 'BLOCKED',
                        blocked_until = NULL
                    WHERE id = ?
                    """
            )) {

                statement.setLong(1, actor.id());

                assertEquals(
                        1,
                        statement.executeUpdate()
                );
            }

            return null;
        });

        assertThrows(
                AccessPolicy.AccessDeniedException.class,
                () -> service.trainerDisplayName(actor)
        );
    }
}
