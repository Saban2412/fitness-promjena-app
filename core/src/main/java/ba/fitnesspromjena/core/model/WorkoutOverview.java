package ba.fitnesspromjena.core.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record WorkoutOverview(long id, long clientId, String clientName, String name,
                              Instant scheduledAt, WorkoutStatus status) {
    public boolean active() {
        return status == WorkoutStatus.ASSIGNED || status == WorkoutStatus.IN_PROGRESS;
    }

    public record SetEntry(int number, int reps, BigDecimal weightKg) {}

    public record Movement(int position, String name, String description, String videoUrl,
                           int restSeconds, List<SetEntry> sets) {
        public Movement { sets = List.copyOf(sets); }
    }

    public record Details(WorkoutOverview workout, Instant startedAt, Instant finishedAt,
                          String notes, boolean stoppedByBlock, List<Movement> exercises) {
        public Details { exercises = List.copyOf(exercises); }
    }
}
