package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcClientBlockDao;
import ba.fitnesspromjena.core.dao.JdbcClientDao;
import ba.fitnesspromjena.core.dao.JdbcNutritionDao;
import ba.fitnesspromjena.core.dao.JdbcWorkoutStatusDao;
import ba.fitnesspromjena.core.dao.UserDao;
import ba.fitnesspromjena.core.model.NutritionPlan;
import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;

public final class NutritionService {
    private final TransactionManager tx;
    private final UserDao users;
    private final AccountService accounts;
    private final JdbcNutritionDao plans = new JdbcNutritionDao();
    private final NutritionStorage storage;

    public NutritionService(TransactionManager tx, UserDao users, AccountService accounts, Path directory) {
        this.tx = tx;
        this.users = users;
        this.accounts = accounts;
        storage = new NutritionStorage(directory);
    }

    public static Path directory() { return NutritionStorage.location(); }

    private void trainer(Connection c, AuthenticatedUser actor, long client) throws SQLException {
        long owner = AccessPolicy.require(actor,AccessPolicy.Action.ASSIGN_NUTRITION).id();
        if (!new JdbcClientDao().lockTrainer(c,owner) || users.findById(c,owner).filter(accounts::canSignIn).isEmpty()
                || !new JdbcClientBlockDao().lockOwned(c,owner,client)) throw new AccessPolicy.AccessDeniedException();
        if (users.findById(c,client).filter(accounts::canSignIn).isEmpty())
            throw new IllegalStateException("Client unavailable");
    }

    public Optional<NutritionPlan> forTrainer(AuthenticatedUser actor, long client) throws SQLException {
        return tx.execute(c -> {
            trainer(c,actor,client);
            return plans.current(c,client).map(JdbcNutritionDao.Stored::plan);
        });
    }

    public NutritionPlan upload(AuthenticatedUser actor, long client, Path file, long expected) throws SQLException {
        var previous = forTrainer(actor,client);
        if (previous.map(NutritionPlan::id).orElse(0L)!=expected) throw new StalePlan();
        byte[] bytes = NutritionStorage.validate(file);
        String key = storage.save(bytes);
        try {
            return tx.execute(c -> {
                trainer(c,actor,client);
                var current = plans.current(c,client);
                if (current.map(row -> row.plan().id()).orElse(0L)!=expected) throw new StalePlan();
                return plans.replace(c,actor.id(),client,key,file.getFileName().toString(),bytes.length,accounts.utcNow());
            });
        } catch (SQLException | RuntimeException failure) {
            storage.discard(key);
            throw failure;
        }
    }

    private Optional<JdbcNutritionDao.Stored> owned(AuthenticatedUser actor) throws SQLException {
        long id = AccessPolicy.require(actor,AccessPolicy.Action.READ_NUTRITION).id();
        return tx.execute(c -> {
            if (!new JdbcWorkoutStatusDao().lockActor(c,id,UserRole.CLIENT)
                    || users.findById(c,id).filter(accounts::canSignIn).isEmpty())
                throw new AccessPolicy.AccessDeniedException();
            return plans.current(c,id);
        });
    }

    public Optional<NutritionPlan> current(AuthenticatedUser actor) throws SQLException {
        return owned(actor).map(JdbcNutritionDao.Stored::plan);
    }

    public Optional<byte[]> download(AuthenticatedUser actor, long id) throws SQLException {
        return owned(actor).filter(row -> row.plan().id()==id)
                .map(row -> storage.read(row.key(),row.plan().sizeBytes()));
    }

    public static final class StalePlan extends IllegalStateException {}
}
