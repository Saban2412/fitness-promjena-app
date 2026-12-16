package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.WorkoutOverview;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import java.time.LocalDate;
import java.time.ZoneId;

record WorkoutFilter(long clientId, View view, WorkoutStatus status, LocalDate from, LocalDate until) {
    enum View { ALL, ACTIVE, HISTORY }

    boolean valid() {
        return from == null || until == null || !until.isBefore(from);
    }

    boolean matches(WorkoutOverview row, ZoneId zone) {
        if (clientId != 0 && row.clientId() != clientId) return false;
        if (view == View.ACTIVE && !row.active() || view == View.HISTORY && row.active()) return false;
        if (status != null && row.status() != status) return false;
        LocalDate day = row.scheduledAt().atZone(zone).toLocalDate();
        return (from == null || !day.isBefore(from)) && (until == null || !day.isAfter(until));
    }
}
