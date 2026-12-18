package ba.fitnesspromjena.core.model;

import java.time.LocalDateTime;

public enum UserStatus {
    PENDING, ACTIVE, BLOCKED;

    public UserStatus effective(LocalDateTime blockedUntil, LocalDateTime now) {
        return this == BLOCKED && blockedUntil != null && !blockedUntil.isAfter(now) ? ACTIVE : this;
    }
}
