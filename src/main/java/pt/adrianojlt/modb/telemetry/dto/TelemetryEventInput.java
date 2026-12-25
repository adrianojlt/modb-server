package pt.adrianojlt.modb.telemetry.dto;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TelemetryEventInput(
        @NotBlank(message = "eventType must not be blank")
        @Size(max = 64, message = "eventType must be at most 64 characters")
        String eventType,

        @NotBlank(message = "outcome must not be blank")
        String outcome,

        @Size(max = 255, message = "target must be at most 255 characters")
        String target,

        @Size(max = 64, message = "appVersion must be at most 64 characters")
        String appVersion,

        @NotBlank(message = "deviceType must not be blank")
        String deviceType,

        @NotBlank(message = "installId must not be blank")
        @Size(max = 64, message = "installId must be at most 64 characters")
        String installId,

        Long clientTimestampMs,

        JsonNode meta) {
}
