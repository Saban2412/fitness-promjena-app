package ba.fitnesspromjena.desktop.controller;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TemplateFieldsTest {
    @Test void decimalCommaAndPointAreEquivalent() {
        assertEquals(new BigDecimal("72.50"), TemplateFields.weight(" 72,50 "));
        assertEquals(TemplateFields.weight("2.5"), TemplateFields.weight("2,5"));
        assertNull(TemplateFields.weight(" "));
        assertThrows(IllegalArgumentException.class, () -> TemplateFields.weight("1.001"));
        assertThrows(IllegalArgumentException.class, () -> TemplateFields.weight("-1"));
        assertThrows(IllegalArgumentException.class, () -> TemplateFields.number("8-10", "Broj"));
    }
}
