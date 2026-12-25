package pt.adrianojlt.modb.admin.dto;

import java.time.Instant;
import java.util.List;

public record AdminUserItem(
        Long id,
        String email,
        String displayName,
        String role,
        Instant createdAt,
        Instant lastSeenAt,
        Instant lastSyncAt,
        long syncedSectionsCount,
        List<AdminSessionItem> sessions,
        List<AdminInstallSummary> installs) {
}
