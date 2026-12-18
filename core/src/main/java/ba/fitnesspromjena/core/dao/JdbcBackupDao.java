package ba.fitnesspromjena.core.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;

public final class JdbcBackupDao {
    public java.util.Set<String> tables(Connection c, String catalog) throws SQLException {
        var tables = new java.util.HashSet<String>();
        try (var q = c.prepareStatement("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = ? AND table_type = 'BASE TABLE'
                """)) {
            q.setString(1, catalog);
            try (var rows = q.executeQuery()) {
                while (rows.next()) tables.add(rows.getString(1));
            }
        }
        return tables;
    }

    public void record(Connection c, long actor, String name, Long size, String failure) throws SQLException {
        try (var q = c.prepareStatement("""
                INSERT INTO backups(created_by, file_name, size_bytes, status, note)
                VALUES (?, ?, ?, ?, ?)
                """)) {
            q.setLong(1, actor);
            q.setString(2, name);
            if (size == null) q.setNull(3, Types.BIGINT);
            else q.setLong(3, size);
            q.setString(4, failure == null ? "SUCCESS" : "FAILED");
            q.setString(5, failure);
            if (q.executeUpdate() != 1) throw new SQLException("Backup log insert failed");
        }
    }
}
