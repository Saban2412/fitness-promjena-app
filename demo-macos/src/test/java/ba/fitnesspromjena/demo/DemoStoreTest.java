package ba.fitnesspromjena.demo;

import ba.fitnesspromjena.core.model.ExerciseInput;
import ba.fitnesspromjena.core.model.WorkoutAction;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import ba.fitnesspromjena.core.service.ClientService.AccessOutcome;
import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.service.TemplateService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

class DemoStoreTest {
    @Test void sprintThreeDemo(@TempDir Path base) throws Exception {
        try (var db = new DemoStore(base, "301")) {
            var actor = db.authenticate(DemoStore.EMAIL, DemoStore.PASSWORD).orElseThrow();
            var rows = db.overview.list(actor);
            assertEquals(3, rows.size());
            var assigned = rows.stream().filter(w -> w.status() == WorkoutStatus.ASSIGNED).findFirst().orElseThrow();
            var running = rows.stream().filter(w -> w.status() == WorkoutStatus.IN_PROGRESS).findFirst().orElseThrow();
            var msg = db.notifications.list(actor).getFirst();
            assertEquals(WorkoutStatus.COMPLETED, db.overview.find(actor, msg.workoutId()).orElseThrow().workout().status());
            db.notifications.markRead(actor, java.util.List.of(msg.id()));
            assertEquals(0L, db.notifications.unread(actor));
            db.statuses.change(actor, assigned.id(), WorkoutAction.CANCEL);
            assertEquals(WorkoutStatus.CANCELLED, db.overview.find(actor, assigned.id()).orElseThrow().workout().status());
            long client = running.clientId();
            assertEquals(AccessOutcome.BLOCKED, db.clients.block(actor, client, null, "Demo", true).outcome());
            assertTrue(db.overview.find(actor, running.id()).orElseThrow().stoppedByBlock());
            long block = db.clients.access(actor, client).orElseThrow().history().getFirst().id();
            assertEquals(AccessOutcome.RELEASED, db.clients.unblock(actor, client, block).outcome());
        }
    }

    @Test void sameReleaseKeepsChangesAndNewReleaseStartsFresh(@TempDir Path base) throws Exception {
        try (var db = new DemoStore(base, "101")) {
            var actor = db.authenticate(DemoStore.EMAIL, DemoStore.PASSWORD).orElseThrow();
            assertTrue(db.authenticate(DemoStore.EMAIL, "wrong").isEmpty());
            assertEquals(5, db.clients.search(actor, "").size());
            assertEquals(10, db.exercises.search(actor, "", false).size());
            assertEquals(3, db.templates.list(actor).size());
            var invite = db.clients.createClient(actor, "Test", "Klijent");
            assertFalse(invite.code().equals(db.clients.reissue(actor, invite.clientId()).code()));
            assertTrue(db.clients.profile(actor, invite.clientId()).isPresent());
            long id = db.exercises.create(actor, new ExerciseInput("Test", null, null));
            assertTrue(db.exercises.update(actor, id, new ExerciseInput("Demo", "Opis", null)));
            assertTrue(db.exercises.archive(actor, id));
            var example = db.templates.find(actor, db.templates.list(actor).getFirst().id()).orElseThrow();
            var data = new WorkoutTemplate("Izmjena", null, example.data().items());
            assertEquals(TemplateService.Result.SAVED, db.templates.save(actor, Optional.of(example), data).result());
            assertEquals(TemplateService.Result.SAVED, db.templates.save(actor, Optional.empty(), data).result());
        }
        try (var db = new DemoStore(base, "101")) {
            var actor = db.authenticate(DemoStore.EMAIL, DemoStore.PASSWORD).orElseThrow();
            assertEquals(6, db.clients.search(actor, "").size());
            assertEquals(4, db.templates.list(actor).size());
            assertEquals(1, db.exercises.search(actor, "Demo", true).size());
        }
        try (var db = new DemoStore(base, "102")) {
            var actor = db.authenticate(DemoStore.EMAIL, DemoStore.PASSWORD).orElseThrow();
            assertEquals(5, db.clients.search(actor, "").size());
            assertEquals(3, db.templates.list(actor).size());
            assertTrue(db.exercises.search(actor, "", true).isEmpty());
        }
    }
}
