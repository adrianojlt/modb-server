package pt.adrianojlt.modb.playback.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;

import pt.adrianojlt.modb.common.exception.TitleNotFoundException;
import pt.adrianojlt.modb.common.exception.TitleSearchNotConfiguredException;
import pt.adrianojlt.modb.playback.dto.EpisodeItem;
import pt.adrianojlt.modb.playback.dto.PlaybackSourceItem;
import pt.adrianojlt.modb.playback.dto.PlaybackSourcesResponse;
import pt.adrianojlt.modb.playback.dto.PlaybackUrlResponse;
import pt.adrianojlt.modb.playback.dto.SeasonItem;
import pt.adrianojlt.modb.playback.dto.SeriesEpisodesResponse;
import pt.adrianojlt.modb.playback.dto.SeriesSeasonsResponse;
import pt.adrianojlt.modb.sync.entity.SyncSection;
import pt.adrianojlt.modb.sync.service.SyncService;
import pt.adrianojlt.modb.titles.service.TitleType;
import pt.adrianojlt.modb.titles.service.TmdbClient;

@Service
public class PlaybackService {

    private static final String TMDB_MOVIE_RESULTS = "movie_results";
    private static final String TMDB_TV_RESULTS = "tv_results";
    private static final String TMDB_SEASONS = "seasons";
    private static final String TMDB_EPISODES = "episodes";

    private static final Logger log = LoggerFactory.getLogger(PlaybackService.class);

    private final TmdbClient tmdbClient;
    private final SyncService syncService;

    public PlaybackService(TmdbClient tmdbClient, SyncService syncService) {
        this.tmdbClient = tmdbClient;
        this.syncService = syncService;
    }

    public PlaybackSourcesResponse getSources(Long userId) {
        PlaybackSettings settings = loadSettings(userId, null);
        List<PlaybackSourceItem> sources = Arrays.stream(PlaybackSource.values())
                .map(source -> new PlaybackSourceItem(source.key(), source.label()))
                .toList();

        return new PlaybackSourcesResponse(
                settings.source().key(),
                settings.source().label(),
                sources);
    }

    public PlaybackUrlResponse getMovieUrl(Long userId, String imdbId, String sourceKey) {
        PlaybackSettings settings = loadSettings(userId, sourceKey);
        String id = imdbId;

        if (!settings.source().isVidSrc()) {
            requireTmdbConfigured();
            id = String.valueOf(resolveTmdbId(imdbId, TitleType.MOVIE));
        }

        String url = buildUrl(settings, id, null, null);

        return new PlaybackUrlResponse(url, settings.source().key(), settings.source().label());
    }

    public PlaybackUrlResponse getEpisodeUrl(
            Long userId,
            String imdbId,
            int season,
            int episode,
            String sourceKey) {
        PlaybackSettings settings = loadSettings(userId, sourceKey);
        String id = imdbId;

        if (!settings.source().isVidSrc()) {
            requireTmdbConfigured();
            id = String.valueOf(resolveTmdbId(imdbId, TitleType.SERIES));
        }

        String url = buildUrl(settings, id, season, episode);

        return new PlaybackUrlResponse(url, settings.source().key(), settings.source().label());
    }

    public SeriesSeasonsResponse getSeasons(Long userId, String imdbId, String sourceKey) {
        PlaybackSettings settings = loadSettings(userId, sourceKey);
        requireTmdbConfigured();

        long tmdbId = resolveTmdbId(imdbId, TitleType.SERIES);
        JsonNode body = tmdbClient.findTv(tmdbId).orElseThrow(TitleNotFoundException::new);
        List<SeasonItem> seasons = new ArrayList<>();

        for (JsonNode node : body.path(TMDB_SEASONS)) {
            int number = node.path("season_number").asInt(0);

            if (number < 1) {
                continue;
            }

            int episodeCount = Math.max(0, node.path("episode_count").asInt(0));
            seasons.add(new SeasonItem(number, episodeCount));
        }

        seasons.sort(Comparator.comparingInt(SeasonItem::number));

        return new SeriesSeasonsResponse(
                settings.source().key(),
                settings.source().label(),
                List.copyOf(seasons));
    }

