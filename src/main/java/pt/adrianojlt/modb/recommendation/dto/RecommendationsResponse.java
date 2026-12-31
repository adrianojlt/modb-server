package pt.adrianojlt.modb.recommendation.dto;

import java.util.List;

public record RecommendationsResponse(List<RecommendationItem> items) {
}
