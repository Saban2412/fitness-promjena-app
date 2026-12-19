package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Item;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Saved;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Series;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Summary;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class JdbcTemplateDao {
    public List<Summary> list(Connection c, long owner) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT id, name FROM workout_templates
                WHERE trainer_id=? AND is_archived=0 ORDER BY name, id
                """)) {
            q.setLong(1, owner);
            var result = new ArrayList<Summary>();
            try (var rows = q.executeQuery()) {
                while (rows.next()) result.add(new Summary(rows.getLong(1), rows.getString(2)));
            }
            return List.copyOf(result);
        }
    }

    public Optional<Saved> find(Connection c, long owner, long id) throws SQLException {
        String name;
        String description;
        try (var q = c.prepareStatement("""
                SELECT name, description FROM workout_templates
                WHERE trainer_id=? AND id=? AND is_archived=0 FOR UPDATE
                """)) {
            q.setLong(1, owner);
            q.setLong(2, id);
            try (var rows = q.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                name = rows.getString(1);
                description = rows.getString(2);
            }
        }
        var items = new ArrayList<Item>();
        try (var q = c.prepareStatement("""
                SELECT te.position, te.exercise_id, te.rest_seconds, ts.set_no, ts.reps,
                       ts.weight_kg, e.trainer_id
                FROM template_exercises te
                JOIN exercises e ON e.id=te.exercise_id
                LEFT JOIN template_sets ts ON ts.template_exercise_id=te.id
                WHERE te.template_id=? ORDER BY te.position, ts.set_no
                """)) {
            q.setLong(1, id);
            try (var rows = q.executeQuery()) {
                var sets = new ArrayList<Series>();
                int position = 0, rest = 0;
                long exercise = 0;
                while (rows.next()) {
                    if (rows.getLong("trainer_id") != owner) return Optional.empty();
                    int next = rows.getInt("position");
                    if (next != position) {
                        if (!sets.isEmpty()) items.add(new Item(exercise, rest, sets));
                        sets.clear();
                        if (next != position + 1) throw new SQLException("Invalid exercise order");
                        position = next;
                        exercise = rows.getLong("exercise_id");
                        rest = rows.getInt("rest_seconds");
                    }
                    if (rows.getInt("set_no") != sets.size() + 1)
                        throw new SQLException("Incomplete template sets");
                    sets.add(new Series(rows.getInt("reps"), rows.getBigDecimal("weight_kg")));
                }
                if (!sets.isEmpty()) items.add(new Item(exercise, rest, sets));
            }
        }
        if (items.isEmpty()) throw new SQLException("Empty template");
        return Optional.of(new Saved(id, new WorkoutTemplate(name, description, items)));
    }

    public boolean lockActiveExercises(Connection c, long owner, WorkoutTemplate data) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT id FROM exercises WHERE trainer_id=? AND id=? AND is_archived=0 FOR UPDATE
                """)) {
            q.setLong(1, owner);
            for (long id : data.items().stream().mapToLong(Item::exerciseId).distinct().sorted().toArray()) {
                q.setLong(2, id);
                try (var rows = q.executeQuery()) {
                    if (!rows.next()) return false;
                }
            }
            return true;
        }
    }

    private long insertKey(PreparedStatement q) throws SQLException {
        if (q.executeUpdate() != 1) throw new SQLException("Insert failed");
        try (var keys = q.getGeneratedKeys()) {
            if (!keys.next()) throw new SQLException("Missing generated ID");
            return keys.getLong(1);
        }
    }

    public long create(Connection c, long owner, WorkoutTemplate data) throws SQLException {
        try (var q = c.prepareStatement("""
                INSERT INTO workout_templates(trainer_id,name,description) VALUES (?,?,?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            q.setLong(1, owner);
            q.setString(2, data.name());
            q.setString(3, data.description());
            return insertKey(q);
        }
    }

    // Caller locked the owned header and checked the previous version in the same transaction.
    public void replace(Connection c, long owner, long id, WorkoutTemplate data) throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE workout_templates SET name=?,description=?,updated_at=CURRENT_TIMESTAMP(3)
                WHERE trainer_id=? AND id=? AND is_archived=0
                """)) {
            q.setString(1, data.name());
            q.setString(2, data.description());
            q.setLong(3, owner);
            q.setLong(4, id);
            q.executeUpdate();
        }
        // Cascade removes the old template_sets. Assigned workouts are independent copies.
        try (var q = c.prepareStatement("""
                DELETE FROM template_exercises WHERE template_id=? AND EXISTS
                (SELECT 1 FROM workout_templates WHERE id=? AND trainer_id=? AND is_archived=0)
                """)) {
            q.setLong(1, id);
            q.setLong(2, id);
            q.setLong(3, owner);
            if (q.executeUpdate() < 1) throw new SQLException("Template changed");
        }
    }

    public void insertItems(Connection c, long id, WorkoutTemplate data) throws SQLException {
        try (var item = c.prepareStatement("""
                INSERT INTO template_exercises(template_id,exercise_id,position,rest_seconds)
                VALUES (?,?,?,?)
                """, Statement.RETURN_GENERATED_KEYS);
             var series = c.prepareStatement("""
                INSERT INTO template_sets(template_exercise_id,set_no,reps,weight_kg) VALUES (?,?,?,?)
                """)) {
            int position = 0;
            item.setLong(1, id);
            for (var row : data.items()) {
                item.setLong(2, row.exerciseId());
                item.setInt(3, ++position);
                item.setInt(4, row.restSeconds());
                long rowId = insertKey(item);
                int number = 0;
                for (var set : row.sets()) {
                    series.setLong(1, rowId);
                    series.setInt(2, ++number);
                    series.setInt(3, set.reps());
                    if (set.weightKg() == null) series.setNull(4, Types.DECIMAL);
                    else series.setBigDecimal(4, set.weightKg());
                    series.addBatch();
                }
                series.executeBatch();
                series.clearBatch();
            }
        }
    }
}
