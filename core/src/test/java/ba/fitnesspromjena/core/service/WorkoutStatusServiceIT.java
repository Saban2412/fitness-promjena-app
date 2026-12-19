package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcClientDao;
import ba.fitnesspromjena.core.dao.JdbcTrainerDao;
import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.ExerciseInput;
import ba.fitnesspromjena.core.model.User;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.model.WorkoutAction;
import ba.fitnesspromjena.core.model.WorkoutAssignment;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static ba.fitnesspromjena.core.model.UserRole.CLIENT;
import static ba.fitnesspromjena.core.model.UserRole.TRAINER;
import static ba.fitnesspromjena.core.model.WorkoutAction.CANCEL;
import static ba.fitnesspromjena.core.model.WorkoutAction.COMPLETE;
import static ba.fitnesspromjena.core.model.WorkoutAction.START;
import static ba.fitnesspromjena.core.model.WorkoutAction.STOP;
import static ba.fitnesspromjena.core.model.WorkoutStatus.CANCELLED;
import static ba.fitnesspromjena.core.model.WorkoutStatus.IN_PROGRESS;
import static ba.fitnesspromjena.core.service.WorkoutStatusService.Outcome.ALREADY_APPLIED;
import static ba.fitnesspromjena.core.service.WorkoutStatusService.Outcome.APPLIED;
import static ba.fitnesspromjena.core.service.WorkoutStatusService.Outcome.INVALID_TRANSITION;
import static ba.fitnesspromjena.core.service.WorkoutStatusService.Outcome.NOT_FOUND;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkoutStatusServiceIT extends MySqlIntegrationTest {
    private final JdbcUserDao users = new JdbcUserDao();
    private WorkoutStatusService service;
    private AuthenticatedUser trainer, client, otherTrainer, otherClient;
    private long id;

    private AuthenticatedUser account(Connection c, UserRole role) throws SQLException {
        var user = new User(null, role, "Test", "Status", uniqueEmail(), null,
                "test-fixture-only", UserStatus.ACTIVE, null, null, null, null);
        return new AuthenticatedUser(users.insert(c, user), role);
    }

    @BeforeEach void prepare() throws SQLException {
        var accounts = new AccountService(transactionManager, users);
        service = new WorkoutStatusService(transactionManager, users, accounts);
        transactionManager.execute(c -> {
            trainer = account(c, TRAINER);
            otherTrainer = account(c, TRAINER);
            client = account(c, CLIENT);
            otherClient = account(c, CLIENT);
            var trainers = new JdbcTrainerDao();
            trainers.insert(c, trainer.id());
            trainers.insert(c, otherTrainer.id());
            var clients = new JdbcClientDao();
            clients.insert(c, client.id(), trainer.id());
            clients.insert(c, otherClient.id(), trainer.id());
            return null;
        });
        var exercises = new ExerciseService(transactionManager, users, accounts);
        long key = exercises.create(trainer, new ExerciseInput("Čučanj", null, null));
        var item = new WorkoutTemplate.Item(key, 60, List.of(new WorkoutTemplate.Series(10, null)));
        var draft = new WorkoutAssignment(client.id(), Instant.now(), new WorkoutTemplate("Noge", null,
                List.of(item)), Optional.empty(), Map.of(key, new Exercise(key, "Čučanj", null, null, false)));
        var assigned = new WorkoutAssignmentService(transactionManager, users, accounts).assign(trainer, draft);
        assertEquals(WorkoutAssignmentService.Status.ASSIGNED, assigned.status());
        id = assigned.workoutId();
    }

    private record State(WorkoutStatus status, LocalDateTime start, LocalDateTime finish, LocalDateTime updated) {}

    private State read() throws SQLException {
        return transactionManager.execute(c -> {
            try (var q = c.prepareStatement("SELECT status,started_at,finished_at,updated_at FROM workouts WHERE id=?")) {
                q.setLong(1, id);
                try (var r = q.executeQuery()) {
                    assertTrue(r.next());
                    return new State(WorkoutStatus.valueOf(r.getString(1)), r.getObject(2, LocalDateTime.class),
                            r.getObject(3, LocalDateTime.class), r.getObject(4, LocalDateTime.class));
                }
            }
        });
    }

    private State applyOnce(AuthenticatedUser actor, WorkoutAction action) throws SQLException {
        var result = service.change(actor, id, action);
        assertEquals(APPLIED, result.outcome());
        assertEquals(Optional.of(action.to()), result.status());
        var state = read();
        assertEquals(action.to(), state.status());
        assertEquals(ALREADY_APPLIED, service.change(actor, id, action).outcome());
        assertEquals(state, read());
        return state;
    }

    private void reject(AuthenticatedUser actor, WorkoutAction action) throws SQLException {
        var before = read();
        var result = service.change(actor, id, action);
        assertEquals(INVALID_TRANSITION, result.outcome());
        assertEquals(Optional.of(before.status()), result.status());
        assertEquals(before, read());
    }

    @Test void startAndCompleteOnlyOnce() throws SQLException {
        reject(client, COMPLETE);
        reject(client, STOP);
        var running = applyOnce(client, START);
        assertNotNull(running.start());
        assertNull(running.finish());
        reject(trainer, CANCEL);
        var done = applyOnce(client, COMPLETE);
        assertEquals(running.start(), done.start());
        assertFalse(done.finish().isBefore(done.start()));
        reject(client, START);
        reject(client, STOP);
        reject(trainer, CANCEL);
    }

    @Test void stoppedWorkoutCannotResumeOrComplete() throws SQLException {
        var running = applyOnce(client, START);
        var stopped = applyOnce(client, STOP);
        assertEquals(running.start(), stopped.start());
        assertFalse(stopped.finish().isBefore(stopped.start()));
        reject(client, START);
        reject(client, COMPLETE);
        reject(trainer, CANCEL);
    }

    @Test void cancelledWorkoutHasNoExecutionTimes() throws SQLException {
        var cancelled = applyOnce(trainer, CANCEL);
        assertNull(cancelled.start());
        assertNull(cancelled.finish());
        reject(client, START);
        reject(client, COMPLETE);
        reject(client, STOP);
    }

    @Test void enforcesRoleOwnershipAndCurrentAccountState() throws SQLException {
        var before = read();
        var missing = service.change(client, 0, START);
        assertEquals(NOT_FOUND, missing.outcome());
        assertTrue(missing.status().isEmpty());
        assertEquals(missing, service.change(otherClient, id, START));
        assertEquals(missing, service.change(otherTrainer, id, CANCEL));
        assertThrows(AccessPolicy.AuthenticationRequiredException.class, () -> service.change(null, id, START));
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> service.change(client, id, CANCEL));
        for (var action : List.of(START, COMPLETE, STOP)) {
            assertThrows(AccessPolicy.AccessDeniedException.class, () -> service.change(trainer, id, action));
        }
        var forged = new AuthenticatedUser(trainer.id(), CLIENT);
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> service.change(forged, id, START));
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("UPDATE users SET status='BLOCKED' WHERE id=?")) {
                q.setLong(1, client.id());
                assertEquals(1, q.executeUpdate());
            }
            return null;
        });
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> service.change(client, id, START));
        assertEquals(before, read());
    }

    @Test void concurrentStartAndCancelHaveOnlyOneWinner() throws Exception {
        var gate = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var start = pool.submit(() -> {
                gate.await(10, TimeUnit.SECONDS);
                return service.change(client, id, START);
            });
            var cancel = pool.submit(() -> {
                gate.await(10, TimeUnit.SECONDS);
                return service.change(trainer, id, CANCEL);
            });
            var a = start.get(30, TimeUnit.SECONDS);
            var b = cancel.get(30, TimeUnit.SECONDS);
            var state = read();
            assertEquals(Optional.of(state.status()), a.status());
            assertEquals(a.status(), b.status());
            if (a.outcome() == APPLIED) {
                assertEquals(INVALID_TRANSITION, b.outcome());
                assertEquals(IN_PROGRESS, state.status());
                assertNotNull(state.start());
            } else {
                assertEquals(APPLIED, b.outcome());
                assertEquals(INVALID_TRANSITION, a.outcome());
                assertEquals(CANCELLED, state.status());
                assertNull(state.start());
            }
            assertNull(state.finish());
        }
    }
}
