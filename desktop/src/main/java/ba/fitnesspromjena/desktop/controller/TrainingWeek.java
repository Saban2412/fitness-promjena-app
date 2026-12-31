package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.ClientSummary;
import ba.fitnesspromjena.core.model.UserStatus;
import ba.fitnesspromjena.core.model.WorkoutOverview;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

record TrainingWeek(LocalDate today, long activeClients, List<WorkoutOverview> agenda,
                    List<Integer> daily, int completed) {
    static TrainingWeek of(LocalDate today, ZoneId zone, List<ClientSummary> clients, List<WorkoutOverview> rows) {
        var monday = today.with(DayOfWeek.MONDAY);
        var days = new ArrayList<>(java.util.Collections.nCopies(7, 0));
        var agenda = new ArrayList<WorkoutOverview>();
        int completed = 0;
        for (var row : rows) {
            if (row.status() == WorkoutStatus.CANCELLED) continue;
            var date = row.scheduledAt().atZone(zone).toLocalDate();
            long index = date.toEpochDay() - monday.toEpochDay();
            if (index < 0 || index > 6) continue;
            days.set((int) index, days.get((int) index) + 1);
            if (row.status() == WorkoutStatus.COMPLETED) completed++;
            if (date.equals(today)) agenda.add(row);
        }
        agenda.sort(Comparator.comparing(WorkoutOverview::scheduledAt).thenComparingLong(WorkoutOverview::id));
        return new TrainingWeek(today, clients.stream().filter(c -> c.status() == UserStatus.ACTIVE).count(),
                List.copyOf(agenda), List.copyOf(days), completed);
    }
}
