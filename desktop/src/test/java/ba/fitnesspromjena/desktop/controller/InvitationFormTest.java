package ba.fitnesspromjena.desktop.controller;

import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.time.ZoneId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InvitationFormTest {
    @Test void followsAccountNameLimits() {
        assertFalse(InvitationForm.valid(null));
        assertFalse(InvitationForm.valid("  "));
        assertTrue(InvitationForm.valid(" Šarić "));
        assertTrue(InvitationForm.valid("a".repeat(100)));
        assertFalse(InvitationForm.valid("a".repeat(101)));
    }

    @Test void convertsUtcUsingOffsetAtExpiry() {
        var zone = ZoneId.of("Europe/Sarajevo");
        assertEquals("20.12.2026. 00:30:00 +01:00",
                InvitationForm.deadline(LocalDateTime.of(2026, 12, 19, 23, 30), zone));
        assertEquals("02.07.2026. 01:30:00 +02:00",
                InvitationForm.deadline(LocalDateTime.of(2026, 7, 1, 23, 30), zone));
    }
}
