package pt.adrianojlt.modb.titles;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pt.adrianojlt.modb.auth.TestAccounts;
import pt.adrianojlt.modb.auth.dto.RegisterRequest;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.tmdb.api-key=" + TitleSearchIntegrationTest.FAKE_KEY)
class TitleSearchIntegrationTest {

    static final String FAKE_KEY = "fake-tmdb-key";

    private static final int MAX_CALLS_PER_MINUTE = 60;
    private static final String SEARCH_ENDPOINT = "/api/titles/search";
    private static final String IMDB_ID_ENDPOINT = "/api/titles/{type}/{tmdbId}/imdb-id";
    private static final FakeTmdb TMDB = new FakeTmdb();

    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @MockitoBean
    private Clock clock;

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
        given(clock.instant()).willReturn(now);
        TMDB.reset();

        userSyncRepository.deleteAll();
        exchangeCodeRepository.deleteAll();
        deviceCodeRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void endpointsRejectRequestsWithoutToken() throws Exception {
        mockMvc.perform(get(SEARCH_ENDPOINT).param("q", "matrix"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get(IMDB_ID_ENDPOINT, "movie", "603"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void searchOfAllTypesKeepsMoviesPeopleAndSeriesInOrder() throws Exception {
        String token = registerAndGetAccessToken("all@example.com");
        TMDB.answer(200, """
                {
                  "page": 2,
                  "results": [
                    {"id": 603, "media_type": "movie", "title": "Matrix", "release_date": "1999-03-31",
                     "poster_path": "/abc.jpg"},
                    {"id": 6384, "media_type": "person", "name": "Keanu Reeves", "profile_path": "/p.jpg",
                     "known_for_department": "Acting"},
                    {"id": 70523, "media_type": "tv", "name": "Dark", "first_air_date": "2017-12-01",
                     "poster_path": "/dark.jpg"}
                  ],
                  "total_pages": 4
                }
                """);

        JsonNode response = json(search(token, "matrix", "all", "2").andExpect(status().isOk()));

        assertThat(response).isEqualTo(objectMapper.readTree("""
                {
                  "items": [
                    {"tmdbId": "603", "type": "movie", "title": "Matrix", "year": "1999",
                     "poster": "https://image.tmdb.org/t/p/w342/abc.jpg", "department": null},
                    {"tmdbId": "6384", "type": "person", "title": "Keanu Reeves", "year": "",
                     "poster": "https://image.tmdb.org/t/p/w342/p.jpg", "department": "Acting"},
                    {"tmdbId": "70523", "type": "series", "title": "Dark", "year": "2017",
                     "poster": "https://image.tmdb.org/t/p/w342/dark.jpg", "department": null}
                  ],
                  "page": 2,
                  "totalPages": 4
                }
                """));
        assertThat(TMDB.requestedPath()).isEqualTo("/search/multi");
        assertThat(TMDB.requestedParameter("page")).isEqualTo("2");
        assertThat(TMDB.requestedParameter("language")).isEqualTo("pt-PT");
        assertThat(TMDB.requestedParameter("api_key")).isEqualTo(FAKE_KEY);
    }

    @Test
    void typeAndPageDefaultToAllAndOne() throws Exception {
        String token = registerAndGetAccessToken("defaults@example.com");

        mockMvc.perform(authorized(get(SEARCH_ENDPOINT).param("q", "matrix"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalPages").value(0));

        assertThat(TMDB.requestedPath()).isEqualTo("/search/multi");
        assertThat(TMDB.requestedParameter("page")).isEqualTo("1");
    }

    @ParameterizedTest
    @CsvSource({
            "movie, /search/movie, title, release_date",
            "series, /search/tv, name, first_air_date"
    })
    void searchOfOneTypeUsesItsOwnSearch(
            String type,
            String expectedPath,
            String titleField,
            String dateField) throws Exception {
        String token = registerAndGetAccessToken("one-type@example.com");
        TMDB.answer(200, """
                {"results": [{"id": 1, "%s": "A title", "%s": "2020-01-02"}], "total_pages": 1}
                """.formatted(titleField, dateField));

        search(token, "title", type, "1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value(type))
                .andExpect(jsonPath("$.items[0].title").value("A title"))
                .andExpect(jsonPath("$.items[0].year").value("2020"));

        assertThat(TMDB.requestedPath()).isEqualTo(expectedPath);
    }

    @Test
    void searchOfPeopleUsesThePersonSearchAndEveryItemIsAPerson() throws Exception {
        String token = registerAndGetAccessToken("people@example.com");
        TMDB.answer(200, """
                {
                  "results": [
                    {"id": 525, "name": "Christopher Nolan", "known_for_department": "Directing",
                     "profile_path": "/n.jpg"},
                    {"id": 526, "name": "Nulls", "known_for_department": null, "profile_path": null},
                    {"id": 527, "name": "Nothing else"},
                    {"id": 528, "name": null}
                  ],
                  "total_pages": 1
                }
                """);

        JsonNode response = json(search(token, "nolan", "person", "1").andExpect(status().isOk()));

        assertThat(response).isEqualTo(objectMapper.readTree("""
                {
                  "items": [
                    {"tmdbId": "525", "type": "person", "title": "Christopher Nolan", "year": "",
                     "poster": "https://image.tmdb.org/t/p/w342/n.jpg", "department": "Directing"},
                    {"tmdbId": "526", "type": "person", "title": "Nulls", "year": "", "poster": null,
                     "department": null},
                    {"tmdbId": "527", "type": "person", "title": "Nothing else", "year": "", "poster": null,
                     "department": null}
                  ],
                  "page": 1,
                  "totalPages": 1
                }
                """));
        assertThat(TMDB.requestedPath()).isEqualTo("/search/person");
    }

    @Test
    void departmentIsAlwaysNullForMoviesAndSeries() throws Exception {
        String token = registerAndGetAccessToken("department@example.com");
        TMDB.answer(200, """
                {"results": [
                  {"id": 1, "media_type": "movie", "title": "A movie", "known_for_department": "Acting"},
                  {"id": 2, "media_type": "tv", "name": "A series", "known_for_department": "Acting"}
                ]}
                """);

        JsonNode response = json(search(token, "a", "all", "1").andExpect(status().isOk()));

        assertThat(response.path("items").findValues("department"))
                .hasSize(2)
                .allMatch(JsonNode::isNull);
    }

    @Test
    void missingAndNullFieldsNeverFailAndResultsWithoutTitleAreLeftOut() throws Exception {
        String token = registerAndGetAccessToken("missing@example.com");
        TMDB.answer(200, """
                {
                  "results": [
                    {"id": 1, "media_type": "movie", "title": "Nothing else"},
                    {"id": 2, "media_type": "movie", "title": "Nulls", "release_date": null, "poster_path": null},
                    {"id": 3, "media_type": "tv", "name": "Empty", "first_air_date": "", "poster_path": ""},
                    {"id": 4, "media_type": "movie"},
                    {"id": 5, "media_type": "tv", "name": null},
                    {"id": 6, "media_type": "movie", "title": " "},
                    {"id": null, "media_type": "movie", "title": "No ID"},
                    {"id": 7, "media_type": null, "title": "No type"},
                    {},
                    null
                  ],
                  "total_pages": null
                }
                """);

        JsonNode response = json(search(token, "x", "all", "1").andExpect(status().isOk()));

        assertThat(response).isEqualTo(objectMapper.readTree("""
                {
                  "items": [
                    {"tmdbId": "1", "type": "movie", "title": "Nothing else", "year": "", "poster": null,
                     "department": null},
                    {"tmdbId": "2", "type": "movie", "title": "Nulls", "year": "", "poster": null,
                     "department": null},
                    {"tmdbId": "3", "type": "series", "title": "Empty", "year": "", "poster": null,
                     "department": null}
                  ],
                  "page": 1,
                  "totalPages": 0
                }
                """));

        TMDB.answer(200, "{\"results\": null}");

        search(token, "x", "all", "1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void searchTextReachesTmdbAsTyped() throws Exception {
        String text = "Tom & Jerry: \u00c9 + 100% {x}";
        String token = registerAndGetAccessToken("encoding@example.com");

        search(token, text, "all", "1").andExpect(status().isOk());

        assertThat(TMDB.requestedParameter("query")).isEqualTo(text);
    }

    @Test
    void searchTextIsTrimmedBeforeItsLengthIsChecked() throws Exception {
        String longest = "#".repeat(100);
        String token = registerAndGetAccessToken("trim@example.com");

        search(token, "  " + longest + "  ", "all", "500").andExpect(status().isOk());

        assertThat(TMDB.requestedParameter("query")).isEqualTo(longest);
    }

    @Test
    void imdbIdIsReturnedOrNullWhenTmdbHasNone() throws Exception {
        String token = registerAndGetAccessToken("imdb@example.com");
        TMDB.answerWith(exchange -> {
            String path = exchange.getRequestURI().getPath();
            int status = path.contains("/404/") ? 404 : 200;
            String body = switch (path) {
                case "/3/movie/603/external_ids" -> "{\"id\": 603, \"imdb_id\": \"tt0133093\"}";
                case "/3/tv/70523/external_ids" -> "{\"id\": 70523, \"imdb_id\": \"tt5753856\"}";
                case "/3/movie/1/external_ids" -> "{\"id\": 1, \"imdb_id\": null}";
                case "/3/movie/2/external_ids" -> "{\"id\": 2, \"imdb_id\": \"\"}";
                default -> "{}";
            };

            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length());
            exchange.getResponseBody().write(body.getBytes());
            exchange.close();
        });

        assertThat(imdbId(token, "movie", "603")).isEqualTo("{\"imdbId\":\"tt0133093\"}");
        assertThat(imdbId(token, "series", "70523")).isEqualTo("{\"imdbId\":\"tt5753856\"}");

        for (String idWithoutImdbId : new String[] {"1", "2", "3", "404"}) {
            assertThat(imdbId(token, "movie", idWithoutImdbId)).isEqualTo("{\"imdbId\":null}");
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {300, 401, 404, 429, 500, 503})
    void tmdbErrorOnSearchIsABadGatewayWithoutKeyOrUrl(int tmdbStatus, CapturedOutput output) throws Exception {
        String token = registerAndGetAccessToken("status@example.com");
        TMDB.answer(tmdbStatus, "{\"status_message\": \"" + TMDB.baseUrl() + "?api_key=" + FAKE_KEY + "\"}");

        assertBadGatewayWithoutKeyOrUrl(search(token, "matrix", "all", "1"), output);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{\"results\": [", "<html></html>", "[]", "null", "\"text\""})
    void unusableTmdbBodyIsABadGatewayWithoutKeyOrUrl(String body, CapturedOutput output) throws Exception {
        String token = registerAndGetAccessToken("body@example.com");
        TMDB.answer(200, body);

        assertBadGatewayWithoutKeyOrUrl(search(token, "matrix", "all", "1"), output);
    }

    @Test
    void droppedConnectionIsABadGatewayWithoutKeyOrUrl(CapturedOutput output) throws Exception {
        String token = registerAndGetAccessToken("dropped@example.com");
        TMDB.answerWith(exchange -> exchange.close());

        assertBadGatewayWithoutKeyOrUrl(search(token, "matrix", "all", "1"), output);
    }

    /** Waits for the real read timeout of 10 seconds. */
    @Test
    void tmdbTimeoutIsABadGatewayWithoutKeyOrUrl(CapturedOutput output) throws Exception {
        CountDownLatch testFinished = new CountDownLatch(1);
        String token = registerAndGetAccessToken("timeout@example.com");
        TMDB.answerWith(exchange -> {
            awaitUpTo30Seconds(testFinished);
            exchange.close();
        });

        try {
            assertBadGatewayWithoutKeyOrUrl(search(token, "matrix", "all", "1"), output);
            assertThat(output.getAll()).contains("tmdb_request_failed reason=SocketTimeoutException");
        } finally {
            testFinished.countDown();
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 429, 500})
    void tmdbErrorOnImdbIdIsABadGatewayWithoutKeyOrUrl(int tmdbStatus, CapturedOutput output) throws Exception {
        String token = registerAndGetAccessToken("imdb-status@example.com");
        TMDB.answer(tmdbStatus, "{}");

        assertBadGatewayWithoutKeyOrUrl(
                mockMvc.perform(authorized(get(IMDB_ID_ENDPOINT, "movie", "603"), token)),
                output);
    }

    @Test
    void invalidSearchParametersAreABadRequest() throws Exception {
        String token = registerAndGetAccessToken("invalid-search@example.com");

        assertBadRequest(get(SEARCH_ENDPOINT), token);
        assertBadRequest(get(SEARCH_ENDPOINT).param("q", ""), token);
        assertBadRequest(get(SEARCH_ENDPOINT).param("q", "   "), token);
        assertBadRequest(get(SEARCH_ENDPOINT).param("q", "a".repeat(101)), token);
        assertBadRequest(get(SEARCH_ENDPOINT).param("q", "matrix").param("page", "0"), token);
        assertBadRequest(get(SEARCH_ENDPOINT).param("q", "matrix").param("page", "501"), token);
        assertBadRequest(get(SEARCH_ENDPOINT).param("q", "matrix").param("page", "abc"), token);
        assertBadRequest(get(SEARCH_ENDPOINT).param("q", "matrix").param("type", "tv"), token);

        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void invalidImdbIdParametersAreABadRequest() throws Exception {
        String token = registerAndGetAccessToken("invalid-imdb@example.com");

        assertBadRequest(get(IMDB_ID_ENDPOINT, "tv", "603"), token);
        assertBadRequest(get(IMDB_ID_ENDPOINT, "all", "603"), token);
        assertBadRequest(get(IMDB_ID_ENDPOINT, "person", "603"), token);
        assertBadRequest(get(IMDB_ID_ENDPOINT, "movie", "0"), token);
        assertBadRequest(get(IMDB_ID_ENDPOINT, "movie", "-1"), token);
        assertBadRequest(get(IMDB_ID_ENDPOINT, "movie", "abc"), token);

        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void limitIsSharedByBothEndpointsAndSeparateForEachUser() throws Exception {
        String token = registerAndGetAccessToken("limited@example.com");
        String otherToken = registerAndGetAccessToken("other@example.com");

        for (int i = 0; i < MAX_CALLS_PER_MINUTE / 2; i++) {
            search(token, "matrix", "all", "1").andExpect(status().isOk());
            imdbId(token, "movie", "603");
        }

        search(token, "matrix", "all", "1")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
        mockMvc.perform(authorized(get(IMDB_ID_ENDPOINT, "movie", "603"), token))
                .andExpect(status().isTooManyRequests());

        assertThat(TMDB.requestCount()).isEqualTo(MAX_CALLS_PER_MINUTE);

        search(otherToken, "matrix", "all", "1").andExpect(status().isOk());

        given(clock.instant()).willReturn(now.plusSeconds(61));

        search(token, "matrix", "all", "1").andExpect(status().isOk());
    }

    private void assertBadGatewayWithoutKeyOrUrl(ResultActions result, CapturedOutput output) throws Exception {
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

    private void assertBadRequest(MockHttpServletRequestBuilder request, String token) throws Exception {
        mockMvc.perform(authorized(request, token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    private ResultActions search(String token, String query, String type, String page) throws Exception {
        return mockMvc.perform(authorized(
                get(SEARCH_ENDPOINT).param("q", query).param("type", type).param("page", page),
                token));
    }

    private String imdbId(String token, String type, String tmdbId) throws Exception {
        return mockMvc.perform(authorized(get(IMDB_ID_ENDPOINT, type, tmdbId), token))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private void awaitUpTo30Seconds(CountDownLatch latch) {
        try {
            latch.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private String registerAndGetAccessToken(String email) throws Exception {
        RegisterRequest request = new RegisterRequest(
                email,
                "secretPass123",
                "Titles User",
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
}
