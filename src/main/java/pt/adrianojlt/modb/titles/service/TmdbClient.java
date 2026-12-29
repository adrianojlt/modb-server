package pt.adrianojlt.modb.titles.service;

import java.time.Duration;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.databind.JsonNode;

import pt.adrianojlt.modb.common.exception.TitleSearchUnavailableException;

/**
 * Calls TMDB, which takes the API key in the URL. The exceptions of the HTTP client can have that URL in their
 * message, so they are never logged nor used as a cause: only the status or the exception class is logged.
 */
@Component
public class TmdbClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(6);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);
    private static final String EXTERNAL_IDS_URI = "/{type}/{id}/external_ids?api_key={key}";
    private static final String FIND_BY_IMDB_URI =
            "/find/{imdbId}?api_key={key}&external_source=imdb_id&language=pt-PT";
    private static final String PERSON_URI =
            "/person/{id}?api_key={key}&language=pt-PT&append_to_response=combined_credits";
    private static final String SEARCH_URI =
            "/search/{type}?api_key={key}&query={query}&language=pt-PT&page={page}";
    private static final String TV_SEASON_URI =
            "/tv/{id}/season/{season}?api_key={key}&language=pt-PT";
    private static final String TV_URI = "/tv/{id}?api_key={key}&language=pt-PT";

    private static final Logger log = LoggerFactory.getLogger(TmdbClient.class);

    private final String apiKey;
    private final RestClient restClient;

    public TmdbClient(
            RestClient.Builder restClientBuilder,
            @Value("${app.tmdb.api-key}") String apiKey,
            @Value("${app.tmdb.base-url}") String baseUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setReadTimeout(READ_TIMEOUT);
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);

        this.apiKey = apiKey;
        this.restClient = restClientBuilder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    public JsonNode search(String tmdbType, String query, int page) {
        return fetch(SEARCH_URI, tmdbType, apiKey, query, page)
                .orElseThrow(() -> unavailable("status_404"));
    }

    /** Empty when TMDB does not know the title. */
    public Optional<JsonNode> findExternalIds(String tmdbType, long tmdbId) {
        return fetch(EXTERNAL_IDS_URI, tmdbType, tmdbId, apiKey);
    }

    /** The person with their combined credits. Empty when TMDB does not know the person. */
    public Optional<JsonNode> findPerson(long tmdbId) {
        return fetch(PERSON_URI, tmdbId, apiKey);
    }

    /** TMDB IDs found for an IMDb ID. Empty when TMDB does not know the IMDb ID. */
    public Optional<JsonNode> findByImdbId(String imdbId) {
        return fetch(FIND_BY_IMDB_URI, imdbId, apiKey);
    }

    /** The series with its seasons. Empty when TMDB does not know the series. */
    public Optional<JsonNode> findTv(long tmdbId) {
        return fetch(TV_URI, tmdbId, apiKey);
    }

    /** The season with its episodes. Empty when TMDB does not know the series or the season. */
    public Optional<JsonNode> findTvSeason(long tmdbId, int seasonNumber) {
        return fetch(TV_SEASON_URI, tmdbId, seasonNumber, apiKey);
    }

    /** Body of the answer, or empty when TMDB answers 404. */
    private Optional<JsonNode> fetch(String uri, Object... uriVariables) {
        ResponseEntity<JsonNode> response;

        try {
            response = restClient.get()
                    .uri(uri, uriVariables)
                    .retrieve()
                    .toEntity(JsonNode.class);
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        } catch (RestClientResponseException ex) {
            throw unavailable("status_" + ex.getStatusCode().value());
        } catch (RestClientException ex) {
            throw unavailable(ex.getMostSpecificCause().getClass().getSimpleName());
        }

        if (!response.getStatusCode().is2xxSuccessful()) {
            throw unavailable("status_" + response.getStatusCode().value());
        }

        JsonNode body = response.getBody();

        if (body == null || !body.isObject()) {
            throw unavailable("unexpected_body");
        }

        return Optional.of(body);
    }

    private TitleSearchUnavailableException unavailable(String reason) {
        log.warn("tmdb_request_failed reason={}", reason);

        return new TitleSearchUnavailableException();
    }
}
