package pt.adrianojlt.modb.recommendation.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Pattern;
import pt.adrianojlt.modb.auth.security.AuthenticatedUser;
import pt.adrianojlt.modb.recommendation.dto.RecommendationRequest;
import pt.adrianojlt.modb.recommendation.dto.RecommendationsResponse;
import pt.adrianojlt.modb.recommendation.service.RecommendationService;

/** What the app shows to the user who gets the recommendations. */
@RestController
@RequestMapping("/api/recommendations")
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping
    public ResponseEntity<RecommendationsResponse> getRecommendations(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(recommendationService.getActiveRecommendations(principal.getUserId()));
    }

    @PostMapping("/{id}/dismiss")
    public ResponseEntity<Void> dismissRecommendation(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable
            @Pattern(
                    regexp = RecommendationRequest.TITLE_ID_PATTERN,
                    message = RecommendationRequest.TITLE_ID_MESSAGE)
            String id) {
        recommendationService.dismiss(principal.getUserId(), id);

        return ResponseEntity.noContent().build();
    }
}
