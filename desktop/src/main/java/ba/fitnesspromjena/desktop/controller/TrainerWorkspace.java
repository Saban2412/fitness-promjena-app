package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.service.ClientService;
import ba.fitnesspromjena.core.service.ExerciseService;
import ba.fitnesspromjena.core.service.NotificationService;
import ba.fitnesspromjena.core.service.TemplateService;
import ba.fitnesspromjena.core.service.WorkoutAssignmentService;
import ba.fitnesspromjena.core.service.WorkoutOverviewService;
import ba.fitnesspromjena.core.service.WorkoutStatusService;
import java.util.concurrent.Executor;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

public final class TrainerWorkspace extends BorderPane {
    private NotificationPane inbox;
    private final Button dashboard = new Button("Pregled treninga");
    private final PageTasks dashboardTasks;
    private final Button clients = new Button("Klijenti");
    private final Button exercises = new Button("Vježbe");
    private final Button templates = new Button("Šabloni");
    private final Button workouts = new Button("Dodjela treninga");
    private final PageTasks workoutTasks;
    private final PageTasks templateTasks;
    private final Label title = new Label();
    private final BorderPane content = new BorderPane();
    private final ClientDirectory directory;
    private final ExercisePane catalog;
    private final PageTasks clientTasks;
    private final PageTasks exerciseTasks;

    public TrainerWorkspace(String name, AuthenticatedUser actor, ClientService clientService,
                            ExerciseService exerciseService, TemplateService templateService,
                            Executor worker, Runnable logout) {
        this(name, actor, clientService, exerciseService, templateService, null, worker, logout);
    }

    public TrainerWorkspace(String name, AuthenticatedUser actor, ClientService clientService,
                            ExerciseService exerciseService, TemplateService templateService,
                            WorkoutAssignmentService assignments, Executor worker, Runnable logout) {
        this(name, actor, clientService, exerciseService, templateService, assignments, null, null, worker, logout);
    }

    public TrainerWorkspace(String name, AuthenticatedUser actor, ClientService clientService,
                            ExerciseService exerciseService, TemplateService templateService,
                            WorkoutAssignmentService assignments, WorkoutOverviewService overview,
                            WorkoutStatusService statuses, Executor worker, Runnable logout) {
        this(name, actor, clientService, exerciseService, templateService, assignments, overview, statuses,
                null, worker, logout);
    }

