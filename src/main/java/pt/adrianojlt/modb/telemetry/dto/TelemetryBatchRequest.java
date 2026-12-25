package pt.adrianojlt.modb.telemetry.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TelemetryBatchRequest(
        @NotNull(message = "events must not be null")
        @Size(min = 1, max = 50, message = "events must contain between 1 and 50 items")
        List<@NotNull(message = "event entry must not be null") @Valid TelemetryEventInput> events) {
}
