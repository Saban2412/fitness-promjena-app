package ba.fitnesspromjena.core.util;

import ba.fitnesspromjena.core.config.DatabaseConfig;
import ba.fitnesspromjena.core.config.DataSourceFactory;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TransactionManagerIT {

    private static HikariDataSource dataSource;

    private static TransactionManager transactionManager;

    @BeforeAll
    static void setUp() {

        DatabaseConfig config = new DatabaseConfig(
                System.getenv("FP_TEST_DB_URL"),
                System.getenv("FP_TEST_DB_USERNAME"),
                System.getenv("FP_TEST_DB_PASSWORD")
        );

        dataSource = DataSourceFactory.create(config);

        transactionManager = new TransactionManager(dataSource);
    }

    @AfterAll
    static void tearDown() {

        if (dataSource != null) {
            dataSource.close();
        }
    }

    @Test
    void shouldObtainValidConnection() throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            assertTrue(connection.isValid(5));
        }
    }

    @Test
    void shouldCommitSuccessfulTransaction() throws SQLException {

        String email = UUID.randomUUID() + "@example.com";

        try {
            transactionManager.execute(connection -> {

                insertUser(connection, email);

                return null;
            });

            assertEquals(1, countUsers(email));

        } finally {
            deleteUser(email);
        }
    }

    @Test
    void shouldRollbackFailedTransaction() throws SQLException {

        String email = UUID.randomUUID() + "@example.com";

        try {
            SQLException exception = assertThrows(
                    SQLException.class,
                    () -> transactionManager.execute(connection -> {

                        insertUser(connection, email);

                        insertUser(connection, email);

                        return null;
                    })
            );

            assertEquals(1062, exception.getErrorCode());

            assertEquals(0, countUsers(email));

        } finally {
            deleteUser(email);
        }
    }

    private void insertUser(
            Connection connection,
            String email
    ) throws SQLException {

        String sql = """
                INSERT INTO users
                    (role, first_name, last_name, email, status)
                VALUES
                    ('CLIENT', 'Test', 'User', ?, 'PENDING')
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, email);

            statement.executeUpdate();
        }
    }

    private int countUsers(String email) throws SQLException {

        String sql = """
                SELECT COUNT(*)
                FROM users
                WHERE email = ?
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, email);

            try (ResultSet result = statement.executeQuery()) {

                result.next();

                return result.getInt(1);
            }
        }
    }

    private void deleteUser(String email) throws SQLException {

        String sql = "DELETE FROM users WHERE email = ?";

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, email);

            statement.executeUpdate();
        }
    }
}