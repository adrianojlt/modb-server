package pt.adrianojlt.modb.recommendation.dto;

import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.recommendation.entity.Recommendation;

public record RecommendationItem(
        String id,
        String title,
        String year,
        String type,
        String poster,
        String message,
        String recommendedBy) {

    public static RecommendationItem from(Recommendation recommendation) {
        User sender = recommendation.getRecommendedBy();

        return new RecommendationItem(
                recommendation.getTitleId(),
                recommendation.getTitle(),
                recommendation.getYear(),
                recommendation.getType(),
                recommendation.getPoster(),
                recommendation.getMessage(),
                sender == null ? null : sender.getDisplayName());
    }
}
