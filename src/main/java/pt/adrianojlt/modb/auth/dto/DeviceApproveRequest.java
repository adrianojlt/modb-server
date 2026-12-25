package pt.adrianojlt.modb.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record DeviceApproveRequest(
        @NotBlank(message = "User code is required")
        String userCode) {
}
