package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.ClientSummary;
import ba.fitnesspromjena.core.model.ClientProfile;
import ba.fitnesspromjena.core.model.UserStatus;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

import ba.fitnesspromjena.core.exception.DuplicateEmailException;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Optional;

public final class JdbcClientDao {
    public List<ClientSummary> search(Connection c, long trainerId, String term, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT u.id, u.first_name, u.last_name, u.blocked_until, u.status
                FROM clients cl JOIN users u ON u.id = cl.user_id
                WHERE cl.trainer_id = ? AND u.role = 'CLIENT'
                  AND (LOCATE(?, CONCAT(u.first_name, ' ', u.last_name)) > 0
                    OR LOCATE(?, CONCAT(u.last_name, ' ', u.first_name)) > 0
                    OR LOCATE(?, u.email) > 0)
                ORDER BY u.last_name, u.first_name, u.id
                """)) {
            q.setLong(1, trainerId);
            for (int i = 2; i <= 4; i++) q.setString(i, term);
            var clients = new ArrayList<ClientSummary>();
            try (var rows = q.executeQuery()) {
                while (rows.next()) clients.add(summary(rows, now));
            }
            return List.copyOf(clients);
        }
    }

    public Optional<ClientProfile> profile(Connection c, long trainerId, long clientId, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT u.id, u.first_name, u.last_name, u.blocked_until, u.status, u.email,
                       u.created_at, cl.questionnaire_completed_at
                FROM clients cl JOIN users u ON u.id = cl.user_id
                WHERE cl.trainer_id = ? AND cl.user_id = ? AND u.role = 'CLIENT'
                """)) {
            q.setLong(1, trainerId);
            q.setLong(2, clientId);
            try (var rows = q.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                return Optional.of(new ClientProfile(summary(rows, now), rows.getString("email"),
                        rows.getObject("created_at", LocalDateTime.class),
                        rows.getObject("questionnaire_completed_at", LocalDateTime.class)));
            }
        }
    }

    private ClientSummary summary(ResultSet row, LocalDateTime now) throws SQLException {
        return new ClientSummary(row.getLong("id"), row.getString("first_name"),
                row.getString("last_name"), UserStatus.valueOf(row.getString("status"))
                        .effective(row.getObject("blocked_until", LocalDateTime.class), now));
    }

    public record Token(long id, String hash, LocalDateTime expiresAt, LocalDateTime usedAt, int attempts) {}

    public boolean lockTrainer(Connection c, long trainerId) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT u.id FROM users u JOIN trainers t ON t.user_id = u.id
                WHERE u.id = ? AND u.role = 'TRAINER' FOR UPDATE
                """)) {
            q.setLong(1, trainerId);
            try (var result = q.executeQuery()) {
                return result.next();
            }
        }
    }

    public void insert(Connection c, long clientId, long trainerId) throws SQLException {
        try (var q = c.prepareStatement("INSERT INTO clients(user_id, trainer_id) VALUES (?, ?)")) {
            q.setLong(1, clientId);
            q.setLong(2, trainerId);
            requireOne(q.executeUpdate());
        }
    }

    // Lock the pending account before its token, including during reissue.
    public Optional<Long> lockPending(Connection c, long clientId) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT p.trainer_id FROM users u JOIN clients p ON p.user_id = u.id
                WHERE u.id = ? AND u.role = 'CLIENT' AND u.status = 'PENDING' FOR UPDATE
                """)) {
            q.setLong(1, clientId);
            try (var result = q.executeQuery()) {
                return result.next() ? Optional.of(result.getLong(1)) : Optional.empty();
            }
        }
    }

    public void bindAddress(Connection c, long id, String email) throws SQLException {
        try (var q = c.prepareStatement("UPDATE users SET email=? WHERE id=? AND role='CLIENT' AND status='PENDING'")) {
            q.setString(1, email);
            q.setLong(2, id);
            requireOne(q.executeUpdate());
        } catch (SQLException failure) {
            if (failure.getErrorCode() == 1062 || "23505".equals(failure.getSQLState()))
                throw new DuplicateEmailException(failure);
            throw failure;
        }
    }

    public void issue(Connection c, long id, String hash, LocalDateTime expires) throws SQLException {
        try (var q = c.prepareStatement("""
                INSERT INTO auth_tokens(user_id, type, token_hash, expires_at)
                VALUES (?, 'ACTIVATION', ?, ?)
                """)) {
            q.setLong(1, id);
            q.setString(2, hash);
            q.setObject(3, expires);
            requireOne(q.executeUpdate());
        }
    }

    public void expirePrevious(Connection c, long clientId, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE auth_tokens SET expires_at = ?
                WHERE user_id = ? AND type = 'ACTIVATION' AND used_at IS NULL AND expires_at > ?
                """)) {
            q.setObject(1, now);
            q.setLong(2, clientId);
            q.setObject(3, now);
            q.executeUpdate();
        }
    }

    public Optional<Token> lockLatest(Connection c, long clientId) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT id, token_hash, expires_at, used_at, attempts FROM auth_tokens
                WHERE user_id = ? AND type = 'ACTIVATION' ORDER BY id DESC LIMIT 1 FOR UPDATE
                """)) {
            q.setLong(1, clientId);
            try (var r = q.executeQuery()) {
                if (!r.next()) return Optional.empty();
                return Optional.of(new Token(r.getLong(1), r.getString(2),
                        r.getObject(3, LocalDateTime.class), r.getObject(4, LocalDateTime.class), r.getInt(5)));
            }
        }
    }

    public boolean wasIssued(Connection c, long clientId, String hash) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT 1 FROM auth_tokens
                WHERE token_hash = ? AND user_id = ? AND type = 'ACTIVATION'
                """)) {
            q.setString(1, hash);
            q.setLong(2, clientId);
            try (var r = q.executeQuery()) {
                return r.next();
            }
        }
    }

    public void failedAttempt(Connection c, long tokenId) throws SQLException {
        try (var q = c.prepareStatement("UPDATE auth_tokens SET attempts = attempts + 1 WHERE id = ?")) {
            q.setLong(1, tokenId);
            requireOne(q.executeUpdate());
        }
    }

    public void consume(Connection c, long tokenId, LocalDateTime now) throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE auth_tokens SET used_at = ?
                WHERE id = ? AND type = 'ACTIVATION' AND used_at IS NULL AND expires_at > ?
                """)) {
            q.setObject(1, now);
            q.setLong(2, tokenId);
            q.setObject(3, now);
            requireOne(q.executeUpdate());
        }
    }

    public void activate(Connection c, long id, String email, String passwordHash) throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE users SET email = ?, password_hash = ?, status = 'ACTIVE'
                WHERE id = ? AND role = 'CLIENT' AND status = 'PENDING'
                """)) {
            q.setString(1, email);
            q.setString(2, passwordHash);
            q.setLong(3, id);
            requireOne(q.executeUpdate());
        } catch (SQLException failure) {
            if (failure.getErrorCode() == 1062 && String.valueOf(failure.getMessage()).contains("uq_users_email")) {
                throw new DuplicateEmailException(failure);
            }
            throw failure;
        }
    }

    private static void requireOne(int rows) throws SQLException {
        if (rows != 1) throw new SQLException("Expected one affected row.");
    }
}
