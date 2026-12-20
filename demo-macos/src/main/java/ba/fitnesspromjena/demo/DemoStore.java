package ba.fitnesspromjena.demo;

import ba.fitnesspromjena.core.dao.*;
import ba.fitnesspromjena.core.model.*;
import ba.fitnesspromjena.core.model.WorkoutTemplate.*;
import ba.fitnesspromjena.core.service.*;
import ba.fitnesspromjena.core.util.TransactionManager;
import ba.fitnesspromjena.desktop.controller.LoginFlow;
import org.h2.jdbcx.JdbcDataSource;
import org.h2.tools.RunScript;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;

final class DemoStore implements LoginFlow.Accounts, AutoCloseable {
    static final String EMAIL = "trener@example.com";
    static final String PASSWORD = "FitnessDemo-2026!";
    final ClientService clients;
    final ExerciseService exercises;
    final TemplateService templates;
    final WorkoutAssignmentService assignments;
    final WorkoutOverviewService overview;
    final WorkoutStatusService statuses;
    final NotificationService notifications;
    private final AccountService accounts;
    private final Connection anchor;

    DemoStore(Path base, String release) throws Exception {
        if (!release.matches("[0-9]+")) throw new IllegalArgumentException("Invalid demo version");
        Path dir = base.resolve("demo-" + release).toAbsolutePath();
        if (dir.toString().contains(";")) throw new IOException("Unsupported folder");
        Files.createDirectories(dir);
        var ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:file:" + dir.resolve("data")
                + ";MODE=MySQL;TIME ZONE=UTC;DATABASE_TO_LOWER=TRUE;IGNORECASE=TRUE;NON_KEYWORDS=ROLE,POSITION,TYPE;DB_CLOSE_ON_EXIT=FALSE");
        ds.setUser("localdemo");
        ds.setPassword("local-test-data");
        var tx = new TransactionManager(ds);
        var users = new JdbcUserDao();
        accounts = new AccountService(tx, users);
        clients = new ClientService(tx, users, accounts);
        exercises = new ExerciseService(tx, users, accounts);
        templates = new TemplateService(tx, users, accounts);
        assignments = new WorkoutAssignmentService(tx, users, accounts);
        overview = new WorkoutOverviewService(tx, users, accounts);
        statuses = new WorkoutStatusService(tx, users, accounts);
        notifications = new NotificationService(tx, users, accounts);
        anchor = ds.getConnection();
        try (var schema = new InputStreamReader(Objects.requireNonNull(
                DemoStore.class.getResourceAsStream("/demo-schema.sql")), StandardCharsets.UTF_8)) {
            RunScript.execute(anchor, schema);
            tx.execute(c -> {
                if (users.findByEmail(c, EMAIL).isEmpty()) seed(c);
                return null;
            });
        } catch (Exception | Error error) {
            anchor.close();
            throw error;
        }
    }

    private void seed(Connection c) throws SQLException {
        long owner = DemoUsers.trainer(accounts, c, EMAIL, PASSWORD);
        new JdbcTrainerDao().insert(c, owner);
        var clientDao = new JdbcClientDao();
        long[] activeIds = new long[3];
        String[][] names = {{"Ena","Šarić"},{"Amar","Hodžić"},{"Lejla","Babić"},{"Tarik","Delić"},{"Sara","Kovač"}};
        for (int i = 0; i < names.length; i++) {
            boolean active = i < 3;
            long id = DemoUsers.client(accounts, c, names[i][0], names[i][1],
                    active ? "demo" + i + "@example.com" : null);
            clientDao.insert(c, id, owner);
            if (active) activeIds[i] = id;
        }
        var catalog = new JdbcExerciseDao();
        String[] titles = {"Bench press", "Potisak bučicama", "Sklekovi", "Veslanje",
                "Zgibovi", "Biceps pregib", "Čučanj", "Iskorak", "Podizanje na prste", "Hip thrust"};
        long[] ids = new long[titles.length];
        for (int i = 0; i < titles.length; i++)
            ids[i] = catalog.insert(c, owner, new ExerciseInput(titles[i], null, null));
        var dao = new JdbcTemplateDao();
        var workouts = new JdbcWorkoutDao();
        var exercisesById = new HashMap<Long, Exercise>();
        for (var e : catalog.search(c, owner, "", false)) exercisesById.put(e.id(), e);
        var now = LocalDateTime.now(ZoneOffset.UTC).withNano(0);
        String[] plans = {"Push A", "Pull A", "Noge A"};
        for (int i = 0; i < plans.length; i++) {
            var items = new ArrayList<Item>();
            for (int j = 0; j < 3; j++) {
                int index = i * 3 + j;
                BigDecimal kg = index == 2 || index == 4 ? null : BigDecimal.valueOf(10L * (3 - j));
                items.add(new Item(ids[index], 120 - 30 * j, List.of(
                        new Series(12, kg), new Series(10, kg), new Series(8, kg))));
            }
            var plan = new WorkoutTemplate(plans[i], "Primjer za testiranje šablona", items);
            long id = dao.create(c, owner, plan);
            dao.insertItems(c, id, plan);
            var time = switch (i) {
                case 0 -> now.plusDays(1);
                case 1 -> now.minusDays(1);
                default -> now.minusMinutes(15);
            };
            var request = new WorkoutAssignment(activeIds[i], time.toInstant(ZoneOffset.UTC), plan,
                    Optional.of(new Saved(id, plan)), exercisesById);
            long workout = workouts.insert(c, owner, request, time);
            int position = 0;
            for (var item : items)
                workouts.insertItem(c, workout, ++position, exercisesById.get(item.exerciseId()), item);
            if (i == 0) continue;
            try (var update = c.prepareStatement(
                    "UPDATE workouts SET status=?,started_at=?,finished_at=? WHERE id=?")) {
                update.setString(1, i == 1 ? "COMPLETED" : "IN_PROGRESS");
                update.setObject(2, time);
                update.setObject(3, i == 1 ? time.plusMinutes(40) : null);
                update.setLong(4, workout);
                update.executeUpdate();
            }
            if (i == 1) new JdbcNotificationDao().insertResult(c, workout, WorkoutAction.COMPLETE);
        }
    }

    @Override public Optional<AuthenticatedUser> authenticate(String email, String password) throws SQLException {
        if (!EMAIL.equalsIgnoreCase(email.strip())) return Optional.empty();
        return accounts.authenticate(email, password).filter(a -> a.role() == UserRole.TRAINER);
    }

    @Override public String trainerDisplayName(AuthenticatedUser actor) throws SQLException {
        return accounts.trainerDisplayName(actor);
    }

    @Override public long createTrainer(AuthenticatedUser actor, String first, String last, String email, String password) {
        throw new SecurityException("Trainer demo only");
    }

    @Override public Path backup(AuthenticatedUser actor) {
        throw new SecurityException("Trainer demo only");
    }

    @Override public void close() throws SQLException { anchor.close(); }
}