    public SeriesEpisodesResponse getEpisodes(
            Long userId,
            String imdbId,
            int season,
            String sourceKey) {
        PlaybackSettings settings = loadSettings(userId, sourceKey);
        requireTmdbConfigured();

        long tmdbId = resolveTmdbId(imdbId, TitleType.SERIES);
        JsonNode body = tmdbClient.findTvSeason(tmdbId, season)
                .orElseThrow(TitleNotFoundException::new);
        List<EpisodeItem> episodes = new ArrayList<>();

        for (JsonNode node : body.path(TMDB_EPISODES)) {
            int number = node.path("episode_number").asInt(0);

            if (number < 1) {
                continue;
            }

            String name = node.path("name").textValue();
            String cleanName = name == null || name.isBlank() ? "" : name;
            episodes.add(new EpisodeItem(number, cleanName));
        }

        episodes.sort(Comparator.comparingInt(EpisodeItem::number));

        return new SeriesEpisodesResponse(
                settings.source().key(),
                settings.source().label(),
                List.copyOf(episodes));
    }

    private PlaybackSettings loadSettings(Long userId, String sourceKey) {
        PlaybackSource requestedSource = sourceKey == null
                ? null
                : PlaybackSource.findByKey(sourceKey).orElse(null);

        try {
            return syncService.findPayload(userId, SyncSection.SETTINGS)
                    .map(payload -> PlaybackSettings.from(payload, requestedSource))
                    .orElseGet(() -> PlaybackSettings.from(null, requestedSource));
        } catch (IllegalStateException ex) {
            log.warn("playback_settings_unreadable user_id={}", userId);

            return PlaybackSettings.from(null, requestedSource);
        }
    }

    private void requireTmdbConfigured() {
        if (!tmdbClient.isConfigured()) {
            throw new TitleSearchNotConfiguredException();
        }
    }

    private long resolveTmdbId(String imdbId, TitleType type) {
        JsonNode body = tmdbClient.findByImdbId(imdbId).orElseThrow(TitleNotFoundException::new);
        String resultsField = type == TitleType.MOVIE ? TMDB_MOVIE_RESULTS : TMDB_TV_RESULTS;

        for (JsonNode result : body.path(resultsField)) {
            JsonNode id = result.path("id");

            if (id.isIntegralNumber() && id.asLong() > 0) {
                return id.asLong();
            }
        }

        throw new TitleNotFoundException();
    }

    private String buildUrl(
            PlaybackSettings settings,
            String id,
            Integer season,
            Integer episode) {
        SourceConfig config = settings.config();
        PlaybackSource source = settings.source();
        boolean series = season != null;
        String base = series ? config.tvUrl(id, season, episode) : config.movieUrl(id);

        return switch (source) {
            case VIDSRC -> buildVidSrcUrl(base, settings.subtitles(), series);
            case VIDCORE -> base + "?autoplay=1&no_ads=1";
            case VIDLINK -> series
                    ? base + "?autoplay=true&nextbutton=true"
                    : base + "?autoplay=true";
            case VIDNEXT -> series
                    ? base + "?autoplay=1&autonext=1"
                    : base + "?autoplay=1";
            case VIDFAST -> series
                    ? base + "?autoPlay=true&nextButton=true&autoNext=true"
                    : base + "?autoPlay=true";
        };
    }

    private String buildVidSrcUrl(String base, SubtitleLanguage subtitles, boolean series) {
        List<String> params = new ArrayList<>();
        params.add("autoplay=1");

        if (!subtitles.codes().isEmpty()) {
            params.add("ds_lang=" + String.join(",", subtitles.codes()));
        }

        if (series) {
            params.add("autonext=1");
        }

        return base + "?" + String.join("&", params);
    }
}
