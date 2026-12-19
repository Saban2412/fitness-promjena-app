package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcExerciseDao;
import ba.fitnesspromjena.core.dao.JdbcTemplateDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Saved;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Summary;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public final class TemplateService {
    private final TransactionManager transactions;
    private final UserDao users;
    private final AccountService accounts;
    private final JdbcTemplateDao templates = new JdbcTemplateDao();
    private final JdbcExerciseDao exercises = new JdbcExerciseDao();

    public TemplateService(TransactionManager tx, UserDao users, AccountService accounts) {
        this.transactions = tx;
        this.users = users;
        this.accounts = accounts;
    }

    private interface Action<T> {
        T run(Connection c, long owner) throws SQLException;
    }

    private <T> T authorized(AuthenticatedUser actor, Action<T> work) throws SQLException {
        long owner = AccessPolicy.require(actor, AccessPolicy.Action.MANAGE_TEMPLATES).id();
        return transactions.execute(c -> {
            if (!exercises.lockTrainer(c, owner)
                    || users.findById(c, owner).filter(accounts::canSignIn).isEmpty())
                throw new AccessPolicy.AccessDeniedException();
            return work.run(c, owner);
        });
    }

    public List<Summary> list(AuthenticatedUser actor) throws SQLException {
        return authorized(actor, templates::list);
    }

    public Optional<Saved> find(AuthenticatedUser actor, long id) throws SQLException {
        return authorized(actor, (c, owner) -> templates.find(c, owner, id));
    }

    public enum Result { SAVED, EXERCISE_UNAVAILABLE, CHANGED_OR_MISSING }
    public record Outcome(Result result, Saved saved) {}

    // An empty previous version creates a new template. Editing requires the original snapshot.
    public Outcome save(AuthenticatedUser actor, Optional<Saved> previous, WorkoutTemplate data)
            throws SQLException {
        return authorized(actor, (c, owner) -> {
            if (previous.isPresent() && !templates.find(c, owner, previous.get().id()).equals(previous))
                return new Outcome(Result.CHANGED_OR_MISSING, null);
            if (!templates.lockActiveExercises(c, owner, data))
                return new Outcome(Result.EXERCISE_UNAVAILABLE, null);
            long id;
            if (previous.isEmpty()) {
                id = templates.create(c, owner, data);
            } else {
                id = previous.get().id();
                templates.replace(c, owner, id, data);
            }
            templates.insertItems(c, id, data);
            return new Outcome(Result.SAVED, new Saved(id, data));
        });
    }
}
