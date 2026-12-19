package ba.fitnesspromjena.desktop.controller;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WorkoutTimeTest {
    private final ZoneId zone = ZoneId.of("Europe/Sarajevo");

    @Test void convertsToUtc() {
        assertEquals(Instant.parse("2026-12-20T17:30:00Z"),
                WorkoutTime.parse(LocalDate.of(2026, 12, 20), "18:30", zone));
        assertEquals(Instant.parse("2026-07-20T16:30:00Z"),
                WorkoutTime.parse(LocalDate.of(2026, 7, 20), "18:30", zone));
    }

    @Test void rejectsInvalidAndAmbiguousTimes() {
        assertThrows(IllegalArgumentException.class, () -> WorkoutTime.parse(null, "12:00", zone));
        assertThrows(IllegalArgumentException.class, () -> WorkoutTime.parse(LocalDate.now(), "24:00", zone));
        assertThrows(IllegalArgumentException.class, () -> WorkoutTime.parse(LocalDate.of(2026,3,29), "02:30", zone));
        assertThrows(IllegalArgumentException.class, () -> WorkoutTime.parse(LocalDate.of(2026,10,25), "02:30", zone));
    }
}
