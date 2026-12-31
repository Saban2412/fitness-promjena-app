package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcClientDao;
import ba.fitnesspromjena.core.dao.JdbcPasswordResetDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.User;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

public final class PasswordResetService {
    @FunctionalInterface public interface Sender { void send(String email, String pin); }
    private final JdbcPasswordResetDao resets = new JdbcPasswordResetDao();
    private final JdbcClientDao clients = new JdbcClientDao();
    private final SecureRandom random = new SecureRandom();
    private final TransactionManager tx;
    private final UserDao users;
    private final AccountService accounts;
    private final SecretKey key;
    private final Sender sender;

    public PasswordResetService(TransactionManager tx, UserDao users, AccountService accounts,
                                SecretKey root, Sender sender) {
        this.tx = tx;
        this.users = users;
        this.accounts = accounts;
        this.sender = sender;
        this.key = new SecretKeySpec(mac(root, "fitness-promjena/password-reset/v1"), "HmacSHA256");
    }

    private static byte[] mac(SecretKey key, String value) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private byte[] proof(User user, LocalDateTime expiry, String pin) {
        return mac(key, user.id() + ":" + expiry + ":" + user.email() + ":" + pin);
    }

    private User lock(Connection c, String email) throws SQLException {
        if (email == null || email.length() > 255) return null;
        String address = email.strip().toLowerCase(Locale.ROOT);
        long id = resets.lockClient(c, address);
        if (id == 0) return null;
        return users.findById(c, id).filter(u -> address.equals(u.email()) && accounts.canSignIn(u)).orElse(null);
    }

    private record Delivery(long user, String email, String hash) {}

    public void request(String email) throws SQLException {
        String pin = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        Delivery delivery = tx.execute(c -> {
            var user = lock(c, email);
            if (user == null) return null;
            var last = resets.latest(c, user.id());
            var now = accounts.utcNow();
            if (last != null) {
                if (last.expiresAt().isAfter(now.plusMinutes(9))) return null;
                resets.close(c, user.id(), last.hash(), now);
            }
            var expires = now.plusMinutes(10);
            String hash = HexFormat.of().formatHex(proof(user, expires, pin));
            resets.insert(c, user.id(), hash, expires);
            return new Delivery(user.id(), user.email(), hash);
        });
        if (delivery == null) return;
        try {
            sender.send(delivery.email(), pin);
        } catch (RuntimeException failure) {
            tx.execute(c -> {
                resets.close(c, delivery.user(), delivery.hash(), accounts.utcNow());
                return null;
            });
            throw failure;
        }
    }

    public boolean confirm(String email, String pin, String password) throws SQLException {
        if (pin == null || !pin.matches("[0-9]{6}")) return false;
        return tx.execute(c -> {
            var user = lock(c, email);
            if (user == null) return false;
            var token = resets.latest(c, user.id());
            if (token == null || token.usedAt() != null || token.attempts() >= 5
                    || !token.expiresAt().isAfter(accounts.utcNow())) return false;
            if (!MessageDigest.isEqual(proof(user, token.expiresAt(), pin), HexFormat.of().parseHex(token.hash()))) {
                clients.failedAttempt(c, token.id());
                return false;
            }
            var prepared = accounts.prepareAccount(UserRole.CLIENT, user.firstName(), user.lastName(), user.email(), password);
            if (new PasswordHasher().matches(password, user.passwordHash())) return false;
            var now = accounts.utcNow();
            if (!token.expiresAt().isAfter(now)) return false;
            resets.close(c, user.id(), token.hash(), now);
            resets.replace(c, user.id(), prepared.passwordHash(), now);
            return true;
        });
    }
}
