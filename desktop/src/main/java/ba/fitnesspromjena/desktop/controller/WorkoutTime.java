package ba.fitnesspromjena.desktop.controller;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;

final class WorkoutTime {
    private WorkoutTime() {}

    static Instant parse(LocalDate day, String time, ZoneId zone) {
        if (day == null) throw new IllegalArgumentException("Odaberite datum.");
        LocalDateTime local;
        try {
            local = day.atTime(LocalTime.parse(time.strip(),
                    DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT)));
        } catch (DateTimeException invalid) {
            throw new IllegalArgumentException("Upišite vrijeme u formatu HH:mm, npr. 18:30.");
        }
        var offsets = zone.getRules().getValidOffsets(local);
        if (offsets.size() != 1)
            throw new IllegalArgumentException("Zbog pomjeranja sata odaberite drugo vrijeme.");
        return local.toInstant(offsets.getFirst());
    }
}
