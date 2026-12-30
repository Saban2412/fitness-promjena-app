package ba.fitnesspromjena.core.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InvitationPinTest {
    @Test void exactlySixAsciiDigitsIncludingLeadingZeros() {
        assertTrue(InvitationPin.valid("000042"));
        for (String invalid : new String[]{"", "12345", "1234567", "12345A", " 12345", "１２３４５６"})
            assertFalse(InvitationPin.valid(invalid));
        assertFalse(InvitationPin.valid(null));
        for (int i=0; i<100; i++) assertTrue(InvitationPin.valid(InvitationPin.generate()));
    }

    @Test void saltedProofIsBoundToTheInvitationAndAddress() {
        String scope = "invite:41:client@example.com";
        String encoded = InvitationPin.encode(scope, "000042");
        assertEquals(64, encoded.length());
        assertNotEquals(encoded, InvitationPin.encode(scope, "000042"));
        assertTrue(InvitationPin.matches(scope, "000042", encoded));
        assertFalse(InvitationPin.matches(scope, "000043", encoded));
        assertFalse(InvitationPin.matches("verify:41:client@example.com", "000042", encoded));
        assertFalse(InvitationPin.matches("invite:41:other@example.com", "000042", encoded));
    }
}
