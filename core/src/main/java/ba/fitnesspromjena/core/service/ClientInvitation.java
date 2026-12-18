package ba.fitnesspromjena.core.service;

import java.time.LocalDateTime;

/** Only the issuing trainer receives the clear code. The expiry is UTC. */
public record ClientInvitation(long clientId, String code, LocalDateTime expiresAt) {
    @Override public String toString() {
        return "ClientInvitation[clientId=" + clientId + ", expiresAt=" + expiresAt + "]";
    }
}
