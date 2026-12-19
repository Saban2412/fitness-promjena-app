package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.model.Exercise;
import ba.fitnesspromjena.core.model.WorkoutAssignment;
import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Item;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Saved;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Series;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkoutAssignmentTest {
    private final Item first = new Item(1, 60, List.of(new Series(12, null)));
    private final Item second = new Item(2, 90, List.of(new Series(8, null)));
    private final WorkoutTemplate plan = new WorkoutTemplate(" Test ", " ", List.of(first));
    private final Exercise a = new Exercise(1, "A", null, null, false);
    private final Exercise b = new Exercise(2, "B", null, null, false);

    @Test void directWorkoutUsesOnlySelectedExercises() {
        var request = new WorkoutAssignment(3, Instant.EPOCH, plan, Optional.empty(), Map.of(1L, a, 2L, b));
        assertTrue(request.source().isEmpty());
        assertEquals("Test", request.plan().name());
        assertNull(request.plan().description());
        assertEquals(Map.of(1L, a), request.catalog());
    }

    @Test void templateIsIndependentFromFinalSelection() {
        var edited = new Item(1, 0, List.of(new Series(10, null), new Series(8, null)));
        var draft = new WorkoutTemplate("Novi", "Opis", List.of(second, edited));
        var request = new WorkoutAssignment(3, Instant.EPOCH, draft, Optional.of(new Saved(42, plan)),
                Map.of(1L, a, 2L, b));
        assertEquals(List.of(second, edited), request.plan().items());
        assertEquals(List.of(first), request.source().orElseThrow().data().items());
    }

    @Test void rejectsMissingAndInactiveSelections() {
        assertThrows(IllegalArgumentException.class, () -> new WorkoutTemplate("", null, List.of(first)));
        assertThrows(IllegalArgumentException.class, () -> new WorkoutTemplate("Test", null, List.of()));
        assertThrows(IllegalArgumentException.class, () ->
                new WorkoutAssignment(3, Instant.EPOCH, plan, Optional.empty(), Map.of()));
        assertThrows(IllegalArgumentException.class, () ->
                new WorkoutAssignment(3, Instant.EPOCH, plan, Optional.empty(),
                        Map.of(1L, new Exercise(1, "A", null, null, true))));
    }
}
