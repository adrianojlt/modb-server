package pt.adrianojlt.modb.sync.dto;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.NotNull;

public record SyncSectionUpdateRequest(
        @NotNull(message = "payload is required")
        JsonNode payload,

        Long clientUpdatedAt) {
}
