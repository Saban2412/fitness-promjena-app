package ba.fitnesspromjena.core.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;

public final class JdbcPasswordResetDao {
    public long lockClient(Connection c, String email) throws SQLException {
        try (var q = c.prepareStatement("SELECT id FROM users WHERE email=? AND role='CLIENT' FOR UPDATE")) {
            q.setString(1, email);
            try (var r = q.executeQuery()) {
                return r.next() ? r.getLong(1) : 0;
            }
        }
    }

    public JdbcClientDao.Token latest(Connection c, long user) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT id,token_hash,expires_at,used_at,attempts FROM auth_tokens
                WHERE user_id=? AND type='PASSWORD_RESET' ORDER BY id DESC LIMIT 1 FOR UPDATE
                """)) {
            q.setLong(1, user);
            try (var r = q.executeQuery()) {
                return r.next() ? new JdbcClientDao.Token(r.getLong(1), r.getString(2),
                        r.getObject(3, LocalDateTime.class), r.getObject(4, LocalDateTime.class), r.getInt(5)) : null;
            }
        }
    }

    public void insert(Connection c, long user, String hash, LocalDateTime expires) throws SQLException {
        try (var q = c.prepareStatement("""
                INSERT INTO auth_tokens(user_id,type,token_hash,expires_at) VALUES (?,'PASSWORD_RESET',?,?)
                """)) {
            q.setLong(1, user);
            q.setString(2, hash);
            q.setObject(3, expires);
            q.executeUpdate();
        }
    }

    public void close(Connection c, long user, String hash, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE auth_tokens SET used_at=? WHERE user_id=? AND type='PASSWORD_RESET'
                AND token_hash=? AND used_at IS NULL
                """)) {
            q.setObject(1, now);
            q.setLong(2, user);
            q.setString(3, hash);
            q.executeUpdate();
        }
    }

    public void replace(Connection c, long user, String passwordHash, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("UPDATE users SET password_hash=? WHERE id=? AND role='CLIENT'")) {
            q.setString(1, passwordHash);
            q.setLong(2, user);
            if (q.executeUpdate() != 1) throw new SQLException("Missing client");
        }
        try (var q = c.prepareStatement("UPDATE refresh_tokens SET revoked_at=? WHERE user_id=? AND revoked_at IS NULL")) {
            q.setObject(1, now);
            q.setLong(2, user);
            q.executeUpdate();
        }
    }
}
