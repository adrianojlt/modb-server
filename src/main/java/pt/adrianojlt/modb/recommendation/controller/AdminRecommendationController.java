package pt.adrianojlt.modb.recommendation.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import pt.adrianojlt.modb.admin.dto.PagedResponse;
import pt.adrianojlt.modb.auth.security.AuthenticatedUser;
import pt.adrianojlt.modb.recommendation.dto.AdminRecommendationItem;
import pt.adrianojlt.modb.recommendation.dto.RecommendationRequest;
import pt.adrianojlt.modb.recommendation.service.RecommendationService;

@RestController
@RequestMapping("/api/admin/recommendations")
public class AdminRecommendationController {

    private final RecommendationService recommendationService;

    public AdminRecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @PostMapping
    public ResponseEntity<Void> recommend(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody RecommendationRequest request) {
        recommendationService.recommend(principal.getUserId(), request);

        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<PagedResponse<AdminRecommendationItem>> getRecommendations(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(recommendationService.getRecommendations(page, size));
    }

    @DeleteMapping("/{recommendationId}")
    public ResponseEntity<Void> deleteRecommendation(@PathVariable Long recommendationId) {
        recommendationService.delete(recommendationId);

        return ResponseEntity.noContent().build();
    }
}
