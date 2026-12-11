package ba.fitnesspromjena.core.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.List;

// List order is persisted as one-based position and set_no.
public record WorkoutTemplate(String name, String description, List<Item> items) {
    public WorkoutTemplate {
        name = name == null ? "" : name.strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 150)
            throw new IllegalArgumentException("Unesite naziv šablona do 150 znakova.");
        description = description == null || description.isBlank() ? null : description.strip();
        if (description != null && description.getBytes(StandardCharsets.UTF_8).length > 65535)
            throw new IllegalArgumentException("Opis šablona je predug.");
        if (items == null || items.isEmpty() || items.size() > 65535)
            throw new IllegalArgumentException("Šablon mora sadržavati 1–65535 vježbi.");
        items = List.copyOf(items);
    }

    public record Item(long exerciseId, int restSeconds, List<Series> sets) {
        public Item {
            if (exerciseId <= 0) throw new IllegalArgumentException("Odaberite vježbu.");
            if (restSeconds < 0 || restSeconds > 65535)
                throw new IllegalArgumentException("Odmor mora biti između 0 i 65535 sekundi.");
            if (sets == null || sets.isEmpty() || sets.size() > 255)
                throw new IllegalArgumentException("Vježba mora imati 1–255 serija.");
            sets = List.copyOf(sets);
        }
    }

    public record Series(int reps, BigDecimal weightKg) {
        public Series {
            if (reps < 1 || reps > 65535)
                throw new IllegalArgumentException("Broj ponavljanja mora biti između 1 i 65535.");
            if (weightKg != null) {
                if (weightKg.signum() < 0 || weightKg.compareTo(new BigDecimal("9999.99")) > 0)
                    throw new IllegalArgumentException("Težina mora biti između 0 i 9999,99 kg.");
                try {
                    weightKg = weightKg.setScale(2, RoundingMode.UNNECESSARY);
                } catch (ArithmeticException invalid) {
                    throw new IllegalArgumentException("Težina može imati najviše dvije decimale.");
                }
            }
        }
    }

    public record Summary(long id, String name) {}
    public record Saved(long id, WorkoutTemplate data) {}
}
