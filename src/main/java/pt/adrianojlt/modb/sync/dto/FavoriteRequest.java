package pt.adrianojlt.modb.sync.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record FavoriteRequest(
        @NotBlank(message = "title is required")
        @Size(max = 300, message = "title must be at most 300 characters")
        String title,

        @NotNull(message = "year is required")
        @Size(max = 20, message = "year must be at most 20 characters")
        String year,

        @NotNull(message = "type is required")
        @Pattern(regexp = "movie|series", message = "type must be movie or series")
        String type,

        @Size(max = 500, message = "poster must be at most 500 characters")
        @Pattern(regexp = "https://[^\\s/?#]+\\S*", message = "poster must be an https URL")
        String poster) {
}
