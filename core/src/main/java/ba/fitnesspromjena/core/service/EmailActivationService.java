package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcClientDao;
import ba.fitnesspromjena.core.dao.JdbcEmailVerificationDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Locale;

public final class EmailActivationService {
    public enum Result { SENT, ACTIVE, INVALID, WAIT, DELIVERY_FAILED, UNAVAILABLE }
    @FunctionalInterface public interface Sender { void send(String email, String pin); }
    private final TransactionManager tx;
    private final UserDao users;
    private final AccountService accounts;
    private final JdbcClientDao clients = new JdbcClientDao();
    private final JdbcEmailVerificationDao emails = new JdbcEmailVerificationDao();
    private final Sender sender;

    public EmailActivationService(TransactionManager tx, UserDao users, AccountService accounts, Sender sender) {
        this.tx = tx;
        this.users = users;
        this.accounts = accounts;
        this.sender = sender;
    }

    static String address(String value) {
        if (value == null || value.length() > 255) throw new IllegalArgumentException();
        String mail = value.strip().toLowerCase(Locale.ROOT);
        if (!mail.matches("[a-z0-9_+%-]+(?:[.][a-z0-9_+%-]+)*@[a-z0-9-]+(?:[.][a-z0-9-]+)+")
                || mail.indexOf('@') > 64) throw new IllegalArgumentException();
        for (String label : mail.substring(mail.indexOf('@')+1).split("[.]"))
            if (label.length() > 63 || label.startsWith("-") || label.endsWith("-"))
                throw new IllegalArgumentException();
        return mail;
    }

    private long pending(String mail) throws SQLException {
        return tx.execute(c -> users.findByEmail(c, mail)
                .filter(u -> u.role() == UserRole.CLIENT && mail.equals(u.email())
                        && u.status() == ba.fitnesspromjena.core.model.UserStatus.PENDING)
                .map(ba.fitnesspromjena.core.model.User::id).orElse(0L));
    }

    private boolean usable(JdbcClientDao.Token token) {
        return token != null && token.usedAt() == null && token.attempts() < 5
                && token.expiresAt().isAfter(accounts.utcNow());
    }

    private JdbcClientDao.Token invitation(Connection c, long id, String mail, String code) throws SQLException {
        if (clients.lockPending(c, id).isEmpty()
                || !mail.equals(users.findById(c, id).orElseThrow().email())) return null;
        var token = clients.lockLatest(c, id).orElse(null);
        if (!usable(token)) return null;
        if (InvitationPin.matches("invite:" + id + ":" + mail, code, token.hash())) return token;
        clients.failedAttempt(c, token.id());
        return null;
    }

    private String scope(JdbcClientDao.Token invite, String mail) {
        return "verify:" + invite.id() + ":" + mail;
    }

    private record Delivery(String hash, String pin) {
        @Override public String toString() { return "Delivery[redacted]"; }
    }

    public Result request(String code, String email) throws SQLException {
        if (!InvitationPin.valid(code)) return Result.INVALID;
        String mail = address(email);
        long id = pending(mail);
        if (id == 0) return Result.INVALID;
        Delivery delivery = tx.execute(c -> {
            var invite = invitation(c, id, mail, code);
            if (invite == null) return null;
            var last = emails.latest(c, id).orElse(null);
            LocalDateTime now = accounts.utcNow();
            if (last != null && last.usedAt() == null) {
                if (last.expiresAt().isAfter(now.plusMinutes(9))) return new Delivery(null, null);
                emails.close(c, id, last.hash(), now);
            }
            String pin;
            do {
                pin = InvitationPin.generate();
            } while (pin.equals(code) || (last != null &&
                    InvitationPin.matches(scope(invite, mail), pin, last.hash())));
            String hash = InvitationPin.encode(scope(invite, mail), pin);
            emails.insert(c, id, hash, now.plusMinutes(10));
            return new Delivery(hash, pin);
        });
        if (delivery == null) return Result.INVALID;
        if (delivery.hash() == null) return Result.WAIT;
        try {
            sender.send(mail, delivery.pin());
            return Result.SENT;
        } catch (RuntimeException failed) {
            tx.execute(c -> { emails.close(c, id, delivery.hash(), accounts.utcNow()); return null; });
            return Result.DELIVERY_FAILED;
        }
    }

    public Result confirm(String code, String email, String pin, String password) throws SQLException {
        if (!InvitationPin.valid(code) || !InvitationPin.valid(pin)) return Result.INVALID;
        String mail = address(email);
        long id = pending(mail);
        if (id == 0) return Result.INVALID;
        record Verified(long invitation, long challenge, String first, String last) {}
        Verified verified = tx.execute(c -> {
            var invite = invitation(c, id, mail, code);
            if (invite == null) return null;
            var challenge = emails.latest(c, id).orElse(null);
            if (!usable(challenge)) return null;
            if (!InvitationPin.matches(scope(invite, mail), pin, challenge.hash())) {
                clients.failedAttempt(c, challenge.id());
                return null;
            }
            var user = users.findById(c, id).orElseThrow();
            return new Verified(invite.id(), challenge.id(), user.firstName(), user.lastName());
        });
        if (verified == null) return Result.INVALID;
        var prepared = accounts.prepareAccount(UserRole.CLIENT, verified.first(), verified.last(), mail, password);
        // Recheck ownership and both row IDs after password hashing, including reissue races.
        return tx.execute(c -> {
            if (clients.lockPending(c, id).isEmpty()
                    || !mail.equals(users.findById(c, id).orElseThrow().email())) return Result.INVALID;
            var invite = clients.lockLatest(c, id).orElse(null);
            var challenge = emails.latest(c, id).orElse(null);
            if (!usable(invite) || !usable(challenge)
                    || invite.id() != verified.invitation() || challenge.id() != verified.challenge())
                return Result.INVALID;
            var now = accounts.utcNow();
            clients.consume(c, invite.id(), now);
            emails.close(c, id, challenge.hash(), now);
            clients.activate(c, id, mail, prepared.passwordHash());
            emails.markVerified(c, id, now);
            return Result.ACTIVE;
        });
    }
}
