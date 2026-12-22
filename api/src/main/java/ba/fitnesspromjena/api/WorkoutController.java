package ba.fitnesspromjena.api;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.WorkoutAction;
import ba.fitnesspromjena.core.model.WorkoutOverview;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import ba.fitnesspromjena.core.service.AccessPolicy;
import ba.fitnesspromjena.core.service.AccountService;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.WorkoutOverviewService;
import ba.fitnesspromjena.core.service.WorkoutStatusService;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestController
@RequestMapping("/api/v1/workouts")
final class WorkoutController {
    private final WorkoutOverviewService overview;
    private final WorkoutStatusService statuses;

    WorkoutController(TransactionManager tx, JdbcUserDao users, AccountService accounts) {
        overview = new WorkoutOverviewService(tx, users, accounts);
        statuses = new WorkoutStatusService(tx, users, accounts);
    }

    record Summary(long id, String name, Instant scheduledAt, WorkoutStatus status) {
        static Summary from(WorkoutOverview w) {
            return new Summary(w.id(), w.name(), w.scheduledAt(), w.status());
        }
    }
    record Details(Summary workout, String description, Instant startedAt, Instant finishedAt,
                   List<WorkoutOverview.Movement> exercises) {}
    record Change(long id, WorkoutStatus status, WorkoutStatusService.Outcome outcome) {}

    private AuthenticatedUser actor(Jwt jwt) {
        if (!"CLIENT".equals(jwt.getClaimAsString("role"))) throw new AccessPolicy.AccessDeniedException();
        return new AuthenticatedUser(Long.parseLong(jwt.getSubject()), UserRole.CLIENT);
    }

    @GetMapping
    List<Summary> list(@AuthenticationPrincipal Jwt jwt) throws SQLException {
        return overview.listForClient(actor(jwt)).stream().map(Summary::from).toList();
    }

    @GetMapping("/{id}")
    ResponseEntity<?> details(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") long id) throws SQLException {
        var found = overview.findForClient(actor(jwt), id);
        if (found.isEmpty()) return missing();
        var row = found.orElseThrow();
        return ResponseEntity.ok(new Details(Summary.from(row.workout()), row.notes(),
                row.startedAt(), row.finishedAt(), row.exercises()));
    }

    @PostMapping("/{id}/start")
    ResponseEntity<?> start(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") long id) throws SQLException {
        return change(jwt, id, WorkoutAction.START);
    }

    @PostMapping("/{id}/complete")
    ResponseEntity<?> complete(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") long id) throws SQLException {
        return change(jwt, id, WorkoutAction.COMPLETE);
    }

    @PostMapping("/{id}/stop")
    ResponseEntity<?> stop(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") long id) throws SQLException {
        return change(jwt, id, WorkoutAction.STOP);
    }

    private ResponseEntity<?> change(Jwt jwt, long id, WorkoutAction action) throws SQLException {
        var result = statuses.change(actor(jwt), id, action);
        return switch (result.outcome()) {
            case NOT_FOUND -> missing();
            case INVALID_TRANSITION -> ResponseEntity.status(409).body(Map.of(
                    "error", "invalid_transition", "status", result.status().orElseThrow()));
            case APPLIED, ALREADY_APPLIED -> ResponseEntity.ok(new Change(id, result.status().orElseThrow(), result.outcome()));
        };
    }

    private ResponseEntity<?> missing() {
        return ResponseEntity.status(404).body(Map.of("error", "not_found"));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<?> invalidId() {
        return ResponseEntity.badRequest().body(Map.of("error", "invalid_id"));
    }

    @ExceptionHandler(AccessPolicy.AccessDeniedException.class)
    ResponseEntity<?> denied() {
        return ResponseEntity.status(401).body(Map.of("error", "unauthorized"));
    }

    @ExceptionHandler(SQLException.class)
    ResponseEntity<?> unavailable() {
        return ResponseEntity.status(503).body(Map.of("error", "service_unavailable"));
    }
}
