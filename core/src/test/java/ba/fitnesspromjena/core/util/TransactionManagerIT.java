package ba.fitnesspromjena.core.util;

import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import ba.fitnesspromjena.core.support.TestDataFactory;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionManagerIT extends MySqlIntegrationTest {

    @Test
    void shouldObtainValidConnection() throws SQLException {

        try (Connection connection = dataSource.getConnection()) {

            assertTrue(connection.isValid(5));
        }
    }

    @Test
    void shouldCommitSuccessfulTransaction() throws SQLException {

        String email = TestDataFactory.uniqueEmail();

        try {
            transactionManager.execute(connection -> {

                TestDataFactory.insertPendingClientUser(
                        connection,
                        email
                );

                return null;
            });

            assertEquals(1, countUsers(email));

        } finally {
            deleteUser(email);
        }
    }

    @Test
    void shouldRollbackFailedTransaction() throws SQLException {

        String email = TestDataFactory.uniqueEmail();

        try {
            SQLException exception = assertThrows(
                    SQLException.class,
                    () -> transactionManager.execute(connection -> {

                        TestDataFactory.insertPendingClientUser(
                                connection,
                                email
                        );

                        TestDataFactory.insertPendingClientUser(
                                connection,
                                email
                        );

                        return null;
                    })
            );

            assertEquals(1062, exception.getErrorCode());

            assertEquals(0, countUsers(email));

        } finally {
            deleteUser(email);
        }
    }

    @Test
    void shouldRollbackOnRuntimeException() throws SQLException {

        String email = TestDataFactory.uniqueEmail();

        try {
            assertThrows(
                    IllegalStateException.class,
                    () -> transactionManager.execute(connection -> {

                        TestDataFactory.insertPendingClientUser(
                                connection,
                                email
                        );

                        throw new IllegalStateException(
                                "Simulated business logic failure"
                        );
                    })
            );

            assertEquals(0, countUsers(email));

        } finally {
            deleteUser(email);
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

        String sql = """
                DELETE FROM users
                WHERE email = ?
                """;

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, email);

            statement.executeUpdate();
        }
    }
}