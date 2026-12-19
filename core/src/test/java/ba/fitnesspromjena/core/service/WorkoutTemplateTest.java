package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.model.WorkoutTemplate;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Item;
import ba.fitnesspromjena.core.model.WorkoutTemplate.Series;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WorkoutTemplateTest {
    @Test void validatesAndCopiesLists() {
        var entries = new ArrayList<>(List.of(new Series(12, null)));
        var item = new Item(1, 0, entries);
        entries.clear();
        var plan = new WorkoutTemplate(" Push ", "  ", List.of(item));
        assertEquals("Push", plan.name());
        assertNull(plan.description());
        assertEquals(1, item.sets().size());
        assertThrows(IllegalArgumentException.class, () -> new WorkoutTemplate(" ", null, List.of(item)));
        assertThrows(IllegalArgumentException.class, () -> new WorkoutTemplate("A", null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Item(1, 60, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Item(1, -1, item.sets()));
        assertThrows(IllegalArgumentException.class, () -> new Item(1, 0, Collections.nCopies(256, new Series(1,null))));
    }

    @Test void rejectsInvalidRepsAndWeightWithoutRounding() {
        assertThrows(IllegalArgumentException.class, () -> new Series(0, null));
        assertThrows(IllegalArgumentException.class, () -> new Series(65536, null));
        for (String invalid : List.of("-1", "10000", "1.234"))
            assertThrows(IllegalArgumentException.class, () -> new Series(1, new BigDecimal(invalid)));
        assertEquals(new BigDecimal("2.50"), new Series(8, new BigDecimal("2.5")).weightKg());
    }
}
