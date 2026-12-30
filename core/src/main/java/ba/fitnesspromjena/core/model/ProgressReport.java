package ba.fitnesspromjena.core.model;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

public record ProgressReport(String client, String trainer, LocalDate from, LocalDate to,
                             List<WorkoutOverview> workouts, Measurements.Report measurements) {
    public static final ZoneId ZONE = ZoneId.of("Europe/Sarajevo");

    public ProgressReport {
        validatePeriod(from, to);
        workouts = List.copyOf(workouts);
    }

    public static void validatePeriod(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to) || from.getYear() < 1900 || to.getYear() > 9998)
            throw new IllegalArgumentException("Invalid report dates");
    }

    public long count(WorkoutStatus status) {
        return workouts.stream().filter(w -> w.status() == status).count();
    }

    public boolean empty() { return workouts.isEmpty() && measurements.history().isEmpty(); }

    @Override public String toString() { return "ProgressReport[redacted]"; }
}
