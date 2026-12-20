package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.model.UserRole;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

// Compiled only in the demo module, using the existing account validation and hashing.
public final class DemoUsers {
    private DemoUsers() {}

    public static long trainer(AccountService accounts, Connection c, String email, String password)
            throws SQLException {
        return accounts.insertAccount(c, accounts.prepareAccount(UserRole.TRAINER,
                "Demo", "Trener", email, password));
    }

    public static long client(AccountService accounts, Connection c, String first, String last, String email)
            throws SQLException {
        var prepared = email == null ? accounts.preparePendingClient(first, last)
                : accounts.prepareAccount(UserRole.CLIENT, first, last, email, UUID.randomUUID().toString());
        return accounts.insertAccount(c, prepared);
    }
}
