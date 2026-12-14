package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.model.WorkoutAction;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import org.junit.jupiter.api.Test;
import java.util.Map;

import static ba.fitnesspromjena.core.model.WorkoutAction.*;
import static ba.fitnesspromjena.core.model.WorkoutStatus.*;
import static org.junit.jupiter.api.Assertions.*;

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
