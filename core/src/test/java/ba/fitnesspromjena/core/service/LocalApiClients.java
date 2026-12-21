package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.config.DataSourceFactory;
import ba.fitnesspromjena.core.config.DatabaseConfig;
import ba.fitnesspromjena.core.dao.JdbcClientDao;
import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.io.Console;
import java.util.Arrays;

// Explicit local development fixture. No Spring endpoint, no production packaging.
public final class LocalApiClients {
    private static final String DB = "fitness_promjena_s14";

    private static String password(Console console, String prompt) {
        char[] input = console.readPassword("%s: ", prompt);
        if (input == null) throw new IllegalStateException("Cancelled");
        try { return new String(input); }
        finally { Arrays.fill(input, ' '); }
    }

    public static void main(String[] args) throws Exception {
        var console = System.console();
        var config = DatabaseConfig.fromEnvironment();
        if (console == null || !config.getUrl().matches("jdbc:mysql://(localhost|127[.]0[.]0[.]1):3306/" + DB + "([?].*)?"))
            throw new IllegalStateException("Use PowerShell with the local fitness_promjena_s14 database.");
        try (var source = DataSourceFactory.create(config)) {
            var tx = new TransactionManager(source);
            if (!DB.equals(tx.execute(c -> c.getCatalog())) || !DB.equals(console.readLine("Confirm DB name: "))) return;
            var users = new JdbcUserDao();
            var accounts = new AccountService(tx, users);
            var trainer = accounts.authenticate(console.readLine("Trainer email: "), password(console,"Trainer password"))
                    .filter(a -> a.role() == UserRole.TRAINER).orElseThrow(() -> new IllegalStateException("Login failed"));
            String suffix = trainer.id() + "@example.com";
            var a = accounts.prepareAccount(UserRole.CLIENT, "Test", "Alfa", "fp30.a." + suffix,
                    password(console, "New password A (15-128 characters)"));
            var b = accounts.prepareAccount(UserRole.CLIENT, "Test", "Beta", "fp30.b." + suffix,
                    password(console, "New password B (15-128 characters)"));
            var clients = new JdbcClientDao();
            boolean created = tx.execute(c -> {
                if (!DB.equals(c.getCatalog()) || !clients.lockTrainer(c, trainer.id())
                        || users.findById(c, trainer.id()).filter(accounts::canSignIn).isEmpty())
                    throw new IllegalStateException("Invalid database or trainer");
                if (users.findByEmail(c, a.email()).isPresent() || users.findByEmail(c, b.email()).isPresent())
                    return false;
                clients.insert(c, accounts.insertAccount(c, a), trainer.id());
                clients.insert(c, accounts.insertAccount(c, b), trainer.id());
                return true;
            });
            console.printf("%s%nA = %s%nB = %s%n", created ? "Created." : "Existing email. No changes.",
                    a.email(), b.email());
        }
    }
}
