package pt.adrianojlt.modb.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        String email,
        @NotBlank(message = "Password is required")
        String password,
        @Size(max = 32, message = "Device type must be at most 32 characters")
        String deviceType,
        @Size(max = 120, message = "Device name must be at most 120 characters")
        String deviceName) {
}
