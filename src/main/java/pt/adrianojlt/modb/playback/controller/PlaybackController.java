package pt.adrianojlt.modb.playback.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import pt.adrianojlt.modb.auth.security.AuthenticatedUser;
import pt.adrianojlt.modb.playback.dto.PlaybackSourcesResponse;
import pt.adrianojlt.modb.playback.dto.PlaybackUrlResponse;
import pt.adrianojlt.modb.playback.dto.SeriesEpisodesResponse;
import pt.adrianojlt.modb.playback.dto.SeriesSeasonsResponse;
import pt.adrianojlt.modb.playback.service.PlaybackService;

@RestController
@RequestMapping("/api/playback")
public class PlaybackController {

    private static final String IMDB_ID_PATTERN = "tt[0-9]{7,10}";
    private static final String IMDB_ID_MESSAGE = "imdbId must be an IMDb ID";
    private static final String SOURCE_PATTERN = "vidsrc|vidcore|vidlink|vidnext|vidnest|vidfast";
    private static final String SOURCE_MESSAGE = "source must be a known playback source";
    private static final String SEASON_MESSAGE = "season must be at least 1";
    private static final String EPISODE_MESSAGE = "episode must be at least 1";

    private final PlaybackService playbackService;

    public PlaybackController(PlaybackService playbackService) {
        this.playbackService = playbackService;
    }

    @GetMapping("/sources")
    public ResponseEntity<PlaybackSourcesResponse> getSources(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(playbackService.getSources(principal.getUserId()));
    }

    @GetMapping("/movie/{imdbId}")
    public ResponseEntity<PlaybackUrlResponse> getMovieUrl(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable
            @Pattern(regexp = IMDB_ID_PATTERN, message = IMDB_ID_MESSAGE)
            String imdbId,
            @RequestParam(required = false)
            @Pattern(regexp = SOURCE_PATTERN, message = SOURCE_MESSAGE)
            String source) {
        return ResponseEntity.ok(
                playbackService.getMovieUrl(principal.getUserId(), imdbId, source));
    }

    @GetMapping("/series/{imdbId}/seasons")
    public ResponseEntity<SeriesSeasonsResponse> getSeasons(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable
            @Pattern(regexp = IMDB_ID_PATTERN, message = IMDB_ID_MESSAGE)
            String imdbId,
            @RequestParam(required = false)
            @Pattern(regexp = SOURCE_PATTERN, message = SOURCE_MESSAGE)
            String source) {
        return ResponseEntity.ok(
                playbackService.getSeasons(principal.getUserId(), imdbId, source));
    }

    @GetMapping("/series/{imdbId}/seasons/{season}/episodes")
    public ResponseEntity<SeriesEpisodesResponse> getEpisodes(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable
            @Pattern(regexp = IMDB_ID_PATTERN, message = IMDB_ID_MESSAGE)
            String imdbId,
            @PathVariable
            @Min(value = 1, message = SEASON_MESSAGE)
            int season,
            @RequestParam(required = false)
            @Pattern(regexp = SOURCE_PATTERN, message = SOURCE_MESSAGE)
            String source) {
        return ResponseEntity.ok(
                playbackService.getEpisodes(principal.getUserId(), imdbId, season, source));
    }

    @GetMapping("/series/{imdbId}/seasons/{season}/episodes/{episode}")
    public ResponseEntity<PlaybackUrlResponse> getEpisodeUrl(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable
            @Pattern(regexp = IMDB_ID_PATTERN, message = IMDB_ID_MESSAGE)
            String imdbId,
            @PathVariable
            @Min(value = 1, message = SEASON_MESSAGE)
            int season,
            @PathVariable
            @Min(value = 1, message = EPISODE_MESSAGE)
            int episode,
            @RequestParam(required = false)
            @Pattern(regexp = SOURCE_PATTERN, message = SOURCE_MESSAGE)
            String source) {
        return ResponseEntity.ok(
                playbackService.getEpisodeUrl(
                        principal.getUserId(),
                        imdbId,
                        season,
                        episode,
                        source));
    }
}
