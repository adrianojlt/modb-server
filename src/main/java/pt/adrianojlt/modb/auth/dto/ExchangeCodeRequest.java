package pt.adrianojlt.modb.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ExchangeCodeRequest(
        @NotBlank(message = "Exchange code is required")
        String code,
        @Size(max = 32, message = "Device type must be at most 32 characters")
        String deviceType,
        @Size(max = 120, message = "Device name must be at most 120 characters")
        String deviceName) {
}
