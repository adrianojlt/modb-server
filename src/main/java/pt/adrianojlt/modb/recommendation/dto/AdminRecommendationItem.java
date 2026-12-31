package pt.adrianojlt.modb.recommendation.dto;

import java.time.Instant;

import pt.adrianojlt.modb.recommendation.entity.Recommendation;
import pt.adrianojlt.modb.recommendation.entity.WatchStatus;

public record AdminRecommendationItem(
        Long recommendationId,
        Long userId,
        String userEmail,
        String userDisplayName,
        String id,
        String title,
        String year,
        String type,
        String poster,
        String message,
        Instant recommendedAt,
        Instant dismissedAt,
        WatchStatus status,
        WatchStatus previousStatus,
        Integer progressPercent,
        Integer lastSeason,
        Integer lastEpisode,
        Integer watchedEpisodes) {

    public static AdminRecommendationItem from(Recommendation recommendation, TitleProgress progress) {
        return new AdminRecommendationItem(
                recommendation.getId(),
                recommendation.getUser().getId(),
                recommendation.getUser().getEmail(),
                recommendation.getUser().getDisplayName(),
                recommendation.getTitleId(),
                recommendation.getTitle(),
                recommendation.getYear(),
                recommendation.getType(),
                recommendation.getPoster(),
                recommendation.getMessage(),
                recommendation.getRecommendedAt(),
                recommendation.getDismissedAt(),
                progress.status(),
                recommendation.getPreviousStatus(),
                progress.progressPercent(),
                progress.lastSeason(),
                progress.lastEpisode(),
                progress.watchedEpisodes());
    }
}
