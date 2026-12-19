package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.ExerciseInput;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class JdbcExerciseDao {
    public boolean lockTrainer(Connection c, long owner) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT u.id FROM users u JOIN trainers t ON t.user_id=u.id
                WHERE u.id=? AND u.role='TRAINER' FOR UPDATE
                """)) {
            q.setLong(1, owner);
            try (var rows = q.executeQuery()) { return rows.next(); }
        }
    }

    public long insert(Connection c, long owner, ExerciseInput input) throws SQLException {
        try (var q = c.prepareStatement("""
                INSERT INTO exercises(name, description, video_url, trainer_id) VALUES (?,?,?,?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            bind(q, input, owner);
            q.executeUpdate();
            try (var keys = q.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Missing exercise ID");
                return keys.getLong(1);
            }
        }
    }

    private void bind(PreparedStatement q, ExerciseInput input, long owner) throws SQLException {
        q.setString(1, input.name());
        q.setString(2, input.description());
        q.setString(3, input.videoUrl());
        q.setLong(4, owner);
    }

    public List<Exercise> search(Connection c, long owner, String term, boolean archived) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT id, name, description, video_url, is_archived FROM exercises
                WHERE trainer_id=? AND is_archived=?
                AND (LOCATE(?, name)>0 OR LOCATE(?, description)>0)
                ORDER BY name, id
                """)) {
            q.setLong(1, owner);
            q.setBoolean(2, archived);
            q.setString(3, term);
            q.setString(4, term);
            var result = new ArrayList<Exercise>();
            try (var rows = q.executeQuery()) {
                while (rows.next()) result.add(new Exercise(rows.getLong(1), rows.getString(2),
                        rows.getString(3), rows.getString(4), rows.getBoolean(5)));
            }
            return List.copyOf(result);
        }
    }

    public boolean update(Connection c, long owner, long id, ExerciseInput input) throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE exercises SET name=?, description=?, video_url=?
                WHERE trainer_id=? AND id=? AND is_archived=0
                """)) {
            bind(q, input, owner);
            q.setLong(5, id);
            if (q.executeUpdate() == 1) return true;
        }
        // Some JDBC configurations report zero affected rows for an unchanged form.
        try (var q = c.prepareStatement(
                "SELECT id FROM exercises WHERE trainer_id=? AND id=? AND is_archived=0 FOR UPDATE")) {
            q.setLong(1, owner);
            q.setLong(2, id);
            try (var rows = q.executeQuery()) { return rows.next(); }
        }
    }

    public boolean archive(Connection c, long owner, long id) throws SQLException {
        try (var q = c.prepareStatement(
                "UPDATE exercises SET is_archived=1 WHERE trainer_id=? AND id=? AND is_archived=0")) {
            q.setLong(1, owner);
            q.setLong(2, id);
            return q.executeUpdate() == 1;
        }
    }
}
