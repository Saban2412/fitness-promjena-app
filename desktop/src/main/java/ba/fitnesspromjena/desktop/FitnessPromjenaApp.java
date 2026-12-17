package ba.fitnesspromjena.desktop;

import ba.fitnesspromjena.core.config.DataSourceFactory;
import ba.fitnesspromjena.core.config.DatabaseConfig;
import ba.fitnesspromjena.core.dao.JdbcUserDao;
import ba.fitnesspromjena.core.service.AccountService;
import ba.fitnesspromjena.core.service.TrainerService;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.core.util.TransactionManager;
import ba.fitnesspromjena.desktop.controller.LoginFlow;
import ba.fitnesspromjena.desktop.controller.TrainerController;
import ba.fitnesspromjena.desktop.session.SessionContext;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.sql.SQLException;
import java.util.Optional;
import java.util.concurrent.Executors;

public final class FitnessPromjenaApp extends Application {
    private final SessionContext session = new SessionContext();
    private final DatabaseAccounts accounts = new DatabaseAccounts();
    private final java.util.concurrent.ExecutorService worker =
            Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon(true).factory());
    private LoginFlow flow;

    @Override public void start(Stage stage) throws Exception {
        var loader = new FXMLLoader(getClass().getResource("/view/trainer.fxml"));
        var scene = new Scene(loader.load(), 960, 650);
        TrainerController controller = loader.getController();
        flow = new LoginFlow(session, accounts, worker, Platform::runLater, controller);
        controller.bind(flow);
        stage.setTitle("Fitness Promjena");
        stage.setMinWidth(800);
        stage.setMinHeight(650);
        stage.setScene(scene);
        stage.show();
    }

    @Override public void stop() throws Exception {
        if (flow != null) flow.close();
        worker.shutdownNow();
        accounts.close();
    }

    // Lazy initialization keeps the first frame and database retries off the same thread.
    private static final class DatabaseAccounts implements LoginFlow.Accounts, AutoCloseable {
        private AutoCloseable pool;
        private AccountService service;
        private TrainerService trainers;
        private boolean closed;

        private synchronized AccountService service() throws SQLException {
            if (closed) throw new SQLException("Application closed");
            if (service == null) {
                var source = DataSourceFactory.create(DatabaseConfig.fromEnvironment());
                try {
                    var tx = new TransactionManager(source);
                    var users = new JdbcUserDao();
                    service = new AccountService(tx, users);
                    trainers = new TrainerService(tx, users, service);
                    pool = source;
                } catch (RuntimeException failure) {
                    source.close();
                    throw failure;
                }
            }
            return service;
        }

        @Override public Optional<AuthenticatedUser> authenticate(String email, String password)
                throws SQLException {
            return service().authenticate(email, password);
        }

        @Override public String trainerDisplayName(AuthenticatedUser trainer) throws SQLException {
            return service().trainerDisplayName(trainer);
        }

        @Override public long createTrainer(AuthenticatedUser actor, String first, String last,
                                            String email, String password) throws SQLException {
            service();
            return trainers.createTrainer(actor, first, last, email, password);
        }

        @Override public synchronized void close() throws Exception {
            closed = true;
            if (pool != null) pool.close();
        }
    }
}
