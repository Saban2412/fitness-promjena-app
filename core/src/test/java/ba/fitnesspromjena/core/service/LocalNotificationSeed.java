package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.config.DataSourceFactory;
import ba.fitnesspromjena.core.config.DatabaseConfig;
import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.util.TransactionManager;
import ba.fitnesspromjena.core.model.WorkoutAction;
import ba.fitnesspromjena.core.model.WorkoutAssignment;
import ba.fitnesspromjena.core.model.WorkoutTemplate;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Arrays;
import java.util.UUID;

// Optional local FP-27 fixture. Never called by the application.
public final class LocalNotificationSeed {
    public static void main(String[] args) throws Exception {
        var console = System.console();
        if (console == null) throw new IllegalStateException("Use PowerShell.");
        String url = System.getenv("FP_DB_URL");
        if (url == null || !url.matches("jdbc:mysql://(localhost|127[.]0[.]0[.]1):3306/fitness_promjena_s14([?].*)?"))
            throw new IllegalStateException("Expected local fitness_promjena_s14.");
        try (var source = DataSourceFactory.create(DatabaseConfig.fromEnvironment())) {
            var tx = new TransactionManager(source);
            String db = tx.execute(c -> c.getCatalog());
            if (!"fitness_promjena_s14".equals(db) || !db.equals(console.readLine("Type %s to confirm: ", db)))
                return;
            var users = new JdbcUserDao();
            var accounts = new AccountService(tx, users);
            var clients = new ClientService(tx, users, accounts);
            String email = console.readLine("Test trainer email: ");
            char[] password = console.readPassword("Trainer password: ");
            if (password == null) return;
            AuthenticatedUser actor;
            try {
                actor = accounts.authenticate(email, new String(password)).orElseThrow(
                        () -> new IllegalStateException("Sign-in failed."));
            } finally {
                Arrays.fill(password, ' ');
            }
            var catalog = new ExerciseService(tx, users, accounts).search(actor, "", false);
            if (catalog.isEmpty()) {
                console.printf("Add one active exercise first.%n");
                return;
            }
            String login = "fp27.demo." + actor.id() + "@example.com";
            boolean exists = tx.execute(c -> users.findByEmail(c, login).isPresent());
            if (exists) {
                console.printf("FP-27 data already exists for this trainer. No changes.%n");
                return;
            }
            if (!"FP-27".equals(console.readLine(
                    "Create a demo client, 2 workouts and 2 notifications for trainer #%d? Type FP-27: ", actor.id())))
                return;
            var invitation = clients.createClient(actor, "Demo", "Obavijesti");
            var secret = UUID.randomUUID().toString();
            if (!clients.activate(invitation.code(), login, secret))
                throw new IllegalStateException("Test activation failed.");
            var client = accounts.authenticate(login, secret).orElseThrow();
            var exercise = catalog.getFirst();
            var item = new WorkoutTemplate.Item(exercise.id(), 60, List.of(new WorkoutTemplate.Series(10, null)));
            var assignments = new WorkoutAssignmentService(tx, users, accounts);
            var statuses = new WorkoutStatusService(tx, users, accounts);
            for (var action : List.of(WorkoutAction.COMPLETE, WorkoutAction.STOP)) {
                String label = action == WorkoutAction.COMPLETE ? "FP-27 Demo A" : "FP-27 Demo B";
                var plan = new WorkoutTemplate(label, null, List.of(item));
                var request = new WorkoutAssignment(client.id(), Instant.now(), plan, Optional.empty(),
                        Map.of(exercise.id(), exercise));
                var result = assignments.assign(actor, request);
                if (result.status() != WorkoutAssignmentService.Status.ASSIGNED)
                    throw new IllegalStateException("Test assignment failed.");
                for (var step : List.of(WorkoutAction.START, action)) {
                    if (statuses.change(client, result.workoutId(), step).outcome() != WorkoutStatusService.Outcome.APPLIED)
                        throw new IllegalStateException("Test transition failed.");
                }
                console.printf("Workout #%d: %s%n", result.workoutId(), action.to());
            }
        }
    }
}
