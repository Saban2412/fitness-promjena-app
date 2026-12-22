package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcClientDao;
import ba.fitnesspromjena.core.dao.JdbcWorkoutOverviewDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.dao.JdbcWorkoutStatusDao;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.model.WorkoutOverview;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public final class WorkoutOverviewService {
    private final TransactionManager transactions;
    private final UserDao users;
    private final AccountService accounts;
    private final JdbcClientDao clients = new JdbcClientDao();
    private final JdbcWorkoutOverviewDao workouts = new JdbcWorkoutOverviewDao();

    public WorkoutOverviewService(TransactionManager transactions, UserDao users, AccountService accounts) {
        this.transactions = transactions;
        this.users = users;
        this.accounts = accounts;
    }

    private long requireTrainer(Connection c, AuthenticatedUser actor) throws SQLException {
        long id = AccessPolicy.require(actor, AccessPolicy.Action.VIEW_WORKOUTS).id();
        if (!clients.lockTrainer(c, id) || users.findById(c, id).filter(accounts::canSignIn).isEmpty())
            throw new AccessPolicy.AccessDeniedException();
        return id;
    }

    public List<WorkoutOverview> list(AuthenticatedUser actor) throws SQLException {
        return transactions.execute(c -> workouts.list(c, requireTrainer(c, actor)));
    }

    public Optional<WorkoutOverview.Details> find(AuthenticatedUser actor, long id) throws SQLException {
        return transactions.execute(c -> workouts.find(c, requireTrainer(c, actor), id));
    }

    private long requireClient(Connection c, AuthenticatedUser actor) throws SQLException {
        long id = AccessPolicy.require(actor, AccessPolicy.Action.EXECUTE_WORKOUT).id();
        if (!new JdbcWorkoutStatusDao().lockActor(c, id, UserRole.CLIENT)
                || users.findById(c, id).filter(accounts::canSignIn).isEmpty())
            throw new AccessPolicy.AccessDeniedException();
        return id;
    }

    public List<WorkoutOverview> listForClient(AuthenticatedUser actor) throws SQLException {
        return transactions.execute(c -> workouts.listForClient(c, requireClient(c, actor)));
    }

    public Optional<WorkoutOverview.Details> findForClient(AuthenticatedUser actor, long id) throws SQLException {
        return transactions.execute(c -> workouts.findForClient(c, requireClient(c, actor), id));
    }
}
