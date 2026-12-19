package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.ExerciseInput;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import org.junit.jupiter.api.Test;
import java.sql.Statement;
import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExerciseServiceIT extends MySqlIntegrationTest {
    @Test void privateCatalogAndHistoricalCopy() throws Exception {
        var users = new JdbcUserDao();
        var accounts = new AccountService(transactionManager, users);
        var trainers = new TrainerService(transactionManager, users, accounts);
        var catalog = new ExerciseService(transactionManager, users, accounts);
        String password = "Test only passphrase 42!";
        String email = uniqueEmail();
        accounts.createAccount(UserRole.ADMIN, "Demo", "Admin", email, password);
        var admin = accounts.authenticate(email, password).orElseThrow();
        var owner = new AuthenticatedUser(trainers.createTrainer(admin, "Test", "Prvi",
                uniqueEmail(), password), UserRole.TRAINER);
        var other = new AuthenticatedUser(trainers.createTrainer(admin, "Test", "Drugi",
                uniqueEmail(), password), UserRole.TRAINER);
        var input = new ExerciseInput("Čučanj", "Noge", null);
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> catalog.create(admin, input));
        assertThrows(AccessPolicy.AuthenticationRequiredException.class, () -> catalog.search(null, "", false));
        long id = catalog.create(owner, input);
        assertEquals(id, catalog.search(owner, "oge", false).getFirst().id());
        assertTrue(catalog.search(owner, "%", false).isEmpty());
        assertTrue(catalog.search(other, "", false).isEmpty());
        assertFalse(catalog.update(other, id, input));
        assertFalse(catalog.archive(other, id));

        long client = new ClientService(transactionManager, users, accounts)
                .createClient(owner, "Demo", "Klijent").clientId();
        // Simulate a previously assigned workout until FP-24 supplies the assignment service.
        transactionManager.execute(c -> {
            try (var w = c.prepareStatement("""
                    INSERT INTO workouts(client_id,trainer_id,name,scheduled_at) VALUES (?,?,'Test',NOW())
                    """, Statement.RETURN_GENERATED_KEYS)) {
                w.setLong(1, client);
                w.setLong(2, owner.id());
                w.executeUpdate();
                try (var keys = w.getGeneratedKeys(); var copy = c.prepareStatement("""
                        INSERT INTO workout_exercises(workout_id,source_exercise_id,position,name,description)
                        SELECT ?,id,1,name,description FROM exercises WHERE id=?
                        """)) {
                    assertTrue(keys.next());
                    copy.setLong(1, keys.getLong(1));
                    copy.setLong(2, id);
                    assertEquals(1, copy.executeUpdate());
                }
            }
            return null;
        });
        assertTrue(catalog.update(owner, id, new ExerciseInput("Prednji čučanj", null, null)));
        assertTrue(catalog.archive(owner, id));
        assertFalse(catalog.archive(owner, id));
        assertFalse(catalog.update(owner, id, input));
        assertTrue(catalog.search(owner, "", false).isEmpty());
        assertEquals(id, catalog.search(owner, "Prednji", true).getFirst().id());
        assertTrue(catalog.search(other, "", true).isEmpty());
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("SELECT name,description FROM workout_exercises WHERE source_exercise_id=?")) {
                q.setLong(1, id);
                try (var rows = q.executeQuery()) {
                    assertTrue(rows.next());
                    assertEquals("Čučanj", rows.getString(1));
                    assertEquals("Noge", rows.getString(2));
                }
            }
            try (var q = c.prepareStatement("UPDATE users SET status='BLOCKED' WHERE id=?")) {
                q.setLong(1, owner.id());
                q.executeUpdate();
            }
            return null;
        });
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> catalog.search(owner, "", true));
    }
}
