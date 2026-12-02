package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.config.DataSourceFactory;
import ba.fitnesspromjena.core.config.DatabaseConfig;
import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.util.Arrays;

// Explicit developer command. Never called during application startup or tests.
public final class LocalAdminSeed {
    public static void main(String[] args) throws Exception {
        var console = System.console();
        if (console == null) throw new IllegalStateException("Run in a real PowerShell terminal.");
        String url = System.getenv("FP_DB_URL");
        if (url == null || !url.matches("jdbc:mysql://(localhost|127[.]0[.]0[.]1):3306/fitness_promjena_s14([?].*)?")) {
            throw new IllegalStateException("Expected local development database fitness_promjena_s14.");
        }

        try (var source = DataSourceFactory.create(DatabaseConfig.fromEnvironment())) {
            var tx = new TransactionManager(source);
            var accounts = new AccountService(tx, new JdbcUserDao());
            if (!"fitness_promjena_s14".equals(console.readLine("Confirm local DB by typing fitness_promjena_s14: "))) {
                console.printf("Cancelled.%n");
                return;
            }
            String email = console.readLine("Development admin email: ");
            char[] secret = console.readPassword("New admin password (15-128 characters): ");
            if (secret == null) return;
            try {
                var user = accounts.prepareAccount(UserRole.ADMIN, "Test", "Admin", email, new String(secret));
                long id = tx.execute(connection -> {
                    if (!"fitness_promjena_s14".equals(connection.getCatalog())) {
                        throw new IllegalStateException("Unexpected database.");
                    }
                    try (var query = connection.prepareStatement(
                            "SELECT id FROM users WHERE role = 'ADMIN' LIMIT 1 FOR UPDATE");
                         var result = query.executeQuery()) {
                        if (result.next()) throw new IllegalStateException("Admin already exists. No change.");
                    }
                    return accounts.insertAccount(connection, user);
                });
                console.printf("Created development admin ID %d%n", id);
            } finally {
                Arrays.fill(secret, ' ');
            }
        }
    }
}
