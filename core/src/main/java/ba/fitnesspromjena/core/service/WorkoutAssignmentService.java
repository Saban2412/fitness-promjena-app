package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcWorkoutMailDao;
import ba.fitnesspromjena.core.dao.JdbcClientDao;
import ba.fitnesspromjena.core.dao.JdbcTemplateDao;
import ba.fitnesspromjena.core.dao.JdbcWorkoutDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.WorkoutAssignment;
import ba.fitnesspromjena.core.model.WorkoutAssignment.Preview;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Item;
import ba.fitnesspromjena.core.util.TransactionManager;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

public final class WorkoutAssignmentService {
    public enum Status { ASSIGNED, CLIENT_UNAVAILABLE, SOURCE_CHANGED }
    public record Result(Status status, long workoutId) {}

    @FunctionalInterface
    interface ItemWriter {
        void insert(Connection c, long workoutId, int position, Exercise exercise, Item item) throws SQLException;
    }

    private final TransactionManager tx;
    private final UserDao users;
    private final AccountService accounts;
    private final JdbcClientDao clients = new JdbcClientDao();
    private final JdbcTemplateDao templates = new JdbcTemplateDao();
    private final JdbcWorkoutDao workouts = new JdbcWorkoutDao();
    private final ItemWriter writer;

    public WorkoutAssignmentService(TransactionManager tx, UserDao users, AccountService accounts) {
        this(tx, users, accounts, new JdbcWorkoutDao()::insertItem);
    }

    WorkoutAssignmentService(TransactionManager tx, UserDao users, AccountService accounts, ItemWriter writer) {
        this.tx = tx;
        this.users = users;
        this.accounts = accounts;
        this.writer = writer;
    }

    private void requireTrainer(Connection c, long id) throws SQLException {
        if (!clients.lockTrainer(c, id) || users.findById(c, id).filter(accounts::canSignIn).isEmpty())
            throw new AccessPolicy.AccessDeniedException();
    }

    private Optional<Preview> load(Connection c, long owner, long id) throws SQLException {
        var source = templates.find(c, owner, id);
        if (source.isEmpty()) return Optional.empty();
        var saved = source.orElseThrow();
        return workouts.lockCatalog(c, owner, saved.data().items()).map(catalog -> new Preview(saved, catalog));
    }

    public Optional<Preview> preview(AuthenticatedUser actor, long templateId) throws SQLException {
        long owner = AccessPolicy.require(actor, AccessPolicy.Action.ASSIGN_WORKOUT).id();
        return tx.execute(c -> {
            requireTrainer(c, owner);
            return load(c, owner, templateId);
        });
    }

    public Result assign(AuthenticatedUser actor, WorkoutAssignment request) throws SQLException {
        long owner = AccessPolicy.require(actor, AccessPolicy.Action.ASSIGN_WORKOUT).id();
        return tx.execute(c -> {
            requireTrainer(c, owner);
            if (!workouts.lockClient(c, owner, request.clientId(), accounts.utcNow()))
                return new Result(Status.CLIENT_UNAVAILABLE, 0);
            if (request.source().isPresent()) {
                long id = request.source().orElseThrow().id();
                if (!templates.find(c, owner, id).equals(request.source()))
                    return new Result(Status.SOURCE_CHANGED, 0);
            }
            var catalog = workouts.lockCatalog(c, owner, request.plan().items());
            if (catalog.isEmpty() || !catalog.get().equals(request.catalog()))
                return new Result(Status.SOURCE_CHANGED, 0);
            var utc = LocalDateTime.ofInstant(request.scheduledAt(), ZoneOffset.UTC);
            long workout = workouts.insert(c, owner, request, utc);
            int position = 0;
            for (var item : request.plan().items()) {
                var exercise = catalog.get().get(item.exerciseId());
                writer.insert(c, workout, ++position, exercise, item);
            }
            new JdbcWorkoutMailDao().enqueue(c, workout, false, accounts.utcNow());
            return new Result(Status.ASSIGNED, workout);
        });
    }
}
