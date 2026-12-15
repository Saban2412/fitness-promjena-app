package ba.fitnesspromjena.core.service;

import ba.fitnesspromjena.core.model.UserRole;

public record AuthenticatedUser(
        long id,
        UserRole role
) {
}