package ba.fitnesspromjena.core.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class JdbcWorkoutMailDao {
    public record Candidate(long workout, long client) {}
    public record Slot(LocalDateTime time, boolean cancelled, boolean reminded) {}

    // Called by the same transaction that creates or cancels the workout.
    public void enqueue(Connection c, long workout, boolean cancelled, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("""
                INSERT INTO notifications(user_id,type,title,body,related_workout_id,created_at)
                SELECT client_id,?,?,?,id,? FROM workouts WHERE id=? AND status=? AND scheduled_at>?
                """)) {
            q.setString(1, cancelled ? "WORKOUT_CANCELLED" : "WORKOUT_ASSIGNED");
            q.setString(2, cancelled ? "Trening je otkazan" : "Novi trening");
            q.setString(3, cancelled ? "Trener je otkazao trening." : "Trener ti je dodijelio trening.");
            q.setObject(4,now);
            q.setLong(5,workout);
            q.setString(6,cancelled ? "CANCELLED" : "ASSIGNED");
            q.setObject(7,now);
            q.executeUpdate();
        }
    }

    public List<Candidate> candidates(Connection c, LocalDateTime now, LocalDateTime horizon,
                                      long after) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT w.id,w.client_id FROM workouts w
                WHERE w.id>? AND w.scheduled_at>? AND w.status IN ('ASSIGNED','CANCELLED')
                  AND ((w.status='ASSIGNED' AND w.reminder_sent_at IS NULL AND w.scheduled_at<=?)
                  OR EXISTS (SELECT 1 FROM notifications n WHERE n.related_workout_id=w.id
                    AND n.user_id=w.client_id AND n.email_sent_at IS NULL
                    AND ((w.status='ASSIGNED' AND n.type='WORKOUT_ASSIGNED')
                      OR (w.status='CANCELLED' AND n.type='WORKOUT_CANCELLED'))))
                ORDER BY w.id LIMIT 100
                """)) {
            q.setLong(1,after);
            q.setObject(2,now);
            q.setObject(3,horizon);
            var result = new ArrayList<Candidate>();
            try (var rows=q.executeQuery()) {
                while (rows.next()) result.add(new Candidate(rows.getLong(1),rows.getLong(2)));
            }
            return result;
        }
    }

    public Optional<String> lockEmail(Connection c, long client, LocalDateTime now) throws SQLException {
        try (var q=c.prepareStatement("""
                SELECT email FROM users WHERE id=? AND role='CLIENT' AND email IS NOT NULL
                  AND (status='ACTIVE' OR (status='BLOCKED' AND blocked_until<=?)) FOR UPDATE
                """)) {
            q.setLong(1,client);
            q.setObject(2,now);
            try (var rows=q.executeQuery()) {
                return rows.next() ? Optional.of(rows.getString(1)) : Optional.empty();
            }
        }
    }

    public Optional<Slot> lockSlot(Connection c, Candidate item) throws SQLException {
        try (var q=c.prepareStatement("""
                SELECT scheduled_at,status,reminder_sent_at FROM workouts WHERE id=? AND client_id=?
                  AND status IN ('ASSIGNED','CANCELLED') FOR UPDATE
                """)) {
            q.setLong(1,item.workout());
            q.setLong(2,item.client());
            try (var rows=q.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                return Optional.of(new Slot(rows.getObject(1,LocalDateTime.class),
                        "CANCELLED".equals(rows.getString(2)), rows.getTimestamp(3)!=null));
            }
        }
    }

    // These writes are visible only after the SMTP client returns successfully and the transaction commits.
    public boolean markEvent(Connection c, Candidate item, boolean cancelled, LocalDateTime time) throws SQLException {
        try (var q=c.prepareStatement("""
                UPDATE notifications SET email_sent_at=? WHERE related_workout_id=? AND user_id=?
                  AND type=? AND email_sent_at IS NULL
                """)) {
            q.setObject(1,time);
            q.setLong(2,item.workout());
            q.setLong(3,item.client());
            q.setString(4,cancelled ? "WORKOUT_CANCELLED" : "WORKOUT_ASSIGNED");
            return q.executeUpdate()>0;
        }
    }

    public void markReminder(Connection c, Candidate item, LocalDateTime time) throws SQLException {
        try (var q=c.prepareStatement("""
                UPDATE workouts SET reminder_sent_at=? WHERE id=? AND client_id=? AND status='ASSIGNED'
                  AND reminder_sent_at IS NULL AND scheduled_at>?
                """)) {
            q.setObject(1,time);
            q.setLong(2,item.workout());
            q.setLong(3,item.client());
            q.setObject(4,time);
            if (q.executeUpdate()!=1) throw new SQLException("Reminder unavailable");
        }
    }
}
