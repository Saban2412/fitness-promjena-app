package ba.fitnesspromjena.desktop.session;

import ba.fitnesspromjena.core.service.AuthenticatedUser;

import java.util.Objects;
import java.util.Optional;

public final class SessionContext {

    private AuthenticatedUser current;

    public Optional<AuthenticatedUser> currentUser() {

        return Optional.ofNullable(current);
    }

    public void start(AuthenticatedUser verified) {

        Objects.requireNonNull(
                verified,
                "Verified identity required."
        );

        if (verified.id() <= 0
                || verified.role() == null) {

            throw new IllegalArgumentException(
                    "Invalid identity."
            );
        }

        if (current != null) {

            throw new IllegalStateException(
                    "Sign out before starting another session."
            );
        }

        current = verified;
    }

    public void clear() {

        current = null;
    }
}