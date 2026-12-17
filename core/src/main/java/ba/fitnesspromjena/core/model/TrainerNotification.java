package ba.fitnesspromjena.core.model;

import java.time.Instant;

public record TrainerNotification(long id, String type, String title, String body,
                                  Long workoutId, Instant createdAt, Instant readAt) {
    public boolean unread() { return readAt == null; }
}
