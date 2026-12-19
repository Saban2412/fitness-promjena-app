package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import org.junit.jupiter.api.Test;

import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientDirectoryIT extends MySqlIntegrationTest {
    @Test void searchAndProfileRespectCurrentTrainer() throws Exception {
        var users = new JdbcUserDao();
        var accounts = new AccountService(transactionManager, users);
        var trainers = new TrainerService(transactionManager, users, accounts);
        var clients = new ClientService(transactionManager, users, accounts);
        String password = "Test only passphrase 42!";
        String email = uniqueEmail();
        accounts.createAccount(UserRole.ADMIN, "Test", "Admin", email, password);
        var admin = accounts.authenticate(email, password).orElseThrow();
        var a = new AuthenticatedUser(trainers.createTrainer(admin, "Test", "Prvi",
                uniqueEmail(), password), UserRole.TRAINER);
        var b = new AuthenticatedUser(trainers.createTrainer(admin, "Test", "Drugi",
                uniqueEmail(), password), UserRole.TRAINER);
        assertTrue(clients.search(a, null).isEmpty());
        var invitation = clients.createClient(a, "Ena", "Šarić");
        long id = invitation.clientId();
        var pending = clients.profile(a, id).orElseThrow();
        assertNull(pending.email());
        assertNull(pending.questionnaireCompletedAt());
        assertEquals(UserStatus.PENDING, pending.client().status());
        clients.createClient(b, "Ena", "Šarić");
        assertEquals(1, clients.search(a, " ").size());
        assertEquals(id, clients.search(a, " Šarić   Ena ").getFirst().id());
        assertTrue(clients.search(a, "%").isEmpty());
        assertTrue(clients.profile(b, id).isEmpty());
        assertTrue(clients.profile(a, -1).isEmpty());
        String activated = uniqueEmail();
        assertTrue(clients.activate(invitation.code(), activated, password));
        assertEquals(UserStatus.ACTIVE, clients.search(a, activated).getFirst().status());
        assertTrue(clients.search(b, activated).isEmpty());
        assertEquals(activated, clients.profile(a, id).orElseThrow().email());
        assertThrows(AccessPolicy.AuthenticationRequiredException.class, () -> clients.search(null, ""));
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> clients.profile(admin, id));
        assertThrows(AccessPolicy.AccessDeniedException.class,
                () -> clients.search(new AuthenticatedUser(id, UserRole.CLIENT), ""));
        transactionManager.execute(c -> {
            try (var q = c.prepareStatement("UPDATE users SET status='BLOCKED' WHERE id=?")) {
                q.setLong(1, a.id());
                q.executeUpdate();
            }
            return null;
        });
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> clients.search(a, ""));
        assertThrows(AccessPolicy.AccessDeniedException.class, () -> clients.profile(a, id));
    }
}
