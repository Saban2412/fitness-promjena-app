package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcClientDao;
import ba.fitnesspromjena.core.dao.JdbcEmailVerificationDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;

public final class EmailActivationService {
    public enum Result { SENT, ACTIVE, INVALID, WAIT, DELIVERY_FAILED, UNAVAILABLE }
    @FunctionalInterface public interface Sender { void send(String email, String pin); }
    private final TransactionManager tx;
    private final UserDao users;
    private final AccountService accounts;
    private final JdbcClientDao clients = new JdbcClientDao();
    private final JdbcEmailVerificationDao emails = new JdbcEmailVerificationDao();
    private final SecureRandom random = new SecureRandom();
    private final Sender sender;

    public EmailActivationService(TransactionManager tx, UserDao users, AccountService accounts, Sender sender) {
        this.tx = tx;
        this.users = users;
        this.accounts = accounts;
        this.sender = sender;
    }

    private static String address(String value) {
        if (value == null || value.length() > 255) throw new IllegalArgumentException();
        String mail = value.strip().toLowerCase(Locale.ROOT);
        if (!mail.matches("[a-z0-9_+%-]+(?:[.][a-z0-9_+%-]+)*@[a-z0-9-]+(?:[.][a-z0-9-]+)+")
                || mail.indexOf('@') > 64) throw new IllegalArgumentException();
        for (String label : mail.substring(mail.indexOf('@')+1).split("[.]"))
            if (label.length() > 63 || label.startsWith("-") || label.endsWith("-"))
                throw new IllegalArgumentException();
        return mail;
    }

    // The invitation, address and emailed code must all belong to the same request.
    private String proof(String invitation, String mail, String pin) {
        return "EMAIL_VERIFY:" + invitation + ":" + mail + ":" + pin;
    }

    private JdbcClientDao.Token invitation(Connection c, long id, String code) throws SQLException {
        if (clients.lockPending(c,id).isEmpty()) return null;
        var token = clients.lockLatest(c,id).orElse(null);
        if (token == null || token.usedAt()!=null || token.attempts()>=5
                || !token.expiresAt().isAfter(accounts.utcNow())) return null;
        return ActivationCodes.matches(code,token.hash()) ? token : null;
    }

    public Result request(String code, String email) throws SQLException {
        long id = ActivationCodes.clientId(code);
        if (id==0) return Result.INVALID;
        String mail = address(email);
        byte[] bytes = new byte[6];
        random.nextBytes(bytes);
        String pin = HexFormat.of().withUpperCase().formatHex(bytes);
        String hash = ActivationCodes.hash(proof(code, mail, pin));
        Result result = tx.execute(c -> {
            if (invitation(c,id,code)==null) return Result.INVALID;
            var last = emails.latest(c,id).orElse(null);
            LocalDateTime now = accounts.utcNow();
            if (last!=null && last.usedAt()==null) {
                if (last.expiresAt().isAfter(now.plusMinutes(9))) return Result.WAIT;
                emails.close(c,id,last.hash(),now);
            }
            emails.insert(c,id,hash,now.plusMinutes(10));
            return Result.SENT;
        });
        if (result!=Result.SENT) return result;
        // No database connection is held during SMTP delivery.
        try {
            sender.send(mail,pin);
            return Result.SENT;
        } catch (RuntimeException failed) {
            tx.execute(c -> { emails.close(c,id,hash,accounts.utcNow()); return null; });
            return Result.DELIVERY_FAILED;
        }
    }

    private JdbcClientDao.Token check(Connection c, long id, String proof) throws SQLException {
        var challenge = emails.latest(c,id).orElse(null);
        if (challenge==null || challenge.usedAt()!=null || challenge.attempts()>=5
                || !challenge.expiresAt().isAfter(accounts.utcNow())) return null;
        if (ActivationCodes.matches(proof,challenge.hash())) return challenge;
        clients.failedAttempt(c,challenge.id());
        return null;
    }

    public Result confirm(String code, String email, String pin, String password) throws SQLException {
        long id = ActivationCodes.clientId(code);
        if (id==0 || pin==null || !pin.matches("[A-Fa-f0-9]{12}")) return Result.INVALID;
        String mail = address(email);
        String proof = proof(code,mail,pin.toUpperCase(Locale.ROOT));
        var pending = tx.execute(c -> {
            if (invitation(c,id,code)==null || check(c,id,proof)==null) return null;
            return users.findById(c,id).orElseThrow();
        });
        if (pending==null) return Result.INVALID;
        var prepared = accounts.prepareAccount(UserRole.CLIENT,pending.firstName(),pending.lastName(),mail,password);
        return tx.execute(c -> {
            var invite = invitation(c,id,code);
            if (invite==null) return Result.INVALID;
            var challenge = emails.latest(c,id).orElse(null);
            var now = accounts.utcNow();
            if (challenge==null || challenge.usedAt()!=null || challenge.attempts()>=5
                    || !challenge.expiresAt().isAfter(now) || !ActivationCodes.matches(proof,challenge.hash()))
                return Result.INVALID;
            if (users.findByEmail(c,mail).isPresent()) return Result.UNAVAILABLE;
            clients.consume(c,invite.id(),now);
            emails.close(c,id,challenge.hash(),now);
            clients.activate(c,id,mail,prepared.passwordHash());
            emails.markVerified(c,id,now);
            return Result.ACTIVE;
        });
    }
}
