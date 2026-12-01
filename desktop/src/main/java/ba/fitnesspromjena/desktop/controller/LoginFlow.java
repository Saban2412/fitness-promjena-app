package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.service.AccessPolicy;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.desktop.session.SessionContext;

import java.sql.SQLException;
import java.util.Optional;
import java.util.concurrent.Executor;

// Public methods and completion callbacks run on the FX thread.
public final class LoginFlow {
    public interface Accounts {
        Optional<AuthenticatedUser> authenticate(String email, String password) throws SQLException;
        String trainerDisplayName(AuthenticatedUser trainer) throws SQLException;
    }

    public interface View {
        void login(String message);
        void pending();
        void home(String name);
    }

    private final SessionContext session;
    private final Accounts accounts;
    private final Executor worker;
    private final Executor ui;
    private final View view;
    private long generation;
    private boolean pending;
    private boolean closed;

    public LoginFlow(SessionContext session, Accounts accounts, Executor worker, Executor ui, View view) {
        this.session = session;
        this.accounts = accounts;
        this.worker = worker;
        this.ui = ui;
        this.view = view;
    }

    public void submit(String email, String password) {
        if (closed || pending || session.currentUser().isPresent()) return;
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            view.login("Unesite e-mail adresu i lozinku.");
            return;
        }
        pending = true;
        long attempt = ++generation;
        view.pending();
        worker.execute(() -> {
            try {
                var trainer = AccessPolicy.require(accounts.authenticate(email, password).orElse(null),
                        AccessPolicy.Action.VIEW_TRAINER_HOME);
                String name = accounts.trainerDisplayName(trainer);
                complete(attempt, () -> {
                    session.start(trainer);
                    view.home(name);
                });
            } catch (AccessPolicy.AuthenticationRequiredException | AccessPolicy.AccessDeniedException denied) {
                complete(attempt, () -> view.login("Prijava nije uspjela. Provjerite podatke trenerskog naloga."));
            } catch (SQLException | RuntimeException failure) {
                System.getLogger(LoginFlow.class.getName()).log(System.Logger.Level.WARNING,
                        "Login service failure: " + failure.getClass().getSimpleName());
                complete(attempt, () -> view.login("Prijava trenutno nije dostupna. Pokušajte ponovo."));
            }
        });
    }

    private void complete(long attempt, Runnable result) {
        ui.execute(() -> {
            if (closed || generation != attempt) return;
            pending = false;
            result.run();
        });
    }

    public void logout() {
        if (closed) return;
        invalidate();
        view.login("");
    }

    public void close() {
        closed = true;
        invalidate();
    }

    private void invalidate() {
        generation++;
        pending = false;
        session.clear();
    }
}
