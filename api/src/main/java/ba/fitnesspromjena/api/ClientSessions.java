package ba.fitnesspromjena.api;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.User;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.service.AccountService;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
final class ClientSessions {
    static final class Denied extends RuntimeException {}
    record Tokens(String accessToken, String refreshToken, String tokenType, long expiresIn) {
        @Override public String toString() { return "Tokens[redacted]"; }
    }
    record Names(String firstName, String lastName) {}
    record Profile(long id, String firstName, String lastName, String email, UserRole role) {}
    private static final long ACCESS_SECONDS = 900;
    private final SecureRandom random = new SecureRandom();
    private final TransactionManager tx;
    private final AccountService accounts;
    private final JdbcUserDao users;
    private final JwtEncoder encoder;

    ClientSessions(TransactionManager tx, AccountService accounts, JdbcUserDao users, JwtEncoder encoder) {
        this.tx = tx;
        this.accounts = accounts;
        this.users = users;
        this.encoder = encoder;
    }

    Tokens login(String email, String password) throws SQLException {
        // A reset between credential verification and session creation must invalidate this login.
        String address = email == null ? "" : email.strip().toLowerCase(java.util.Locale.ROOT);
        String before = address.length() > 255 ? null : tx.execute(c ->
                users.findByEmail(c, address).map(User::passwordHash).orElse(null));
        var actor = accounts.authenticate(email, password)
                .filter(a -> a.role() == UserRole.CLIENT).orElseThrow(Denied::new);
        return tx.execute(c -> {
            if (before == null || !before.equals(lockClient(c, actor.id()).passwordHash())) throw new Denied();
            return issue(c, actor.id());
        });
    }

    // Serialize refresh, profile changes and logout with FP-28 blocking on the user's row.
    private User lockClient(Connection c, long id) throws SQLException {
        try (var q = c.prepareStatement("SELECT id FROM users WHERE id=? FOR UPDATE")) {
            q.setLong(1, id);
            try (var r = q.executeQuery()) { if (!r.next()) throw new Denied(); }
        }
        return users.findById(c, id).filter(u -> u.role() == UserRole.CLIENT
                && u.status().effective(u.blockedUntil(), LocalDateTime.now(ZoneOffset.UTC)) == UserStatus.ACTIVE)
                .orElseThrow(Denied::new);
    }

    private static String hash(byte[] token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private Tokens issue(Connection c, long id) throws SQLException {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        long sid;
        try (var q = c.prepareStatement("""
                INSERT INTO refresh_tokens(user_id,token_hash,expires_at) VALUES (?,?,?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            q.setLong(1, id);
            q.setString(2, hash(raw));
            q.setObject(3, LocalDateTime.now(ZoneOffset.UTC).plusDays(7));
            q.executeUpdate();
            try (var keys = q.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Missing session key");
                sid = keys.getLong(1);
            }
        }
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(ApiSecurity.ISSUER).audience(List.of(ApiSecurity.AUDIENCE))
                .subject(Long.toString(id)).id(Long.toString(sid)).claim("role", "CLIENT")
                .issuedAt(now).expiresAt(now.plusSeconds(ACCESS_SECONDS)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String jwt = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Tokens(jwt, Base64.getUrlEncoder().withoutPadding().encodeToString(raw), "Bearer", ACCESS_SECONDS);
    }

    Tokens refresh(String token) throws SQLException {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) throw new Denied();
        byte[] raw = Base64.getUrlDecoder().decode(token);
        if (!Base64.getUrlEncoder().withoutPadding().encodeToString(raw).equals(token)) throw new Denied();
        String digest = hash(raw);
        // Read the owner before the write transaction. The conditional UPDATE decides the single winner.
        long[] row = tx.execute(c -> {
            try (var q = c.prepareStatement("SELECT user_id,id FROM refresh_tokens WHERE token_hash=?")) {
                q.setString(1, digest);
                try (var r = q.executeQuery()) {
                    if (!r.next()) throw new Denied();
                    return new long[]{r.getLong(1), r.getLong(2)};
                }
            }
        });
        return tx.execute(c -> {
            lockClient(c, row[0]);
            revoke(c, row[0], row[1]);
            return issue(c, row[0]);
        });
    }

    private void revoke(Connection c, long id, long sid) throws SQLException {
        try (var q = c.prepareStatement("""
                UPDATE refresh_tokens SET revoked_at=UTC_TIMESTAMP(3)
                WHERE user_id=? AND id=? AND revoked_at IS NULL AND expires_at>UTC_TIMESTAMP(3)
                """)) {
            q.setLong(1, id);
            q.setLong(2, sid);
            if (q.executeUpdate() != 1) throw new Denied();
        }
    }

    void logout(long id, long sid) throws SQLException {
        tx.execute(c -> { lockClient(c, id); revoke(c, id, sid); return null; });
    }

    private boolean valid(Connection c, long id, long sid) throws SQLException {
        try (var q = c.prepareStatement("""
                SELECT 1 FROM refresh_tokens r JOIN clients cl ON cl.user_id=r.user_id
                JOIN users u ON u.id=cl.user_id WHERE r.user_id=? AND r.id=?
                AND r.revoked_at IS NULL AND r.expires_at>UTC_TIMESTAMP(3) AND u.role='CLIENT'
                AND (u.status='ACTIVE' OR (u.status='BLOCKED' AND u.blocked_until<=UTC_TIMESTAMP(3)))
                """)) {
            q.setLong(1, id);
            q.setLong(2, sid);
            try (var r = q.executeQuery()) { return r.next(); }
        }
    }

    boolean active(long id, long sid) throws SQLException {
        return tx.execute(c -> valid(c, id, sid));
    }

    Profile profile(long id, long sid, Names edit) throws SQLException {
        return tx.execute(c -> {
            User user = lockClient(c, id);
            if (!valid(c, id, sid)) throw new Denied();
            if (edit != null) {
                users.updateProfile(c, id, name(edit.firstName()), name(edit.lastName()));
                user = users.findById(c, id).orElseThrow(Denied::new);
            }
            return new Profile(id, user.firstName(), user.lastName(), user.email(), user.role());
        });
    }

    private static String name(String value) {
        if (value == null || value.isBlank() || value.strip().length() > 100
                || value.codePoints().anyMatch(Character::isISOControl)) throw new IllegalArgumentException();
        return value.strip();
    }
}
