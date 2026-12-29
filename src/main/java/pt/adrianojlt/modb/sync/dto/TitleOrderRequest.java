package pt.adrianojlt.modb.sync.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** The ids can have any format, as the app can store titles without an IMDb ID. */
public record TitleOrderRequest(
        @NotNull(message = "ids is required")
        List<@NotBlank(message = "ids must not have empty values") String> ids) {
}
