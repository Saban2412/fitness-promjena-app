package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.WorkoutAction;
import ba.fitnesspromjena.core.model.WorkoutStatus;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;

public final class JdbcWorkoutStatusDao {
    // Lock the notification recipient before the client, in the same order as trainer writes.
    public boolean lockRecipient(Connection c, long client) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT t.id FROM clients cl JOIN users t ON t.id=cl.trainer_id
                WHERE cl.user_id=? FOR SHARE OF t
                """)) {
            q.setLong(1, client);
            try (var rows = q.executeQuery()) { return rows.next(); }
        }
    }

    public boolean lockActor(Connection c, long actorId, UserRole role) throws SQLException {
        try (var q = c.prepareStatement("SELECT id FROM users WHERE id=? AND role=? FOR UPDATE")) {
            q.setLong(1, actorId);
            q.setString(2, role.name());
            try (var rows = q.executeQuery()) {
                return rows.next();
            }
        }
    }

    public Optional<WorkoutStatus> lockOwned(Connection c, long id, long actorId, UserRole role)
            throws SQLException {
        String sql = switch (role) {
            case CLIENT -> "SELECT status FROM workouts WHERE id=? AND client_id=? FOR UPDATE";
            case TRAINER -> "SELECT status FROM workouts WHERE id=? AND trainer_id=? FOR UPDATE";
            case ADMIN -> throw new IllegalArgumentException("Unsupported workout role");
        };
        try (var q = c.prepareStatement(sql)) {
            q.setLong(1, id);
            q.setLong(2, actorId);
            try (var rows = q.executeQuery()) {
                return rows.next() ? Optional.of(WorkoutStatus.valueOf(rows.getString(1))) : Optional.empty();
            }
        }
    }

    // Called with the owned workout locked on this connection. Keep the expected status in the UPDATE.
    public void apply(Connection c, long id, WorkoutAction action) throws SQLException {
        String sql = switch (action) {
            case START -> "UPDATE workouts SET status=?, started_at=UTC_TIMESTAMP(3) WHERE id=? AND status=?";
            case COMPLETE, STOP -> """
                    UPDATE workouts SET status=?, finished_at=GREATEST(started_at, UTC_TIMESTAMP(3))
                    WHERE id=? AND status=?
                    """;
            case CANCEL -> "UPDATE workouts SET status=? WHERE id=? AND status=?";
        };
        try (var q = c.prepareStatement(sql)) {
            q.setString(1, action.to().name());
            q.setLong(2, id);
            q.setString(3, action.from().name());
            if (q.executeUpdate() != 1) throw new SQLException("Unexpected workout update count");
        }
    }
}
