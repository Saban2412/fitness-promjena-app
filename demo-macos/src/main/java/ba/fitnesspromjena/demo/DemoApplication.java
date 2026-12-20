package ba.fitnesspromjena.demo;

import ba.fitnesspromjena.desktop.controller.*;
import ba.fitnesspromjena.desktop.session.SessionContext;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;
import java.nio.file.*;
import java.util.concurrent.*;

public final class DemoApplication extends Application {
    private final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon(true).factory());
    private DemoStore store;
    private LoginFlow flow;
    private boolean smoke;
    private boolean ready;

    @Override public void start(Stage stage) throws Exception {
        String version = System.getProperty("fp.demo.release", "1");
        smoke = getParameters().getRaw().contains("--smoke-test");
        Path base = smoke ? Files.createTempDirectory("fitness-demo-check")
                : Path.of(System.getProperty("user.home"), "Library", "Application Support", "FitnessPromjenaDemo");
        try {
            store = new DemoStore(base, version);
        } catch (Exception failure) {
            if (smoke) throw failure;
            var alert = new Alert(Alert.AlertType.ERROR, "Zatvorite drugu kopiju aplikacije i provjerite prostor na disku.");
            alert.setHeaderText("Lokalna demo baza se ne može otvoriti.");
            alert.showAndWait();
            Platform.exit();
            return;
        }
        var loader = new FXMLLoader(getClass().getResource("/view/trainer.fxml"));
        var scene = new Scene(loader.load(), 1120, 710);
        TrainerController controller = loader.getController();
        var session = new SessionContext();
        flow = new LoginFlow(session, store, worker, Platform::runLater, controller);
        var loginPane = (VBox) loader.getNamespace().get("loginPane");
        var email = (TextField) loader.getNamespace().get("email");
        var password = (PasswordField) loader.getNamespace().get("password");
        var submit = (Button) loader.getNamespace().get("submitButton");
        var info = new Label("DEMO   /   Koristite samo izmišljene podatke.");
        info.setWrapText(true);
        info.getStyleClass().add("badge");
        loginPane.getChildren().add(0, info);
        Runnable fill = () -> {
            email.setText(DemoStore.EMAIL);
            password.setText(DemoStore.PASSWORD);
        };
        controller.bind(flow, name -> {
            var workspace = new TrainerWorkspace(name, session.currentUser().orElseThrow(), store.clients,
                    store.exercises, store.templates, store.assignments, store.overview, store.statuses, store.notifications, worker, () -> { flow.logout(); fill.run(); });
            if (smoke) Platform.runLater(() -> {
                if (workspace.getScene() == scene && stage.isShowing()) {
                    ready = true;
                    System.out.println("FP_DEMO_LOGIN_OK");
                    Platform.exit();
                }
            });
            return workspace;
        });
        fill.run();
        stage.setTitle("Fitness Promjena  •  DEMO " + version + "  •  Samo testni podaci");
        stage.setMinWidth(800);
        stage.setMinHeight(650);
        stage.setScene(scene);
        stage.show();
        submit.requestFocus();
        if (smoke) {
            var timeout = new PauseTransition(Duration.seconds(45));
            timeout.setOnFinished(e -> { if (!ready) Platform.exit(); });
            timeout.play();
            submit.fire();
        }
    }

    @Override public void stop() throws Exception {
        if (flow != null) flow.close();
        worker.shutdown();
        if (!worker.awaitTermination(4, TimeUnit.SECONDS)) worker.shutdownNow();
        if (store != null) store.close();
        if (smoke && !ready) throw new IllegalStateException("Demo login smoke test failed");
    }
}
