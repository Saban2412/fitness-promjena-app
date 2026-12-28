package ba.fitnesspromjena.api;

import ba.fitnesspromjena.core.service.WorkoutMailService;
import ba.fitnesspromjena.core.util.TransactionManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods=false)
@EnableScheduling
@ConditionalOnProperty(name="fp.workout-mail.enabled", havingValue="true", matchIfMissing=true)
class ReminderScheduler {
    private static final System.Logger LOG = System.getLogger(ReminderScheduler.class.getName());
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy. 'u' HH:mm")
            .withZone(ZoneId.of("Europe/Sarajevo"));
    private final WorkoutMailService service;

    ReminderScheduler(TransactionManager tx, JavaMailSender smtp,
                      @Value("${fp.workout-mail.minutes:60}") int minutes) {
        service=new WorkoutMailService(tx,Clock.systemUTC(),minutes,mail -> smtp.send(message(mail)));
    }

    static SimpleMailMessage message(WorkoutMailService.Mail mail) {
        String subject=switch (mail.kind()) {
            case ASSIGNED -> "Dodijeljen ti je novi trening";
            case ASSIGNED_SOON -> "Novi trening počinje uskoro";
            case REMINDER -> "Podsjetnik na trening";
            case CANCELLED -> "Trening je otkazan";
        };
        String time=FORMAT.format(mail.scheduledUtc().toInstant(ZoneOffset.UTC));
        String sentence=switch (mail.kind()) {
            case CANCELLED -> "Trener je otkazao trening zakazan za " + time + ".";
            case ASSIGNED -> "Trener ti je dodijelio trening za " + time + ".";
            case ASSIGNED_SOON -> "Trener ti je dodijelio novi trening koji počinje " + time + ".";
            case REMINDER -> "Tvoj trening počinje " + time + ".";
        };
        var result=new SimpleMailMessage();
        result.setFrom("Fitness Promjena <treninzi@fitness-promjena.test>");
        result.setTo(mail.recipient());
        result.setSubject("Fitness Promjena · " + subject);
        result.setText(sentence + "\nVrijeme je prikazano za Sarajevo.\n\n"
                + "Detalje treninga #" + mail.workout() + " možeš provjeriti u aplikaciji Fitness Promjena.");
        return result;
    }

    @Scheduled(fixedDelayString="${fp.workout-mail.delay-ms:30000}", initialDelayString="${fp.workout-mail.initial-ms:5000}")
    void tick() {
        try {
            var counts=service.process();
            if (counts.sent()>0 || counts.failed()>0)
                LOG.log(counts.failed()>0 ? System.Logger.Level.WARNING : System.Logger.Level.INFO,
                        "Workout mail sent={0}, failed={1}",counts.sent(),counts.failed());
        } catch (SQLException | RuntimeException failure) {
            LOG.log(System.Logger.Level.WARNING,"Workout mail cycle unavailable. Next cycle will retry.");
        }
    }
}
