package ba.fitnesspromjena.desktop.controller;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

final class InvitationForm {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy. HH:mm:ss XXX");

    private InvitationForm() {}

    static boolean valid(String name) {
        return name != null && !name.isBlank() && name.strip().length() <= 100;
    }

    static String deadline(LocalDateTime utc, ZoneId zone) {
        return FORMAT.format(utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(zone));
    }
}
