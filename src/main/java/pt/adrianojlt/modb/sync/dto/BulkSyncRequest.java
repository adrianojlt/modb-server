package pt.adrianojlt.modb.sync.dto;

import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.NotNull;

public record BulkSyncRequest(
        @NotNull(message = "sections is required")
        Map<String, JsonNode> sections) {
}
