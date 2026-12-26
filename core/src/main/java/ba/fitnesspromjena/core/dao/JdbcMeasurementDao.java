package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.Measurements.Entry;
import ba.fitnesspromjena.core.model.Measurements.Input;
import ba.fitnesspromjena.core.model.UserRole;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

public final class JdbcMeasurementDao {
    public static final ZoneId ZONE = ZoneId.of("Europe/Sarajevo");

    public void insert(Connection c, long client, long actor, UserRole source, Input data) throws SQLException {
        try (var q = c.prepareStatement("""
                INSERT INTO measurements(client_id,measured_at,weight_kg,chest_cm,waist_cm,hips_cm,
                    arm_cm,thigh_cm,source,recorded_by) VALUES (?,?,?,?,?,?,?,?,?,?)
                """)) {
            q.setLong(1,client);
            // Manual entries carry a local date only. Store noon in UTC like other timestamps.
            q.setObject(2,data.date().atTime(12,0).atZone(ZONE).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime());
            q.setBigDecimal(3,data.weightKg());
            q.setBigDecimal(4,data.chestCm());
            q.setBigDecimal(5,data.waistCm());
            q.setBigDecimal(6,data.hipsCm());
            q.setBigDecimal(7,data.armCm());
            q.setBigDecimal(8,data.thighCm());
            q.setString(9,source.name());
            q.setLong(10,actor);
            if (q.executeUpdate() != 1) throw new SQLException("Measurement not saved");
        }
    }

    public List<Entry> history(Connection c, long client) throws SQLException {
        var rows = new ArrayList<Entry>();
        try (var q = c.prepareStatement("""
                SELECT measured_at,weight_kg,chest_cm,waist_cm,hips_cm,arm_cm,thigh_cm,source
                FROM measurements WHERE client_id=? ORDER BY id DESC
                """)) {
            q.setLong(1,client);
            try (var r = q.executeQuery()) {
                while (r.next()) {
                    var date = r.getObject(1,LocalDateTime.class).atOffset(ZoneOffset.UTC)
                            .atZoneSameInstant(ZONE).toLocalDate();
                    rows.add(new Entry(new Input(date,r.getBigDecimal(2),r.getBigDecimal(3),
                            r.getBigDecimal(4),r.getBigDecimal(5),r.getBigDecimal(6),r.getBigDecimal(7)),
                            r.getString(8)));
                }
            }
        }
        // Stable sort preserves insertion order for same-day and questionnaire entries.
        rows.sort((x,y) -> y.data().date().compareTo(x.data().date()));
        return rows;
    }
}
