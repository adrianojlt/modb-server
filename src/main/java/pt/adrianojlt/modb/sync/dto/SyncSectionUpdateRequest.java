package pt.adrianojlt.modb.sync.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

import jakarta.validation.constraints.NotNull;

/**
 * {@code baseUpdatedAt} is the {@code updatedAt} of the version the app started from, or 0 when it never saw one. It is
 * null in the apps that do not send it, and then the last write wins.
 */
public record SyncSectionUpdateRequest(
        @NotNull(message = "payload is required")
        JsonNode payload,

        Long clientUpdatedAt,

        @JsonDeserialize(using = StrictLongDeserializer.class)
        Long baseUpdatedAt) {
}
