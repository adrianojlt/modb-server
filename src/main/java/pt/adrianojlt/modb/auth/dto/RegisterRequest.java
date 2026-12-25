package pt.adrianojlt.modb.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        @Size(max = 255, message = "Email must be at most 255 characters")
        String email,
        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 128, message = "Password must be between 8 and 128 characters")
        String password,
        @Size(max = 120, message = "Display name must be at most 120 characters")
        String displayName,
        @Size(max = 32, message = "Device type must be at most 32 characters")
        String deviceType,
        @Size(max = 120, message = "Device name must be at most 120 characters")
        String deviceName) {
}
