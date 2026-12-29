package ba.fitnesspromjena.api;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.service.AccountService;
import ba.fitnesspromjena.core.service.PasswordResetService;
import ba.fitnesspromjena.core.util.TransactionManager;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.crypto.SecretKey;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Component
final class ResetMail implements PasswordResetService.Sender {
    private final JavaMailSender smtp;
    ResetMail(JavaMailSender smtp) { this.smtp = smtp; }

    @Override public void send(String email, String pin) {
        var message = new SimpleMailMessage();
        message.setFrom("Fitness Promjena <lozinka@fitness-promjena.test>");
        message.setTo(email);
        message.setSubject("Fitness Promjena · Promjena lozinke");
        message.setText("""
                Tvoj jednokratni kod za promjenu lozinke je

                %s

                Kod vrijedi 10 minuta. Nemoj ga dijeliti s drugima.
                Ako nisi zatražio promjenu, zanemari ovu poruku.
                """.formatted(pin));
        smtp.send(message);
    }
}

@RestController
@RequestMapping("/api/v1/auth/password-reset")
class PasswordResetController {
    record Request(String email) {
        @Override public String toString() { return "PasswordResetRequest"; }
    }
    record Confirmation(String email, String pin, String password) {
        @Override public String toString() { return "PasswordResetConfirmation"; }
    }

    private final PasswordResetService service;
    private final ThreadPoolExecutor queue = new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(32));
    private final Map<String, Integer> counts = new HashMap<>();
    private long window;

    PasswordResetController(TransactionManager tx, JdbcUserDao users, AccountService accounts,
                            SecretKey key, PasswordResetService.Sender sender) {
        service = new PasswordResetService(tx, users, accounts, key, sender);
    }

    @PreDestroy void stop() { queue.shutdownNow(); }

    private synchronized boolean allowed(HttpServletRequest req, String route, int limit) {
        long minute = System.currentTimeMillis() / 60_000;
        if (window != minute) {
            counts.clear();
            window = minute;
        }
        String key = route + req.getRemoteAddr();
        if (counts.size() >= 4096 && !counts.containsKey(key)) return false;
        return counts.merge(key, 1, Integer::sum) <= limit;
    }

    @PostMapping("/request")
    ResponseEntity<?> request(@RequestBody Request body, HttpServletRequest req) {
        if (!allowed(req, "request", 12)) return limited();
        String email = body.email();
        if (email == null || email.length() > 255 || !email.contains("@")) return invalid();
        // Return the same result before looking up the address or contacting SMTP.
        try {
            queue.execute(() -> {
                try {
                    service.request(email);
                } catch (RuntimeException | SQLException e) {
                    System.getLogger(getClass().getName()).log(System.Logger.Level.WARNING,
                            "Password reset request could not be processed.");
                }
            });
        } catch (RejectedExecutionException busy) {
            return limited();
        }
        return ResponseEntity.accepted().body(Map.of("status", "accepted"));
    }

    @PostMapping("/confirm")
    ResponseEntity<?> confirm(@RequestBody Confirmation body, HttpServletRequest req) throws SQLException {
        if (!allowed(req, "confirm", 30)) return limited();
        if (!service.confirm(body.email(), body.pin(), body.password())) return invalid();
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<?> limited() {
        return ResponseEntity.status(429).header("Retry-After", "60").body(Map.of("error", "wait"));
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class})
    ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest().body(Map.of("error", "invalid_reset"));
    }

    @ExceptionHandler(SQLException.class)
    ResponseEntity<?> unavailable() {
        return ResponseEntity.status(503).body(Map.of("error", "reset_unavailable"));
    }
}
