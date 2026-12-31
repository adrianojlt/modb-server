package pt.adrianojlt.modb.recommendation.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.JsonNode;

import pt.adrianojlt.modb.recommendation.dto.TitleProgress;
import pt.adrianojlt.modb.recommendation.entity.WatchStatus;

/**
 * What a user has started and watched, from the sections {@code progress} and {@code watched} that the app syncs.
 * Whatever does not follow their format counts as missing.
 */
final class WatchActivity {

    private static final int COMPLETE_PERCENT = 100;
    private static final String SERIES_TYPE = "series";
    private static final String MOVIE_KEY_PREFIX = "movie:";
    private static final Pattern EPISODE_KEY_PATTERN = Pattern.compile("tv:(tt[0-9]+):([0-9]{1,9}):([0-9]{1,9})");

    private final JsonNode watched;
    private final JsonNode progress;

    WatchActivity(JsonNode progress, JsonNode watched) {
        this.watched = watched;
        this.progress = progress;
    }

    TitleProgress progressOf(String titleId, String type) {
        return SERIES_TYPE.equals(type) ? progressOfSeries(titleId) : progressOfMovie(titleId);
    }

    private TitleProgress progressOfMovie(String titleId) {
        WatchStatus status = WatchStatus.NOT_STARTED;
        boolean isWatched = isMovieWatched(titleId);
        JsonNode entry = progress.path(MOVIE_KEY_PREFIX + titleId);

        if (isWatched) {
            status = WatchStatus.WATCHED;
        } else if (entry.isObject()) {
            status = WatchStatus.STARTED;
        }

        return new TitleProgress(
                status,
                percentOf(entry, isWatched),
                null,
                null,
                null);
    }

    /** Never watched as a whole, because the server does not know how many episodes the series has. */
    private TitleProgress progressOfSeries(String titleId) {
        Set<Episode> watchedEpisodes = findWatchedEpisodes(titleId);
        Map<Episode, JsonNode> startedEpisodes = findStartedEpisodes(titleId);

        return Stream.concat(watchedEpisodes.stream(), startedEpisodes.keySet().stream())
                .max(Comparator.comparingInt(Episode::season).thenComparingInt(Episode::number))
                .map(last -> new TitleProgress(
                        WatchStatus.STARTED,
                        percentOf(startedEpisodes.get(last), watchedEpisodes.contains(last)),
                        last.season(),
                        last.number(),
                        watchedEpisodes.size()))
                .orElseGet(() -> new TitleProgress(
                        WatchStatus.NOT_STARTED,
                        null,
                        null,
                        null,
                        0));
    }

    private boolean isMovieWatched(String titleId) {
        JsonNode movies = watched.path("movies");

        if (!movies.isArray()) {
            return false;
        }

        for (JsonNode movie : movies) {
            if (titleId.equals(movie.path("id").textValue())) {
                return true;
            }
        }

        return false;
    }

    private Set<Episode> findWatchedEpisodes(String titleId) {
        Set<Episode> episodes = new HashSet<>();
        JsonNode keys = watched.path("episodes");

        if (keys.isArray()) {
            keys.forEach(key -> parseEpisode(titleId, key.textValue()).ifPresent(episodes::add));
        }

        return episodes;
    }

    private Map<Episode, JsonNode> findStartedEpisodes(String titleId) {
        Map<Episode, JsonNode> episodes = new HashMap<>();

        for (Map.Entry<String, JsonNode> entry : progress.properties()) {
            if (entry.getValue().isObject()) {
                parseEpisode(titleId, entry.getKey()).ifPresent(episode -> episodes.put(episode, entry.getValue()));
            }
        }

        return episodes;
    }

    /** Empty when the key is of another title. */
    private static Optional<Episode> parseEpisode(String titleId, String key) {
        if (key == null) {
            return Optional.empty();
        }

        Matcher matcher = EPISODE_KEY_PATTERN.matcher(key);

        if (!matcher.matches() || !titleId.equals(matcher.group(1))) {
            return Optional.empty();
        }

        return Optional.of(new Episode(Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3))));
    }

    /** Something watched can be playing again, so what is in progress comes first. */
    private static Integer percentOf(JsonNode entry, boolean isWatched) {
        if (entry == null || !entry.isObject()) {
            return isWatched ? COMPLETE_PERCENT : null;
        }

        JsonNode position = entry.path("pos");
        JsonNode duration = entry.path("dur");

        if (!position.isNumber() || !duration.isNumber() || duration.decimalValue().signum() <= 0) {
            return null;
        }

        // Not with doubles, where 17.4 of 60 seconds is just below 29%.
        BigDecimal percent = position.decimalValue()
                .movePointRight(2)
                .divide(duration.decimalValue(), 0, RoundingMode.FLOOR);

        return percent.max(BigDecimal.ZERO)
                .min(BigDecimal.valueOf(COMPLETE_PERCENT))
                .intValue();
    }

    private record Episode(int season, int number) {
    }
}
