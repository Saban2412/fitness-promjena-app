package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcTemplateDao;
import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.ExerciseInput;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Item;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Saved;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Series;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Summary;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static ba.fitnesspromjena.core.service.TemplateService.Result.CHANGED_OR_MISSING;
import static ba.fitnesspromjena.core.service.TemplateService.Result.EXERCISE_UNAVAILABLE;
import static ba.fitnesspromjena.core.service.TemplateService.Result.SAVED;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemplateServiceIT extends MySqlIntegrationTest {
    private TemplateService service;
    private ExerciseService exercises;
    private AuthenticatedUser owner, other, admin;
    private Item first, second;
    private WorkoutTemplate plan;

    @BeforeEach void setupTemplates() throws SQLException {
        var users = new JdbcUserDao();
        var accounts = new AccountService(transactionManager, users);
        var trainers = new TrainerService(transactionManager, users, accounts);
        service = new TemplateService(transactionManager, users, accounts);
        exercises = new ExerciseService(transactionManager, users, accounts);
        String password = "Test only passphrase 42!";
        String email = uniqueEmail();
        accounts.createAccount(UserRole.ADMIN, "Demo", "Admin", email, password);
        admin = accounts.authenticate(email, password).orElseThrow();
        owner = new AuthenticatedUser(trainers.createTrainer(admin, "Test", "Prvi",
                uniqueEmail(), password), UserRole.TRAINER);
        other = new AuthenticatedUser(trainers.createTrainer(admin, "Test", "Drugi",
                uniqueEmail(), password), UserRole.TRAINER);
        long a = exercises.create(owner, new ExerciseInput("Čučanj", null, null));
        long b = exercises.create(owner, new ExerciseInput("Iskorak", null, null));
        first = new Item(a, 120, List.of(new Series(10, new BigDecimal("72.5")), new Series(8, null)));
        second = new Item(b, 0, List.of(new Series(12, BigDecimal.ZERO)));
        plan = new WorkoutTemplate("Noge", "Plan A", List.of(first, second, first));
    }

    @Test void roundTripReorderAndRejectStaleEdit() throws SQLException {
        var saved = service.save(owner, Optional.empty(), plan).saved();
        assertEquals(plan, service.find(owner, saved.id()).orElseThrow().data());
        var edited = new WorkoutTemplate("Noge B", null, List.of(second, first));
        var updated = service.save(owner, Optional.of(saved), edited);
        assertEquals(SAVED, updated.result());
        assertEquals(saved.id(), updated.saved().id());
        assertEquals(CHANGED_OR_MISSING, service.save(owner, Optional.of(saved), plan).result());
        assertEquals(edited, service.find(owner, saved.id()).orElseThrow().data());
        assertEquals(List.of(new Summary(saved.id(), "Noge B")), service.list(owner));
    }

    @Test void ownershipAndArchive() throws SQLException {
        var saved = service.save(owner, Optional.empty(), plan).saved();
        assertTrue(service.list(other).isEmpty());
        assertTrue(service.find(other, saved.id()).isEmpty());
        assertEquals(CHANGED_OR_MISSING, service.save(other, Optional.of(saved), plan).result());
        assertEquals(EXERCISE_UNAVAILABLE, service.save(other, Optional.empty(), plan).result());
        assertTrue(service.list(other).isEmpty());
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> service.list(admin));
        assertThrows(AccessPolicy.AuthenticationRequiredException.class, () -> service.list(null));
        assertTrue(exercises.archive(owner, first.exerciseId()));
        assertEquals(EXERCISE_UNAVAILABLE, service.save(owner, Optional.of(saved), plan).result());
        assertEquals(EXERCISE_UNAVAILABLE, service.save(owner, Optional.empty(), plan).result());
        assertEquals(saved, service.find(owner, saved.id()).orElseThrow());
        assertEquals(SAVED, service.save(owner, Optional.of(saved),
                new WorkoutTemplate("Noge", null, List.of(second))).result());
    }

    @Test void failureAfterReplacingHeaderRollsBackOldItemsAndSets() throws SQLException {
        var saved = service.save(owner, Optional.empty(), plan).saved();
        var dao = new JdbcTemplateDao();
        assertThrows(SQLException.class, () -> transactionManager.execute(c -> {
            assertEquals(saved, dao.find(c, owner.id(), saved.id()).orElseThrow());
            dao.replace(c, owner.id(), saved.id(), new WorkoutTemplate("Novo", null, List.of(second)));
            throw new SQLException("Forced failure before inserting replacement rows");
        }));
        assertEquals(saved, service.find(owner, saved.id()).orElseThrow());
    }
}
