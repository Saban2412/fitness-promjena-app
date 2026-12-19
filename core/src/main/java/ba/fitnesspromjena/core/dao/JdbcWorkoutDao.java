package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.WorkoutAssignment;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Item;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class JdbcWorkoutDao {
    public boolean lockClient(Connection c, long owner, long client, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT u.id FROM users u JOIN clients cl ON cl.user_id=u.id
                WHERE cl.trainer_id=? AND u.id=? AND u.role='CLIENT'
                  AND (u.status='ACTIVE' OR (u.status='BLOCKED' AND u.blocked_until<=?))
                FOR UPDATE
                """)) {
            q.setLong(1, owner);
            q.setLong(2, client);
            q.setObject(3, now);
            try (var r = q.executeQuery()) { return r.next(); }
        }
    }

    // Lock each distinct exercise once. A template may reference one exercise several times.
    public Optional<Map<Long, Exercise>> lockCatalog(Connection c, long owner, List<Item> items)
            throws SQLException {
        var catalog = new HashMap<Long, Exercise>();
        try (var q = c.prepareStatement("""
                SELECT name, description, video_url FROM exercises
                WHERE id=? AND trainer_id=? AND is_archived=0 FOR UPDATE
                """)) {
            q.setLong(2, owner);
            for (long id : items.stream().mapToLong(Item::exerciseId)
                    .distinct().sorted().toArray()) {
                q.setLong(1, id);
                try (var r = q.executeQuery()) {
                    if (!r.next()) return Optional.empty();
                    catalog.put(id, new Exercise(id, r.getString(1), r.getString(2), r.getString(3), false));
                }
            }
        }
        return Optional.of(Map.copyOf(catalog));
    }

    public long insert(Connection c, long owner, WorkoutAssignment request,
                       LocalDateTime scheduledUtc) throws SQLException {
        try (var q = c.prepareStatement("""
                INSERT INTO workouts(client_id,trainer_id,name,scheduled_at,status,trainer_notes,source_template_id)
                VALUES (?,?,?,?,'ASSIGNED',?,?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            q.setLong(1, request.clientId());
            q.setLong(2, owner);
            q.setString(3, request.plan().name());
            q.setObject(4, scheduledUtc);
            q.setString(5, request.plan().description());
            if (request.source().isEmpty()) q.setNull(6, Types.BIGINT);
            else q.setLong(6, request.source().orElseThrow().id());
            return insertKey(q);
        }
    }

    public void insertItem(Connection c, long workout, int position, Exercise exercise, Item item)
            throws SQLException {
        long row;
        try (var q = c.prepareStatement("""
                INSERT INTO workout_exercises
                    (workout_id,source_exercise_id,position,name,description,video_url,rest_seconds)
                VALUES (?,?,?,?,?,?,?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            q.setLong(1, workout);
            q.setLong(2, exercise.id());
            q.setInt(3, position);
            q.setString(4, exercise.name());
            q.setString(5, exercise.description());
            q.setString(6, exercise.videoUrl());
            q.setInt(7, item.restSeconds());
            row = insertKey(q);
        }
        try (var q = c.prepareStatement("""
                INSERT INTO workout_sets(workout_exercise_id,set_no,reps,weight_kg) VALUES (?,?,?,?)
                """)) {
            int number = 0;
            for (var set : item.sets()) {
                q.setLong(1, row);
                q.setInt(2, ++number);
                q.setInt(3, set.reps());
                if (set.weightKg() == null) q.setNull(4, Types.DECIMAL);
                else q.setBigDecimal(4, set.weightKg());
                q.addBatch();
            }
            int[] counts = q.executeBatch();
            if (counts.length != number) throw new SQLException("Incomplete workout sets");
            for (int count : counts)
                if (count != 1 && count != Statement.SUCCESS_NO_INFO) throw new SQLException("Set insert failed");
        }
    }

    private long insertKey(PreparedStatement q) throws SQLException {
        if (q.executeUpdate() != 1) throw new SQLException("Workout insert failed");
        try (var keys = q.getGeneratedKeys()) {
            if (!keys.next()) throw new SQLException("Missing workout key");
            return keys.getLong(1);
        }
    }
}
