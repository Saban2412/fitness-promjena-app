package ba.fitnesspromjena.core.dao;

import java.sql.Connection;
import java.sql.SQLException;

public final class JdbcTrainerDao {
    // Caller owns the transaction. Keep this user's role/status stable until commit.
    public boolean lockActor(Connection connection, long id) throws SQLException {
        try (var query = connection.prepareStatement("SELECT id FROM users WHERE id = ? FOR UPDATE")) {
            query.setLong(1, id);
            try (var rows = query.executeQuery()) {
                return rows.next();
            }
        }
    }

    public void insert(Connection connection, long userId) throws SQLException {
        try (var query = connection.prepareStatement("INSERT INTO trainers (user_id) VALUES (?)")) {
            query.setLong(1, userId);
            if (query.executeUpdate() != 1) {
                throw new SQLException("Expected one trainer profile.");
            }
        }
    }
}
