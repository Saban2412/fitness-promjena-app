package ba.fitnesspromjena.desktop.controller;

import java.math.BigDecimal;

final class TemplateFields {
    private TemplateFields() {}

    static int number(String value, String field) {
        String text = value.strip();
        if (!text.matches("[0-9]{1,5}"))
            throw new IllegalArgumentException(field + " mora biti cijeli broj do 65535.");
        return Integer.parseInt(text);
    }

    static BigDecimal weight(String value) {
        if (value.isBlank()) return null;
        String text = value.strip().replace(',', '.');
        if (!text.matches("[0-9]{1,4}([.][0-9]{1,2})?"))
            throw new IllegalArgumentException("Unesite kg do 9999,99 ili ostavite prazno.");
        return new BigDecimal(text);
    }
}
