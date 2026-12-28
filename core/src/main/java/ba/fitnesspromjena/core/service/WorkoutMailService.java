package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.dao.JdbcWorkoutMailDao;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

public final class WorkoutMailService {
    public enum Kind { ASSIGNED, REMINDER, ASSIGNED_SOON, CANCELLED }
    public record Mail(long workout, String recipient, LocalDateTime scheduledUtc, Kind kind) {
        @Override public String toString() { return "WorkoutMail[" + kind + "]"; }
    }
    public record Counts(int sent, int failed) {}
    @FunctionalInterface public interface Sender { void send(Mail mail); }

    private final JdbcWorkoutMailDao dao = new JdbcWorkoutMailDao();
    private final TransactionManager tx;
    private final Clock clock;
    private final int minutes;
    private final Sender sender;

    public WorkoutMailService(TransactionManager tx, Clock clock, int minutes, Sender sender) {
        if (minutes<1 || minutes>1440) throw new IllegalArgumentException("Reminder minutes must be 1–1440");
        this.tx=tx;
        this.clock=clock.withZone(ZoneOffset.UTC);
        this.minutes=minutes;
        this.sender=sender;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }

    public Counts process() throws SQLException {
        var start=now();
        long after=0;
        int sent=0, failed=0;
        while (true) {
            long cursor=after;
            var batch=tx.execute(c -> dao.candidates(c,start,start.plusMinutes(minutes),cursor));
            for (var item:batch) {
                after=item.workout();
                try {
                    if (deliver(item)) sent++;
                } catch (SQLException | RuntimeException failure) {
                    // TransactionManager rolls the pending flags back. Try again in the next cycle.
                    failed++;
                }
            }
            if (batch.size()<100) return new Counts(sent,failed);
        }
    }

    private boolean deliver(JdbcWorkoutMailDao.Candidate item) throws SQLException {
        return tx.execute(c -> {
            var email=dao.lockEmail(c,item.client(),now());
            if (email.isEmpty() || email.get().isBlank()) return false;
            var slot=dao.lockSlot(c,item).orElse(null);
            var time=now();
            if (slot==null || !slot.time().isAfter(time)) return false;
            boolean reminder=!slot.cancelled() && !slot.reminded() && !slot.time().isAfter(time.plusMinutes(minutes));
            boolean event=dao.markEvent(c,item,slot.cancelled(),time);
            if (!event && !reminder) return false;
            if (reminder) dao.markReminder(c,item,time);
            Kind kind=slot.cancelled() ? Kind.CANCELLED : !reminder ? Kind.ASSIGNED
                    : event ? Kind.ASSIGNED_SOON : Kind.REMINDER;
            sender.send(new Mail(item.workout(),email.get(),slot.time(),kind));
            return true;
        });
    }
}
