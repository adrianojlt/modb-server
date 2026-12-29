package pt.adrianojlt.modb.titles;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;

import pt.adrianojlt.modb.auth.TestAccounts;
import pt.adrianojlt.modb.auth.dto.RegisterRequest;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.sync.entity.UserSync;
import pt.adrianojlt.modb.sync.entity.UserSyncId;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.tmdb.api-key=" + PlaybackIntegrationTest.FAKE_KEY)
class PlaybackIntegrationTest {

    static final String FAKE_KEY = "fake-playback-key";

    private static final String MOVIE_ENDPOINT = "/api/playback/movie/{imdbId}";
    private static final String SEASONS_ENDPOINT = "/api/playback/series/{imdbId}/seasons";
    private static final String EPISODES_ENDPOINT =
            "/api/playback/series/{imdbId}/seasons/{season}/episodes";
    private static final String EPISODE_ENDPOINT =
            "/api/playback/series/{imdbId}/seasons/{season}/episodes/{episode}";
    private static final String FIND_RESPONSE = """
            {
              "movie_results": [{"id": 603}],
              "tv_results": [{"id": 1399}]
            }
            """;
    private static final FakeTmdb TMDB = new FakeTmdb();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSyncRepository userSyncRepository;

    @Autowired
    private DeviceCodeRepository deviceCodeRepository;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @Autowired
    private AuthExchangeCodeRepository exchangeCodeRepository;

    @DynamicPropertySource
    static void useFakeTmdb(DynamicPropertyRegistry registry) {
        registry.add("app.tmdb.base-url", TMDB::baseUrl);
    }

    @AfterAll
    static void stopFakeTmdb() {
        TMDB.stop();
    }

    @BeforeEach
    void cleanDatabaseAndFakeTmdb() {
        TMDB.reset();

        userSyncRepository.deleteAll();
        exchangeCodeRepository.deleteAll();
        deviceCodeRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void endpointsRejectRequestsWithoutToken() throws Exception {
        String[] urls = {
                "/api/playback/sources",
                "/api/playback/movie/tt0133093",
                "/api/playback/series/tt0944947/seasons",
                "/api/playback/series/tt0944947/seasons/1/episodes",
                "/api/playback/series/tt0944947/seasons/1/episodes/1"
        };

        for (String url : urls) {
            mockMvc.perform(get(url))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401));
        }

        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void movieWithoutSettingsUsesVidSrcDefaultsAndDoesNotCallTmdb() throws Exception {
        String token = registerAndGetAccessToken("default@example.com");
        JsonNode response = json(mockMvc.perform(authorized(get(MOVIE_ENDPOINT, "tt0133093"), token))
                .andExpect(status().isOk()));

        assertThat(response).isEqualTo(objectMapper.readTree("""
                {
                  "url": "https://vidsrc.sh/embed/movie/tt0133093?autoplay=1&ds_lang=pob,por,eng",
                  "source": "vidsrc",
                  "sourceLabel": "VidSrc"
                }
                """));
        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void sourcesEndpointListsSourcesAndCurrentSetting() throws Exception {
        String token = registerAndGetAccessToken("sources@example.com");
        JsonNode defaults = json(mockMvc.perform(
                        authorized(get("/api/playback/sources"), token))
                .andExpect(status().isOk()));

        assertThat(defaults).isEqualTo(objectMapper.readTree("""
                {
                  "source": "vidsrc",
                  "sourceLabel": "VidSrc",
                  "sources": [
                    {"key": "vidsrc", "label": "VidSrc"},
                    {"key": "vidcore", "label": "VidCore"},
                    {"key": "vidlink", "label": "VidLink"},
                    {"key": "vidnext", "label": "VidNext"},
                    {"key": "vidfast", "label": "VidFast"}
                  ]
                }
                """));

        putSettings(token, "{\"source\":\"vidnest\"}");
        mockMvc.perform(authorized(get("/api/playback/sources"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("vidnext"))
                .andExpect(jsonPath("$.sourceLabel").value("VidNext"));
    }

    @Test
    void sourceParameterOverridesConfiguredSourceWithItsOwnConfig() throws Exception {
        String token = registerAndGetAccessToken("override@example.com");
        putSettings(token, """
                {
                  "source": "vidsrc",
                  "subtitles": "en",
                  "sourceConfigs": {
                    "vidcore": {"baseUrl": "https://cdn.example/", "moviePath": "m/", "tvPath": "tv"}
                  }
                }
                """);
        TMDB.answer(200, FIND_RESPONSE);

        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093").param("source", "vidcore"),
                "https://cdn.example/m/603?autoplay=1&no_ads=1",
                "vidcore",
                "VidCore");
        assertPlaybackUrl(
                token,
                get(EPISODE_ENDPOINT, "tt0944947", "2", "3").param("source", "vidcore"),
                "https://cdn.example/tv/1399/2/3?autoplay=1&no_ads=1",
                "vidcore",
                "VidCore");
        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093").param("source", "vidnest"),
                "https://vidnext.pro/movie/603?autoplay=1",
                "vidnext",
                "VidNext");

        int requestsBeforeVidSrc = TMDB.requestCount();

        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093").param("source", "vidsrc"),
                "https://vidsrc.sh/embed/movie/tt0133093?autoplay=1&ds_lang=eng",
                "vidsrc",
                "VidSrc");
        assertThat(TMDB.requestCount()).isEqualTo(requestsBeforeVidSrc);
    }

