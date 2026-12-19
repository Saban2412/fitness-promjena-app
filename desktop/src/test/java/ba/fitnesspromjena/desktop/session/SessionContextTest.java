package ba.fitnesspromjena.desktop.session;

import ba.fitnesspromjena.core.model.UserRole;
import ba.fitnesspromjena.core.service.AccessPolicy;
import ba.fitnesspromjena.core.service.AuthenticatedUser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionContextTest {

    private final SessionContext session =
            new SessionContext();

    private final AuthenticatedUser trainer =
            new AuthenticatedUser(
                    7L,
                    UserRole.TRAINER
            );

    @Test
    void startsEmptyAndKeepsInstancesIndependent() {

        assertTrue(
                session.currentUser().isEmpty()
        );

        session.start(trainer);

        assertSame(
                trainer,
                session.currentUser().orElseThrow()
        );

        assertTrue(
                new SessionContext()
                        .currentUser()
                        .isEmpty()
        );
    }

    @Test
    void logoutRemovesAccessForNextCall() {

        session.start(trainer);

        session.clear();

        session.clear();

        assertThrows(
                AccessPolicy.AuthenticationRequiredException.class,
                () -> AccessPolicy.require(
                        session.currentUser().orElse(null),
                        AccessPolicy.Action.VIEW_TRAINER_HOME
                )
        );
    }

    @Test
    void requiresLogoutBeforeSwitchingAccounts() {

        AuthenticatedUser admin =
                new AuthenticatedUser(
                        8L,
                        UserRole.ADMIN
                );

        session.start(trainer);

        assertThrows(
                IllegalStateException.class,
                () -> session.start(admin)
        );

        assertSame(
                trainer,
                session.currentUser().orElseThrow()
        );

        session.clear();

        session.start(admin);

        assertSame(
                admin,
                session.currentUser().orElseThrow()
        );
    }

    @Test
    void refusesNullAndInvalidIdentity() {

        assertThrows(
                NullPointerException.class,
                () -> session.start(null)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> session.start(
                        new AuthenticatedUser(
                                -1L,
                                UserRole.TRAINER
                        )
                )
        );

        assertTrue(
                session.currentUser().isEmpty()
        );
    }
}