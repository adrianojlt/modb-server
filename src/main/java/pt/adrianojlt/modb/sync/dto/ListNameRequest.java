package pt.adrianojlt.modb.sync.dto;

import jakarta.validation.constraints.NotNull;

public record ListNameRequest(
        @NotNull(message = "name is required")
        String name) {
}
