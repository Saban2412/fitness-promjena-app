package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.Questionnaire.Answers;
import ba.fitnesspromjena.core.model.Questionnaire.Entry;
import ba.fitnesspromjena.core.model.Questionnaire.Status;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public final class JdbcQuestionnaireDao {
    private static Instant time(ResultSet row, String column) throws SQLException {
        var value = row.getObject(column, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    private static Status status(ResultSet row) throws SQLException {
        return new Status(row.getLong("id"), time(row,"submitted_at"), time(row,"reviewed_at"));
    }

    public Status latest(Connection c, long client) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT f.id, f.submitted_at, h.reviewed_at FROM client_questionnaires f
                JOIN client_health_info h ON h.questionnaire_id=f.id
                WHERE f.client_id=? ORDER BY f.id DESC LIMIT 1
                """)) {
            q.setLong(1, client);
            try (var row = q.executeQuery()) {
                return row.next() ? status(row) : new Status(0, null, null);
            }
        }
    }

    public void insert(Connection c, long client, Answers a, LocalDateTime now) throws SQLException {
        long id;
        try (var q = c.prepareStatement("""
                INSERT INTO client_questionnaires(client_id,submitted_at,birth_date,height_cm,goal,goal_other,
                  experience_level,days_per_week,preferred_training_days,minutes_per_session,location,
                  equipment,equipment_other,allergies_dislikes,additional_notes)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            q.setLong(1, client);
            q.setObject(2, now);
            q.setObject(3, a.birthDate());
            q.setInt(4, a.heightCm());
            q.setString(5, a.goal());
            q.setString(6, a.goalOther());
            q.setString(7, a.experience());
            q.setInt(8, a.daysPerWeek());
            q.setString(9, a.days().isEmpty() ? null : String.join(",", a.days()));
            q.setInt(10, a.minutes());
            q.setString(11, a.location());
            // Only fixed tokens from the Answers allowlist can reach this JSON array.
            q.setString(12, a.equipment().stream().map(v -> "\"" + v + "\"").collect(Collectors.joining(",", "[", "]")));
            q.setString(13, a.equipmentOther());
            q.setString(14, a.allergies());
            q.setString(15, a.notes());
            q.executeUpdate();
            try (var keys = q.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Questionnaire unavailable");
                id = keys.getLong(1);
            }
        }
        try (var q = c.prepareStatement("""
                INSERT INTO client_health_info(questionnaire_id,has_heart_condition,has_chest_pain,
                  has_dizziness,has_bone_joint_problem,takes_medication,has_other_reason,limitations_notes,consent_at)
                VALUES (?,?,?,?,?,?,?,?,?)
                """)) {
            q.setLong(1, id);
            q.setBoolean(2, a.heart());
            q.setBoolean(3, a.chest());
            q.setBoolean(4, a.dizziness());
            q.setBoolean(5, a.joints());
            q.setBoolean(6, a.medication());
            q.setBoolean(7, a.other());
            q.setString(8, a.limitations());
            q.setObject(9, now);
            q.executeUpdate();
        }
        if (a.weightKg() != null) {
            try (var q = c.prepareStatement("""
                    INSERT INTO measurements(client_id,measured_at,weight_kg,source,recorded_by)
                    VALUES (?,?,?,'QUESTIONNAIRE',?)
                    """)) {
                q.setLong(1, client);
                q.setObject(2, now);
                q.setBigDecimal(3, a.weightKg());
                q.setLong(4, client);
                q.executeUpdate();
            }
        }
        try (var q = c.prepareStatement("UPDATE clients SET questionnaire_completed_at=? WHERE user_id=?")) {
            q.setObject(1, now);
            q.setLong(2, client);
            if (q.executeUpdate() != 1) throw new SQLException("Client unavailable");
        }
    }

    private List<String> tokens(String text) {
        if (text == null) return List.of();
        String plain = text.replace("[","").replace("]","").replace("\"","").replace(" ","");
        return plain.isEmpty() ? List.of() : List.of(plain.split(","));
    }

    public Optional<Entry> find(Connection c, long trainer, long client) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT f.*, h.has_heart_condition,h.has_chest_pain,h.has_dizziness,h.has_bone_joint_problem,
                  h.takes_medication,h.has_other_reason,h.limitations_notes,h.consent_at,h.reviewed_at,m.weight_kg
                FROM client_questionnaires f JOIN clients cl ON cl.user_id=f.client_id
                JOIN client_health_info h ON h.questionnaire_id=f.id
                LEFT JOIN measurements m ON m.client_id=f.client_id AND m.source='QUESTIONNAIRE'
                  AND m.measured_at=f.submitted_at
                WHERE cl.trainer_id=? AND f.client_id=? ORDER BY f.id DESC LIMIT 1
                """)) {
            q.setLong(1, trainer);
            q.setLong(2, client);
            try (var r = q.executeQuery()) {
                if (!r.next()) return Optional.empty();
                var a = new Answers(r.getObject("birth_date",LocalDate.class), r.getInt("height_cm"),
                        r.getBigDecimal("weight_kg"),r.getString("goal"),r.getString("goal_other"),
                        r.getString("experience_level"),r.getInt("days_per_week"),tokens(r.getString("preferred_training_days")),
                        r.getInt("minutes_per_session"),r.getString("location"),tokens(r.getString("equipment")),
                        r.getString("equipment_other"),r.getString("allergies_dislikes"),r.getString("additional_notes"),
                        r.getBoolean("has_heart_condition"),r.getBoolean("has_chest_pain"),r.getBoolean("has_dizziness"),
                        r.getBoolean("has_bone_joint_problem"),r.getBoolean("takes_medication"),
                        r.getBoolean("has_other_reason"),r.getString("limitations_notes"),true);
                return Optional.of(new Entry(status(r), a, time(r,"consent_at")));
            }
        }
    }

    public boolean review(Connection c, long trainer, long client, long version, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE client_health_info SET reviewed_by=?,reviewed_at=?
                WHERE reviewed_at IS NULL AND questionnaire_id=? AND questionnaire_id=(
                   SELECT MAX(f.id) FROM client_questionnaires f JOIN clients cl ON cl.user_id=f.client_id
                   WHERE cl.trainer_id=? AND f.client_id=?)
                """)) {
            q.setLong(1, trainer);
            q.setObject(2, now);
            q.setLong(3, version);
            q.setLong(4, trainer);
            q.setLong(5, client);
            return q.executeUpdate() == 1;
        }
    }
}
