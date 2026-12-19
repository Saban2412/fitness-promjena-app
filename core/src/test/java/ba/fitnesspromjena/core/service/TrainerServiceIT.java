package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.exception.DuplicateEmailException;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.sql.SQLException;
import java.util.Locale;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainerServiceIT extends MySqlIntegrationTest {
    private final String target = uniqueEmail();
    private static final String PASSWORD = "Generated for tests 123!";
    private final JdbcUserDao users = new JdbcUserDao();
    private AccountService accounts;
    private TrainerService trainers;

    @BeforeEach void setupTrainerService() {
        accounts = new AccountService(transactionManager, users);
        trainers = new TrainerService(transactionManager, users, accounts);
    }

    private AuthenticatedUser login(UserRole role) throws SQLException {
        String email = uniqueEmail();
        accounts.createAccount(role, "Test", "Actor", email, PASSWORD);
        return accounts.authenticate(email, PASSWORD).orElseThrow();
    }

    private long create(AuthenticatedUser actor) throws SQLException {
        return trainers.createTrainer(actor, "Novi", "Trener", target, PASSWORD);
    }

    private void checkRows(int expected) throws SQLException {
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("""
                    SELECT COUNT(u.id), COUNT(t.user_id)
                    FROM users u LEFT JOIN trainers t ON t.user_id = u.id WHERE u.email = ?
                    """)) {
                q.setString(1, target);
                try (var r = q.executeQuery()) {
                    assertTrue(r.next());
                    assertEquals(expected, r.getInt(1));
                    assertEquals(expected, r.getInt(2));
                }
            }
            return null;
        });
    }

    @Test void adminCreatesProfileAndNewTrainerCanSignIn() throws SQLException {
        long id = create(login(UserRole.ADMIN));
        checkRows(1);
        var trainer = accounts.authenticate(target, PASSWORD).orElseThrow();
        assertEquals(new AuthenticatedUser(id, UserRole.TRAINER), trainer);
        assertEquals("Novi Trener", accounts.trainerDisplayName(trainer));
    }

    @Test void duplicatePreservesOriginalCredentials() throws SQLException {
        var admin = login(UserRole.ADMIN);
        long id = create(admin);
        String other = "Different password 456!";
        assertThrows(DuplicateEmailException.class, () -> trainers.createTrainer(
                admin, "Drugi", "Trener", " " + target.toUpperCase(Locale.ROOT) + " ", other));
        checkRows(1);
        assertEquals(id, accounts.authenticate(target, PASSWORD).orElseThrow().id());
        assertTrue(accounts.authenticate(target, other).isEmpty());
    }

    @Test void trainerAndClientCannotCreateTrainer() throws SQLException {
        for (var role : new UserRole[]{UserRole.TRAINER, UserRole.CLIENT}) {
            var actor = login(role);
            assertThrows(AccessPolicy.AccessDeniedException.class, () -> create(actor));
            checkRows(0);
        }
    }

    @Test void missingIdentityIsRejected() throws SQLException {
        assertThrows(AccessPolicy.AuthenticationRequiredException.class, () -> create(null));
        checkRows(0);
    }

    @Test void staleRoleDoesNotGrantAccess() throws SQLException {
        var stale = new AuthenticatedUser(login(UserRole.CLIENT).id(), UserRole.ADMIN);
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> create(stale));
        checkRows(0);
    }

    @Test void blockedAdminCannotWrite() throws SQLException {
        var admin = login(UserRole.ADMIN);
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("UPDATE users SET status='BLOCKED', blocked_until=NULL WHERE id=?")) {
                q.setLong(1, admin.id());
                assertEquals(1, q.executeUpdate());
            }
            return null;
        });
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> create(admin));
        checkRows(0);
    }

    @Test void failedProfileInsertRollsBackUser() throws SQLException {
        var admin = login(UserRole.ADMIN);
        var error = new SQLException("Simulated failure");
        var broken = new TrainerService(transactionManager, users, accounts, (c, id) -> {
            assertTrue(users.findById(c, id).isPresent());
            throw error;
        });
        assertSame(error, assertThrows(SQLException.class, () ->
                broken.createTrainer(admin, "Test", "Trener", target, PASSWORD)));
        checkRows(0);
    }

    @Test void invalidInputDoesNotCreateUser() throws SQLException {
        var admin = login(UserRole.ADMIN);
        assertThrows(IllegalArgumentException.class, () ->
                trainers.createTrainer(admin, "Test", "Trener", target, "short"));
        checkRows(0);
    }
}
