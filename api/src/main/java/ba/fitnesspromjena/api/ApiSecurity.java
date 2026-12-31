package ba.fitnesspromjena.api;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
class ApiSecurity {
    static final String ISSUER = "https://fitness-promjena.local";
    static final String AUDIENCE = "fitness-promjena-client";

    @Bean SecretKey jwtKey(Environment env) {
        byte[] raw = Base64.getDecoder().decode(env.getRequiredProperty("FP_JWT_SECRET"));
        if (raw.length != 32) throw new IllegalStateException("FP_JWT_SECRET requires 32 random bytes in Base64");
        return new SecretKeySpec(raw, "HmacSHA256");
    }

    @Bean JwtEncoder encoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean JwtDecoder decoder(SecretKey key, ClientSessions sessions) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        var timestamps = new JwtTimestampValidator(Duration.ZERO);
        var denied = OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        decoder.setJwtValidator(jwt -> {
            try {
                if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())
                        || timestamps.validate(jwt).hasErrors()
                        || !ISSUER.equals(jwt.getClaimAsString("iss"))
                        || jwt.getAudience() == null || !jwt.getAudience().contains(AUDIENCE)
                        || !"CLIENT".equals(jwt.getClaimAsString("role"))
                        || !sessions.active(Long.parseLong(jwt.getSubject()), Long.parseLong(jwt.getId()))) {
                    return denied;
                }
                return OAuth2TokenValidatorResult.success();
            } catch (SQLException | IllegalArgumentException ex) {
                return denied;
            }
        });
        return decoder;
    }

    private static void unauthorized(HttpServletResponse res) throws IOException {
        res.setStatus(401);
        res.setHeader("WWW-Authenticate", "Bearer");
        res.setContentType("application/json");
        res.getWriter().write("{\"error\":\"unauthorized\"}");
    }

    @Bean SecurityFilterChain security(HttpSecurity http, JwtDecoder decoder) throws Exception {
        // Credentials are explicitly supplied in JSON or the Authorization header. No auth cookies.
        return http.csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable()).logout(c -> c.disable())
                .authorizeHttpRequests(r -> r
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/refresh",
                                "/api/v1/auth/activation/request", "/api/v1/auth/activation/confirm",
                                "/api/v1/auth/password-reset/request", "/api/v1/auth/password-reset/confirm").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex) -> unauthorized(res)))
                .oauth2ResourceServer(o -> o.jwt(j -> j.decoder(decoder))
                        .authenticationEntryPoint((req,res,ex) -> unauthorized(res)))
                .build();
    }
}
