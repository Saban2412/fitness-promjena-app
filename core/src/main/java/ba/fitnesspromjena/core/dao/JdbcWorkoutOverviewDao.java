package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.WorkoutOverview;
import ba.fitnesspromjena.core.model.WorkoutOverview.Details;
import ba.fitnesspromjena.core.model.WorkoutOverview.Movement;
import ba.fitnesspromjena.core.model.WorkoutOverview.SetEntry;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class JdbcWorkoutOverviewDao {
    private static final String COLUMNS = """
            SELECT w.id, w.client_id, u.first_name, u.last_name, w.name, w.scheduled_at, w.status
            """;
    private static final String OWNED = """
            FROM workouts w JOIN users u ON u.id=w.client_id WHERE %s
            """;

    private enum Scope {
        TRAINER("w.trainer_id=?"), CLIENT("w.client_id=?");
        final String condition;
        Scope(String condition) { this.condition = condition; }
    }

    public List<WorkoutOverview> list(Connection c, long trainer) throws SQLException {
        return list(c, Scope.TRAINER, trainer);
    }

    public List<WorkoutOverview> listForClient(Connection c, long client) throws SQLException {
        return list(c, Scope.CLIENT, client);
    }

    private List<WorkoutOverview> list(Connection c, Scope scope, long owner) throws SQLException {
        try (var q = c.prepareStatement(COLUMNS + OWNED.formatted(scope.condition) + " ORDER BY w.scheduled_at DESC, w.id DESC")) {
            q.setLong(1, owner);
            var rows = new ArrayList<WorkoutOverview>();
            try (var r = q.executeQuery()) {
                while (r.next()) rows.add(summary(r));
            }
            return List.copyOf(rows);
        }
    }

    public Optional<Details> find(Connection c, long trainer, long id) throws SQLException {
        return find(c, Scope.TRAINER, trainer, id);
    }

    public Optional<Details> findForClient(Connection c, long client, long id) throws SQLException {
        return find(c, Scope.CLIENT, client, id);
    }

    private Optional<Details> find(Connection c, Scope scope, long owner, long id) throws SQLException {
        String sql = COLUMNS + ", w.started_at, w.finished_at, w.trainer_notes, w.stopped_by_block_id "
                + OWNED.formatted(scope.condition) + " AND w.id=?";
        try (var q = c.prepareStatement(sql)) {
            q.setLong(1, owner);
            q.setLong(2, id);
            try (var r = q.executeQuery()) {
                if (!r.next()) return Optional.empty();
                return Optional.of(new Details(summary(r), utc(r, "started_at"), utc(r, "finished_at"),
                        r.getString("trainer_notes"), r.getObject("stopped_by_block_id") != null, movements(c, scope, owner, id)));
            }
        }
    }

    private static WorkoutOverview summary(ResultSet r) throws SQLException {
        return new WorkoutOverview(r.getLong("id"), r.getLong("client_id"),
                r.getString("first_name") + " " + r.getString("last_name"), r.getString("name"),
                utc(r, "scheduled_at"), WorkoutStatus.valueOf(r.getString("status")));
    }

    private static Instant utc(ResultSet r, String column) throws SQLException {
        var value = r.getObject(column, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    // Read the assigned snapshot, even if its original template or exercise no longer exists.
    private List<Movement> movements(Connection c, Scope scope, long owner, long id) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT e.position, e.name, e.description, e.video_url, e.rest_seconds,
                       s.set_no, s.reps, s.weight_kg
                FROM workouts w JOIN workout_exercises e ON e.workout_id=w.id
                LEFT JOIN workout_sets s ON s.workout_exercise_id=e.id
                WHERE %s AND w.id=? ORDER BY e.position, s.set_no
                """.formatted(scope.condition))) {
            q.setLong(1, owner);
            q.setLong(2, id);
            var result = new ArrayList<Movement>();
            try (var r = q.executeQuery()) {
                boolean more = r.next();
                while (more) {
                    int position = r.getInt("position");
                    String name = r.getString("name");
                    String description = r.getString("description");
                    String video = r.getString("video_url");
                    int rest = r.getInt("rest_seconds");
                    var sets = new ArrayList<SetEntry>();
                    do {
                        int number = r.getInt("set_no");
                        if (!r.wasNull()) sets.add(new SetEntry(number, r.getInt("reps"), r.getBigDecimal("weight_kg")));
                        more = r.next();
                    } while (more && r.getInt("position") == position);
                    result.add(new Movement(position, name, description, video, rest, sets));
                }
            }
            return result;
        }
    }

    public List<WorkoutOverview> forReport(Connection c, long trainer, long client,
                                           LocalDateTime start, LocalDateTime until) throws SQLException {
        String filter = "w.trainer_id=? AND w.client_id=? AND w.scheduled_at>=? AND w.scheduled_at<?";
        try (var q = c.prepareStatement(COLUMNS + OWNED.formatted(filter) + " ORDER BY w.scheduled_at, w.id")) {
            q.setLong(1, trainer);
            q.setLong(2, client);
            q.setObject(3, start);
            q.setObject(4, until);
            var rows = new ArrayList<WorkoutOverview>();
            try (var r = q.executeQuery()) {
                while (r.next()) rows.add(summary(r));
            }
            return rows;
        }
    }
}
