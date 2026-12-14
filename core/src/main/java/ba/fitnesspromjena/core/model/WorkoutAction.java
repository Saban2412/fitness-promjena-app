package ba.fitnesspromjena.core.model;

import static ba.fitnesspromjena.core.model.WorkoutStatus.*;

public enum WorkoutAction {
    START(ASSIGNED, IN_PROGRESS),
    COMPLETE(IN_PROGRESS, COMPLETED),
    STOP(IN_PROGRESS, STOPPED),
    CANCEL(ASSIGNED, CANCELLED);

    private final WorkoutStatus from;
    private final WorkoutStatus to;

    WorkoutAction(WorkoutStatus from, WorkoutStatus to) {
        this.from = from;
        this.to = to;
    }

    public WorkoutStatus from() { return from; }
    public WorkoutStatus to() { return to; }

    public boolean allows(WorkoutStatus current) {
        return current == from;
    }
}
