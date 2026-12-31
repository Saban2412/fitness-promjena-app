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
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import ba.fitnesspromjena.core.service.WorkoutMailService;
import ba.fitnesspromjena.core.service.WorkoutMailService.Kind;
import ba.fitnesspromjena.core.service.WorkoutStatusService;
import ba.fitnesspromjena.core.model.WorkoutAction;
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

@SpringBootTest(properties = "fp.workout-mail.enabled=false")
class ClientAuthIT {
    @org.junit.jupiter.api.io.TempDir static java.nio.file.Path plansDir;
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.45")
            .withDatabaseName("fp30_test").withUsername("fitness_test").withPassword("test_password");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry props) {
        props.add("FP_NUTRITION_DIR", () -> plansDir.toString());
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
        var invite = clients.createClient(trainer, "Test", "Klijent", mail);
        var box = new Outbox();
        var activation = new ba.fitnesspromjena.core.service.EmailActivationService(tx, users, accounts, box);
        assertEquals(ba.fitnesspromjena.core.service.EmailActivationService.Result.SENT, activation.request(invite.code(), mail));
        assertEquals(ba.fitnesspromjena.core.service.EmailActivationService.Result.ACTIVE,
                activation.confirm(invite.code(), mail, box.pin, P));
        return invite.clientId();
    }

    ResultActions send(String path, Object body) throws Exception {
        return mvc.perform(post(AUTH + path)
                .with(request -> { request.setRemoteAddr("192.0.2." + (1 + id % 254)); return request; })
                .contentType("application/json").content(mapper.writeValueAsBytes(body)));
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

    private boolean reminded(long workout) throws Exception {
        return tx.execute(c -> {
            try (var q = c.prepareStatement("SELECT reminder_sent_at FROM workouts WHERE id=?")) {
                q.setLong(1, workout);
                try (var rows = q.executeQuery()) {
                    assertTrue(rows.next());
                    return rows.getTimestamp(1) != null;
                }
            }
        });
    }

    private WorkoutMailService worker(Instant now, WorkoutMailService.Sender sender) {
        return new WorkoutMailService(tx, Clock.fixed(now, ZoneOffset.UTC), 60, sender);
    }

    @Test void reminderRetriesAfterFailureAndNeverRepeatsAfterSuccess() throws Exception {
        var slot = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
        long workout = assign(id, slot);
        var sent = new java.util.ArrayList<Kind>();
        WorkoutMailService.Sender capture = mail -> {
            if (mail.workout() != workout) return;
            assertEquals(email, mail.recipient());
            sent.add(mail.kind());
        };
        var early = worker(slot.minusSeconds(3660), capture);
        early.process();
        early.process();
        assertEquals(List.of(Kind.ASSIGNED), sent);
        assertFalse(reminded(workout));
        var due = slot.minusSeconds(3600);
        var offline = worker(due, mail -> {
            if (mail.workout() == workout) throw new IllegalStateException("SMTP offline");
        });
        assertTrue(offline.process().failed() >= 1);
        assertFalse(reminded(workout));
        worker(due, capture).process();
        assertTrue(reminded(workout));
        worker(due.plusSeconds(30), capture).process();
        assertEquals(List.of(Kind.ASSIGNED, Kind.REMINDER), sent);
    }

    @Test void concurrentDeliveryCombinesAssignmentAndReminderOnce() throws Exception {
        var slot = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
        long workout = assign(id, slot);
        var sent = new java.util.concurrent.ConcurrentLinkedQueue<Kind>();
        var service = worker(slot.minusSeconds(1200), mail -> {
            if (mail.workout() == workout) sent.add(mail.kind());
        });
        var start = new java.util.concurrent.CyclicBarrier(2);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> task = () -> {
                start.await(10, java.util.concurrent.TimeUnit.SECONDS);
                return service.process().failed();
            };
            var one = pool.submit(task);
            var two = pool.submit(task);
            assertEquals(0, one.get() + two.get());
        }
        assertEquals(List.of(Kind.ASSIGNED_SOON), List.copyOf(sent));
        assertTrue(reminded(workout));
    }

    @Test void cancellationSupersedesUnsentAssignmentAndBlockedClientGetsNoMail() throws Exception {
        var slot = Instant.now().plus(4, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
        long workout = assign(id, slot);
        new WorkoutStatusService(tx, users, accounts).change(trainer, workout, WorkoutAction.CANCEL);
        var sent = new java.util.ArrayList<Kind>();
        WorkoutMailService.Sender capture = mail -> {
            if (mail.recipient().equals(email)) sent.add(mail.kind());
        };
        var service = worker(slot.minusSeconds(300), capture);
        service.process();
        service.process();
        assertEquals(List.of(Kind.CANCELLED), sent);
        assertFalse(reminded(workout));
        long other = assign(id, slot.plusSeconds(60));
        worker(slot.plusSeconds(60), capture).process();
        assertEquals(ClientService.AccessOutcome.BLOCKED, clients.block(trainer,id,null,"Test",true).outcome());
        service.process();
        assertEquals(List.of(Kind.CANCELLED), sent);
        assertFalse(reminded(other));
    }

    @Test void reminderUsesSarajevoSummerTime() {
        var mail = new WorkoutMailService.Mail(1, email, java.time.LocalDateTime.of(2026,7,1,10,0), Kind.REMINDER);
        var message = ReminderScheduler.message(mail);
        assertArrayEquals(new String[]{email}, message.getTo());
        assertTrue(message.getText().contains("12:00"));
    }

    private long assign(long client) throws Exception {
        return assign(client, Instant.parse("2026-12-24T10:00:00Z"));
    }

    private long assign(long client, Instant scheduled) throws Exception {
        var exercises = new ExerciseService(tx, users, accounts);
        long exercise = exercises.create(trainer, new ExerciseInput("Čučanj", "Kontrolisano", null));
        var item = new WorkoutTemplate.Item(exercise, 75, List.of(
                new WorkoutTemplate.Series(8, new BigDecimal("42.50")), new WorkoutTemplate.Series(12, null)));
        var plan = new WorkoutTemplate("Noge", "Zagrijavanje", List.of(item));
        var request = new WorkoutAssignment(client, scheduled, plan,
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

        @org.springframework.context.annotation.Bean
        @org.springframework.context.annotation.Primary
        ResetInbox resetInbox() { return new ResetInbox(); }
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
        String mail = UUID.randomUUID() + "@example.com";
        var invite = clients.createClient(trainer, "Ena", "Test", mail);
        String code = invite.code();
        assertTrue(code.matches("[0-9]{6}"));
        requestCode(code, " " + mail + " ").andExpect(status().isAccepted())
                .andExpect(content().json("{\"status\":\"sent\"}")).andExpect(jsonPath("$.pin").doesNotExist());
        assertEquals(mail, outbox.recipient);
        assertTrue(outbox.pin.matches("[0-9]{6}"));
        assertNotEquals(code, outbox.pin);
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
        String mail = UUID.randomUUID() + "@example.com";
        var first = clients.createClient(trainer, "Ena", "Test", mail);
        String other = UUID.randomUUID() + "@example.com";
        requestCode(first.code(), other).andExpect(status().isBadRequest());
        requestCode("invalid", mail).andExpect(status().isBadRequest());
        requestCode(first.code(), mail).andExpect(status().isAccepted());
        String pin = outbox.pin;
        confirm(first.code(), other, pin, P).andExpect(status().isBadRequest());
        var replacement = clients.reissue(trainer, first.clientId(), mail);
        assertNotEquals(first.code(), replacement.code());
        confirm(first.code(), mail, pin, P).andExpect(status().isBadRequest());
        confirm(replacement.code(), mail, pin, P).andExpect(status().isBadRequest());
    }

    @Test void limitsAttemptsAndReplacesExpiredChallenges() throws Exception {
        String mail = UUID.randomUUID() + "@example.com";
        var invite = clients.createClient(trainer, "Ena", "Test", mail);
        String code = invite.code();
        assertTrue(code.matches("[0-9]{6}"));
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
        assertThrows(ba.fitnesspromjena.core.exception.DuplicateEmailException.class,
                () -> clients.createClient(trainer, "Ena", "Test", email));
        String mail = UUID.randomUUID() + "@example.com";
        var invite = clients.createClient(trainer, "Ena", "Test", mail);
        outbox.fail = true;
        try {
            requestCode(invite.code(), mail).andExpect(status().isServiceUnavailable());
        } finally {
            outbox.fail = false;
        }
        requestCode(invite.code(), mail).andExpect(status().isAccepted());
        confirm(invite.code(), mail, outbox.pin, P).andExpect(status().isNoContent());
        login();
    }

    @Test void trainerCanCorrectAddressAndReplaceLockedInvitation() throws Exception {
        String mail = UUID.randomUUID() + "@example.com";
        var invite = clients.createClient(trainer, "Ena", "Test", mail);
        String bad = invite.code().equals("000000") ? "000001" : "000000";
        for (int i=0; i<5; i++) requestCode(bad, mail).andExpect(status().isBadRequest());
        requestCode(invite.code(), mail).andExpect(status().isBadRequest());
        String corrected = UUID.randomUUID() + "@example.com";
        var fresh = clients.reissue(trainer, invite.clientId(), corrected);
        requestCode(fresh.code(), mail).andExpect(status().isBadRequest());
        requestCode(fresh.code(), corrected).andExpect(status().isAccepted());
        assertEquals(corrected, outbox.recipient);
        confirm(fresh.code(), corrected, outbox.pin, P).andExpect(status().isNoContent());
        assertThrows(ba.fitnesspromjena.core.service.AccessPolicy.AccessDeniedException.class,
                () -> clients.reissue(trainer, invite.clientId(), mail));
    }

    private static final String FORM = "/api/v1/questionnaire";

    private java.util.HashMap<String,Object> answers() {
        var data = new java.util.HashMap<String,Object>();
        data.put("birthDate","2001-05-10");
        data.put("heightCm",181);
        data.put("weightKg",79.55);
        data.put("goal","STRENGTH");
        data.put("experience","BEGINNER");
        data.put("daysPerWeek",2);
        data.put("days",List.of("MON","FRI"));
        data.put("minutes",45);
        data.put("location","HOME");
        data.put("equipment",List.of("DUMBBELLS","BENCH"));
        for (String name : List.of("heart","chest","dizziness","joints","medication","other")) data.put(name,false);
        data.put("joints",true);
        data.put("limitations","Test 35");
        data.put("consent",true);
        return data;
    }

    private ResultActions submitForm(String token, long version, Map<String,Object> answers) throws Exception {
        return mvc.perform(post(FORM).header("Authorization","Bearer " + token).contentType("application/json")
                .content(mapper.writeValueAsBytes(Map.of("version",version,"answers",answers))));
    }

    @Test void questionnaireReviewPersistsAndIsBoundToOneSubmission() throws Exception {
        var token = login().accessToken();
        submitForm(token,0,answers()).andExpect(status().isCreated()).andExpect(jsonPath("$.answers").doesNotExist());
        var entry = clients.questionnaire(trainer,id).orElseThrow();
        var version = entry.status().version();
        assertTrue(entry.answers().warning());
        assertEquals(List.of("DUMBBELLS","BENCH"),entry.answers().equipment());
        assertEquals("Test 35",entry.answers().limitations());
        assertEquals(new BigDecimal("79.55"),entry.answers().weightKg());
        assertNotNull(clients.profile(trainer,id).orElseThrow().questionnaireCompletedAt());
        submitForm(token,0,answers()).andExpect(status().isConflict());
        assertTrue(clients.reviewQuestionnaire(trainer,id,version));
        assertFalse(clients.reviewQuestionnaire(trainer,id,version));
        assertNotNull(new ClientService(tx,users,accounts).questionnaire(trainer,id).orElseThrow().status().reviewedAt());
        mvc.perform(get(FORM).header("Authorization","Bearer "+token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewedAt").isNotEmpty()).andExpect(jsonPath("$.answers").doesNotExist());
        var next = answers();
        next.remove("weightKg");
        next.put("joints",false);
        submitForm(token,version,next).andExpect(status().isCreated());
        assertFalse(clients.reviewQuestionnaire(trainer,id,version));
        var latest = clients.questionnaire(trainer,id).orElseThrow();
        assertNull(latest.status().reviewedAt());
        assertFalse(latest.answers().warning());
        assertNull(latest.answers().weightKg());
        tx.execute(c -> {
            try (var q = c.prepareStatement("SELECT COUNT(*) FROM client_questionnaires WHERE client_id=?")) {
                q.setLong(1,id);
                try (var r = q.executeQuery()) { assertTrue(r.next()); assertEquals(2,r.getInt(1)); }
            }
            return null;
        });
    }

    @Test void questionnaireRejectsIncompleteAnswersAndMissingConsent() throws Exception {
        var token = login().accessToken();
        var data = answers();
        data.remove("heart");
        submitForm(token,0,data).andExpect(status().isBadRequest());
        for (var change : Map.<String,Object>of("consent",false,"minutes",25,"weightKg",401,
                "goal","OTHER","birthDate","2099-01-01","heightCm",99,"equipment",List.of("UNKNOWN")).entrySet()) {
            data = answers();
            data.put(change.getKey(),change.getValue());
            submitForm(token,0,data).andExpect(status().isBadRequest());
        }
        assertTrue(clients.questionnaire(trainer,id).isEmpty());
        assertNull(clients.profile(trainer,id).orElseThrow().questionnaireCompletedAt());
    }

    @Test void questionnaireIsPrivateAndBlockedClientsLoseAccess() throws Exception {
        mvc.perform(get(FORM)).andExpect(status().isUnauthorized());
        var token = login().accessToken();
        submitForm(token,0,answers()).andExpect(status().isCreated());
        long version = clients.questionnaire(trainer,id).orElseThrow().status().version();
        var stranger = ApiFixture.trainer(tx,accounts,UUID.randomUUID()+"@example.com",P);
        assertTrue(clients.questionnaire(stranger,id).isEmpty());
        assertFalse(clients.reviewQuestionnaire(stranger,id,version));
        String second = UUID.randomUUID()+"@example.com";
        create(second);
        var other = tokens(send("login",new AuthController.Login(second,P))).accessToken();
        mvc.perform(get(FORM).param("clientId",String.valueOf(id)).header("Authorization","Bearer "+other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
        submitForm(other,version,answers()).andExpect(status().isConflict());
        assertEquals(ClientService.AccessOutcome.BLOCKED,clients.block(trainer,id,null,"Test",true).outcome());
        mvc.perform(get(FORM).header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
        submitForm(token,version,answers()).andExpect(status().isUnauthorized());
        assertEquals(version,clients.questionnaire(trainer,id).orElseThrow().status().version());
    }

    private static final String MEASURES = "/api/v1/measurements";

    private ResultActions saveMeasures(String jwt, Object values) throws Exception {
        return mvc.perform(post(MEASURES).header("Authorization","Bearer " + jwt)
                .contentType("application/json").content(mapper.writeValueAsBytes(values)));
    }

    @Test void bothActorsShareDatedMeasurementsAndPartialEntries() throws Exception {
        String jwt = login().accessToken();
        saveMeasures(jwt,Map.of("date","2024-01-08","weightKg",78.25,"waistCm",84.3))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.history[0].source").value("CLIENT"));
        var input = new ba.fitnesspromjena.core.model.Measurements.Input(java.time.LocalDate.of(2024,1,1),
                new BigDecimal("80.50"),null,new BigDecimal("85.5"),null,null,null);
        var report = clients.recordMeasurement(trainer,id,input);
        assertEquals("TRAINER", report.history().get(1).source());
        assertEquals(new BigDecimal("-2.25"),report.metrics().getFirst().change());
        saveMeasures(jwt,Map.of("date","2024-01-08","waistCm",84.5))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.metrics[2].change").value(-1.0))
                .andExpect(jsonPath("$.metrics[0].change").value(-2.25));
        saveMeasures(jwt,Map.of("date","2024-01-10","armCm",35.1,"chestCm",97,"hipsCm",88,"thighCm",55))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.history.length()").value(4))
                .andExpect(jsonPath("$.metrics[0].points.length()").value(2))
                .andExpect(jsonPath("$.metrics[0].unit").value("kg"))
                .andExpect(jsonPath("$.metrics[4].unit").value("cm"))
                .andExpect(jsonPath("$.metrics[5].points[0].value").value(55));
        assertNull(clients.measurements(trainer,id).metrics().get(4).change());
    }

    @Test void questionnaireWeightAndValidation() throws Exception {
        String jwt = login().accessToken();
        submitForm(jwt,0,answers()).andExpect(status().isCreated());
        for (var invalid : List.of(Map.of("date","2024-01-01"),Map.of("date","2099-12-30","armCm",45),
                Map.of("date","2024-01-01","weightKg",19),Map.of("date","2024-01-01","weightKg",80.001),
                Map.of("date","2024-01-01","armCm",0),Map.of("date","2024-01-01","thighCm",30.05))) {
            saveMeasures(jwt,invalid).andExpect(status().isBadRequest());
        }
        mvc.perform(get(MEASURES).header("Authorization","Bearer "+jwt)).andExpect(status().isOk())
                .andExpect(jsonPath("$.history.length()").value(1))
                .andExpect(jsonPath("$.history[0].source").value("QUESTIONNAIRE"))
                .andExpect(jsonPath("$.metrics[0].points[0].value").value(79.55));
    }

    @Test void measurementsRespectOwnershipAndBlock() throws Exception {
        mvc.perform(get(MEASURES)).andExpect(status().isUnauthorized());
        String jwt = login().accessToken();
        var values = Map.of("date","2024-01-01","weightKg",85);
        saveMeasures(jwt,values).andExpect(status().isCreated());
        String mail = UUID.randomUUID()+"@example.com";
        long second = create(mail);
        var other = tokens(send("login",new AuthController.Login(mail,P))).accessToken();
        mvc.perform(get(MEASURES).param("clientId",String.valueOf(id)).header("Authorization","Bearer "+other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.history.length()").value(0));
        var stranger = ApiFixture.trainer(tx,accounts,UUID.randomUUID()+"@example.com",P);
        var entry = clients.measurements(trainer,id).history().getFirst().data();
        assertThrows(SecurityException.class, () -> clients.recordMeasurement(stranger,id,entry));
        assertThrows(SecurityException.class, () -> clients.measurements(stranger,id));
        var b = new AuthenticatedUser(second, ba.fitnesspromjena.core.model.UserRole.CLIENT);
        assertThrows(SecurityException.class, () -> clients.recordMeasurement(b,id,entry));
        assertThrows(SecurityException.class, () -> clients.measurements(b,id));
        assertEquals(ClientService.AccessOutcome.BLOCKED,clients.block(trainer,id,null,"Test",true).outcome());
        mvc.perform(get(MEASURES).header("Authorization","Bearer "+jwt)).andExpect(status().isUnauthorized());
        saveMeasures(jwt,values).andExpect(status().isUnauthorized());
    }

    @Test void reportChecksOwnershipAndLocalDateBoundaries() throws Exception {
        long workout = assign(id);
        long second = create(UUID.randomUUID()+"@example.com");
        assign(second);
        var date = java.time.LocalDate.of(2024,3,31);
        var stranger = ApiFixture.trainer(tx,accounts,UUID.randomUUID()+"@example.com",P);
        assertTrue(clients.progressReport(stranger,id,date,date).isEmpty());
        var client = new AuthenticatedUser(id,ba.fitnesspromjena.core.model.UserRole.CLIENT);
        assertThrows(SecurityException.class, () -> clients.progressReport(client,id,date,date));
        assertThrows(IllegalArgumentException.class, () -> clients.progressReport(trainer,id,date,date.minusDays(1)));
        assertTrue(clients.progressReport(trainer,id,date,date).orElseThrow().empty());
        for (String time : List.of("2024-03-30T22:59:59","2024-03-30T23:00:00",
                "2024-03-31T21:59:59","2024-03-31T22:00:00")) {
            tx.execute(c -> {
                try (var q = c.prepareStatement("UPDATE workouts SET scheduled_at=? WHERE id=?")) {
                    q.setObject(1,java.time.LocalDateTime.parse(time));
                    q.setLong(2,workout);
                    q.executeUpdate();
                }
                return null;
            });
            int count = time.contains("T23:") || time.contains("T21:") ? 1 : 0;
            assertEquals(count,clients.progressReport(trainer,id,date,date).orElseThrow().workouts().size());
        }
        for(int n=-1;n<=1;n++){
            clients.recordMeasurement(trainer,id,new ba.fitnesspromjena.core.model.Measurements.Input(
                    date.plusDays(n),BigDecimal.valueOf(80+n),null,null,null,null,null));
        }
        var report = clients.progressReport(trainer,id,date,date).orElseThrow();
        assertEquals(1,report.measurements().history().size());
        assertEquals(80,report.measurements().history().getFirst().data().weightKg().intValueExact());
        assertTrue(clients.progressReport(trainer,id,date,java.time.LocalDate.of(2027,1,1))
                .orElseThrow().workouts().stream().allMatch(w -> w.clientId()==id));
    }

    private static final String PLANS = "/api/v1/nutrition-plans/";

    private java.nio.file.Path planFile() throws Exception {
        var path = plansDir.resolve("Plan-čćž-"+UUID.randomUUID()+".pdf");
        try (var pdf = new org.apache.pdfbox.pdmodel.PDDocument()) {
            pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            pdf.save(path.toFile());
        }
        return path;
    }

    private ResultActions plan(String token, String suffix) throws Exception {
        return mvc.perform(get(PLANS+suffix).header("Authorization","Bearer "+token));
    }

    @Test void nutritionOriginalAndReplacement() throws Exception {
        var store = new ba.fitnesspromjena.core.service.NutritionService(tx,users,accounts,plansDir);
        String token = login().accessToken();
        plan(token,"current").andExpect(status().isNoContent());
        var file = planFile();
        var bytes = java.nio.file.Files.readAllBytes(file);
        var first = store.upload(trainer,id,file,0);
        java.nio.file.Files.delete(file);
        plan(token,"current").andExpect(status().isOk()).andExpect(jsonPath("$.id").value(first.id()))
                .andExpect(jsonPath("$.name").value(first.name())).andExpect(jsonPath("$.filePath").doesNotExist());
        plan(token,first.id()+"/pdf").andExpect(status().isOk()).andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Cache-Control","no-store")).andExpect(content().bytes(bytes));
        var next = planFile();
        assertThrows(ba.fitnesspromjena.core.service.NutritionService.StalePlan.class,()->store.upload(trainer,id,next,0));
        var second = store.upload(trainer,id,next,first.id());
        plan(token,first.id()+"/pdf").andExpect(status().isNotFound());
        plan(token,second.id()+"/pdf").andExpect(content().bytes(java.nio.file.Files.readAllBytes(next)));
        assertEquals(second,store.forTrainer(trainer,id).orElseThrow());
        var key = tx.execute(c -> new ba.fitnesspromjena.core.dao.JdbcNutritionDao().current(c,id).orElseThrow().key());
        java.nio.file.Files.delete(plansDir.resolve(key));
        plan(token,second.id()+"/pdf").andExpect(status().isServiceUnavailable());
    }

    @Test void invalidPlansKeepPreviousVersion() throws Exception {
        var store = new ba.fitnesspromjena.core.service.NutritionService(tx,users,accounts,plansDir);
        var first = store.upload(trainer,id,planFile(),0);
        var file = planFile();
        var wrong = java.nio.file.Files.move(file,plansDir.resolve("invalid.txt"));
        assertThrows(IllegalArgumentException.class,()->store.upload(trainer,id,wrong,first.id()));
        for(String body:List.of("", "hello", "%PDF-1.7 invalid")) {
            java.nio.file.Files.writeString(file,body);
            assertThrows(IllegalArgumentException.class,()->store.upload(trainer,id,file,first.id()));
        }
        java.nio.file.Files.write(file,new byte[10*1024*1024+1]);
        assertThrows(IllegalArgumentException.class,()->store.upload(trainer,id,file,first.id()));
        try (var pdf = new org.apache.pdfbox.pdmodel.PDDocument()) {
            for(int i=0;i<101;i++) pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            pdf.save(file.toFile());
        }
        assertThrows(IllegalArgumentException.class,()->store.upload(trainer,id,file,first.id()));
        try (var pdf = new org.apache.pdfbox.pdmodel.PDDocument()) {
            pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            var access = new org.apache.pdfbox.pdmodel.encryption.AccessPermission();
            pdf.protect(new org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy("owner","reader",access));
            pdf.save(file.toFile());
        }
        assertThrows(IllegalArgumentException.class,()->store.upload(trainer,id,file,first.id()));
        assertEquals(first,store.forTrainer(trainer,id).orElseThrow());
    }

    @Test void nutritionRejectsOtherOwnersAndBlockedSessions() throws Exception {
        var store = new ba.fitnesspromjena.core.service.NutritionService(tx,users,accounts,plansDir);
        var file = planFile();
        var first = store.upload(trainer,id,file,0);
        String jwt = login().accessToken();
        String mail = UUID.randomUUID()+"@example.com";
        create(mail);
        var other = tokens(send("login",new AuthController.Login(mail,P))).accessToken();
        mvc.perform(get(PLANS+"current")).andExpect(status().isUnauthorized());
        plan(other,"current").andExpect(status().isNoContent());
        plan(other,first.id()+"/pdf").andExpect(status().isNotFound());
        var stranger = ApiFixture.trainer(tx,accounts,UUID.randomUUID()+"@example.com",P);
        assertThrows(SecurityException.class,()->store.upload(stranger,id,file,first.id()));
        assertThrows(SecurityException.class,()->store.forTrainer(stranger,id));
        assertEquals(ClientService.AccessOutcome.BLOCKED,clients.block(trainer,id,null,"Test",true).outcome());
        plan(jwt,"current").andExpect(status().isUnauthorized());
        plan(jwt,first.id()+"/pdf").andExpect(status().isUnauthorized());
        assertThrows(IllegalStateException.class,()->store.upload(trainer,id,file,first.id()));
    }

    static class ResetInbox implements ba.fitnesspromjena.core.service.PasswordResetService.Sender {
        final java.util.concurrent.BlockingQueue<String> messages = new java.util.concurrent.LinkedBlockingQueue<>();
        @Override public void send(String email, String pin) { messages.add(email + ":" + pin); }
    }

    @Autowired ResetInbox resetInbox;
    @Autowired javax.crypto.SecretKey resetRoot;
    private static final String NEW_PASSWORD = "Replacement password 2027!";

    private String requestReset() throws Exception {
        send("password-reset/request", Map.of("email", email)).andExpect(status().isAccepted());
        String message = resetInbox.messages.poll(5, java.util.concurrent.TimeUnit.SECONDS);
        assertNotNull(message);
        assertTrue(message.startsWith(email + ":"));
        String code = message.substring(email.length()+1);
        assertTrue(code.matches("[0-9]{6}"));
        return code;
    }

    private ResultActions reset(String address, String pin, String password) throws Exception {
        return send("password-reset/confirm", Map.of("email", address, "pin", pin, "password", password));
    }

    @Test void passwordResetRevokesAllSessionsAndCannotBeReplayed() throws Exception {
        var first = login();
        var second = login();
        String pin = requestReset();
        reset(email, pin, "short").andExpect(status().isBadRequest());
        reset(email, pin, P).andExpect(status().isBadRequest());
        reset("another@example.com", pin, NEW_PASSWORD).andExpect(status().isBadRequest());
        reset(email, pin, NEW_PASSWORD).andExpect(status().isNoContent());
        reset(email, pin, P).andExpect(status().isBadRequest());
        me(first.accessToken()).andExpect(status().isUnauthorized());
        me(second.accessToken()).andExpect(status().isUnauthorized());
        send("refresh", new AuthController.Refresh(first.refreshToken())).andExpect(status().isUnauthorized());
        send("login", new AuthController.Login(email, P)).andExpect(status().isUnauthorized());
        tokens(send("login", new AuthController.Login(email, NEW_PASSWORD)));
    }

    @Test void resetRejectsFiveMistakesAndBlocksReuse() throws Exception {
        String pin = requestReset();
        String wrong = pin.equals("000000") ? "000001" : "000000";
        for (int i=0; i<5; i++) reset(email, wrong, NEW_PASSWORD).andExpect(status().isBadRequest());
        reset(email, pin, NEW_PASSWORD).andExpect(status().isBadRequest());
        login();
    }

    @Test void resetChecksBlockAtConfirmation() throws Exception {
        String pin = requestReset();
        assertEquals(ClientService.AccessOutcome.BLOCKED, clients.block(trainer,id,null,"Test",true).outcome());
        reset(email, pin, NEW_PASSWORD).andExpect(status().isBadRequest());
    }

    @Test void resetSuppressesUnknownTrainerAndDuplicateAddressAndExpires() throws Exception {
        var sent = new java.util.ArrayList<String>();
        var service = new ba.fitnesspromjena.core.service.PasswordResetService(tx, users, accounts, resetRoot,
                (address, pin) -> sent.add(pin));
        service.request(trainerEmail);
        service.request("missing@example.com");
        assertTrue(sent.isEmpty());
        service.request(email);
        service.request(email);
        assertEquals(1, sent.size());
        tx.execute(c -> {
            try (var q = c.prepareStatement("UPDATE auth_tokens SET expires_at=? WHERE user_id=? AND type='PASSWORD_RESET'")) {
                q.setObject(1, java.time.LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1));
                q.setLong(2, id);
                assertEquals(1, q.executeUpdate());
            }
            return null;
        });
        assertFalse(service.confirm(email, sent.get(0), NEW_PASSWORD));
        service.request(email);
        assertEquals(2, sent.size());
        assertTrue(service.confirm(email, sent.get(1), NEW_PASSWORD));
    }

    @Test void resetHasOneWinnerUnderConcurrentConfirmation() throws Exception {
        String pin = requestReset();
        var start = new java.util.concurrent.CyclicBarrier(2);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Integer> task = () -> {
                start.await(5, java.util.concurrent.TimeUnit.SECONDS);
                return reset(email, pin, NEW_PASSWORD).andReturn().getResponse().getStatus();
            };
            var first = pool.submit(task);
            var second = pool.submit(task);
            assertEquals(List.of(204,400), java.util.stream.Stream.of(first.get(), second.get()).sorted().toList());
        }
    }

    @Test void failedDeliveryClosesResetCode() throws Exception {
        var delivered = new java.util.ArrayList<String>();
        var service = new ba.fitnesspromjena.core.service.PasswordResetService(tx, users, accounts, resetRoot,
                (address, pin) -> { delivered.add(pin); throw new IllegalStateException("offline"); });
        assertThrows(IllegalStateException.class, () -> service.request(email));
        assertFalse(service.confirm(email, delivered.get(0), NEW_PASSWORD));
        login();
    }
}
