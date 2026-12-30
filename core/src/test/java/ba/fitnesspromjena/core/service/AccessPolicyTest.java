package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.model.UserRole;
import org.junit.jupiter.api.Test;
import static ba.fitnesspromjena.core.service.AccessPolicy.AccessDeniedException;
import static ba.fitnesspromjena.core.service.AccessPolicy.Action;
import static ba.fitnesspromjena.core.service.AccessPolicy.AuthenticationRequiredException;
import static ba.fitnesspromjena.core.service.AccessPolicy.require;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AccessPolicyTest {

    @Test
    void checksAllRolesForEveryAction() {

        for (Action action : Action.values()) {

            for (UserRole role : UserRole.values()) {

                AuthenticatedUser actor =
                        new AuthenticatedUser(1L, role);

                boolean permit = switch (role) {

                    case ADMIN ->
                            action == Action.CREATE_TRAINER
                                    || action == Action.RUN_BACKUP;

                    case TRAINER ->
                            action == Action.VIEW_TRAINER_HOME
                                    || action == Action.CREATE_CLIENT
                                    || action == Action.VIEW_CLIENTS
                                    || action == Action.MANAGE_CLIENT_ACCESS
                                    || action == Action.MANAGE_EXERCISES
                                    || action == Action.MANAGE_TEMPLATES
                                    || action == Action.ASSIGN_WORKOUT
                                    || action == Action.VIEW_WORKOUTS
                                    || action == Action.VIEW_NOTIFICATIONS
                                    || action == Action.CANCEL_WORKOUT || action == Action.TRAINER_MEASUREMENTS
                                    || action == Action.EXPORT_PROGRESS || action == Action.ASSIGN_NUTRITION;

                    case CLIENT -> action == Action.EXECUTE_WORKOUT || action == Action.SUBMIT_QUESTIONNAIRE || action == Action.CLIENT_MEASUREMENTS
                            || action == Action.READ_NUTRITION;
                };

                if (permit) {

                    assertSame(
                            actor,
                            require(actor, action)
                    );

                } else {

                    assertThrows(
                            AccessDeniedException.class,
                            () -> require(actor, action),
                            role + " / " + action
                    );
                }
            }
        }
    }

    @Test
    void rejectsAnonymousCalls() {

        for (Action action : Action.values()) {

            assertThrows(
                    AuthenticationRequiredException.class,
                    () -> require(null, action)
            );
        }
    }

    @Test
    void rejectsInvalidIdentitiesAndMissingActions() {

        assertThrows(
                AccessDeniedException.class,
                () -> require(
                        new AuthenticatedUser(
                                0L,
                                UserRole.ADMIN
                        ),
                        Action.RUN_BACKUP
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> require(
                        new AuthenticatedUser(1L, null),
                        Action.RUN_BACKUP
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> require(
                        new AuthenticatedUser(
                                1L,
                                UserRole.ADMIN
                        ),
                        null
                )
        );
    }
}