package ba.fitnesspromjena.core.support;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

public final class TestDataFactory {

    private TestDataFactory() {
    }

    public static String uniqueEmail() {
        return UUID.randomUUID() + "@example.com";
    }

    public static void insertPendingClientUser(
            Connection connection,
            String email
    ) throws SQLException {

        String sql = """
                INSERT INTO users
                    (role, first_name, last_name, email, status)
                VALUES
                    ('CLIENT', 'Test', 'Client', ?, 'PENDING')
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, email);

            statement.executeUpdate();
        }
    }
}