package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcExerciseDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.ExerciseInput;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

public final class ExerciseService {
    private final TransactionManager transactions;
    private final UserDao users;
    private final AccountService accounts;
    private final JdbcExerciseDao dao = new JdbcExerciseDao();

    public ExerciseService(TransactionManager transactions, UserDao users, AccountService accounts) {
        this.transactions = transactions;
        this.users = users;
        this.accounts = accounts;
    }

    private interface Operation<T> {
        T run(Connection c, long owner) throws SQLException;
    }

    private <T> T authorized(AuthenticatedUser actor, Operation<T> operation) throws SQLException {
        long owner = AccessPolicy.require(actor, AccessPolicy.Action.MANAGE_EXERCISES).id();
        return transactions.execute(c -> {
            if (!dao.lockTrainer(c, owner)
                    || users.findById(c, owner).filter(accounts::canSignIn).isEmpty())
                throw new AccessPolicy.AccessDeniedException();
            return operation.run(c, owner);
        });
    }

    public long create(AuthenticatedUser actor, ExerciseInput input) throws SQLException {
        return authorized(actor, (c, owner) -> dao.insert(c, owner, input));
    }

    public List<Exercise> search(AuthenticatedUser actor, String term, boolean archived) throws SQLException {
        return authorized(actor, (c, owner) -> dao.search(c, owner, term == null ? "" : term.strip(), archived));
    }

    public boolean update(AuthenticatedUser actor, long id, ExerciseInput input) throws SQLException {
        return authorized(actor, (c, owner) -> dao.update(c, owner, id, input));
    }

    public boolean archive(AuthenticatedUser actor, long id) throws SQLException {
        return authorized(actor, (c, owner) -> dao.archive(c, owner, id));
    }
}
