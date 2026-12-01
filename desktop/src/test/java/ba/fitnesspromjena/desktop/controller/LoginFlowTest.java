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

    @Test void wrongRolesDoNotReachHome() {
        for (UserRole role : new UserRole[]{UserRole.ADMIN, UserRole.CLIENT}) {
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
}
