package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.NutritionPlan;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

public final class JdbcNutritionDao {
    public record Stored(NutritionPlan plan, String key) {}

    public Optional<Stored> current(Connection c, long client) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT id,original_name,size_bytes,uploaded_at,file_path FROM nutrition_plans
                WHERE client_id=? AND current_flag=1
                """)) {
            q.setLong(1, client);
            try (var r = q.executeQuery()) {
                if (!r.next()) return Optional.empty();
                var date = r.getObject(4,LocalDateTime.class).toInstant(ZoneOffset.UTC);
                return Optional.of(new Stored(new NutritionPlan(r.getLong(1),r.getString(2),r.getInt(3),date),
                        r.getString(5)));
            }
        }
    }

    public NutritionPlan replace(Connection c, long trainer, long client, String key, String name,
                                 int size, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("UPDATE nutrition_plans SET current_flag=NULL WHERE client_id=? AND current_flag=1")) {
            q.setLong(1, client);
            q.executeUpdate();
        }
        try (var q = c.prepareStatement("""
                INSERT INTO nutrition_plans(client_id,uploaded_by,file_path,original_name,size_bytes,current_flag,uploaded_at)
                VALUES(?,?,?,?,?,1,?)
                """)) {
            q.setLong(1, client);
            q.setLong(2, trainer);
            q.setString(3, key);
            q.setString(4, name);
            q.setInt(5, size);
            q.setObject(6, now);
            q.executeUpdate();
        }
        return current(c, client).orElseThrow(() -> new SQLException("Missing plan")).plan();
    }
}
