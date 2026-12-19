package ba.fitnesspromjena.core.model;

import java.time.LocalDateTime;

public record ClientProfile(ClientSummary client, String email, LocalDateTime createdAt,
                            LocalDateTime questionnaireCompletedAt) {}
