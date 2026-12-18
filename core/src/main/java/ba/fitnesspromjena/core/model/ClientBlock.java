package ba.fitnesspromjena.core.model;

import java.time.LocalDateTime;
import java.util.List;

// Trainer-only data. Never expose reasons in client responses or notifications.
public record ClientBlock(long id, LocalDateTime started, LocalDateTime until, String reason,
                          LocalDateTime released, int stopped) {
    public LocalDateTime endedAt(LocalDateTime now) {
        if (released != null) return released;
        return until != null && !until.isAfter(now) ? until : null;
    }

    public static String normalize(String reason) {
        if (reason == null || reason.isBlank()) return null;
        String value = reason.strip();
        if (value.codePointCount(0, value.length()) > 255)
            throw new IllegalArgumentException("Razlog može imati najviše 255 znakova.");
        return value;
    }

    public record Overview(ClientProfile profile, List<ClientBlock> history, LocalDateTime asOf, int running) {
        public Overview { history = List.copyOf(history); }
    }

    @Override public String toString() { return "ClientBlock[id=" + id + "]"; }
}
