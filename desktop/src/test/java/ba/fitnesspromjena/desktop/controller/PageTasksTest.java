package ba.fitnesspromjena.desktop.controller;

import org.junit.jupiter.api.Test;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

class PageTasksTest {
    @Test void oldResultsCannotReplaceNewSelectionOrSurviveLogout() {
        var ui = new ArrayDeque<Runnable>();
        var events = new ArrayList<String>();
        var tasks = new PageTasks(Runnable::run, ui::add, () -> events.add("denied"));
        tasks.submit(() -> "first", events::add, () -> fail());
        tasks.submit(() -> "second", events::add, () -> fail());
        ui.removeLast().run();
        ui.removeFirst().run();
        assertEquals(java.util.List.of("second"), events);
        tasks.submit(() -> "after logout", events::add, () -> fail());
        tasks.close();
        ui.removeFirst().run();
        assertEquals(1, events.size());
    }

    @Test void deniedAccessAndConnectionErrorsHaveDifferentOutcomes() {
        var events = new ArrayList<String>();
        var tasks = new PageTasks(Runnable::run, Runnable::run, () -> events.add("denied"));
        tasks.submit(() -> { throw new SQLException(); }, v -> fail(), () -> events.add("retry"));
        tasks.submit(() -> { throw new SecurityException(); }, v -> fail(), () -> fail());
        assertEquals(java.util.List.of("retry", "denied"), events);
    }
}
