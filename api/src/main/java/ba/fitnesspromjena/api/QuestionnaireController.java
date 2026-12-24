package ba.fitnesspromjena.api;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.Questionnaire;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.service.AccessPolicy;
import ba.fitnesspromjena.core.service.AccountService;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ClientService;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.sql.SQLException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/questionnaire")
final class QuestionnaireController {
    private final ClientService clients;

    QuestionnaireController(TransactionManager tx, JdbcUserDao users, AccountService accounts) {
        clients = new ClientService(tx, users, accounts);
    }

    record Submission(Long version, Questionnaire.Answers answers) {}

    private AuthenticatedUser actor(Jwt jwt) {
        if (!"CLIENT".equals(jwt.getClaimAsString("role"))) throw new AccessPolicy.AccessDeniedException();
        return new AuthenticatedUser(Long.parseLong(jwt.getSubject()), UserRole.CLIENT);
    }

    @GetMapping
    Questionnaire.Status status(@AuthenticationPrincipal Jwt jwt) throws SQLException {
        return clients.questionnaireStatus(actor(jwt));
    }

    @PostMapping
    ResponseEntity<?> submit(@AuthenticationPrincipal Jwt jwt, @RequestBody Submission data) throws SQLException {
        if (data.version() == null || data.version() < 0 || data.answers() == null) return invalid();
        var saved = clients.submitQuestionnaire(actor(jwt), data.version(), data.answers());
        if (saved.isEmpty()) return ResponseEntity.status(409).body(Map.of("error","stale_version"));
        return ResponseEntity.status(201).body(saved.get());
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class})
    ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest().body(Map.of("error","invalid_questionnaire"));
    }

    @ExceptionHandler(AccessPolicy.AccessDeniedException.class)
    ResponseEntity<?> denied() {
        return ResponseEntity.status(401).body(Map.of("error","unauthorized"));
    }

    @ExceptionHandler(SQLException.class)
    ResponseEntity<?> unavailable() {
        return ResponseEntity.status(503).body(Map.of("error","service_unavailable"));
    }
}
