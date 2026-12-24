package ba.fitnesspromjena.core.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public final class Questionnaire {
    private Questionnaire() {}

    public record Status(long version, Instant submittedAt, Instant reviewedAt) {}
    public record Entry(Status status, Answers answers, Instant consentAt) {
        @Override public String toString() { return "Entry[redacted]"; }
    }

    public record Answers(LocalDate birthDate, int heightCm, BigDecimal weightKg,
                          String goal, String goalOther, String experience, int daysPerWeek,
                          List<String> days, int minutes, String location, List<String> equipment,
                          String equipmentOther, String allergies, String notes,
                          Boolean heart, Boolean chest, Boolean dizziness, Boolean joints,
                          Boolean medication, Boolean other, String limitations, boolean consent) {
        public Answers {
            goalOther = clean(goalOther, 255);
            equipmentOther = clean(equipmentOther, 255);
            allergies = clean(allergies, 2000);
            notes = clean(notes, 2000);
            limitations = clean(limitations, 2000);
            if (birthDate == null || birthDate.getYear() < 1900 || heightCm < 100 || heightCm > 250
                    || weightKg != null && (weightKg.scale() > 2 || weightKg.compareTo(BigDecimal.valueOf(20)) < 0
                    || weightKg.compareTo(BigDecimal.valueOf(400)) > 0)
                    || goal == null || !Set.of("FAT_LOSS","MUSCLE_GAIN","BODY_RECOMPOSITION","STRENGTH",
                        "CONDITIONING","HEALTH_MOBILITY","MAINTENANCE","OTHER").contains(goal)
                    || "OTHER".equals(goal) && goalOther == null
                    || experience == null || !Set.of("BEGINNER","INTERMEDIATE","ADVANCED").contains(experience)
                    || daysPerWeek < 1 || daysPerWeek > 7 || !Set.of(30,45,60,90).contains(minutes)
                    || location == null || !Set.of("HOME","GYM","OUTDOOR","MIXED").contains(location)
                    || heart == null || chest == null || dizziness == null || joints == null
                    || medication == null || other == null || !consent) throw new IllegalArgumentException();
            days = choices(days, Set.of("MON","TUE","WED","THU","FRI","SAT","SUN"));
            equipment = choices(equipment, Set.of("DUMBBELLS","BARBELL","BENCH","BANDS","MACHINES","PULLUP"));
        }

        private static List<String> choices(List<String> values, Set<String> allowed) {
            if (values == null || values.size() > allowed.size()
                    || values.stream().anyMatch(v -> v == null || !allowed.contains(v))
                    || values.stream().distinct().count() != values.size()) throw new IllegalArgumentException();
            return List.copyOf(values);
        }

        private static String clean(String text, int limit) {
            if (text == null || text.isBlank()) return null;
            if (text.length() > limit) throw new IllegalArgumentException();
            return text.strip();
        }

        public boolean warning() { return heart || chest || dizziness || joints || medication || other; }
        @Override public String toString() { return "Answers[redacted]"; }
    }
}
