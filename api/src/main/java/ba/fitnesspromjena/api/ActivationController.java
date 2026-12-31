package ba.fitnesspromjena.api;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.exception.DuplicateEmailException;
import ba.fitnesspromjena.core.service.AccountService;
import ba.fitnesspromjena.core.service.EmailActivationService;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.sql.SQLException;
import java.util.Map;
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
final class ActivationMail implements EmailActivationService.Sender {
    private final JavaMailSender sender;

    ActivationMail(JavaMailSender sender) { this.sender = sender; }

    @Override public void send(String email, String pin) {
        var message = new SimpleMailMessage();
        message.setFrom("Fitness Promjena <aktivacija@fitness-promjena.test>");
        message.setTo(email);
        message.setSubject("Fitness Promjena · Potvrda e-mail adrese");
        message.setText("""
                Tvoj kod za potvrdu e-mail adrese je

                %s

                Kod vrijedi 10 minuta, najduže do isteka poziva trenera.
                Unesi ga samo u aplikaciju Fitness Promjena.
                Ako nisi zatražio aktivaciju, zanemari ovu poruku.
                """.formatted(pin));
        sender.send(message);
    }
}

@RestController
@RequestMapping("/api/v1/auth/activation")
final class ActivationController {
    record Request(String code, String email) {
        @Override public String toString() { return "Request[redacted]"; }
    }
    record Confirmation(String code, String email, String pin, String password) {
        @Override public String toString() { return "Confirmation[redacted]"; }
    }

    private final EmailActivationService activation;

    ActivationController(TransactionManager tx, JdbcUserDao users, AccountService accounts,
                         EmailActivationService.Sender sender) {
        activation = new EmailActivationService(tx,users,accounts,sender);
    }

    private final Map<String, Integer> attempts = new java.util.HashMap<>();
    private long window;

    private synchronized boolean limited(jakarta.servlet.http.HttpServletRequest request) {
        long minute = System.currentTimeMillis() / 60_000;
        if (window != minute) {
            window = minute;
            attempts.clear();
        }
        String ip = request.getRemoteAddr();
        if (attempts.size() >= 4096 && !attempts.containsKey(ip)) return true;
        return attempts.merge(ip, 1, Integer::sum) > 30;
    }

    @PostMapping("/request")
    ResponseEntity<?> request(@RequestBody Request input, jakarta.servlet.http.HttpServletRequest req) throws SQLException {
        if (limited(req)) return ResponseEntity.status(429).header("Retry-After", "60").body(Map.of("error","limit"));
        return response(activation.request(input.code(),input.email()));
    }

    @PostMapping("/confirm")
    ResponseEntity<?> confirm(@RequestBody Confirmation input, jakarta.servlet.http.HttpServletRequest req) throws SQLException {
        if (limited(req)) return ResponseEntity.status(429).header("Retry-After", "60").body(Map.of("error","limit"));
        return response(activation.confirm(input.code(),input.email(),input.pin(),input.password()));
    }

    private ResponseEntity<?> response(EmailActivationService.Result result) {
        return switch (result) {
            case SENT -> ResponseEntity.accepted().body(Map.of("status","sent"));
            case ACTIVE -> ResponseEntity.noContent().build();
            case WAIT -> ResponseEntity.status(429).header("Retry-After","60").body(Map.of("error","wait"));
            case INVALID -> invalid();
            case UNAVAILABLE -> unavailable();
            case DELIVERY_FAILED -> failure();
        };
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class})
    ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest().body(Map.of("error","invalid_activation"));
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ResponseEntity<?> unavailable() {
        return ResponseEntity.status(409).body(Map.of("error","email_unavailable"));
    }

    @ExceptionHandler(SQLException.class)
    ResponseEntity<?> failure() {
        return ResponseEntity.status(503).body(Map.of("error","activation_unavailable"));
    }
}
