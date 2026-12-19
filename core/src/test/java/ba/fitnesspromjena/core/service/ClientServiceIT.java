package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcTrainerDao;
import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.exception.DuplicateEmailException;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientServiceIT extends MySqlIntegrationTest {
    private static final String PASSWORD = "Example password 2026!";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-01-01T10:00:00Z"), ZoneOffset.UTC);
    private final JdbcUserDao users = new JdbcUserDao();
    private AccountService accounts;
    private ClientService clients;
    private AuthenticatedUser trainer;
    private String trainerEmail;

    @BeforeEach
    void setupClientService() throws SQLException {
        accounts = new AccountService(transactionManager, users, CLOCK);
        clients = new ClientService(transactionManager, users, accounts, CLOCK);
        trainerEmail = uniqueEmail();
        trainer = createTrainer(trainerEmail);
    }

    private AuthenticatedUser createTrainer(String email) throws SQLException {
        long id = accounts.createAccount(UserRole.TRAINER, "Test", "Trener", email, PASSWORD);
        transactionManager.execute(c -> {
            new JdbcTrainerDao().insert(c, id);
            return null;
        });
        return new AuthenticatedUser(id, UserRole.TRAINER);
    }

    private ClientInvitation invite() throws SQLException {
        return clients.createClient(trainer, "Test", "Klijent");
    }

    private record State(long owner, String status, String email, String passwordHash,
                         String tokenHash, LocalDateTime used, int attempts) {}

    private State state(long id) throws SQLException {
        return transactionManager.execute(c -> {
            try (var q = c.prepareStatement("""
                    SELECT p.trainer_id, u.status, u.email, u.password_hash, t.token_hash,
                           t.used_at, t.attempts, u.email_verified_at
                    FROM users u JOIN clients p ON p.user_id = u.id
                    JOIN auth_tokens t ON t.user_id = u.id
                    WHERE u.id = ? AND u.role = 'CLIENT' AND t.type = 'ACTIVATION'
                    ORDER BY t.id DESC LIMIT 1
                    """)) {
                q.setLong(1, id);
                try (var r = q.executeQuery()) {
                    assertTrue(r.next());
                    assertNull(r.getObject(8));
                    return new State(r.getLong(1), r.getString(2), r.getString(3), r.getString(4),
                            r.getString(5), r.getObject(6, LocalDateTime.class), r.getInt(7));
                }
            }
        });
    }

    private void change(String sql, long id) throws SQLException {
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement(sql)) {
                q.setLong(1, id);
                assertEquals(1, q.executeUpdate());
            }
            return null;
        });
    }

    @Test void activationPreservesOwnerAndIdentityAndAllowsLoginOnceActivated() throws SQLException {
        var invitation = invite();
        long id = invitation.clientId();
        var before = state(id);
        assertEquals(trainer.id(), before.owner());
        assertEquals("PENDING", before.status());
        assertNull(before.email());
        assertNull(before.passwordHash());
        assertNull(before.used());
        assertEquals(ActivationCodes.hash(invitation.code()), before.tokenHash());
        String email = uniqueEmail();
        assertTrue(clients.activate(invitation.code(), " " + email.toUpperCase(java.util.Locale.ROOT) + " ", PASSWORD));
        var after = state(id);
        assertEquals("ACTIVE", after.status());
        assertEquals(trainer.id(), after.owner());
        assertEquals(email, after.email());
        assertTrue(after.passwordHash().startsWith("$argon2id$"));
        assertEquals(LocalDateTime.now(CLOCK), after.used());
        assertEquals(new AuthenticatedUser(id, UserRole.CLIENT), accounts.authenticate(email, PASSWORD).orElseThrow());
        assertFalse(clients.activate(invitation.code(), uniqueEmail(), PASSWORD));
        assertEquals(after, state(id));
    }

    @Test void rejectsWrongClientAndCommitsFailedAttempt() throws SQLException {
        var a = invite();
        var b = invite();
        String mixed = a.clientId() + b.code().substring(b.code().indexOf('.'));
        assertFalse(clients.activate(mixed, uniqueEmail(), PASSWORD));
        assertEquals(1, state(a.clientId()).attempts());
        assertEquals(0, state(b.clientId()).attempts());
        assertTrue(clients.activate(a.code(), uniqueEmail(), PASSWORD));
    }

    @Test void onlyCurrentTrainerMayInvite() throws SQLException {
        assertThrows(AccessPolicy.AuthenticationRequiredException.class,
                () -> clients.createClient(null, "Test", "Klijent"));
        for (var actor : new AuthenticatedUser[]{new AuthenticatedUser(trainer.id(), UserRole.ADMIN),
                new AuthenticatedUser(trainer.id(), UserRole.CLIENT),
                new AuthenticatedUser(Long.MAX_VALUE, UserRole.TRAINER)}) {
            assertThrows(AccessPolicy.AccessDeniedException.class,
                    () -> clients.createClient(actor, "Test", "Klijent"));
        }
        assertThrows(IllegalArgumentException.class, () -> clients.createClient(trainer, " ", "Test"));
        change("UPDATE users SET status = 'BLOCKED' WHERE id = ?", trainer.id());
        assertThrows(AccessPolicy.AccessDeniedException.class, this::invite);
    }

    @Test void expiresExactlyAtDeadline() throws SQLException {
        var a = invite();
        assertEquals(LocalDateTime.now(CLOCK).plusHours(24), a.expiresAt());
        var later = new ClientService(transactionManager, users, accounts, Clock.offset(CLOCK, Duration.ofHours(24)));
        assertFalse(later.activate(a.code(), uniqueEmail(), PASSWORD));
        assertNull(state(a.clientId()).used());
    }

    @Test void locksAfterFiveFailuresAndOnlyOwnerCanReplace() throws SQLException {
        var a = invite();
        String invalid = ActivationCodes.issue(a.clientId());
        for (int i = 0; i < 5; i++) assertFalse(clients.activate(invalid, uniqueEmail(), PASSWORD));
        assertFalse(clients.activate(a.code(), uniqueEmail(), PASSWORD));
        assertEquals(5, state(a.clientId()).attempts());
        var other = createTrainer(uniqueEmail());
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> clients.reissue(other, a.clientId()));
        var replacement = clients.reissue(trainer, a.clientId());
        assertEquals(0, state(a.clientId()).attempts());
        assertFalse(clients.activate(a.code(), uniqueEmail(), PASSWORD));
        assertEquals(0, state(a.clientId()).attempts());
        assertTrue(clients.activate(replacement.code(), uniqueEmail(), PASSWORD));
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> clients.reissue(trainer, a.clientId()));
    }

    @Test void invalidInputAndDuplicateEmailLeaveCodeUsable() throws SQLException {
        var a = invite();
        assertThrows(IllegalArgumentException.class, () -> clients.activate(a.code(), "broken", PASSWORD));
        assertThrows(IllegalArgumentException.class, () -> clients.activate(a.code(), uniqueEmail(), "short"));
        assertThrows(DuplicateEmailException.class, () -> clients.activate(a.code(), trainerEmail, PASSWORD));
        assertNull(state(a.clientId()).used());
        assertEquals("PENDING", state(a.clientId()).status());
        assertTrue(clients.activate(a.code(), uniqueEmail(), PASSWORD));
    }

    @Test void otherTokenTypesCannotActivate() throws SQLException {
        var a = invite();
        change("UPDATE auth_tokens SET type = 'PASSWORD_RESET' WHERE user_id = ?", a.clientId());
        assertFalse(clients.activate(a.code(), uniqueEmail(), PASSWORD));
    }

    @Test void concurrentRequestsHaveExactlyOneWinner() throws Exception {
        var a = invite();
        var start = new CyclicBarrier(2);
        String one = uniqueEmail(), two = uniqueEmail();
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return clients.activate(a.code(), one, PASSWORD);
            });
            Future<Boolean> second = pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return clients.activate(a.code(), two, PASSWORD);
            });
            boolean won = first.get(30, TimeUnit.SECONDS);
            assertNotEquals(won, second.get(30, TimeUnit.SECONDS));
            assertEquals(won ? one : two, state(a.clientId()).email());
            assertNotNull(state(a.clientId()).used());
        }
    }
}
