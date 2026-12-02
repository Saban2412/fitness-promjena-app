package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcTrainerDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.util.TransactionManager;

import java.sql.Connection;
import java.sql.SQLException;

public final class TrainerService {
    @FunctionalInterface
    interface ProfileWriter {
        void insert(Connection connection, long id) throws SQLException;
    }

    private final TransactionManager transactions;
    private final UserDao users;
    private final AccountService accounts;
    private final JdbcTrainerDao trainers = new JdbcTrainerDao();
    private final ProfileWriter profiles;

    public TrainerService(TransactionManager transactions, UserDao users, AccountService accounts) {
        this(transactions, users, accounts, new JdbcTrainerDao()::insert);
    }

    // Allows a test to simulate failure on the second write.
    TrainerService(TransactionManager transactions, UserDao users, AccountService accounts,
                   ProfileWriter profiles) {
        this.transactions = transactions;
        this.users = users;
        this.accounts = accounts;
        this.profiles = profiles;
    }

    public long createTrainer(AuthenticatedUser actor, String firstName, String lastName,
                              String email, String password) throws SQLException {
        var admin = AccessPolicy.require(actor, AccessPolicy.Action.CREATE_TRAINER);
        // Expensive hashing runs before holding a database connection.
        var prepared = accounts.prepareAccount(UserRole.TRAINER, firstName, lastName, email, password);

        return transactions.execute(connection -> {
            if (!trainers.lockActor(connection, admin.id())) {
                throw new AccessPolicy.AccessDeniedException();
            }
            users.findById(connection, admin.id())
                    .filter(user -> user.role() == UserRole.ADMIN)
                    .filter(accounts::canSignIn)
                    .orElseThrow(AccessPolicy.AccessDeniedException::new);

            long id = accounts.insertAccount(connection, prepared);
            profiles.insert(connection, id);
            return id;
        });
    }
}
