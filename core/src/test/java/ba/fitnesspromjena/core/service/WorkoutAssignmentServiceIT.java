package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.dao.JdbcWorkoutDao;
import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.ExerciseInput;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.WorkoutAction;
import ba.fitnesspromjena.core.model.WorkoutAssignment;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Item;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Saved;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Series;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static ba.fitnesspromjena.core.service.WorkoutAssignmentService.Status.ASSIGNED;
import static ba.fitnesspromjena.core.service.WorkoutAssignmentService.Status.CLIENT_UNAVAILABLE;
import static ba.fitnesspromjena.core.service.WorkoutAssignmentService.Status.SOURCE_CHANGED;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkoutAssignmentServiceIT extends MySqlIntegrationTest {
    private static final String PASS = "Test only passphrase 42!";
    private static final Instant TIME = Instant.parse("2028-04-03T15:30:00Z");
    private final JdbcUserDao users = new JdbcUserDao();
    private AccountService accounts;
    private ClientService clients;
    private ExerciseService exercises;
    private TemplateService templates;
    private WorkoutAssignmentService service;
    private AuthenticatedUser owner, other, admin;
    private long client, first, second;
    private Saved saved;
    private WorkoutAssignment.Preview preview;

    private long active(AuthenticatedUser trainer) throws SQLException {
        var invitation = clients.createClient(trainer, "Demo", "Klijent");
        assertTrue(clients.activate(invitation.code(), uniqueEmail(), PASS));
        return invitation.clientId();
    }

    @BeforeEach void prepare() throws SQLException {
        accounts = new AccountService(transactionManager, users);
        clients = new ClientService(transactionManager, users, accounts);
        exercises = new ExerciseService(transactionManager, users, accounts);
        templates = new TemplateService(transactionManager, users, accounts);
        service = new WorkoutAssignmentService(transactionManager, users, accounts);
        var trainers = new TrainerService(transactionManager, users, accounts);
        String email = uniqueEmail();
        accounts.createAccount(UserRole.ADMIN, "Test", "Admin", email, PASS);
        admin = accounts.authenticate(email, PASS).orElseThrow();
        owner = new AuthenticatedUser(trainers.createTrainer(admin, "Test", "Prvi", uniqueEmail(), PASS), UserRole.TRAINER);
        other = new AuthenticatedUser(trainers.createTrainer(admin, "Test", "Drugi", uniqueEmail(), PASS), UserRole.TRAINER);
        client = active(owner);
        first = exercises.create(owner, new ExerciseInput("Čučanj", "Opis", "https://youtu.be/abcdefghijk"));
        second = exercises.create(owner, new ExerciseInput("Iskorak", null, null));
        var a = new Item(first, 120, List.of(new Series(10, new BigDecimal("60")), new Series(8, null)));
        var b = new Item(second, 45, List.of(new Series(12, null)));
        var plan = new WorkoutTemplate("Noge", "Opis šablona", List.of(a, b, a));
        saved = templates.save(owner, Optional.empty(), plan).saved();
        preview = service.preview(owner, saved.id()).orElseThrow();
    }

    private WorkoutAssignment request(long id) {
        return new WorkoutAssignment(id, TIME, new WorkoutTemplate("Noge", " Test ", saved.data().items()),
                Optional.of(saved), preview.catalog());
    }

    private void verifyCopy(long id, List<Item> expected) throws SQLException {
        verifyCopy(id, expected, saved.id(), "Noge", "Test");
    }

    private void verifyCopy(long id, List<Item> expected, Long source, String name, String notes) throws SQLException {
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("""
                    SELECT w.client_id,w.trainer_id,w.source_template_id,w.status,w.scheduled_at,
                           w.trainer_notes,w.name AS workout_name,e.position,e.source_exercise_id,
                           e.name,e.description,e.video_url,e.rest_seconds,s.set_no,s.reps,s.weight_kg
                    FROM workouts w JOIN workout_exercises e ON e.workout_id=w.id
                    JOIN workout_sets s ON s.workout_exercise_id=e.id
                    WHERE w.id=? ORDER BY e.position,s.set_no
                    """)) {
                q.setLong(1, id);
                try (var r = q.executeQuery()) {
                    int pos = 0;
                    for (var item : expected) {
                        ++pos;
                        var src = preview.catalog().get(item.exerciseId());
                        int number = 0;
                        for (var series : item.sets()) {
                            assertTrue(r.next());
                            assertEquals(client, r.getLong("client_id"));
                            assertEquals(owner.id(), r.getLong("trainer_id"));
                            if (source == null) assertNull(r.getObject("source_template_id"));
                            else assertEquals(source.longValue(), r.getLong("source_template_id"));
                            assertEquals(name, r.getString("workout_name"));
                            assertEquals("ASSIGNED", r.getString("status"));
                            assertEquals(notes, r.getString("trainer_notes"));
                            assertEquals(LocalDateTime.ofInstant(TIME, ZoneOffset.UTC),
                                    r.getObject("scheduled_at", LocalDateTime.class));
                            assertEquals(pos, r.getInt("position"));
                            assertEquals(item.exerciseId(), r.getLong("source_exercise_id"));
                            assertEquals(src.name(), r.getString("name"));
                            assertEquals(src.description(), r.getString("description"));
                            assertEquals(src.videoUrl(), r.getString("video_url"));
                            assertEquals(item.restSeconds(), r.getInt("rest_seconds"));
                            assertEquals(++number, r.getInt("set_no"));
                            assertEquals(series.reps(), r.getInt("reps"));
                            assertEquals(series.weightKg(), r.getBigDecimal("weight_kg"));
                        }
                    }
                    assertFalse(r.next());
                }
            }
            return null;
        });
    }

    private void noWorkouts() throws SQLException {
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("SELECT COUNT(*) FROM workouts WHERE trainer_id IN (?,?)")) {
                q.setLong(1, owner.id());
                q.setLong(2, other.id());
                try (var r = q.executeQuery()) {
                    assertTrue(r.next());
                    assertEquals(0, r.getInt(1));
                }
            }
            return null;
        });
    }

    @Test void directWorkoutWithoutAnyTemplate() throws SQLException {
        long person = active(other);
        long exercise = exercises.create(other, new ExerciseInput("Plank", null, null));
        var plan = new WorkoutTemplate("Stabilnost", "Drži položaj", List.of(
                new Item(exercise, 45, List.of(new Series(1, null)))));
        var draft = new WorkoutAssignment(person, TIME, plan, Optional.empty(),
                Map.of(exercise, new Exercise(exercise, "Plank", null, null, false)));
        assertTrue(templates.list(other).isEmpty());
        var result = service.assign(other, draft);
        assertEquals(ASSIGNED, result.status());
        assertTrue(templates.list(other).isEmpty());
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("""
                    SELECT w.source_template_id, w.name, w.trainer_notes, w.status, e.source_exercise_id, s.reps
                    FROM workouts w JOIN workout_exercises e ON w.id=e.workout_id
                    JOIN workout_sets s ON e.id=s.workout_exercise_id WHERE w.id=? AND w.client_id=?
                    """)) {
                q.setLong(1, result.workoutId());
                q.setLong(2, person);
                try (var r = q.executeQuery()) {
                    assertTrue(r.next());
                    assertNull(r.getObject(1));
                    assertEquals(plan.name(), r.getString(2));
                    assertEquals(plan.description(), r.getString(3));
                    assertEquals("ASSIGNED", r.getString(4));
                    assertEquals(exercise, r.getLong(5));
                    assertEquals(1, r.getInt(6));
                    assertFalse(r.next());
                }
            }
            return null;
        });
    }

    @Test void loadedTemplateCanBeRenamedAndReordered() throws SQLException {
        var items = List.of(saved.data().items().get(1), saved.data().items().getFirst());
        var plan = new WorkoutTemplate("Kraći trening", "Novi opis", items);
        var result = service.assign(owner, new WorkoutAssignment(client, TIME, plan,
                Optional.of(saved), preview.catalog()));
        assertEquals(ASSIGNED, result.status());
        verifyCopy(result.workoutId(), items, saved.id(), plan.name(), plan.description());
        assertEquals(saved, templates.find(owner, saved.id()).orElseThrow());
    }

    @Test void directWorkoutChecksCatalogAndClientOwnership() throws SQLException {
        long person = active(other);
        var foreign = new WorkoutAssignment(person, TIME, saved.data(), Optional.empty(), preview.catalog());
        assertEquals(SOURCE_CHANGED, service.assign(other, foreign).status());
        assertEquals(CLIENT_UNAVAILABLE, service.assign(owner, foreign).status());
        var draft = new WorkoutAssignment(client, TIME, saved.data(), Optional.empty(), preview.catalog());
        assertTrue(exercises.archive(owner, second));
        assertEquals(SOURCE_CHANGED, service.assign(owner, draft).status());
        noWorkouts();
    }

    @Test void sprintThreeReviewPreservesAssignmentThroughCompletion() throws SQLException {
        var result = service.assign(owner, request(client));
        assertEquals(ASSIGNED, result.status());
        long id = result.workoutId();
        var dashboard = new WorkoutOverviewService(transactionManager, users, accounts);
        var before = dashboard.find(owner, id).orElseThrow();
        assertEquals(WorkoutStatus.ASSIGNED, before.workout().status());
        assertEquals(3, before.exercises().size());
        assertTrue(dashboard.find(other, id).isEmpty());

        var changed = new WorkoutTemplate("Noge B", null,
                List.of(new Item(second, 30, List.of(new Series(6, null)))));
        assertEquals(TemplateService.Result.SAVED, templates.save(owner, Optional.of(saved), changed).result());
        assertEquals(changed, templates.find(owner, saved.id()).orElseThrow().data());
        assertEquals(before, dashboard.find(owner, id).orElseThrow());

        var actor = new AuthenticatedUser(client, UserRole.CLIENT);
        var statuses = new WorkoutStatusService(transactionManager, users, accounts);
        assertEquals(WorkoutStatusService.Outcome.APPLIED, statuses.change(actor, id, WorkoutAction.START).outcome());
        assertEquals(WorkoutStatus.IN_PROGRESS, dashboard.find(owner, id).orElseThrow().workout().status());
        assertEquals(WorkoutStatusService.Outcome.APPLIED, statuses.change(actor, id, WorkoutAction.COMPLETE).outcome());
        assertEquals(WorkoutStatusService.Outcome.ALREADY_APPLIED,
                statuses.change(actor, id, WorkoutAction.COMPLETE).outcome());

        var after = dashboard.find(owner, id).orElseThrow();
        assertEquals(WorkoutStatus.COMPLETED, after.workout().status());
        assertEquals(before.workout().name(), after.workout().name());
        assertEquals(before.notes(), after.notes());
        assertEquals(before.exercises(), after.exercises());
        var inbox = new NotificationService(transactionManager, users, accounts);
        var messages = inbox.list(owner);
        assertEquals(1, messages.size());
        assertEquals(id, messages.getFirst().workoutId().longValue());
        assertTrue(inbox.list(other).isEmpty());
    }

    @Test void copySurvivesSourceChanges() throws SQLException {
        var result = service.assign(owner, request(client));
        assertEquals(ASSIGNED, result.status());
        var changed = new WorkoutTemplate("Drugi", null, List.of(saved.data().items().get(1)));
        assertEquals(TemplateService.Result.SAVED, templates.save(owner, Optional.of(saved), changed).result());
        assertEquals(SOURCE_CHANGED, service.assign(owner, request(client)).status());
        assertTrue(exercises.update(owner, first, new ExerciseInput("Novo", null, null)));
        assertTrue(exercises.archive(owner, second));
        verifyCopy(result.workoutId(), saved.data().items());
    }

    @Test void adjustsCountRepsWeightAndRestWithoutEditingSource() throws SQLException {
        var items = List.of(new Item(first, 30, List.of(new Series(9, new BigDecimal("47.5")))),
                new Item(second, 0, List.of(new Series(12, null), new Series(10, BigDecimal.ZERO))),
                saved.data().items().getLast());
        var result = service.assign(owner, new WorkoutAssignment(client, TIME,
                new WorkoutTemplate("Noge", "Test", items), Optional.of(saved), preview.catalog()));
        assertEquals(ASSIGNED, result.status());
        assertEquals(saved, templates.find(owner, saved.id()).orElseThrow());
        verifyCopy(result.workoutId(), items);
    }

    @Test void deniesWrongOwnerInactiveClientsAndArchivedExercises() throws SQLException {
        var pending = clients.createClient(owner, "Test", "Pending");
        assertEquals(CLIENT_UNAVAILABLE, service.assign(owner, request(pending.clientId())).status());
        long foreign = active(other);
        assertEquals(CLIENT_UNAVAILABLE, service.assign(owner, request(foreign)).status());
        assertTrue(service.preview(other, saved.id()).isEmpty());
        assertEquals(SOURCE_CHANGED, service.assign(other, request(foreign)).status());
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> service.assign(admin, request(client)));
        assertThrows(AccessPolicy.AuthenticationRequiredException.class, () -> service.assign(null, request(client)));
        assertTrue(exercises.archive(owner, first));
        assertTrue(service.preview(owner, saved.id()).isEmpty());
        assertEquals(SOURCE_CHANGED, service.assign(owner, request(client)).status());
        noWorkouts();
    }

    @Test void clientBlockedAfterPreview() throws SQLException {
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("UPDATE users SET status='BLOCKED' WHERE id=?")) {
                q.setLong(1, client);
                q.executeUpdate();
            }
            return null;
        });
        assertEquals(CLIENT_UNAVAILABLE, service.assign(owner, request(client)).status());
        noWorkouts();
    }

    @Test void rollbackAfterFirstExerciseAndItsSets() throws SQLException {
        var dao = new JdbcWorkoutDao();
        var broken = new WorkoutAssignmentService(transactionManager, users, accounts,
                (c, id, position, exercise, item) -> {
                    dao.insertItem(c, id, position, exercise, item);
                    if (position == 1) throw new SQLException("FP24 forced rollback");
                });
        var error = assertThrows(SQLException.class, () -> broken.assign(owner, request(client)));
        assertEquals("FP24 forced rollback", error.getMessage());
        var direct = new WorkoutAssignment(client, TIME, saved.data(), Optional.empty(), preview.catalog());
        assertThrows(SQLException.class, () -> broken.assign(owner, direct));
        noWorkouts();
        assertEquals(saved, templates.find(owner, saved.id()).orElseThrow());
    }
}
