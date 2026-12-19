package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.WorkoutOverview;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import ba.fitnesspromjena.desktop.controller.WorkoutFilter.View;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkoutFilterTest {
    private final ZoneId zone = ZoneId.of("Europe/Sarajevo");

    private WorkoutOverview row(WorkoutStatus status) {
        return new WorkoutOverview(15, 4, "Test Klijent", "Trening",
                Instant.parse("2026-12-19T23:30:00Z"), status);
    }

    @Test void partitionsEveryStatusAndFiltersByClient() {
        var active = new WorkoutFilter(4, View.ACTIVE, null, null, null);
        var history = new WorkoutFilter(4, View.HISTORY, null, null, null);
        var other = new WorkoutFilter(5, View.ALL, null, null, null);
        for (var status : WorkoutStatus.values()) {
            var value = row(status);
            boolean running = status == WorkoutStatus.ASSIGNED || status == WorkoutStatus.IN_PROGRESS;
            assertEquals(running, active.matches(value, zone));
            assertEquals(!running, history.matches(value, zone));
            assertFalse(other.matches(value, zone));
            for (var selected : WorkoutStatus.values()) {
                var filter = new WorkoutFilter(0, View.ALL, selected, null, null);
                assertEquals(status == selected, filter.matches(value, zone));
            }
        }
    }

    @Test void dateRangeUsesInclusiveLocalDates() {
        var date = LocalDate.of(2026, 12, 20);
        var value = row(WorkoutStatus.COMPLETED);
        var sameDay = new WorkoutFilter(0, View.ALL, null, date, date);
        assertTrue(sameDay.valid());
        assertTrue(sameDay.matches(value, zone));
        assertFalse(sameDay.matches(value, ZoneOffset.UTC));
        assertFalse(new WorkoutFilter(0, View.ALL, null, date.plusDays(1), null).matches(value, zone));
        assertFalse(new WorkoutFilter(0, View.ALL, null, null, date.minusDays(1)).matches(value, zone));
        assertFalse(new WorkoutFilter(0, View.ALL, null, date, date.minusDays(1)).valid());
    }
}
