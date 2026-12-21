package ba.fitnesspromjena.api;

import java.sql.SQLException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
final class AuthController {
    record Login(String email, String password) {
        @Override public String toString() { return "Login[redacted]"; }
    }
    record Refresh(String refreshToken) {
        @Override public String toString() { return "Refresh[redacted]"; }
    }
    private final ClientSessions sessions;
    AuthController(ClientSessions sessions) { this.sessions = sessions; }

    @PostMapping("/auth/login")
    ClientSessions.Tokens login(@RequestBody Login input) throws SQLException {
        return sessions.login(input.email(), input.password());
    }

    @PostMapping("/auth/refresh")
    ClientSessions.Tokens refresh(@RequestBody Refresh input) throws SQLException {
        return sessions.refresh(input.refreshToken());
    }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal Jwt jwt) throws SQLException {
        sessions.logout(Long.parseLong(jwt.getSubject()), Long.parseLong(jwt.getId()));
    }

    @GetMapping({"/auth/me", "/clients/{id}/profile"})
    ClientSessions.Profile get(@AuthenticationPrincipal Jwt jwt,
                               @PathVariable(value = "id", required = false) Long id) throws SQLException {
        return sessions.profile(owner(jwt, id), Long.parseLong(jwt.getId()), null);
    }

    @PutMapping("/clients/{id}/profile")
    ClientSessions.Profile update(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") long id,
                                  @RequestBody ClientSessions.Names input) throws SQLException {
        return sessions.profile(owner(jwt, id), Long.parseLong(jwt.getId()), input);
    }

    private long owner(Jwt jwt, Long requested) {
        long actor = Long.parseLong(jwt.getSubject());
        if (requested != null && requested != actor) throw new NotFound();
        return actor;
    }

    private static final class NotFound extends RuntimeException {}

    @ExceptionHandler(NotFound.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    Map<String,String> missing() { return Map.of("error", "not_found"); }

    @ExceptionHandler(ClientSessions.Denied.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    Map<String,String> denied() { return Map.of("error", "unauthorized"); }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String,String> invalid() { return Map.of("error", "invalid_request"); }

    @ExceptionHandler(SQLException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    Map<String,String> unavailable() { return Map.of("error", "service_unavailable"); }
}
