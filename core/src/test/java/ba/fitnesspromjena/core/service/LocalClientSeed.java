package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.config.DataSourceFactory;
import ba.fitnesspromjena.core.config.DatabaseConfig;
import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.util.Arrays;
import java.util.UUID;

// Manual smoke-test data for an empty trainer directory. Never called by the application.
public final class LocalClientSeed {
    public static void main(String[] args) throws Exception {
        var console = System.console();
        if (console == null) throw new IllegalStateException("Use PowerShell.");
        String url = System.getenv("FP_DB_URL");
        if (url == null || !url.matches("jdbc:mysql://(localhost|127[.]0[.]0[.]1):3306/fitness_promjena_s14([?].*)?"))
            throw new IllegalStateException("Expected local fitness_promjena_s14.");
        try (var source = DataSourceFactory.create(DatabaseConfig.fromEnvironment())) {
            var tx = new TransactionManager(source);
            String db = tx.execute(c -> c.getCatalog());
            if (!"fitness_promjena_s14".equals(db) || !db.equals(console.readLine("Type %s to confirm: ", db)))
                return;
            var users = new JdbcUserDao();
            var accounts = new AccountService(tx, users);
            var clients = new ClientService(tx, users, accounts);
            String email = console.readLine("Test trainer email: ");
            char[] password = console.readPassword("Trainer password: ");
            if (password == null) return;
            AuthenticatedUser actor;
            try {
                actor = accounts.authenticate(email, new String(password)).orElseThrow(
                        () -> new IllegalStateException("Sign-in failed."));
            } finally {
                Arrays.fill(password, ' ');
            }
            if (!clients.search(actor, "").isEmpty()) {
                console.printf("Trainer already has clients. No changes.%n");
                return;
            }
            var invitation = clients.createClient(actor, "Ena", "Šarić");
            String demoEmail = "ena.fp23." + actor.id() + "@example.com";
            if (!clients.activate(invitation.code(), demoEmail, UUID.randomUUID().toString()))
                throw new IllegalStateException("Activation failed. Check the demo account.");
            clients.createClient(actor, "Amar", "Hodžić");
            clients.createClient(actor, "Lejla", "Babić");
            console.printf("Created 3 demo clients for trainer #%d. Search: %s%n", actor.id(), demoEmail);
        }
    }
}
