package ba.fitnesspromjena.core.migration;

import ba.fitnesspromjena.core.support.MySqlIntegrationTest;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseMigrationIT extends MySqlIntegrationTest {

    @Test
    void shouldCreateAllRequiredTables() throws SQLException {

        Set<String> expectedTables = Set.of(
                "users",
                "trainers",
                "clients",
                "client_blocks",
                "auth_tokens",
                "refresh_tokens",
                "client_questionnaires",
                "client_health_info",
                "exercises",
                "workout_templates",
                "template_exercises",
                "template_sets",
                "workouts",
                "workout_exercises",
                "workout_sets",
                "measurements",
                "nutrition_plans",
                "notifications",
                "backups"
        );

        String sql = """
                SELECT TABLE_NAME
                FROM information_schema.TABLES
                WHERE TABLE_SCHEMA = DATABASE()
                AND TABLE_TYPE = 'BASE TABLE'
                """;

        Set<String> actualTables = new HashSet<>();

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            while (result.next()) {
                actualTables.add(result.getString("TABLE_NAME"));
            }
        }

        for (String table : expectedTables) {

            assertTrue(
                    actualTables.contains(table),
                    "Missing table: " + table
            );
        }
    }

    @Test
    void shouldRecordSuccessfulV1Migration() throws SQLException {

        String sql = """
                SELECT COUNT(*)
                FROM flyway_schema_history
                WHERE version = '1'
                AND success = 1
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            result.next();

            assertEquals(1, result.getInt(1));
        }
    }

    @Test
    void shouldValidateMigrations() {

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load();

        assertDoesNotThrow(() -> flyway.validate());
    }

    @Test
    void shouldNotApplyMigrationTwice() {

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load();

        var result = flyway.migrate();

        assertEquals(0, result.migrationsExecuted);
    }
}