package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.support.MySqlIntegrationTest;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static ba.fitnesspromjena.core.support.TestDataFactory.uniqueEmail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountLifecycleIT extends MySqlIntegrationTest {
    @Test
    void adminCreatesTrainerWhoInvitesOneClient() throws SQLException {
        var users = new JdbcUserDao();
        var accounts = new AccountService(transactionManager, users);
        var trainers = new TrainerService(transactionManager, users, accounts);
        var clients = new ClientService(transactionManager, users, accounts);
        String adminEmail = uniqueEmail();
        String trainerEmail = uniqueEmail();
        String clientEmail = uniqueEmail();
        String password = "Test only passphrase 42!";

        accounts.createAccount(UserRole.ADMIN, "Demo", "Admin", adminEmail, password);
        var admin = accounts.authenticate(adminEmail, password).orElseThrow();
        assertThrows(AccessPolicy.AccessDeniedException.class,
                () -> clients.createClient(admin, "Demo", "Klijent"));

        long trainerId = trainers.createTrainer(admin, "Demo", "Trener", trainerEmail, password);
        var trainer = accounts.authenticate(trainerEmail, password).orElseThrow();
        assertEquals(new AuthenticatedUser(trainerId, UserRole.TRAINER), trainer);
        assertThrows(AccessPolicy.AccessDeniedException.class,
                () -> AccessPolicy.require(trainer, AccessPolicy.Action.RUN_BACKUP));

        var invitation = clients.createClient(trainer, "Demo", "Klijent");
        assertTrue(clients.activate(invitation.code(), clientEmail, password));
        assertFalse(clients.activate(invitation.code(), uniqueEmail(), password));
        var client = accounts.authenticate(clientEmail, password).orElseThrow();
        assertEquals(new AuthenticatedUser(invitation.clientId(), UserRole.CLIENT), client);
        assertThrows(AccessPolicy.AccessDeniedException.class,
                () -> AccessPolicy.require(client, AccessPolicy.Action.VIEW_TRAINER_HOME));
    }
}
