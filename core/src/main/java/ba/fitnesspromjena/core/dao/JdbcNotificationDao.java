package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.TrainerNotification;
import ba.fitnesspromjena.core.model.WorkoutAction;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

public final class JdbcNotificationDao {
    // Called only for a successful transition, while the workout is locked.
    public void insertResult(Connection c, long workout, WorkoutAction action) throws SQLException {
        String title = switch (action) {
            case COMPLETE -> "Trening završen";
            case STOP -> "Trening prekinut";
            default -> throw new IllegalArgumentException("Expected a workout result");
        };
        try (var q = c.prepareStatement("""
                INSERT INTO notifications(user_id,type,title,body,related_workout_id,created_at)
                SELECT w.trainer_id, ?, ?, CONCAT(u.first_name,' ',u.last_name,' · Trening #',w.id),
                       w.id, UTC_TIMESTAMP(3)
                FROM workouts w JOIN users u ON u.id=w.client_id
                WHERE w.id=? AND w.status=?
                """)) {
            q.setString(1, "WORKOUT_" + action.to().name());
            q.setString(2, title);
            q.setLong(3, workout);
            q.setString(4, action.to().name());
            if (q.executeUpdate() != 1) throw new SQLException("Missing workout notification");
        }
    }

    public List<TrainerNotification> list(Connection c, long owner) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT id,type,title,body,related_workout_id,created_at,read_at
                FROM notifications WHERE user_id=? ORDER BY created_at DESC,id DESC
                """)) {
            q.setLong(1, owner);
            var result = new ArrayList<TrainerNotification>();
            try (var r = q.executeQuery()) {
                while (r.next()) {
                    long workout = r.getLong("related_workout_id");
                    Long related = r.wasNull() ? null : workout;
                    result.add(new TrainerNotification(r.getLong("id"), r.getString("type"), r.getString("title"),
                            r.getString("body"), related, utc(r, "created_at"), utc(r, "read_at")));
                }
            }
            return List.copyOf(result);
        }
    }

    private static Instant utc(ResultSet rows, String column) throws SQLException {
        var time = rows.getObject(column, LocalDateTime.class);
        return time == null ? null : time.toInstant(ZoneOffset.UTC);
    }

    public long unread(Connection c, long owner) throws SQLException {
        try (var q = c.prepareStatement("SELECT COUNT(*) FROM notifications WHERE user_id=? AND read_at IS NULL")) {
            q.setLong(1, owner);
            try (var r = q.executeQuery()) {
                if (!r.next()) throw new SQLException("Missing count");
                return r.getLong(1);
            }
        }
    }

    // Only acknowledge notifications the trainer has actually loaded.
    public void markRead(Connection c, long owner, List<Long> ids) throws SQLException {
        if (ids.isEmpty()) return;
        try (var q = c.prepareStatement("""
                UPDATE notifications SET read_at=UTC_TIMESTAMP(3)
                WHERE user_id=? AND id=? AND read_at IS NULL
                """)) {
            for (long id : ids) {
                q.setLong(1, owner);
                q.setLong(2, id);
                q.addBatch();
            }
            for (int count : q.executeBatch()) {
                if (count == Statement.EXECUTE_FAILED) throw new SQLException("Cannot mark notification read");
            }
        }
    }
}
