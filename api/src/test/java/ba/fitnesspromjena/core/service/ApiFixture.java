package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcTrainerDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.sql.SQLException;

public final class ApiFixture {
    private ApiFixture() {}

    public static AuthenticatedUser trainer(TransactionManager tx, AccountService accounts,
                                            String email, String password) throws SQLException {
        var prepared = accounts.prepareAccount(UserRole.TRAINER, "Test", "Trener", email, password);
        return tx.execute(c -> {
            long id = accounts.insertAccount(c, prepared);
            new JdbcTrainerDao().insert(c, id);
            return new AuthenticatedUser(id, UserRole.TRAINER);
        });
    }
}