    public TrainerWorkspace(String name, AuthenticatedUser actor, ClientService clientService,
                            ExerciseService exerciseService, TemplateService templateService,
                            WorkoutAssignmentService assignments, WorkoutOverviewService overview,
                            WorkoutStatusService statuses, NotificationService notifications,
                            Executor worker, Runnable logout) {
        dashboardTasks = new PageTasks(worker, Platform::runLater, logout);
        workoutTasks = new PageTasks(worker, Platform::runLater, logout);
        clientTasks = new PageTasks(worker, Platform::runLater, logout);
        exerciseTasks = new PageTasks(worker, Platform::runLater, logout);
        directory = new ClientDirectory(clientService, actor, clientTasks);
        catalog = new ExercisePane(exerciseService, actor, exerciseTasks);
        templateTasks = new PageTasks(worker, Platform::runLater, logout);
        var editor = new TemplatePane(templateService, exerciseService, actor, templateTasks);
        getStyleClass().add("workspace");
        var mark = new SVGPath();
        mark.setContent("M0 24 L10 0 H18 L8 24 Z M13 24 L23 0 H31 L21 24 Z");
        mark.getStyleClass().add("mark");
        var brand = new Label("FITNESS\nPROMJENA");
        brand.getStyleClass().add("wordmark");
        var logo = new HBox(10, mark, brand);
        logo.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        var push = new Region();
        VBox.setVgrow(push, Priority.ALWAYS);
        var trainer = new Label(name);
        trainer.setMaxWidth(Double.MAX_VALUE);
        trainer.getStyleClass().add("trainer-name");
        trainer.setTooltip(new javafx.scene.control.Tooltip(name));
        var signOut = new Button("Odjavi se");
        signOut.setOnAction(e -> logout.run());
        for (var button : new Button[]{dashboard, clients, exercises, templates, workouts, signOut}) {
            button.setMaxWidth(Double.MAX_VALUE);
            button.getStyleClass().add("nav");
        }
        var menu = new VBox(9, logo, caption("RADNI PROSTOR"), clients, exercises, templates,
                push, caption("TRENER"), trainer, signOut);
        if (assignments != null) {
            var assignmentPane = new AssignmentPane(actor, clientService, templateService, exerciseService, assignments, workoutTasks);
            menu.getChildren().add(menu.getChildren().indexOf(push), workouts);
            workouts.disableProperty().bind(directory.disableProperty());
            workouts.setOnAction(e -> {
                if (content.getCenter() == assignmentPane) return;
                directory.leave();
                select(workouts, "Dodjela treninga");
                content.setCenter(assignmentPane);
                assignmentPane.enter();
            });
        }
        menu.getStyleClass().add("sidebar");
        menu.setMinWidth(184);
        menu.setPrefWidth(200);
        menu.setMaxWidth(200);
        setLeft(menu);
        title.getStyleClass().add("page-title");
        content.setTop(title);
        content.getStyleClass().add("page");
        setCenter(content);
        clients.setOnAction(e -> showClients());
        exercises.disableProperty().bind(directory.disableProperty());
        templates.disableProperty().bind(directory.disableProperty());
        templates.setOnAction(e -> {
            if (content.getCenter() == editor) return;
            directory.leave();
            select(templates, "Šabloni treninga");
            content.setCenter(editor);
            editor.refresh();
        });
        exercises.setOnAction(e -> {
            if (content.getCenter() == catalog) return;
            directory.leave();
            select(exercises, "Katalog vježbi");
            content.setCenter(catalog);
            catalog.start();
        });
        if (overview != null && statuses != null) {
            var panel = new WorkoutDashboard(actor, overview, statuses, dashboardTasks);
            if (notifications != null) {
                var bell = new Button("Obavijesti");
                var icon = new SVGPath();
                icon.setContent("M3 16 L5 13 V8 A6 6 0 0 1 17 8 V13 L19 16 Z M9 18 Q11 23 13 18 Z");
                icon.setStyle("-fx-fill: #16483e;");
                bell.setGraphic(icon);
                bell.setMinWidth(Region.USE_PREF_SIZE);
                bell.getStyleClass().add("secondary");
                bell.disableProperty().bind(directory.disableProperty().or(panel.disableProperty()));
                var space = new Region();
                HBox.setHgrow(space, Priority.ALWAYS);
                content.setTop(null);
                content.setTop(new HBox(8, title, space, bell));
                inbox = new NotificationPane(actor, notifications, new PageTasks(worker, Platform::runLater, logout),
                        count -> bell.setText(count < 0 ? "Obavijesti (?)" : "Obavijesti (" + count + ")"),
                        id -> {
                            select(dashboard, "Pregled treninga");
                            content.setCenter(panel);
                            panel.showWorkout(id);
                        });
                bell.setOnAction(e -> {
                    directory.leave();
                    select(bell, "Obavijesti");
                    content.setCenter(inbox);
                    inbox.refresh();
                });
            }
            menu.getChildren().add(menu.getChildren().indexOf(clients), dashboard);
            dashboard.disableProperty().bind(directory.disableProperty());
            dashboard.setOnAction(e -> {
                if (content.getCenter() != panel) {
                    directory.leave();
                    select(dashboard, "Pregled treninga");
                    content.setCenter(panel);
                }
                panel.refresh();
            });
            select(dashboard, "Pregled treninga");
            content.setCenter(panel);
            panel.refresh();
        } else {
            showClients();
        }
    }

    private Label caption(String text) {
        var label = new Label(text);
        label.getStyleClass().add("section");
        return label;
    }

    private void showClients() {
        if (content.getCenter() == directory) return;
        select(clients, "Klijenti");
        content.setCenter(directory);
        directory.refresh();
    }

    private void select(Button active, String text) {
        dashboard.getStyleClass().remove("current");
        clients.getStyleClass().remove("current");
        exercises.getStyleClass().remove("current");
        templates.getStyleClass().remove("current");
        workouts.getStyleClass().remove("current");
        if (active.getStyleClass().contains("nav")) active.getStyleClass().add("current");
        title.setText(text);
    }

    void close() {
        directory.leave();
        clientTasks.close();
        exerciseTasks.close();
        templateTasks.close();
        workoutTasks.close();
        dashboardTasks.close();
        if (inbox != null) inbox.close();
    }
}
