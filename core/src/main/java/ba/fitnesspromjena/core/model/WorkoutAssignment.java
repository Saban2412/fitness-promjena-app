package ba.fitnesspromjena.core.model;

import ba.fitnesspromjena.core.model.WorkoutTemplate.Saved;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

// The editable plan is independent of its optional persisted source.
public record WorkoutAssignment(long clientId, Instant scheduledAt, WorkoutTemplate plan,
                                Optional<Saved> source, Map<Long, Exercise> catalog) {
    public record Preview(Saved source, Map<Long, Exercise> catalog) {
        public Preview {
            Objects.requireNonNull(source);
            catalog = Map.copyOf(catalog);
        }
    }

    public WorkoutAssignment {
        if (clientId <= 0) throw new IllegalArgumentException("Odaberite klijenta.");
        if (scheduledAt == null || scheduledAt.isBefore(Instant.parse("1000-01-01T00:00:00Z"))
                || scheduledAt.isAfter(Instant.parse("9999-12-31T23:59:59.999Z")))
            throw new IllegalArgumentException("Neispravan datum treninga.");
        Objects.requireNonNull(source);
        Objects.requireNonNull(plan);
        var selected = new HashMap<Long, Exercise>();
        for (var item : plan.items()) {
            var exercise = catalog.get(item.exerciseId());
            if (exercise == null || exercise.archived() || exercise.id() != item.exerciseId())
                throw new IllegalArgumentException("Odaberite aktivnu vježbu iz kataloga.");
            selected.put(exercise.id(), exercise);
        }
        catalog = Map.copyOf(selected);
    }
}
