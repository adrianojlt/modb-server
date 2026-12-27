package pt.adrianojlt.modb.titles.controller;

import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import pt.adrianojlt.modb.auth.security.AuthenticatedUser;
import pt.adrianojlt.modb.titles.dto.ImdbIdResponse;
import pt.adrianojlt.modb.titles.dto.TitleSearchResponse;
import pt.adrianojlt.modb.titles.service.TitleService;

@RestController
@RequestMapping("/api/titles")
public class TitleController {

    private final TitleService titleService;

    public TitleController(TitleService titleService) {
        this.titleService = titleService;
    }

    /** Trims the search text before its length is checked. */
    @InitBinder("q")
    public void trimSearchText(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(false));
    }

    @GetMapping("/search")
    public ResponseEntity<TitleSearchResponse> search(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam
            @NotBlank(message = "q is required")
            @Size(max = 100, message = "q must be at most 100 characters")
            String q,
            @RequestParam(defaultValue = "all")
            @Pattern(regexp = "all|movie|series|person", message = "type must be all, movie, series or person")
            String type,
            @RequestParam(defaultValue = "1")
            @Min(value = 1, message = "page must be at least 1")
            @Max(value = 500, message = "page must be at most 500")
            int page) {
        return ResponseEntity.ok(titleService.search(principal.getUserId(), q, type, page));
    }

    @GetMapping("/{type}/{tmdbId}/imdb-id")
    public ResponseEntity<ImdbIdResponse> getImdbId(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable
            @Pattern(regexp = "movie|series", message = "type must be movie or series")
            String type,
            @PathVariable
            @Positive(message = "tmdbId must be a positive number")
            long tmdbId) {
        return ResponseEntity.ok(titleService.findImdbId(principal.getUserId(), type, tmdbId));
    }
}
