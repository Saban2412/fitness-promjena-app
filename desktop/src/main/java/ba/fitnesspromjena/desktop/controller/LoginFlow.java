package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.service.AccessPolicy;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.desktop.session.SessionContext;

import ba.fitnesspromjena.core.exception.DuplicateEmailException;
import ba.fitnesspromjena.core.model.UserRole;
import java.sql.SQLException;
import java.util.Optional;
import java.nio.file.Path;
import ba.fitnesspromjena.core.service.BackupService;
import java.util.concurrent.Executor;

// Public methods and completion callbacks run on the FX thread.
public final class LoginFlow {
    public interface Accounts {
        Path backup(AuthenticatedUser actor) throws SQLException, BackupService.Failure;
        long createTrainer(AuthenticatedUser actor, String first, String last, String email, String password)
                throws SQLException;
        Optional<AuthenticatedUser> authenticate(String email, String password) throws SQLException;
        String trainerDisplayName(AuthenticatedUser trainer) throws SQLException;
    }

    public interface View {
        void login(String message);
        void pending();
        void home(String name);
        void admin();
        void saving();
        void backingUp();
        void backupResult(String message, boolean success);
        void result(String message, boolean success);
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
                var actor = accounts.authenticate(email, password)
                        .orElseThrow(AccessPolicy.AuthenticationRequiredException::new);
                if (actor.role() == UserRole.ADMIN) {
                    AccessPolicy.require(actor, AccessPolicy.Action.CREATE_TRAINER);
                    complete(attempt, () -> {
                        session.start(actor);
                        view.admin();
                    });
                } else {
                    AccessPolicy.require(actor, AccessPolicy.Action.VIEW_TRAINER_HOME);
                    String name = accounts.trainerDisplayName(actor);
                    complete(attempt, () -> {
                        session.start(actor);
                        view.home(name);
                    });
                }
            } catch (AccessPolicy.AuthenticationRequiredException | AccessPolicy.AccessDeniedException denied) {
                complete(attempt, () -> view.login("Prijava nije uspjela. Provjerite podatke naloga."));
            } catch (SQLException | RuntimeException failure) {
                System.getLogger(LoginFlow.class.getName()).log(System.Logger.Level.WARNING,
                        "Login service failure: " + failure.getClass().getSimpleName());
                complete(attempt, () -> view.login("Prijava trenutno nije dostupna. Pokušajte ponovo."));
            }
        });
    }

    public void createTrainer(String first, String last, String email, String password, String confirmation) {
        if (closed || pending) return;
        var actor = session.currentUser().orElse(null);
        if (actor == null || actor.role() != UserRole.ADMIN) {
            logout();
            return;
        }
        if (password == null || !password.equals(confirmation)) {
            view.result("Lozinke se ne podudaraju.", false);
            return;
        }
        pending = true;
        long attempt = ++generation;
        view.saving();
        worker.execute(() -> {
            try {
                accounts.createTrainer(actor, first, last, email, password);
                complete(attempt, () -> view.result("Nalog je kreiran. Trener se može prijaviti.", true));
            } catch (DuplicateEmailException duplicate) {
                complete(attempt, () -> view.result("Ova e-mail adresa je već zauzeta.", false));
            } catch (SecurityException denied) {
                complete(attempt, () -> {
                    invalidate();
                    view.login("Pristup je odbijen. Prijavite se ponovo.");
                });
            } catch (IllegalArgumentException invalid) {
                complete(attempt, () -> view.result("Provjerite ime, prezime, e-mail i dužinu lozinke.", false));
            } catch (SQLException | RuntimeException failure) {
                System.getLogger(LoginFlow.class.getName()).log(System.Logger.Level.WARNING,
                        "Trainer creation failure: " + failure.getClass().getSimpleName());
                complete(attempt, () -> view.result("Provjerite stanje naloga prije novog pokušaja.", false));
            }
        });
    }

    public void backup() {
        if (closed || pending) return;
        var actor = session.currentUser().orElse(null);
        if (actor == null || actor.role() != UserRole.ADMIN) {
            logout();
            return;
        }
        pending = true;
        long attempt = ++generation;
        view.backingUp();
        worker.execute(() -> {
            try {
                Path path = accounts.backup(actor);
                complete(attempt, () -> view.backupResult(path.toString(), true));
            } catch (SecurityException denied) {
                complete(attempt, () -> {
                    invalidate();
                    view.login("Pristup je odbijen. Prijavite se ponovo.");
                });
            } catch (BackupService.Failure failure) {
                complete(attempt, () -> view.backupResult(failure.getMessage(), false));
            } catch (SQLException | RuntimeException failure) {
                complete(attempt, () -> view.backupResult("Provjerite vezu s bazom i direktorij kopija.", false));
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
