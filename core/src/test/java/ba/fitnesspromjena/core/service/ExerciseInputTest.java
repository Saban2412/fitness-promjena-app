package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.model.ExerciseInput;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExerciseInputTest {
    @Test void validatesForm() {
        var input = new ExerciseInput(" Čučanj ", "  ", null);
        assertEquals("Čučanj", input.name());
        assertNull(input.description());
        assertNull(input.videoUrl());
        assertThrows(IllegalArgumentException.class, () -> new ExerciseInput(" ", null, null));
        assertThrows(IllegalArgumentException.class, () -> new ExerciseInput("a".repeat(151), null, null));
        assertThrows(IllegalArgumentException.class, () -> new ExerciseInput("A", "č".repeat(32768), null));
    }

    @Test void checksVideoFormat() {
        for (String link : new String[]{"https://youtu.be/abcdefghijk", "https://www.youtube.com/watch?v=abcdefghijk"})
            assertEquals(link, new ExerciseInput("A", null, link).videoUrl());
        for (String link : new String[]{"https://youtube.com.example.org/watch?v=abcdefghijk",
                "http://youtu.be/abcdefghijk", "https://youtube.com/watch", "nije link"})
            assertThrows(IllegalArgumentException.class, () -> new ExerciseInput("A", null, link));
    }
}
