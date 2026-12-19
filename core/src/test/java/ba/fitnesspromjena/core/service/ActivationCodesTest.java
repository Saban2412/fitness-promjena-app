package ba.fitnesspromjena.core.service;

import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActivationCodesTest {
    @Test void codeBindsClientAndUsesFreshRandomness() {
        String a = ActivationCodes.issue(42);
        String b = ActivationCodes.issue(42);
        assertNotEquals(a, b);
        assertEquals(42, ActivationCodes.clientId(a));
        String hash = ActivationCodes.hash(a);
        assertTrue(hash.matches("[a-f0-9]{64}"));
        assertTrue(ActivationCodes.matches(a, hash));
        assertFalse(ActivationCodes.matches("41" + a.substring(2), hash));
    }

    @Test void malformedCodesAreRejectedWithoutThrowing() {
        assertEquals(0, ActivationCodes.clientId(null));
        for (String s : new String[]{"", "1.bad", "0." + "a".repeat(32), "42." + "!".repeat(32),
                "9223372036854775808." + "a".repeat(32), "1".repeat(256)}) {
            assertEquals(0, ActivationCodes.clientId(s));
        }
    }

    @Test void logsDoNotRevealSecret() {
        var invite = new ClientInvitation(17, ActivationCodes.issue(17), LocalDateTime.now());
        assertFalse(invite.toString().contains(invite.code()));
    }
}
