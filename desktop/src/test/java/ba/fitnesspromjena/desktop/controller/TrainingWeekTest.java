package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.ClientSummary;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.model.WorkoutOverview;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TrainingWeekTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 28);
    private static final ZoneId ZONE = ZoneId.of("Europe/Sarajevo");

    private WorkoutOverview row(long id, String utc, WorkoutStatus status) {
        return new WorkoutOverview(id, 1, "Ime", "Trening", Instant.parse(utc), status);
    }

    @Test void localWeekAcrossNewYearExcludesCancelledAndSortsToday() {
        var first = row(1, "2026-12-27T23:00:00Z", WorkoutStatus.COMPLETED);
        var second = row(2, "2026-12-28T12:00:00Z", WorkoutStatus.IN_PROGRESS);
        var week = TrainingWeek.of(MONDAY, ZONE, List.of(
                new ClientSummary(1, "A", "B", UserStatus.ACTIVE),
                new ClientSummary(2, "C", "D", UserStatus.BLOCKED),
                new ClientSummary(3, "E", "F", UserStatus.PENDING)), List.of(
                second, first, row(3, "2026-12-27T22:59:59Z", WorkoutStatus.COMPLETED),
                row(4, "2026-12-28T10:00:00Z", WorkoutStatus.CANCELLED),
                row(5, "2027-01-03T22:59:59Z", WorkoutStatus.ASSIGNED),
                row(6, "2027-01-03T23:00:00Z", WorkoutStatus.COMPLETED)));
        assertEquals(List.of(first, second), week.agenda());
        assertEquals(1, week.activeClients());
        assertEquals(1, week.completed());
        assertEquals(List.of(2,0,0,0,0,0,1), week.daily());
    }

    @Test void emptyTrainerHasSevenEmptyDays() {
        var week = TrainingWeek.of(MONDAY, ZONE, List.of(), List.of());
        assertTrue(week.agenda().isEmpty());
        assertEquals(List.of(0,0,0,0,0,0,0), week.daily());
        assertEquals(0, week.completed());
    }
}