    @Test
    void sourceParameterChangesSourceLabelOnSeasonsAndEpisodes() throws Exception {
        String token = registerAndGetAccessToken("source-metadata@example.com");
        TMDB.answerWith(exchange -> {
            String path = exchange.getRequestURI().getPath();

            if (path.equals("/3/find/tt0944947")) {
                respondJson(
                        exchange,
                        200,
                        "{\"movie_results\":[],\"tv_results\":[{\"id\":1399}]}");
            } else if (path.equals("/3/tv/1399")) {
                respondJson(exchange, 200, "{\"seasons\":[{\"season_number\":1,\"episode_count\":3}]}");
            } else if (path.equals("/3/tv/1399/season/1")) {
                respondJson(exchange, 200, "{\"episodes\":[{\"episode_number\":1,\"name\":\"Piloto\"}]}");
            } else {
                respondJson(exchange, 404, "{}");
            }
        });

        mockMvc.perform(authorized(
                        get(SEASONS_ENDPOINT, "tt0944947").param("source", "vidfast"),
                        token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("vidfast"))
                .andExpect(jsonPath("$.sourceLabel").value("VidFast"));
        mockMvc.perform(authorized(
                        get(EPISODES_ENDPOINT, "tt0944947", "1").param("source", "vidfast"),
                        token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("vidfast"))
                .andExpect(jsonPath("$.sourceLabel").value("VidFast"));
    }

    @Test
    void customVidLinkConfigAndSubtitlesResolveTmdbIds() throws Exception {
        String token = registerAndGetAccessToken("vidlink@example.com");
        putSettings(token, """
                {
                  "source": "vidlink",
                  "subtitles": "pt-pt",
                  "sourceConfigs": {
                    "vidlink": {"baseUrl": "https://cdn.example/", "moviePath": "/m/", "tvPath": "t"}
                  }
                }
                """);
        TMDB.answer(200, FIND_RESPONSE);

        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093"),
                "https://cdn.example/m/603?autoplay=true",
                "vidlink",
                "VidLink");
        assertPlaybackUrl(
                token,
                get(EPISODE_ENDPOINT, "tt0944947", "2", "3"),
                "https://cdn.example/t/1399/2/3?autoplay=true&nextbutton=true",
                "vidlink",
                "VidLink");

        assertThat(TMDB.requests()).hasSize(2);
        assertThat(TMDB.requests().get(0).getPath()).isEqualTo("/3/find/tt0133093");
        assertThat(TMDB.requests().get(1).getPath()).isEqualTo("/3/find/tt0944947");

        for (URI request : TMDB.requests()) {
            assertThat(queryParameter(request, "external_source")).isEqualTo("imdb_id");
            assertThat(queryParameter(request, "language")).isEqualTo("pt-PT");
            assertThat(queryParameter(request, "api_key")).isEqualTo(FAKE_KEY);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "vidcore, VidCore, https://framextv.fun/embed/movie/603?autoplay=1&no_ads=1, https://framextv.fun/embed/tv/1399/2/3?autoplay=1&no_ads=1",
            "vidlink, VidLink, https://vidlink.pro/movie/603?autoplay=true, https://vidlink.pro/tv/1399/2/3?autoplay=true&nextbutton=true",
            "vidnext, VidNext, https://vidnext.pro/movie/603?autoplay=1, https://vidnext.pro/tv/1399/2/3?autoplay=1&autonext=1",
            "vidfast, VidFast, https://vidfast.vc/movie/603?autoPlay=true, https://vidfast.vc/tv/1399/2/3?autoPlay=true&nextButton=true&autoNext=true"
    })
    void defaultUrlsOfTmdbSources(
            String source,
            String label,
            String movieUrl,
            String episodeUrl) throws Exception {
        String token = registerAndGetAccessToken(source + "@example.com");
        putSettings(token, "{\"source\":\"" + source + "\"}");
        TMDB.answer(200, FIND_RESPONSE);

        assertPlaybackUrl(token, get(MOVIE_ENDPOINT, "tt0133093"), movieUrl, source, label);
        assertPlaybackUrl(
                token,
                get(EPISODE_ENDPOINT, "tt0944947", "2", "3"),
                episodeUrl,
                source,
                label);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "pt-pt|ds_lang=por,pob,eng",
            "en|ds_lang=eng",
            "off|''"
    })
    void vidSrcSubtitlesSetOrOmitDsLang(String subtitles, String subtitleParam) throws Exception {
        String token = registerAndGetAccessToken("subs-" + subtitles + "@example.com");
        putSettings(token, "{\"source\":\"vidsrc\",\"subtitles\":\"" + subtitles + "\"}");
        String movieSuffix = subtitleParam.isEmpty() ? "" : "&" + subtitleParam;
        String episodeSuffix = movieSuffix + "&autonext=1";

        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093"),
                "https://vidsrc.sh/embed/movie/tt0133093?autoplay=1" + movieSuffix,
                "vidsrc",
                "VidSrc");
        assertPlaybackUrl(
                token,
                get(EPISODE_ENDPOINT, "tt0944947", "2", "3"),
                "https://vidsrc.sh/embed/tv/tt0944947/2/3?autoplay=1" + episodeSuffix,
                "vidsrc",
                "VidSrc");
        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void vidnestIsAcceptedAsVidNext() throws Exception {
        String token = registerAndGetAccessToken("vidnest@example.com");
        putSettings(token, "{\"source\":\"vidnest\"}");
        TMDB.answer(200, FIND_RESPONSE);

        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093"),
                "https://vidnext.pro/movie/603?autoplay=1",
                "vidnext",
                "VidNext");
    }

    @Test
    void invalidSettingsAndCustomConfigsUseDefaults() throws Exception {
        String token = registerAndGetAccessToken("invalid-settings@example.com");
        TMDB.answer(200, FIND_RESPONSE);

        putSettings(token, "{\"source\":\"unknown\",\"subtitles\":\"invalid\"}");
        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093"),
                "https://vidsrc.sh/embed/movie/tt0133093?autoplay=1&ds_lang=pob,por,eng",
                "vidsrc",
                "VidSrc");
        assertThat(TMDB.requestCount()).isZero();

        putSettings(token, """
                {
                  "source": "vidlink",
                  "sourceConfigs": {
                    "vidlink": {"baseUrl": "http://cdn.example", "moviePath": "/m", "tvPath": "/t"}
                  }
                }
                """);
        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093"),
                "https://vidlink.pro/movie/603?autoplay=true",
                "vidlink",
                "VidLink");

        putSettings(token, """
                {
                  "source": "vidlink",
                  "sourceConfigs": {
                    "vidlink": {"baseUrl": "https://cdn.example/a b", "moviePath": "/m", "tvPath": "/t"}
                  }
                }
                """);
        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093"),
                "https://vidlink.pro/movie/603?autoplay=true",
                "vidlink",
                "VidLink");
    }

    @Test
    void invalidStoredSettingsJsonAndNonObjectPayloadUseDefaults() throws Exception {
        String token = registerAndGetAccessToken("corrupt-settings@example.com");
        User user = userRepository.findByEmailIgnoreCase("corrupt-settings@example.com")
                .orElseThrow();
        userSyncRepository.save(new UserSync(
                new UserSyncId(user.getId(), "settings"),
                "{not json",
                Instant.now().truncatedTo(ChronoUnit.MILLIS)));

        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093"),
                "https://vidsrc.sh/embed/movie/tt0133093?autoplay=1&ds_lang=pob,por,eng",
                "vidsrc",
                "VidSrc");

        putSettings(token, "\"text\"");
        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093"),
                "https://vidsrc.sh/embed/movie/tt0133093?autoplay=1&ds_lang=pob,por,eng",
                "vidsrc",
                "VidSrc");
        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void seasonsAndEpisodesComeFromTmdbSortedAndFiltered() throws Exception {
        String token = registerAndGetAccessToken("seasons@example.com");
        TMDB.answerWith(exchange -> {
            String path = exchange.getRequestURI().getPath();

            if (path.equals("/3/find/tt0944947")) {
                respondJson(
                        exchange,
                        200,
                        "{\"movie_results\":[],\"tv_results\":[{\"id\":1399}]}");
            } else if (path.equals("/3/tv/1399")) {
                respondJson(exchange, 200, """
                        {
                          "seasons": [
                            {"season_number": 0, "episode_count": 1},
                            {"season_number": 2, "episode_count": 5},
                            {"season_number": 1, "episode_count": 3}
                          ]
                        }
                        """);
            } else if (path.equals("/3/tv/1399/season/1")) {
                respondJson(exchange, 200, """
                        {
                          "episodes": [
                            {"episode_number": 3, "name": "Terceiro"},
                            {"episode_number": 1, "name": "Primeiro"},
                            {"episode_number": 2, "name": null},
                            {"episode_number": 0, "name": "Especial"}
                          ]
                        }
                        """);
            } else {
                respondJson(exchange, 404, "{}");
            }
        });

        JsonNode seasons = json(mockMvc.perform(
                        authorized(get(SEASONS_ENDPOINT, "tt0944947"), token))
                .andExpect(status().isOk()));

        assertThat(seasons).isEqualTo(objectMapper.readTree("""
                {
                  "source": "vidsrc",
                  "sourceLabel": "VidSrc",
                  "seasons": [
                    {"number": 1, "episodeCount": 3},
                    {"number": 2, "episodeCount": 5}
                  ]
                }
                """));

        JsonNode episodes = json(mockMvc.perform(
                        authorized(get(EPISODES_ENDPOINT, "tt0944947", "1"), token))
                .andExpect(status().isOk()));

        assertThat(episodes).isEqualTo(objectMapper.readTree("""
                {
                  "source": "vidsrc",
                  "sourceLabel": "VidSrc",
                  "episodes": [
                    {"number": 1, "name": "Primeiro"},
                    {"number": 2, "name": ""},
                    {"number": 3, "name": "Terceiro"}
                  ]
                }
                """));

        assertThat(TMDB.requestCount()).isEqualTo(4);
        assertThat(TMDB.requests())
                .extracting(URI::getPath)
                .containsExactly(
                        "/3/find/tt0944947",
                        "/3/tv/1399",
                        "/3/find/tt0944947",
                        "/3/tv/1399/season/1");

        for (URI request : TMDB.requests()) {
            assertThat(queryParameter(request, "language")).isEqualTo("pt-PT");
        }
    }

    @Test
    void missingTmdbIdOrWrongResultTypeIsNotFound() throws Exception {
        String token = registerAndGetAccessToken("not-found-id@example.com");
        putSettings(token, "{\"source\":\"vidlink\"}");
        TMDB.answer(200, "{\"movie_results\":[],\"tv_results\":[]}");

        mockMvc.perform(authorized(get(MOVIE_ENDPOINT, "tt0133093"), token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
        mockMvc.perform(authorized(get(SEASONS_ENDPOINT, "tt0944947"), token))
                .andExpect(status().isNotFound());
        mockMvc.perform(authorized(get(EPISODES_ENDPOINT, "tt0944947", "1"), token))
                .andExpect(status().isNotFound());
        mockMvc.perform(authorized(get(EPISODE_ENDPOINT, "tt0944947", "1", "1"), token))
                .andExpect(status().isNotFound());

        TMDB.answer(200, "{\"movie_results\":[{\"id\":603}],\"tv_results\":[]}");
        mockMvc.perform(authorized(get(SEASONS_ENDPOINT, "tt0944947"), token))
                .andExpect(status().isNotFound());
        mockMvc.perform(authorized(get(EPISODE_ENDPOINT, "tt0944947", "1", "1"), token))
                .andExpect(status().isNotFound());
    }

    @Test
    void tmdbNotFoundIsNotFoundAndVidSrcMovieDoesNotCallTmdb() throws Exception {
        String vidLinkToken = registerAndGetAccessToken("tmdb-404@example.com");
        putSettings(vidLinkToken, "{\"source\":\"vidlink\"}");
        TMDB.answer(404, "{}");

        mockMvc.perform(authorized(get(MOVIE_ENDPOINT, "tt0133093"), vidLinkToken))
                .andExpect(status().isNotFound());

        TMDB.answerWith(exchange -> {
            String path = exchange.getRequestURI().getPath();

            if (path.equals("/3/find/tt0944947")) {
                respondJson(
                        exchange,
                        200,
                        "{\"movie_results\":[],\"tv_results\":[{\"id\":1399}]}");
            } else {
                respondJson(exchange, 404, "{}");
            }
        });

        mockMvc.perform(authorized(get(SEASONS_ENDPOINT, "tt0944947"), vidLinkToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(authorized(get(EPISODES_ENDPOINT, "tt0944947", "1"), vidLinkToken))
                .andExpect(status().isNotFound());

        String vidSrcToken = registerAndGetAccessToken("vidsrc-ok@example.com");
        int requestsBefore = TMDB.requestCount();

        assertPlaybackUrl(
                vidSrcToken,
                get(MOVIE_ENDPOINT, "tt0133093"),
                "https://vidsrc.sh/embed/movie/tt0133093?autoplay=1&ds_lang=pob,por,eng",
                "vidsrc",
                "VidSrc");
        assertThat(TMDB.requestCount()).isEqualTo(requestsBefore);
    }

    @Test
    void tmdbFailureIsBadGatewayWithoutKeyOrUrl(CapturedOutput output) throws Exception {
        String token = registerAndGetAccessToken("tmdb-500@example.com");
        putSettings(token, "{\"source\":\"vidlink\"}");
        TMDB.answer(
                500,
                "{\"status_message\": \"" + TMDB.baseUrl() + "?api_key=" + FAKE_KEY + "\"}");

        assertBadGatewayWithoutKeyOrUrl(
                mockMvc.perform(authorized(get(MOVIE_ENDPOINT, "tt0133093"), token)),
                output);
        assertBadGatewayWithoutKeyOrUrl(
                mockMvc.perform(authorized(get(EPISODE_ENDPOINT, "tt0944947", "1", "1"), token)),
                output);
        assertBadGatewayWithoutKeyOrUrl(
                mockMvc.perform(authorized(get(SEASONS_ENDPOINT, "tt0944947"), token)),
                output);
        assertBadGatewayWithoutKeyOrUrl(
                mockMvc.perform(authorized(get(EPISODES_ENDPOINT, "tt0944947", "1"), token)),
                output);
    }

    @Test
    void droppedConnectionAndInvalidTmdbBodyAreBadGateway(CapturedOutput output) throws Exception {
        String token = registerAndGetAccessToken("tmdb-network@example.com");
        putSettings(token, "{\"source\":\"vidlink\"}");
        TMDB.answerWith(exchange -> exchange.close());

        assertBadGatewayWithoutKeyOrUrl(
                mockMvc.perform(authorized(get(SEASONS_ENDPOINT, "tt0944947"), token)),
                output);

        TMDB.answer(200, "[]");

        assertBadGatewayWithoutKeyOrUrl(
                mockMvc.perform(authorized(get(MOVIE_ENDPOINT, "tt0133093"), token)),
                output);
    }

    @Test
    void invalidParametersAreBadRequest() throws Exception {
        String token = registerAndGetAccessToken("invalid-params@example.com");
        String[] invalidImdbIds = {
                "tt123",
                "tt123456",
                "tt12345678901",
                "1234567",
                "ttabcdefg"
        };

        for (String imdbId : invalidImdbIds) {
            assertBadRequest(get(MOVIE_ENDPOINT, imdbId), token);
            assertBadRequest(get(SEASONS_ENDPOINT, imdbId), token);
            assertBadRequest(get(EPISODES_ENDPOINT, imdbId, "1"), token);
            assertBadRequest(get(EPISODE_ENDPOINT, imdbId, "1", "1"), token);
        }

        assertBadRequest(get(EPISODES_ENDPOINT, "tt0944947", "0"), token);
        assertBadRequest(get(EPISODES_ENDPOINT, "tt0944947", "-1"), token);
        assertBadRequest(get(EPISODES_ENDPOINT, "tt0944947", "abc"), token);
        assertBadRequest(get(EPISODE_ENDPOINT, "tt0944947", "0", "1"), token);
        assertBadRequest(get(EPISODE_ENDPOINT, "tt0944947", "1", "0"), token);
        assertBadRequest(get(EPISODE_ENDPOINT, "tt0944947", "1", "-1"), token);
        assertBadRequest(get(EPISODE_ENDPOINT, "tt0944947", "abc", "1"), token);
        assertBadRequest(get(EPISODE_ENDPOINT, "tt0944947", "1", "abc"), token);
        assertBadRequest(get(MOVIE_ENDPOINT, "tt0133093").param("source", "unknown"), token);
        assertBadRequest(get(SEASONS_ENDPOINT, "tt0944947").param("source", "unknown"), token);
        assertBadRequest(get(EPISODES_ENDPOINT, "tt0944947", "1").param("source", "unknown"), token);
        assertBadRequest(
                get(EPISODE_ENDPOINT, "tt0944947", "1", "1").param("source", "unknown"),
                token);
        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void playbackDoesNotChangeSyncSections() throws Exception {
        String token = registerAndGetAccessToken("sync-unchanged@example.com");
        putSection(token, "settings", "{\"source\":\"vidlink\"}");
        putSection(
                token,
                "favorites",
                "[{\"id\":\"tt0133093\",\"title\":\"Matrix\",\"year\":\"1999\","
                        + "\"type\":\"movie\",\"poster\":null}]");
        TMDB.answer(200, FIND_RESPONSE);

        JsonNode before = json(mockMvc.perform(authorized(get("/api/sync"), token))
                .andExpect(status().isOk()));

        assertPlaybackUrl(
                token,
                get(MOVIE_ENDPOINT, "tt0133093"),
                "https://vidlink.pro/movie/603?autoplay=true",
                "vidlink",
                "VidLink");

        JsonNode after = json(mockMvc.perform(authorized(get("/api/sync"), token))
                .andExpect(status().isOk()));

        assertThat(after).isEqualTo(before);
    }

    private void assertBadGatewayWithoutKeyOrUrl(ResultActions result, CapturedOutput output)
            throws Exception {
        String body = result
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(body).doesNotContain(FAKE_KEY, TMDB.address());
        assertThat(output.getAll())
                .contains("tmdb_request_failed")
                .doesNotContain(FAKE_KEY, TMDB.address());
    }

    private void assertBadRequest(MockHttpServletRequestBuilder request, String token)
            throws Exception {
        mockMvc.perform(authorized(request, token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    private void assertPlaybackUrl(
            String token,
            MockHttpServletRequestBuilder request,
            String expectedUrl,
            String expectedSource,
            String expectedLabel) throws Exception {
        mockMvc.perform(authorized(request, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(expectedUrl))
                .andExpect(jsonPath("$.source").value(expectedSource))
                .andExpect(jsonPath("$.sourceLabel").value(expectedLabel));
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private MockHttpServletRequestBuilder authorized(
            MockHttpServletRequestBuilder request,
            String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private void putSettings(String token, String payloadJson) throws Exception {
        putSection(token, "settings", payloadJson);
    }

    private void putSection(String token, String section, String payloadJson) throws Exception {
        mockMvc.perform(put("/api/sync/" + section)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":" + payloadJson + "}"))
                .andExpect(status().isOk());
    }

    private String registerAndGetAccessToken(String email) throws Exception {
        RegisterRequest request = new RegisterRequest(
                email,
                "secretPass123",
                "Playback User",
                "web",
                "Browser");
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        TestAccounts.approve(userRepository, email);

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }

    private static String queryParameter(URI uri, String name) {
        String query = uri.getRawQuery();

        if (query == null) {
            return null;
        }

        for (String parameter : query.split("&")) {
            String[] parts = parameter.split("=", 2);

            if (parts[0].equals(name)) {
                return URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
            }
        }

        return null;
    }

    private static void respondJson(HttpExchange exchange, int status, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().add("Content-Type", "application/json;charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
