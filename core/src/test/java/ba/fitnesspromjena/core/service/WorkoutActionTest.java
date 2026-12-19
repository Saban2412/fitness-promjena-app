package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.model.WorkoutAction;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static ba.fitnesspromjena.core.model.WorkoutAction.CANCEL;
import static ba.fitnesspromjena.core.model.WorkoutAction.COMPLETE;
import static ba.fitnesspromjena.core.model.WorkoutAction.START;
import static ba.fitnesspromjena.core.model.WorkoutAction.STOP;
import static ba.fitnesspromjena.core.model.WorkoutStatus.ASSIGNED;
import static ba.fitnesspromjena.core.model.WorkoutStatus.CANCELLED;
import static ba.fitnesspromjena.core.model.WorkoutStatus.COMPLETED;
import static ba.fitnesspromjena.core.model.WorkoutStatus.IN_PROGRESS;
import static ba.fitnesspromjena.core.model.WorkoutStatus.STOPPED;
import static org.junit.jupiter.api.Assertions.assertEquals;

class WorkoutActionTest {
    @Test void coversEveryActionAndDatabaseStatus() {
        var rules = Map.of(
                START, Map.of(ASSIGNED, IN_PROGRESS),
                COMPLETE, Map.of(IN_PROGRESS, COMPLETED),
                STOP, Map.of(IN_PROGRESS, STOPPED),
                CANCEL, Map.of(ASSIGNED, CANCELLED));
        for (var action : WorkoutAction.values()) {
            for (var status : WorkoutStatus.values()) {
                var expected = rules.get(action).get(status);
                assertEquals(expected != null, action.allows(status));
                if (expected != null) assertEquals(expected, action.to());
            }
        }
    }
}
