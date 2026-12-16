package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.*;
import ba.fitnesspromjena.core.model.*;
import ba.fitnesspromjena.core.model.WorkoutTemplate.*;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;

import static ba.fitnesspromjena.core.model.UserRole.*;
import static ba.fitnesspromjena.core.model.WorkoutAction.*;
import static ba.fitnesspromjena.core.model.WorkoutStatus.*;
import static ba.fitnesspromjena.core.service.WorkoutStatusService.Outcome.*;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;
import static org.junit.jupiter.api.Assertions.*;

class WorkoutOverviewServiceIT extends MySqlIntegrationTest {
    private static final Instant TIME = Instant.parse("2026-12-19T23:30:00Z");
    private final JdbcUserDao users = new JdbcUserDao();
    private WorkoutOverviewService dashboard;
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
        var accounts = new AccountService(transactionManager, users);
        dashboard = new WorkoutOverviewService(transactionManager, users, accounts);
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

    @Test void onlyOwnerCanReadListAndDetails() throws SQLException {
        assertTrue(dashboard.list(other).isEmpty());
        assertTrue(dashboard.find(other, id).isEmpty());
        assertTrue(dashboard.find(owner, 0).isEmpty());
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> dashboard.list(client));
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> dashboard.find(client, id));
        assertThrows(AccessPolicy.AuthenticationRequiredException.class, () -> dashboard.list(null));
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("UPDATE users SET status='BLOCKED' WHERE id=?")) {
                q.setLong(1, owner.id());
                assertEquals(1, q.executeUpdate());
            }
            return null;
        });
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> dashboard.find(owner, id));
    }

    @Test void readsOrderedSnapshotAfterCatalogChanges() throws SQLException {
        assertTrue(exercises.update(owner, key, new ExerciseInput("Novo", null, null)));
        assertTrue(exercises.archive(owner, key));
        var data = dashboard.find(owner, id).orElseThrow();
        assertEquals(List.of(data.workout()), dashboard.list(owner));
        assertEquals(client.id(), data.workout().clientId());
        assertEquals("Test Pregled", data.workout().clientName());
        assertEquals("Noge", data.workout().name());
        assertEquals(TIME, data.workout().scheduledAt());
        assertEquals("Napomena", data.notes());
        assertEquals(2, data.exercises().size());
        var first = data.exercises().getFirst();
        assertEquals("Čučanj", first.name());
        assertEquals("Opis", first.description());
        assertEquals(60, first.restSeconds());
        assertEquals(List.of(new WorkoutOverview.SetEntry(1, 8, new BigDecimal("40.50")),
                new WorkoutOverview.SetEntry(2, 10, null)), first.sets());
        assertEquals(2, data.exercises().getLast().position());
        assertEquals(30, data.exercises().getLast().restSeconds());
    }

    @Test void refreshReflectsExecutionAndCancellation() throws SQLException {
        long cancelled = assign();
        long stopped = assign();
        assertEquals(ASSIGNED, dashboard.find(owner, id).orElseThrow().workout().status());
        assertEquals(APPLIED, statuses.change(client, id, START).outcome());
        assertEquals(IN_PROGRESS, dashboard.find(owner, id).orElseThrow().workout().status());
        assertEquals(INVALID_TRANSITION, statuses.change(owner, id, CANCEL).outcome());
        assertEquals(APPLIED, statuses.change(client, id, COMPLETE).outcome());
        assertEquals(APPLIED, statuses.change(owner, cancelled, CANCEL).outcome());
        assertEquals(APPLIED, statuses.change(client, stopped, START).outcome());
        assertEquals(APPLIED, statuses.change(client, stopped, STOP).outcome());
        var rows = dashboard.list(owner);
        assertEquals(List.of(stopped, cancelled, id), rows.stream().map(WorkoutOverview::id).toList());
        assertEquals(List.of(STOPPED, CANCELLED, COMPLETED), rows.stream().map(WorkoutOverview::status).toList());
        assertTrue(rows.stream().noneMatch(WorkoutOverview::active));
        var done = dashboard.find(owner, id).orElseThrow();
        assertNotNull(done.startedAt());
        assertNotNull(done.finishedAt());
        var prior = dashboard.find(owner, cancelled).orElseThrow();
        assertNull(prior.startedAt());
        assertNull(prior.finishedAt());
        assertEquals(done.exercises(), prior.exercises());
    }
}
