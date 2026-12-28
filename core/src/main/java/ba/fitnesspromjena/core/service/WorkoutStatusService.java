package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcWorkoutMailDao;
import ba.fitnesspromjena.core.dao.JdbcWorkoutStatusDao;
import ba.fitnesspromjena.core.dao.JdbcNotificationDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.WorkoutAction;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import ba.fitnesspromjena.core.util.TransactionManager;

import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

public final class WorkoutStatusService {
    public enum Outcome { APPLIED, ALREADY_APPLIED, INVALID_TRANSITION, NOT_FOUND }
    public record Result(Outcome outcome, Optional<WorkoutStatus> status) {}

    @FunctionalInterface
    interface ResultWriter {
        void insert(java.sql.Connection c, long workoutId, WorkoutAction action) throws SQLException;
    }

    private final ResultWriter writer;
    private final TransactionManager transactions;
    private final UserDao users;
    private final AccountService accounts;
    private final JdbcWorkoutStatusDao workouts = new JdbcWorkoutStatusDao();

    public WorkoutStatusService(TransactionManager transactions, UserDao users, AccountService accounts) {
        this(transactions, users, accounts, new JdbcNotificationDao()::insertResult);
    }

    WorkoutStatusService(TransactionManager transactions, UserDao users, AccountService accounts, ResultWriter writer) {
        this.writer = writer;
        this.transactions = transactions;
        this.users = users;
        this.accounts = accounts;
    }

    public Result change(AuthenticatedUser actor, long workoutId, WorkoutAction action) throws SQLException {
        Objects.requireNonNull(action, "Workout action required");
        AccessPolicy.require(actor, switch (action) {
            case START, COMPLETE, STOP -> AccessPolicy.Action.EXECUTE_WORKOUT;
            case CANCEL -> AccessPolicy.Action.CANCEL_WORKOUT;
        });
        return transactions.execute(c -> {
            if ((action == WorkoutAction.COMPLETE || action == WorkoutAction.STOP)
                    && !workouts.lockRecipient(c, actor.id())) throw new AccessPolicy.AccessDeniedException();
            if (!workouts.lockActor(c, actor.id(), actor.role())
                    || users.findById(c, actor.id()).filter(accounts::canSignIn).isEmpty()) {
                throw new AccessPolicy.AccessDeniedException();
            }
            var current = workouts.lockOwned(c, workoutId, actor.id(), actor.role());
            if (current.isEmpty()) return new Result(Outcome.NOT_FOUND, current);
            var status = current.orElseThrow();
            if (status == action.to()) return new Result(Outcome.ALREADY_APPLIED, current);
            if (!action.allows(status)) return new Result(Outcome.INVALID_TRANSITION, current);
            workouts.apply(c, workoutId, action);
            if (action == WorkoutAction.CANCEL)
                new JdbcWorkoutMailDao().enqueue(c, workoutId, true, accounts.utcNow());
            if (action == WorkoutAction.COMPLETE || action == WorkoutAction.STOP)
                writer.insert(c, workoutId, action);
            return new Result(Outcome.APPLIED, Optional.of(action.to()));
        });
    }
}
