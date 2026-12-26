package ba.fitnesspromjena.api;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.Measurements;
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
@RequestMapping("/api/v1/measurements")
final class MeasurementsController {
    private final ClientService clients;

    MeasurementsController(TransactionManager tx, JdbcUserDao users, AccountService accounts) {
        clients = new ClientService(tx, users, accounts);
    }

    private AuthenticatedUser actor(Jwt jwt) {
        if (!"CLIENT".equals(jwt.getClaimAsString("role"))) throw new AccessPolicy.AccessDeniedException();
        return new AuthenticatedUser(Long.parseLong(jwt.getSubject()), UserRole.CLIENT);
    }

    @GetMapping
    Measurements.Report list(@AuthenticationPrincipal Jwt jwt) throws SQLException {
        var client = actor(jwt);
        return clients.measurements(client, client.id());
    }

    @PostMapping
    ResponseEntity<?> save(@AuthenticationPrincipal Jwt jwt, @RequestBody Measurements.Input input)
            throws SQLException {
        var client = actor(jwt);
        return ResponseEntity.status(201).body(clients.recordMeasurement(client, client.id(), input));
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class})
    ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest().body(Map.of("error","invalid_measurement"));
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
