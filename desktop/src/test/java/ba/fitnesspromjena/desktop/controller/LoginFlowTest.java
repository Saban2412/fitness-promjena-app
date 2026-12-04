package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import ba.fitnesspromjena.desktop.session.SessionContext;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class LoginFlowTest implements LoginFlow.View, LoginFlow.Accounts {
    private final SessionContext session = new SessionContext();
    private final ArrayDeque<Runnable> jobs = new ArrayDeque<>();
    private final ArrayDeque<Runnable> callbacks = new ArrayDeque<>();
    private final LoginFlow flow = new LoginFlow(session, this, jobs::add, callbacks::add, this);
    private AuthenticatedUser actor = new AuthenticatedUser(7, UserRole.TRAINER);
    private String screen = "login";
    private String message = "";
    private int reads;
    private boolean offline;

    public Optional<AuthenticatedUser> authenticate(String email, String password) {
        return Optional.ofNullable(actor);
    }
    public String trainerDisplayName(AuthenticatedUser user) throws SQLException {
        reads++;
        if (offline) throw new SQLException("private technical information");
        return "Test Trener";
    }
    public void login(String text) { screen = "login"; message = text; }
    public void pending() { screen = "pending"; }
    public void home(String name) { screen = name; }

    private void submit() { flow.submit("trainer@example.com", "test input"); }
    private void finish() { jobs.remove().run(); callbacks.remove().run(); }

    @Test void successThenLogout() {
        submit();
        assertEquals("pending", screen);
        assertTrue(session.currentUser().isEmpty());
        finish();
        assertEquals("Test Trener", screen);
        assertEquals(actor, session.currentUser().orElseThrow());
        flow.logout();
        assertTrue(session.currentUser().isEmpty());
        assertEquals("login", screen);
    }

    @Test void invalidCredentialsStayOnLogin() {
        actor = null;
        submit();
        finish();
        assertEquals("login", screen);
        assertFalse(message.isEmpty());
        assertEquals(0, reads);
        assertTrue(session.currentUser().isEmpty());
    }

    @Test void clientCannotOpenDesktop() {
        for (UserRole role : new UserRole[]{UserRole.CLIENT}) {
            actor = new AuthenticatedUser(8, role);
            submit();
            finish();
            assertTrue(session.currentUser().isEmpty());
            assertEquals("login", screen);
        }
        assertEquals(0, reads);
    }

    @Test void offlineDoesNotLeavePartialSessionAndRetryWorks() {
        offline = true;
        submit();
        finish();
        assertEquals("login", screen);
        assertFalse(message.contains("private"));
        assertTrue(session.currentUser().isEmpty());
        offline = false;
        submit();
        finish();
        assertEquals("Test Trener", screen);
    }

    @Test void emptyFieldsNeverCallDatabase() {
        flow.submit(" ", "abc");
        flow.submit("test@example.com", "");
        assertTrue(jobs.isEmpty());
        assertFalse(message.isEmpty());
    }

    @Test void doubleClickStartsOneRequest() {
        submit();
        submit();
        assertEquals(1, jobs.size());
        finish();
        assertEquals(1, reads);
    }

    @Test void lateSuccessAfterLogoutIsIgnoredEvenDuringNextAttempt() {
        submit();
        jobs.remove().run();
        flow.logout();
        actor = null;
        submit();
        callbacks.remove().run();
        assertTrue(session.currentUser().isEmpty());
        assertEquals("pending", screen);
        finish();
        assertEquals("login", screen);
    }

    @Test void closeDiscardsPendingResult() {
        submit();
        jobs.remove().run();
        flow.close();
        callbacks.remove().run();
        assertTrue(session.currentUser().isEmpty());
        assertNotEquals("Test Trener", screen);
    }

    private int writes;
    private boolean duplicate;
    private boolean revoked;

    public long createTrainer(AuthenticatedUser user, String first, String last, String email,
                              String password) throws SQLException {
        assertEquals(UserRole.ADMIN, user.role());
        writes++;
        if (revoked) throw new SecurityException();
        if (duplicate) throw new ba.fitnesspromjena.core.exception.DuplicateEmailException(
                new SQLException("Duplicate entry", "23000", 1062));
        return 9;
    }

    public void admin() { screen = "admin"; }
    public void saving() { screen = "saving"; }
    public void result(String text, boolean success) {
        screen = success ? "created" : "error";
        message = text;
    }

    private void loginAdmin() {
        actor = new AuthenticatedUser(3, UserRole.ADMIN);
        submit();
        finish();
        assertEquals("admin", screen);
        assertEquals(0, reads);
    }

    private int exports;
    public java.nio.file.Path backup(AuthenticatedUser user) throws SQLException {
        assertEquals(actor, user);
        exports++;
        if (revoked) throw new SecurityException();
        if (offline) throw new SQLException("PRIVATE");
        return java.nio.file.Path.of("test.sql");
    }
    public void backingUp() { screen = "exporting"; }
    public void backupResult(String text, boolean ok) {
        screen = ok ? "exported" : "failed";
        message = text;
    }

    @Test void adminBackupRunsOnceOffUiAndBlocksSave() {
        loginAdmin();
        flow.backup();
        flow.backup();
        save();
        assertEquals(1, jobs.size());
        assertEquals(0, exports);
        assertEquals("exporting", screen);
        finish();
        assertEquals(1, exports);
        assertEquals("test.sql", message);
        assertEquals("exported", screen);
        assertTrue(session.currentUser().isPresent());
    }

    @Test void guestsAndTrainersCannotStartBackup() {
        flow.backup();
        assertTrue(jobs.isEmpty());
        submit();
        finish();
        flow.backup();
        assertTrue(jobs.isEmpty());
        assertEquals(0, exports);
    }

    @Test void backupErrorIsSanitizedAndRetryWorks() {
        loginAdmin();
        offline = true;
        flow.backup();
        finish();
        assertEquals("failed", screen);
        assertFalse(message.contains("PRIVATE"));
        offline = false;
        flow.backup();
        finish();
        assertEquals("exported", screen);
    }

    @Test void revokedBackupSessionIsCleared() {
        loginAdmin();
        revoked = true;
        flow.backup();
        finish();
        assertTrue(session.currentUser().isEmpty());
        assertEquals("login", screen);
    }

    @Test void closingDiscardsLateBackupPath() {
        loginAdmin();
        flow.backup();
        jobs.remove().run();
        flow.close();
        callbacks.remove().run();
        assertNotEquals("test.sql", message);
    }

    private void save() {
        flow.createTrainer("Test", "Trener", "new@example.com", "test only", "test only");
    }

    @Test void adminCreatesOnceAndKeepsSession() {
        loginAdmin();
        save();
        save();
        assertEquals(1, jobs.size());
        finish();
        assertEquals(1, writes);
        assertEquals("created", screen);
        assertEquals(actor, session.currentUser().orElseThrow());
    }

    @Test void passwordMismatchDoesNotSubmit() {
        loginAdmin();
        flow.createTrainer("Test", "Trener", "new@example.com", "one", "two");
        assertEquals("error", screen);
        assertTrue(jobs.isEmpty());
    }

    @Test void duplicateAllowsCorrection() {
        loginAdmin();
        duplicate = true;
        save();
        finish();
        assertEquals("error", screen);
        assertTrue(message.contains("zauzeta"));
        assertTrue(session.currentUser().isPresent());
    }

    @Test void revokedAdminIsSignedOut() {
        loginAdmin();
        revoked = true;
        save();
        finish();
        assertTrue(session.currentUser().isEmpty());
        assertEquals("login", screen);
    }

    @Test void lateSaveDoesNotReopenAdminScreen() {
        loginAdmin();
        save();
        jobs.remove().run();
        flow.logout();
        callbacks.remove().run();
        assertEquals("login", screen);
        assertTrue(session.currentUser().isEmpty());
    }

    @Test void trainerCannotSubmitAdminForm() {
        submit();
        finish();
        save();
        assertTrue(jobs.isEmpty());
        assertEquals(0, writes);
    }
}
