package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcClientDao;
import ba.fitnesspromjena.core.dao.JdbcNotificationDao;
import ba.fitnesspromjena.core.dao.JdbcTrainerDao;
import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.ExerciseInput;
import ba.fitnesspromjena.core.model.TrainerNotification;
import ba.fitnesspromjena.core.model.User;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.model.WorkoutAssignment;
import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Item;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Series;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static ba.fitnesspromjena.core.model.UserRole.CLIENT;
import static ba.fitnesspromjena.core.model.UserRole.TRAINER;
import static ba.fitnesspromjena.core.model.WorkoutAction.CANCEL;
import static ba.fitnesspromjena.core.model.WorkoutAction.COMPLETE;
import static ba.fitnesspromjena.core.model.WorkoutAction.START;
import static ba.fitnesspromjena.core.model.WorkoutAction.STOP;
import static ba.fitnesspromjena.core.model.WorkoutStatus.IN_PROGRESS;
import static ba.fitnesspromjena.core.service.WorkoutStatusService.Outcome.ALREADY_APPLIED;
import static ba.fitnesspromjena.core.service.WorkoutStatusService.Outcome.APPLIED;
import static ba.fitnesspromjena.core.service.WorkoutStatusService.Outcome.INVALID_TRANSITION;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationServiceIT extends MySqlIntegrationTest {
    private static final Instant TIME = Instant.parse("2026-12-19T23:30:00Z");
    private final JdbcUserDao users = new JdbcUserDao();
    private NotificationService inbox;
    private AccountService accounts;
    private WorkoutAssignmentService assignments;
    private WorkoutStatusService statuses;
    private ExerciseService exercises;
    private AuthenticatedUser owner, other, client;
    private WorkoutAssignment draft;
    private long id, key;

    private AuthenticatedUser account(Connection c, UserRole role) throws SQLException {
        var user = new User(null, role, "Test", "Pregled", uniqueEmail(), null,
                "fixture-only", UserStatus.ACTIVE, null, null, null, null);
        return new AuthenticatedUser(users.insert(c, user), role);
    }

    @BeforeEach void prepare() throws SQLException {
        accounts = new AccountService(transactionManager, users);
        inbox = new NotificationService(transactionManager, users, accounts);
        assignments = new WorkoutAssignmentService(transactionManager, users, accounts);
        statuses = new WorkoutStatusService(transactionManager, users, accounts);
        exercises = new ExerciseService(transactionManager, users, accounts);
        transactionManager.execute(c -> {
            owner = account(c, TRAINER);
            other = account(c, TRAINER);
            client = account(c, CLIENT);
            var trainers = new JdbcTrainerDao();
            trainers.insert(c, owner.id());
            trainers.insert(c, other.id());
            new JdbcClientDao().insert(c, client.id(), owner.id());
            return null;
        });
        key = exercises.create(owner, new ExerciseInput("Čučanj", "Opis", null));
        var exercise = new Exercise(key, "Čučanj", "Opis", null, false);
        var first = new Item(key, 60, List.of(new Series(8, new BigDecimal("40.50")), new Series(10, null)));
        var last = new Item(key, 30, List.of(new Series(12, null)));
        draft = new WorkoutAssignment(client.id(), TIME, new WorkoutTemplate("Noge", "Napomena",
                List.of(first, last)), Optional.empty(), Map.of(key, exercise));
        id = assign();
    }

    private long assign() throws SQLException {
        var result = assignments.assign(owner, draft);
        assertEquals(WorkoutAssignmentService.Status.ASSIGNED, result.status());
        return result.workoutId();
    }

    @Test void onlyTheOwningTrainerReceivesAndCanReadTheResult() throws SQLException {
        assertEquals(INVALID_TRANSITION, statuses.change(client, id, COMPLETE).outcome());
        assertEquals(APPLIED, statuses.change(client, id, START).outcome());
        assertTrue(inbox.list(owner).isEmpty());
        assertEquals(APPLIED, statuses.change(client, id, COMPLETE).outcome());
        assertEquals(ALREADY_APPLIED, statuses.change(client, id, COMPLETE).outcome());
        assertEquals(INVALID_TRANSITION, statuses.change(client, id, STOP).outcome());
        var rows = inbox.list(owner);
        assertEquals(1, rows.size());
        var item = rows.getFirst();
        assertEquals("WORKOUT_COMPLETED", item.type());
        assertEquals(id, item.workoutId().longValue());
        assertTrue(item.body().contains("Test Pregled"));
        assertFalse(item.body().contains("Napomena"));
        assertTrue(item.unread());
        assertNotNull(item.createdAt());
        assertTrue(inbox.list(other).isEmpty());
        assertEquals(0L, inbox.unread(other));
        assertTrue(inbox.markRead(other, List.of(item.id())).isEmpty());
        assertEquals(1L, inbox.unread(owner));
        var read = inbox.markRead(owner, List.of(item.id())).getFirst();
        assertNotNull(read.readAt());
        assertEquals(0L, inbox.unread(owner));
        assertEquals(read, inbox.markRead(owner, List.of(item.id())).getFirst());
    }

    @Test void markingVisibleRowsDoesNotConsumeNewArrivals() throws SQLException {
        assertEquals(APPLIED, statuses.change(owner, assign(), CANCEL).outcome());
        assertTrue(inbox.list(owner).isEmpty());
        statuses.change(client, id, START);
        statuses.change(client, id, STOP);
        assertEquals(ALREADY_APPLIED, statuses.change(client, id, STOP).outcome());
        var first = inbox.list(owner).getFirst();
        assertEquals("WORKOUT_STOPPED", first.type());
        long next = assign();
        statuses.change(client, next, START);
        statuses.change(client, next, COMPLETE);
        var updated = inbox.markRead(owner, List.of(first.id()));
        assertEquals(2, updated.size());
        assertEquals(next, updated.getFirst().workoutId().longValue());
        assertTrue(updated.getFirst().unread());
        assertFalse(updated.getLast().unread());
        assertTrue(inbox.markRead(owner, updated.stream().map(TrainerNotification::id).toList())
                .stream().noneMatch(TrainerNotification::unread));
        assertTrue(inbox.list(other).isEmpty());
    }

    @Test void failureAfterNotificationInsertRollsBackBothWrites() throws SQLException {
        statuses.change(client, id, START);
        var broken = new WorkoutStatusService(transactionManager, users, accounts, (c, workout, action) -> {
            new JdbcNotificationDao().insertResult(c, workout, action);
            throw new SQLException("FP27 rollback");
        });
        var error = assertThrows(SQLException.class, () -> broken.change(client, id, STOP));
        assertEquals("FP27 rollback", error.getMessage());
        assertTrue(inbox.list(owner).isEmpty());
        var dashboard = new WorkoutOverviewService(transactionManager, users, accounts);
        assertEquals(IN_PROGRESS, dashboard.find(owner, id).orElseThrow().workout().status());
        assertEquals(APPLIED, statuses.change(client, id, STOP).outcome());
        assertEquals(1L, inbox.unread(owner));
    }

    @Test void rejectsUnauthorizedReaders() throws SQLException {
        assertThrows(AccessPolicy.AuthenticationRequiredException.class, () -> inbox.list(null));
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> inbox.unread(client));
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> inbox.markRead(client, List.of(1L)));
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("UPDATE users SET status='BLOCKED' WHERE id=?")) {
                q.setLong(1, owner.id());
                assertEquals(1, q.executeUpdate());
            }
            return null;
        });
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> inbox.list(owner));
    }
}
