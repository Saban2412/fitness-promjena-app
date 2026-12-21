package ba.fitnesspromjena.api;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.service.AccountService;
import ba.fitnesspromjena.core.service.ApiFixture;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ClientService;
import ba.fitnesspromjena.core.util.TransactionManager;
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
}
