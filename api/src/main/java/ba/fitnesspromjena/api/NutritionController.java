package ba.fitnesspromjena.api;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.service.AccessPolicy;
import ba.fitnesspromjena.core.service.AccountService;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.NutritionService;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/nutrition-plans")
final class NutritionController {
    private final NutritionService service;

    NutritionController(TransactionManager tx, JdbcUserDao users, AccountService accounts, Environment env) {
        String dir = env.getProperty("FP_NUTRITION_DIR");
        service = new NutritionService(tx,users,accounts,
                dir==null || dir.isBlank() ? NutritionService.directory() : Path.of(dir));
    }

    private AuthenticatedUser actor(Jwt jwt) {
        if (!"CLIENT".equals(jwt.getClaimAsString("role"))) throw new AccessPolicy.AccessDeniedException();
        return new AuthenticatedUser(Long.parseLong(jwt.getSubject()), UserRole.CLIENT);
    }

    @GetMapping("/current")
    ResponseEntity<?> current(@AuthenticationPrincipal Jwt jwt) throws SQLException {
        var plan = service.current(actor(jwt));
        if (plan.isEmpty()) return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(plan.get());
    }

    @GetMapping("/{id}/pdf")
    ResponseEntity<?> pdf(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") long id) throws SQLException {
        var bytes = service.download(actor(jwt),id);
        if (bytes.isEmpty()) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                .header("Content-Disposition","attachment; filename=\"plan-ishrane.pdf\"")
                .header("X-Content-Type-Options","nosniff").body(bytes.get());
    }

    @ExceptionHandler(AccessPolicy.AccessDeniedException.class)
    ResponseEntity<?> denied() { return ResponseEntity.status(401).body(Map.of("error","unauthorized")); }

    @ExceptionHandler({SQLException.class,UncheckedIOException.class,IllegalStateException.class})
    ResponseEntity<?> unavailable() { return ResponseEntity.status(503).body(Map.of("error","plan_unavailable")); }
}
