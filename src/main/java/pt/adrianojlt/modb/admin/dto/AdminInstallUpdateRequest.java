package pt.adrianojlt.modb.admin.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdminInstallUpdateRequest(
        @Size(max = 120, message = "label must be at most 120 characters")
        String label,

        @NotNull(message = "confirmed must not be null")
        Boolean confirmed) {
}
