package pt.adrianojlt.modb.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record DevicePollRequest(
        @NotBlank(message = "Device code is required")
        String deviceCode) {
}
