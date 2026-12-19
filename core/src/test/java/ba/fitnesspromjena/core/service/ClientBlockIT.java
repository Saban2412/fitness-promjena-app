package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcClientBlockDao;
import ba.fitnesspromjena.core.dao.JdbcTrainerDao;
import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.ClientBlock;
import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.ExerciseInput;
import ba.fitnesspromjena.core.model.User;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.model.WorkoutAction;
import ba.fitnesspromjena.core.model.WorkoutAssignment;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Item;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Series;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static ba.fitnesspromjena.core.model.UserRole.CLIENT;
import static ba.fitnesspromjena.core.model.UserRole.TRAINER;
import static ba.fitnesspromjena.core.model.WorkoutAction.COMPLETE;
import static ba.fitnesspromjena.core.model.WorkoutAction.START;
import static ba.fitnesspromjena.core.service.ClientService.AccessOutcome.BLOCKED;
import static ba.fitnesspromjena.core.service.ClientService.AccessOutcome.CONFIRM_STOP;
import static ba.fitnesspromjena.core.service.ClientService.AccessOutcome.INVALID_DEADLINE;
import static ba.fitnesspromjena.core.service.ClientService.AccessOutcome.RELEASED;
import static ba.fitnesspromjena.core.service.ClientService.AccessOutcome.UNAVAILABLE;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientBlockIT extends MySqlIntegrationTest {
    private static final String PASSWORD = "Test client password 28!";
    private static final Instant BASE = Instant.parse("2027-01-01T10:00:00Z");
    private final JdbcUserDao users = new JdbcUserDao();
    private final String email = uniqueEmail();
    private AccountService accounts;
    private ClientService clients;
    private WorkoutAssignmentService assignments;
    private WorkoutStatusService statuses;
    private WorkoutOverviewService dashboard;
    private AuthenticatedUser trainer, other, client;
    private WorkoutAssignment draft;

    private void at(Instant time) {
        accounts = new AccountService(transactionManager, users, Clock.fixed(time, ZoneOffset.UTC));
        clients = new ClientService(transactionManager, users, accounts);
        assignments = new WorkoutAssignmentService(transactionManager, users, accounts);
        statuses = new WorkoutStatusService(transactionManager, users, accounts);
        dashboard = new WorkoutOverviewService(transactionManager, users, accounts);
    }

    private AuthenticatedUser trainer() throws SQLException {
        return transactionManager.execute(c -> {
            long id = users.insert(c, new User(null, TRAINER, "Test", "Trener", uniqueEmail(),
                    null, "fixture", UserStatus.ACTIVE, null, null, null, null));
            new JdbcTrainerDao().insert(c, id);
            return new AuthenticatedUser(id, TRAINER);
        });
    }

    @BeforeEach void prepare() throws SQLException {
        at(BASE);
        trainer = trainer();
        other = trainer();
        var invite = clients.createClient(trainer, "Test", "Klijent");
        assertTrue(clients.activate(invite.code(), email, PASSWORD));
        client = accounts.authenticate(email, PASSWORD).orElseThrow();
        var exercises = new ExerciseService(transactionManager, users, accounts);
        long key = exercises.create(trainer, new ExerciseInput("Vježba", null, null));
        var item = new Item(key, 45, List.of(new Series(8, null)));
        draft = new WorkoutAssignment(client.id(), BASE, new WorkoutTemplate("Test", null, List.of(item)),
                Optional.empty(), Map.of(key, new Exercise(key, "Vježba", null, null, false)));
    }

    private long assign() throws SQLException {
        var result = assignments.assign(trainer, draft);
        assertEquals(WorkoutAssignmentService.Status.ASSIGNED, result.status());
        return result.workoutId();
    }

    private ClientBlock.Overview profile() throws SQLException {
        return clients.access(trainer, client.id()).orElseThrow();
    }

    private void start(long id) throws SQLException {
        assertEquals(WorkoutStatusService.Outcome.APPLIED, statuses.change(client, id, START).outcome());
    }

    @Test void blocksExistingSessionStopsOnlyRunningAndPreservesHistory() throws SQLException {
        long first = assign(), second = assign(), pending = assign(), completed = assign();
        start(completed);
        statuses.change(client, completed, COMPLETE);
        start(first);
        start(second);
        var inbox = new NotificationService(transactionManager, users, accounts);
        var before = inbox.list(trainer);
        assertEquals(2, profile().running());
        assertEquals(CONFIRM_STOP, clients.block(trainer, client.id(), null, null, false).outcome());
        assertTrue(profile().history().isEmpty());
        var result = clients.block(trainer, client.id(), null, " Pauza ", true);
        assertEquals(BLOCKED, result.outcome());
        assertEquals(2, result.stopped());
        assertEquals(before, inbox.list(trainer));
        assertTrue(accounts.authenticate(email, PASSWORD).isEmpty());
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> statuses.change(client, pending, START));
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> statuses.change(client, first, COMPLETE));
        assertEquals(WorkoutAssignmentService.Status.CLIENT_UNAVAILABLE, assignments.assign(trainer, draft).status());
        assertEquals(UserStatus.BLOCKED, profile().profile().client().status());
        assertEquals(UNAVAILABLE, clients.block(trainer, client.id(), null, null, true).outcome());
        assertEquals(1, profile().history().size());
        var event = profile().history().getFirst();
        assertEquals("Pauza", event.reason());
        assertEquals(2, event.stopped());
        assertEquals(UNAVAILABLE, clients.unblock(other, client.id(), event.id()).outcome());
        assertEquals(RELEASED, clients.unblock(trainer, client.id(), event.id()).outcome());
        assertEquals(UNAVAILABLE, clients.unblock(trainer, client.id(), event.id()).outcome());
        assertEquals(client, accounts.authenticate(email, PASSWORD).orElseThrow());
        assertNotNull(profile().history().getFirst().released());
        for (long id : List.of(first, second)) {
            var data = dashboard.find(trainer, id).orElseThrow();
            assertTrue(data.stoppedByBlock());
            assertEquals(WorkoutStatus.STOPPED, data.workout().status());
            assertFalse(data.finishedAt().isBefore(data.startedAt()));
        }
        assertEquals(WorkoutStatus.COMPLETED, dashboard.find(trainer, completed).orElseThrow().workout().status());
        assertEquals(WorkoutStatus.ASSIGNED, dashboard.find(trainer, pending).orElseThrow().workout().status());
        start(pending);
    }

    @Test void expiryIsEffectiveAtDeadlineAcrossAllServices() throws SQLException {
        long id = assign();
        var end = BASE.plusSeconds(3600);
        assertEquals(INVALID_DEADLINE, clients.block(trainer, client.id(), BASE, null, false).outcome());
        assertEquals(BLOCKED, clients.block(trainer, client.id(), end, " ", false).outcome());
        var entry = profile().history().getFirst();
        assertNull(entry.reason());
        at(end.minusMillis(1));
        assertEquals(UserStatus.BLOCKED, clients.search(trainer, email).getFirst().status());
        at(end);
        assertEquals(client, accounts.authenticate(email, PASSWORD).orElseThrow());
        assertEquals(UserStatus.ACTIVE, clients.profile(trainer, client.id()).orElseThrow().client().status());
        assertEquals(profile().asOf(), entry.endedAt(profile().asOf()));
        assign();
        assertEquals(UserStatus.ACTIVE, clients.search(trainer, email).getFirst().status());
        var restored = transactionManager.execute(c -> users.findById(c, client.id()).orElseThrow());
        assertEquals(UserStatus.ACTIVE, restored.status());
        assertNull(restored.blockedUntil());
        start(id);
        assertEquals(BLOCKED, clients.block(trainer, client.id(), end.plusSeconds(60), null, true).outcome());
        assertEquals(2, profile().history().size());
        assertEquals(UNAVAILABLE, clients.unblock(trainer, client.id(), entry.id()).outcome());
        assertEquals(RELEASED, clients.unblock(trainer, client.id(), profile().history().getFirst().id()).outcome());
        assertEquals(UserStatus.ACTIVE, profile().profile().client().status());
    }

    @Test void deniesOtherTrainerPendingAndWrongRoles() throws SQLException {
        long pending = clients.createClient(trainer, "Test", "Pending").clientId();
        assertEquals(UNAVAILABLE, clients.block(trainer, pending, null, null, true).outcome());
        assertTrue(clients.access(other, client.id()).isEmpty());
        assertEquals(UNAVAILABLE, clients.block(other, client.id(), null, null, true).outcome());
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> clients.block(client, client.id(), null, null, true));
        assertThrows(AccessPolicy.AuthenticationRequiredException.class, () -> clients.unblock(null, client.id(), 1));
        assertTrue(profile().history().isEmpty());
    }

    @Test void rollbackPreservesTokenAndWorkout() throws SQLException {
        long id = assign();
        start(id);
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("""
                    INSERT INTO refresh_tokens(user_id,token_hash,expires_at)
                    VALUES (?,?,DATE_ADD(UTC_TIMESTAMP(3), INTERVAL 1 DAY))
                    """)) {
                q.setLong(1, client.id());
                q.setString(2, UUID.randomUUID().toString().replace("-", "").repeat(2));
                q.executeUpdate();
            }
            return null;
        });
        var failure = assertThrows(SQLException.class, () -> transactionManager.execute(c -> {
            var dao = new JdbcClientBlockDao();
            assertTrue(dao.lockOwned(c, trainer.id(), client.id()));
            assertEquals(1, dao.block(c, trainer.id(), client.id(), accounts.utcNow(), null, null));
            throw new SQLException("FP28 rollback");
        }));
        assertEquals("FP28 rollback", failure.getMessage());
        assertTrue(profile().history().isEmpty());
        assertEquals(1, profile().running());
        assertEquals(UserStatus.ACTIVE, profile().profile().client().status());
        assertFalse(revoked());
        clients.block(trainer, client.id(), null, null, true);
        assertTrue(revoked());
    }

    private boolean revoked() throws SQLException {
        return transactionManager.execute(c -> {
            try (var q = c.prepareStatement("SELECT revoked_at FROM refresh_tokens WHERE user_id=?")) {
                q.setLong(1, client.id());
                try (var r = q.executeQuery()) {
                    assertTrue(r.next());
                    return r.getObject(1) != null;
                }
            }
        });
    }

    @Test void simultaneousStartAndBlockLeaveNoRunningWorkout() throws Exception {
        long id = assign();
        var gate = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var start = pool.submit(() -> {
                gate.await(10, TimeUnit.SECONDS);
                try { start(id); return true; }
                catch (AccessPolicy.AccessDeniedException expected) { return false; }
            });
            var block = pool.submit(() -> {
                gate.await(10, TimeUnit.SECONDS);
                return clients.block(trainer, client.id(), null, null, true);
            });
            var outcome = block.get(30, TimeUnit.SECONDS);
            assertEquals(BLOCKED, outcome.outcome());
            assertEquals(start.get(30, TimeUnit.SECONDS) ? 1 : 0, outcome.stopped());
            assertEquals(0, profile().running());
        }
    }
}
