package pt.adrianojlt.modb.sync.dto;

import com.fasterxml.jackson.databind.JsonNode;

public record SyncSectionPayload(
        JsonNode payload,
        long updatedAt) {
}
