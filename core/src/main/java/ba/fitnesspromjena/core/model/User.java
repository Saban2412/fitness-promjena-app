package ba.fitnesspromjena.core.model;

import java.time.LocalDateTime;
import java.util.Objects;

public record User(
        Long id,
        UserRole role,
        String firstName,
        String lastName,
        String email,
        LocalDateTime emailVerifiedAt,
        String passwordHash,
        UserStatus status,
        LocalDateTime blockedUntil,
        String blockReason,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public User {
        Objects.requireNonNull(role, "Role is required.");
        Objects.requireNonNull(firstName, "First name is required.");
        Objects.requireNonNull(lastName, "Last name is required.");
        Objects.requireNonNull(status, "Status is required.");
    }

    @Override
    public String toString() {
        return "User[id=" + id
                + ", role=" + role
                + ", status=" + status
                + "]";
    }
}