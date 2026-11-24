package ba.fitnesspromjena.core.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DatabaseConfigTest {

    @Test
    void shouldCreateValidConfiguration() {

        DatabaseConfig config = new DatabaseConfig(
                "jdbc:mysql://localhost:3306/test",
                "test_user",
                "test_password"
        );

        assertEquals(
                "jdbc:mysql://localhost:3306/test",
                config.getUrl()
        );

        assertEquals("test_user", config.getUsername());
    }

    @Test
    void shouldRejectMissingUrl() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new DatabaseConfig(
                        null,
                        "test_user",
                        "test_password"
                )
        );
    }

    @Test
    void shouldRejectEmptyUsername() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new DatabaseConfig(
                        "jdbc:mysql://localhost:3306/test",
                        " ",
                        "test_password"
                )
        );
    }

    @Test
    void shouldRejectMissingPassword() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new DatabaseConfig(
                        "jdbc:mysql://localhost:3306/test",
                        "test_user",
                        null
                )
        );
    }
}