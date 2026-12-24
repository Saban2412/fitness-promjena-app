package ba.fitnesspromjena.core.dao;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Optional;

public final class JdbcEmailVerificationDao {
    public Optional<JdbcClientDao.Token> latest(Connection c, long user) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT id,token_hash,expires_at,used_at,attempts FROM auth_tokens
                WHERE user_id=? AND type='EMAIL_VERIFY' ORDER BY id DESC LIMIT 1 FOR UPDATE
                """)) {
            q.setLong(1,user);
            try (var r = q.executeQuery()) {
                if (!r.next()) return Optional.empty();
                return Optional.of(new JdbcClientDao.Token(r.getLong(1), r.getString(2),
                        r.getObject(3,LocalDateTime.class), r.getObject(4,LocalDateTime.class), r.getInt(5)));
            }
        }
    }

    public void insert(Connection c, long user, String hash, LocalDateTime expiry) throws SQLException {
        try (var q = c.prepareStatement("""
                INSERT INTO auth_tokens(user_id,type,token_hash,expires_at) VALUES (?,'EMAIL_VERIFY',?,?)
                """)) {
            q.setLong(1,user);
            q.setString(2,hash);
            q.setObject(3,expiry);
            if (q.executeUpdate()!=1) throw new SQLException("Cannot save verification");
        }
    }

    public void close(Connection c, long user, String hash, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE auth_tokens SET used_at=? WHERE user_id=? AND type='EMAIL_VERIFY'
                AND token_hash=? AND used_at IS NULL
                """)) {
            q.setObject(1,now);
            q.setLong(2,user);
            q.setString(3,hash);
            q.executeUpdate();
        }
    }

    public void markVerified(Connection c, long user, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE users SET email_verified_at=? WHERE id=? AND role='CLIENT' AND status='ACTIVE'
                """)) {
            q.setObject(1,now);
            q.setLong(2,user);
            if (q.executeUpdate()!=1) throw new SQLException("Cannot confirm email");
        }
    }
}
