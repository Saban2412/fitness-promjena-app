package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.model.ClientBlock;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import static ba.fitnesspromjena.core.model.UserStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class ClientBlockTest {
    @Test void exactBoundaryAndManualRelease() {
        var now = LocalDateTime.of(2027, 1, 1, 12, 0);
        var end = now.plusHours(2);
        var block = new ClientBlock(1, now, end, null, null, 0);
        assertEquals(BLOCKED, BLOCKED.effective(null, end));
        assertEquals(BLOCKED, BLOCKED.effective(end, end.minusNanos(1)));
        assertEquals(ACTIVE, BLOCKED.effective(end, end));
        assertEquals(PENDING, PENDING.effective(end, end));
        assertNull(block.endedAt(now));
        assertEquals(end, block.endedAt(end.plusHours(1)));
        var early = new ClientBlock(2, now, end, null, now.plusMinutes(30), 0);
        assertEquals(now.plusMinutes(30), early.endedAt(end));
    }

    @Test void privateReasonIsOptionalAndBounded() {
        assertNull(ClientBlock.normalize(" "));
        assertNull(ClientBlock.normalize(null));
        assertEquals("Pauza", ClientBlock.normalize(" Pauza "));
        assertEquals("č".repeat(255), ClientBlock.normalize("č".repeat(255)));
        assertThrows(IllegalArgumentException.class, () -> ClientBlock.normalize("a".repeat(256)));
        assertFalse(new ClientBlock(1, null, null, "privatno", null, 0).toString().contains("privatno"));
    }
}
