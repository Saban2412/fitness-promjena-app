package ba.fitnesspromjena.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class DatabaseMigrationResourceTest {

    private static final String MIGRATION_PATH =
            "/db/migration/V1__init.sql";
    @Test
    void shouldFailToVerifyCiPipeline() {

        org.junit.jupiter.api.Assertions.fail(
                "Intentional failure for CI verification."
        );
    }

    @Test
    void initialMigrationShouldExist() {

        var migration = getClass().getResource(MIGRATION_PATH);

        assertNotNull(
                migration,
                "Initial Flyway migration is missing."
        );
    }

    @Test
    void initialMigrationShouldNotBeEmpty() throws IOException {

        try (InputStream migration =
                     getClass().getResourceAsStream(MIGRATION_PATH)) {

            assertNotNull(migration);

            String sql = new String(
                    migration.readAllBytes(),
                    StandardCharsets.UTF_8
            );

            assertFalse(
                    sql.isBlank(),
                    "Initial Flyway migration is empty."
            );
        }
    }
}