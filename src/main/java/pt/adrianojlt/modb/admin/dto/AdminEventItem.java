package pt.adrianojlt.modb.admin.dto;

import java.time.Instant;

import com.fasterxml.jackson.databind.JsonNode;

public record AdminEventItem(
        Long id,
        Instant createdAt,
        String eventType,
        String outcome,
        String target,
        String appVersion,
        String deviceType,
        String installId,
        String installName,
        boolean installConfirmed,
        Long userId,
        JsonNode meta) {
}
