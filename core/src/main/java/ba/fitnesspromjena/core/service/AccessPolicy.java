package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.model.UserRole;

public final class AccessPolicy {

    private AccessPolicy() {
    }

    public enum Action {
        VIEW_TRAINER_HOME,
        CREATE_TRAINER,
        CREATE_CLIENT,
        VIEW_CLIENTS,
        MANAGE_CLIENT_ACCESS,
        MANAGE_EXERCISES,
        MANAGE_TEMPLATES,
        ASSIGN_WORKOUT,
        VIEW_WORKOUTS,
        VIEW_NOTIFICATIONS,
        EXECUTE_WORKOUT,
        SUBMIT_QUESTIONNAIRE,
        CLIENT_MEASUREMENTS,
        TRAINER_MEASUREMENTS,
        EXPORT_PROGRESS,
        ASSIGN_NUTRITION,
        READ_NUTRITION,
        CANCEL_WORKOUT,
        RUN_BACKUP
    }

    public static AuthenticatedUser require(
            AuthenticatedUser actor,
            Action action
    ) {

        if (actor == null) {
            throw new AuthenticationRequiredException();
        }

        if (actor.id() <= 0
                || actor.role() == null
                || action == null) {

            throw new AccessDeniedException();
        }

        boolean allowed = switch (action) {

            case ASSIGN_NUTRITION, EXPORT_PROGRESS, TRAINER_MEASUREMENTS, VIEW_TRAINER_HOME, CREATE_CLIENT, VIEW_CLIENTS, MANAGE_CLIENT_ACCESS, MANAGE_EXERCISES, MANAGE_TEMPLATES,
                    ASSIGN_WORKOUT, VIEW_WORKOUTS, VIEW_NOTIFICATIONS, CANCEL_WORKOUT ->
                    actor.role() == UserRole.TRAINER;

            case READ_NUTRITION, CLIENT_MEASUREMENTS, EXECUTE_WORKOUT, SUBMIT_QUESTIONNAIRE -> actor.role() == UserRole.CLIENT;

            case CREATE_TRAINER, RUN_BACKUP ->
                    actor.role() == UserRole.ADMIN;
        };

        if (!allowed) {
            throw new AccessDeniedException();
        }

        return actor;
    }

    public static final class AuthenticationRequiredException
            extends SecurityException {

        public AuthenticationRequiredException() {
            super("Sign-in required.");
        }
    }

    public static final class AccessDeniedException
            extends SecurityException {

        public AccessDeniedException() {
            super("Access denied.");
        }
    }
}