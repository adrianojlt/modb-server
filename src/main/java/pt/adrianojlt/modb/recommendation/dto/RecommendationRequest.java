package pt.adrianojlt.modb.recommendation.dto;

import java.util.Set;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** {@code userIds} is a set, so that a repeated ID counts once. */
public record RecommendationRequest(
        @NotNull(message = "id is required")
        @Pattern(regexp = TITLE_ID_PATTERN, message = TITLE_ID_MESSAGE)
        String id,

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
        String poster,

        @Size(max = 200, message = "message must be at most 200 characters")
        String message,

        @NotNull(message = "userIds is required")
        @Size(min = 1, max = 200, message = "userIds must have 1 to 200 values")
        Set<@NotNull(message = "userIds must not have empty values") Long> userIds) {

    public static final String TITLE_ID_PATTERN = "tt[0-9]{7,10}";
    public static final String TITLE_ID_MESSAGE = "id must be an IMDb ID: tt followed by 7 to 10 digits";

    /** Trims the message before its length is checked. An empty one counts as no message. */
    public RecommendationRequest {
        message = message == null || message.isBlank() ? null : message.strip();
    }
}
