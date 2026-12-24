package ba.fitnesspromjena.api;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.service.AccountService;
import ba.fitnesspromjena.core.service.ApiFixture;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ClientService;
import ba.fitnesspromjena.core.util.TransactionManager;
import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.ExerciseInput;
import ba.fitnesspromjena.core.model.WorkoutAssignment;
import ba.fitnesspromjena.core.model.WorkoutOverview;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.service.ExerciseService;
import ba.fitnesspromjena.core.service.NotificationService;
import ba.fitnesspromjena.core.service.WorkoutAssignmentService;
import ba.fitnesspromjena.core.service.WorkoutOverviewService;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.mysql.MySQLContainer;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class ClientAuthIT {
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.45")
            .withDatabaseName("fp30_test").withUsername("fitness_test").withPassword("test_password");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry props) {
        MYSQL.start();
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()).load().migrate();
        props.add("FP_DB_URL", MYSQL::getJdbcUrl);
        props.add("FP_DB_USERNAME", MYSQL::getUsername);
        props.add("FP_DB_PASSWORD", MYSQL::getPassword);
        props.add("FP_JWT_SECRET", () -> Base64.getEncoder().encodeToString(new byte[32]));
    }

    @AfterAll static void stop() { MYSQL.stop(); }

    private static final String P = "Test client password 2026!";
    private static final String AUTH = "/api/v1/auth/";
    private final ObjectMapper mapper = new ObjectMapper();
    @Autowired WebApplicationContext web;
    @Autowired AccountService accounts;
    @Autowired JdbcUserDao users;
    @Autowired TransactionManager tx;
    @Autowired JwtEncoder encoder;
    MockMvc mvc;
    ClientService clients;
    AuthenticatedUser trainer;
    String trainerEmail, email;
    long id;

    @BeforeEach void setup() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        trainerEmail = UUID.randomUUID() + "@example.com";
        trainer = ApiFixture.trainer(tx, accounts, trainerEmail, P);
        clients = new ClientService(tx, users, accounts);
        email = UUID.randomUUID() + "@example.com";
        id = create(email);
    }

    long create(String mail) throws Exception {
        var invite = clients.createClient(trainer, "Test", "Klijent");
        assertTrue(clients.activate(invite.code(), mail, P));
        return invite.clientId();
    }

    ResultActions send(String path, Object body) throws Exception {
        return mvc.perform(post(AUTH + path).contentType("application/json").content(mapper.writeValueAsBytes(body)));
    }

    ClientSessions.Tokens tokens(ResultActions result) throws Exception {
        return mapper.readValue(result.andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsByteArray(), ClientSessions.Tokens.class);
    }

    ClientSessions.Tokens login() throws Exception {
        return tokens(send("login", new AuthController.Login(email, P)));
    }

    ResultActions me(String token) throws Exception {
        return mvc.perform(get(AUTH + "me").header("Authorization", "Bearer " + token));
    }

    @Test void ownsOnlyPersonalProfile() throws Exception {
        String otherEmail = UUID.randomUUID() + "@example.com";
        long other = create(otherEmail);
        String jwt = login().accessToken();
        me(jwt).andExpect(status().isOk()).andExpect(jsonPath("$.id").value((int) id))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        String route = "/api/v1/clients/{id}/profile";
        String edit = "{\"firstName\":\"Novo\",\"lastName\":\"Ime\"}";
        mvc.perform(get(route, other).header("Authorization","Bearer " + jwt)).andExpect(status().isNotFound());
        mvc.perform(put(route, other).header("Authorization","Bearer " + jwt)
                .contentType("application/json").content(edit)).andExpect(status().isNotFound());
        mvc.perform(put(route, id).header("Authorization","Bearer " + jwt)
                .contentType("application/json").content(edit)).andExpect(status().isOk());
        me(jwt).andExpect(jsonPath("$.firstName").value("Novo"));
        var second = tokens(send("login", new AuthController.Login(otherEmail, P)));
        me(second.accessToken()).andExpect(jsonPath("$.firstName").value("Test"));
    }

    @Test void rejectsBadCredentialsRoleAndTokens() throws Exception {
        send("login", new AuthController.Login(email, "wrong")).andExpect(status().isUnauthorized());
        send("login", new AuthController.Login(trainerEmail, P)).andExpect(status().isUnauthorized());
        mvc.perform(get(AUTH + "me")).andExpect(status().isUnauthorized());
        me("garbage").andExpect(status().isUnauthorized());
        String jwt = login().accessToken();
        int pos = jwt.lastIndexOf('.') + 1;
        me(jwt.substring(0,pos) + (jwt.charAt(pos) == 'A' ? 'B' : 'A') + jwt.substring(pos+1))
                .andExpect(status().isUnauthorized());
        var claims = mapper.readTree(Base64.getUrlDecoder().decode(jwt.split("\\.")[1]));
        Instant now = Instant.now();
        var expired = JwtClaimsSet.builder().subject(Long.toString(id)).id(claims.get("jti").asString())
                .issuer(ApiSecurity.ISSUER).audience(List.of(ApiSecurity.AUDIENCE)).claim("role","CLIENT")
                .issuedAt(now.minusSeconds(120)).expiresAt(now.minusSeconds(1)).build();
        me(encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), expired))
                .getTokenValue()).andExpect(status().isUnauthorized());
    }

    @Test void rotationAndLogoutRevokeBothTokens() throws Exception {
        var first = login();
        var body = new AuthController.Refresh(first.refreshToken());
        var next = tokens(send("refresh", body));
        send("refresh", body).andExpect(status().isUnauthorized());
        me(first.accessToken()).andExpect(status().isUnauthorized());
        me(next.accessToken()).andExpect(status().isOk());
        mvc.perform(post(AUTH + "logout").header("Authorization","Bearer " + next.accessToken()))
                .andExpect(status().isNoContent());
        me(next.accessToken()).andExpect(status().isUnauthorized());
        send("refresh", new AuthController.Refresh(next.refreshToken())).andExpect(status().isUnauthorized());
    }

    @Test void concurrentRefreshHasOneWinner() throws Exception {
        var request = new AuthController.Refresh(login().refreshToken());
        var start = new java.util.concurrent.CyclicBarrier(2);
        java.util.concurrent.Callable<Integer> attempt = () -> {
            start.await(10, java.util.concurrent.TimeUnit.SECONDS);
            return send("refresh", request).andReturn().getResponse().getStatus();
        };
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var a = pool.submit(attempt);
            var b = pool.submit(attempt);
            assertEquals(List.of(200,401), java.util.stream.Stream.of(a.get(),b.get()).sorted().toList());
        }
    }

    @Test void trainerBlockInvalidatesExistingSessionEvenAfterUnblock() throws Exception {
        var pair = login();
        assertEquals(ClientService.AccessOutcome.BLOCKED, clients.block(trainer, id, null, "Test", true).outcome());
        me(pair.accessToken()).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/clients/{id}/profile",id)
                .header("Authorization","Bearer " + pair.accessToken()).contentType("application/json")
                .content(mapper.writeValueAsBytes(new ClientSessions.Names("Blocked","Edit"))))
                .andExpect(status().isUnauthorized());
        send("login", new AuthController.Login(email,P)).andExpect(status().isUnauthorized());
        send("refresh", new AuthController.Refresh(pair.refreshToken())).andExpect(status().isUnauthorized());
        long block = clients.access(trainer, id).orElseThrow().history().getFirst().id();
        assertEquals(ClientService.AccessOutcome.RELEASED, clients.unblock(trainer,id,block).outcome());
        me(pair.accessToken()).andExpect(status().isUnauthorized());
        me(login().accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Test"));
    }

    private static final String WORKOUTS = "/api/v1/workouts";

    private long assign(long client) throws Exception {
        var exercises = new ExerciseService(tx, users, accounts);
        long exercise = exercises.create(trainer, new ExerciseInput("Čučanj", "Kontrolisano", null));
        var item = new WorkoutTemplate.Item(exercise, 75, List.of(
                new WorkoutTemplate.Series(8, new BigDecimal("42.50")), new WorkoutTemplate.Series(12, null)));
        var plan = new WorkoutTemplate("Noge", "Zagrijavanje", List.of(item));
        var request = new WorkoutAssignment(client, Instant.parse("2026-12-24T10:00:00Z"), plan,
                Optional.empty(), Map.of(exercise, new Exercise(exercise, "Čučanj", "Kontrolisano", null, false)));
        var result = new WorkoutAssignmentService(tx, users, accounts).assign(trainer, request);
        assertEquals(WorkoutAssignmentService.Status.ASSIGNED, result.status());
        assertTrue(exercises.archive(trainer, exercise));
        return result.workoutId();
    }

    private ResultActions action(String token, long workout, String command) throws Exception {
        return mvc.perform(post(WORKOUTS + "/{id}/{command}", workout, command)
                .header("Authorization", "Bearer " + token));
    }

    private ResultActions details(String token, long workout) throws Exception {
        return mvc.perform(get(WORKOUTS + "/{id}", workout).header("Authorization", "Bearer " + token));
    }

    private WorkoutOverview.Details desktop(long workout) throws Exception {
        return new WorkoutOverviewService(tx, users, accounts).find(trainer, workout).orElseThrow();
    }

    @Test void listAndDetailsReadAssignedCopyOnly() throws Exception {
        String token = login().accessToken();
        mvc.perform(get(WORKOUTS).header("Authorization","Bearer " + token))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        long mine = assign(id);
        long other = create(UUID.randomUUID() + "@example.com");
        assign(other);
        mvc.perform(get(WORKOUTS).param("clientId", Long.toString(other)).header("Authorization","Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value((int) mine));
        details(token, mine).andExpect(status().isOk()).andExpect(jsonPath("$.workout.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.description").value("Zagrijavanje"))
                .andExpect(jsonPath("$.exercises[0].name").value("Čučanj"))
                .andExpect(jsonPath("$.exercises[0].restSeconds").value(75))
                .andExpect(jsonPath("$.exercises[0].sets[0].weightKg").value(42.5))
                .andExpect(jsonPath("$.exercises[0].sets[1].reps").value(12));
    }

    @Test void completionAndRetriesMatchDesktop() throws Exception {
        long workout = assign(id);
        String token = login().accessToken();
        for (String command : List.of("complete", "stop"))
            action(token, workout, command).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value("ASSIGNED"));
        assertNull(desktop(workout).startedAt());
        action(token, workout, "start").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        var started = desktop(workout);
        assertNotNull(started.startedAt());
        action(token, workout, "start").andExpect(jsonPath("$.outcome").value("ALREADY_APPLIED"));
        assertEquals(started, desktop(workout));
        action(token, workout, "complete").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        var done = desktop(workout);
        assertEquals(WorkoutStatus.COMPLETED, done.workout().status());
        assertNotNull(done.finishedAt());
        action(token, workout, "complete").andExpect(jsonPath("$.outcome").value("ALREADY_APPLIED"));
        action(token, workout, "stop").andExpect(status().isConflict());
        assertEquals(done, desktop(workout));
        var messages = new NotificationService(tx, users, accounts).list(trainer);
        assertEquals(1, messages.size());
        assertEquals(workout, messages.getFirst().workoutId().longValue());
    }

    @Test void stoppedWorkoutIsFinal() throws Exception {
        long workout = assign(id);
        String token = login().accessToken();
        action(token, workout, "start").andExpect(status().isOk());
        action(token, workout, "stop").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("STOPPED"));
        action(token, workout, "stop").andExpect(jsonPath("$.outcome").value("ALREADY_APPLIED"));
        action(token, workout, "start").andExpect(status().isConflict());
        action(token, workout, "complete").andExpect(status().isConflict());
        details(token, workout).andExpect(jsonPath("$.workout.status").value("STOPPED"));
        assertEquals(WorkoutStatus.STOPPED, desktop(workout).workout().status());
        var messages = new NotificationService(tx, users, accounts).list(trainer);
        assertEquals(1, messages.size());
        assertEquals("WORKOUT_STOPPED", messages.getFirst().type());
    }

    @Test void foreignAndMissingWorkoutsAreIndistinguishable() throws Exception {
        String token = login().accessToken();
        long foreign = assign(create(UUID.randomUUID() + "@example.com"));
        var before = desktop(foreign);
        for (long target : List.of(foreign, Long.MAX_VALUE)) {
            details(token, target).andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("not_found"));
            for (String cmd : List.of("start", "stop", "complete"))
                action(token, target, cmd).andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("not_found"));
        }
        assertEquals(before, desktop(foreign));
        assertTrue(new NotificationService(tx, users, accounts).list(trainer).isEmpty());
    }

    @Test void blockedClientCannotReadOrChangeWorkouts() throws Exception {
        String token = login().accessToken();
        long workout = assign(id);
        mvc.perform(get(WORKOUTS)).andExpect(status().isUnauthorized());
        assertEquals(ClientService.AccessOutcome.BLOCKED, clients.block(trainer, id, null, "Test", true).outcome());
        mvc.perform(get(WORKOUTS).header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        details(token, workout).andExpect(status().isUnauthorized());
        for (String cmd : List.of("start", "stop", "complete"))
            action(token, workout, cmd).andExpect(status().isUnauthorized());
        assertEquals(WorkoutStatus.ASSIGNED, desktop(workout).workout().status());
        assertTrue(new NotificationService(tx, users, accounts).list(trainer).isEmpty());
    }

    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods = false)
    static class MailConfig {
        @org.springframework.context.annotation.Bean
        @org.springframework.context.annotation.Primary
        Outbox outbox() { return new Outbox(); }
    }

    static class Outbox implements ba.fitnesspromjena.core.service.EmailActivationService.Sender {
        String pin, recipient;
        boolean fail;

        @Override public void send(String email, String pin) {
            if (fail) throw new IllegalStateException();
            this.pin = pin;
            recipient = email;
        }
    }

    @Autowired Outbox outbox;

    ResultActions requestCode(String code, String mail) throws Exception {
        return send("activation/request", new ActivationController.Request(code, mail));
    }

    ResultActions confirm(String code, String mail, String pin, String password) throws Exception {
        return send("activation/confirm", new ActivationController.Confirmation(code, mail, pin, password));
    }

    @Test void verifiesAddressBeforeLoginAndConsumesBothCodes() throws Exception {
        var invite = clients.createClient(trainer, "Ena", "Test");
        String code = invite.code(), mail = UUID.randomUUID() + "@example.com";
        requestCode(code, " " + mail + " ").andExpect(status().isAccepted())
                .andExpect(content().json("{\"status\":\"sent\"}")).andExpect(jsonPath("$.pin").doesNotExist());
        assertEquals(mail, outbox.recipient);
        String pin = outbox.pin;
        send("login", new AuthController.Login(mail, P)).andExpect(status().isUnauthorized());
        confirm(code, trainerEmail, pin, P).andExpect(status().isBadRequest());
        confirm(code, mail, pin, "short").andExpect(status().isBadRequest());
        confirm(code, mail, pin, P).andExpect(status().isNoContent());
        tx.execute(c -> {
            try (var q = c.prepareStatement("SELECT email_verified_at FROM users WHERE id=?")) {
                q.setLong(1, invite.clientId());
                try (var row = q.executeQuery()) {
                    assertTrue(row.next());
                    assertNotNull(row.getTimestamp(1));
                }
            }
            return null;
        });
        me(tokens(send("login", new AuthController.Login(mail, P))).accessToken()).andExpect(status().isOk());
        requestCode(code, mail).andExpect(status().isBadRequest());
        confirm(code, mail, pin, P).andExpect(status().isBadRequest());
    }

    @Test void rejectsReissuedAndUnrelatedInvitations() throws Exception {
        var first = clients.createClient(trainer, "Ena", "Test");
        var other = clients.createClient(trainer, "Ana", "Test");
        String mail = UUID.randomUUID() + "@example.com";
        requestCode("invalid", mail).andExpect(status().isBadRequest());
        requestCode(first.code(), mail).andExpect(status().isAccepted());
        String pin = outbox.pin;
        confirm(other.code(), mail, pin, P).andExpect(status().isBadRequest());
        var replacement = clients.reissue(trainer, first.clientId());
        confirm(first.code(), mail, pin, P).andExpect(status().isBadRequest());
        confirm(replacement.code(), mail, pin, P).andExpect(status().isBadRequest());
    }

    @Test void limitsAttemptsAndReplacesExpiredChallenges() throws Exception {
        var invite = clients.createClient(trainer, "Ena", "Test");
        String code = invite.code(), mail = UUID.randomUUID() + "@example.com";
        requestCode(code, mail).andExpect(status().isAccepted());
        requestCode(code, mail).andExpect(status().isTooManyRequests());
        String pin = outbox.pin;
        String wrong = (pin.startsWith("0") ? "1" : "0") + pin.substring(1);
        for (int i = 0; i < 5; i++) confirm(code, mail, wrong, P).andExpect(status().isBadRequest());
        confirm(code, mail, pin, P).andExpect(status().isBadRequest());
        tx.execute(c -> {
            try (var q = c.prepareStatement("UPDATE auth_tokens SET expires_at=? WHERE user_id=? AND type='EMAIL_VERIFY'")) {
                q.setObject(1, java.time.LocalDateTime.of(2020, 1, 1, 0, 0));
                q.setLong(2, invite.clientId());
                q.executeUpdate();
            }
            return null;
        });
        requestCode(code, mail).andExpect(status().isAccepted());
        confirm(code, mail, pin, P).andExpect(status().isBadRequest());
        confirm(code, mail, outbox.pin, P).andExpect(status().isNoContent());
    }

    @Test void mailFailureIsRetryableAndDuplicateEmailCannotBeClaimed() throws Exception {
        var invite = clients.createClient(trainer, "Ena", "Test");
        outbox.fail = true;
        try {
            requestCode(invite.code(), email).andExpect(status().isServiceUnavailable());
        } finally {
            outbox.fail = false;
        }
        requestCode(invite.code(), email).andExpect(status().isAccepted());
        confirm(invite.code(), email, outbox.pin, P).andExpect(status().isConflict());
        login();
    }
}
