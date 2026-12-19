package ba.fitnesspromjena.core.dao;

import ba.fitnesspromjena.core.model.ClientBlock;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class JdbcClientBlockDao {
    // Access checks use the deadline independently. A directory refresh also cleans up the V1 snapshot.
    public void clearExpired(Connection c, long owner, LocalDateTime time) throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE clients cl JOIN users u ON u.id=cl.user_id
                SET u.status='ACTIVE',u.blocked_until=NULL,u.block_reason=NULL
                WHERE cl.trainer_id=? AND u.role='CLIENT' AND u.status='BLOCKED' AND u.blocked_until<=?
                """)) {
            q.setLong(1, owner);
            q.setObject(2, time);
            q.executeUpdate();
        }
    }

    public boolean lockOwned(Connection c, long owner, long client) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT u.id FROM clients cl JOIN users u ON u.id=cl.user_id
                WHERE cl.trainer_id=? AND cl.user_id=? AND u.role='CLIENT' FOR UPDATE
                """)) {
            q.setLong(1, owner);
            q.setLong(2, client);
            try (var r = q.executeQuery()) { return r.next(); }
        }
    }

    public List<ClientBlock> history(Connection c, long owner, long client) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT b.id,b.blocked_at,b.blocked_until,b.reason,b.released_at,
                       (SELECT COUNT(*) FROM workouts w WHERE w.stopped_by_block_id=b.id) AS stopped
                FROM client_blocks b WHERE b.trainer_id=? AND b.client_id=? ORDER BY b.id DESC
                """)) {
            q.setLong(1, owner);
            q.setLong(2, client);
            var result = new ArrayList<ClientBlock>();
            try (var r = q.executeQuery()) {
                while (r.next()) result.add(new ClientBlock(r.getLong("id"),
                        r.getObject("blocked_at", LocalDateTime.class),
                        r.getObject("blocked_until", LocalDateTime.class), r.getString("reason"),
                        r.getObject("released_at", LocalDateTime.class), r.getInt("stopped")));
            }
            return result;
        }
    }

    public int running(Connection c, long owner, long client) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT COUNT(*) FROM workouts WHERE trainer_id=? AND client_id=? AND status='IN_PROGRESS'
                """)) {
            q.setLong(1, owner);
            q.setLong(2, client);
            try (var r = q.executeQuery()) {
                if (!r.next()) throw new SQLException("Missing workout count");
                return r.getInt(1);
            }
        }
    }

    public int lockRunning(Connection c, long owner, long client) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT id FROM workouts WHERE trainer_id=? AND client_id=? AND status='IN_PROGRESS' FOR UPDATE
                """)) {
            q.setLong(1, owner);
            q.setLong(2, client);
            int count = 0;
            try (var r = q.executeQuery()) {
                while (r.next()) count++;
            }
            return count;
        }
    }

    // Caller holds the trainer and client locks. Never dispatch a voluntary STOP notification here.
    public int block(Connection c, long owner, long client, LocalDateTime now,
                     LocalDateTime until, String reason) throws SQLException {
        long block;
        try (var q = c.prepareStatement("""
                INSERT INTO client_blocks(trainer_id,client_id,blocked_at,blocked_until,reason)
                VALUES (?,?,?,?,?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            q.setLong(1, owner);
            q.setLong(2, client);
            q.setObject(3, now);
            q.setObject(4, until);
            q.setString(5, reason);
            requireOne(q.executeUpdate());
            try (var keys = q.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Missing block ID");
                block = keys.getLong(1);
            }
        }
        try (var q = c.prepareStatement("""
                UPDATE users SET status='BLOCKED',blocked_until=?,block_reason=? WHERE id=? AND role='CLIENT'
                """)) {
            q.setObject(1, until);
            q.setString(2, reason);
            q.setLong(3, client);
            requireOne(q.executeUpdate());
        }
        try (var q = c.prepareStatement("""
                UPDATE refresh_tokens SET revoked_at=? WHERE user_id=? AND revoked_at IS NULL
                """)) {
            q.setObject(1, now);
            q.setLong(2, client);
            q.executeUpdate();
        }
        try (var q = c.prepareStatement("""
                UPDATE workouts SET status='STOPPED',finished_at=GREATEST(started_at,?),stopped_by_block_id=?
                WHERE trainer_id=? AND client_id=? AND status='IN_PROGRESS'
                """)) {
            q.setObject(1, now);
            q.setLong(2, block);
            q.setLong(3, owner);
            q.setLong(4, client);
            return q.executeUpdate();
        }
    }

    public boolean release(Connection c, long owner, long client, long expectedId, LocalDateTime now)
            throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE client_blocks SET released_at=?
                WHERE trainer_id=? AND client_id=? AND id=? AND released_at IS NULL
                  AND (blocked_until IS NULL OR blocked_until>?)
                """)) {
            q.setObject(1, now);
            q.setLong(2, owner);
            q.setLong(3, client);
            q.setLong(4, expectedId);
            q.setObject(5, now);
            if (q.executeUpdate() != 1) return false;
        }
        try (var q = c.prepareStatement("""
                UPDATE users SET status='ACTIVE',blocked_until=NULL,block_reason=NULL
                WHERE id=? AND role='CLIENT' AND status='BLOCKED'
                """)) {
            q.setLong(1, client);
            requireOne(q.executeUpdate());
        }
        return true;
    }

    private static void requireOne(int count) throws SQLException {
        if (count != 1) throw new SQLException("Unexpected client access update count");
    }
}
