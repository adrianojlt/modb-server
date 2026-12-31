package pt.adrianojlt.modb.recommendation.dto;

import pt.adrianojlt.modb.recommendation.entity.WatchStatus;

/** How far a user is in a title. The last three fields are null in a movie. */
public record TitleProgress(
        WatchStatus status,
        Integer progressPercent,
        Integer lastSeason,
        Integer lastEpisode,
        Integer watchedEpisodes) {
}
