package pt.adrianojlt.modb.titles;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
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
@TestPropertySource(properties = "app.tmdb.api-key=" + PersonIntegrationTest.FAKE_KEY)
class PersonIntegrationTest {

    static final String FAKE_KEY = "fake-person-key";

    private static final int MAX_CALLS_PER_MINUTE = 60;
    private static final String PERSON_ENDPOINT = "/api/people/{tmdbId}";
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
    void personHasNameDepartmentPhotoAndTitlesFromOneCall() throws Exception {
        String token = registerAndGetAccessToken("person@example.com");
        TMDB.answer(200, """
                {
                  "id": 525,
                  "name": "Christopher Nolan",
                  "known_for_department": "Directing",
                  "profile_path": "/n.jpg",
                  "combined_credits": {
                    "cast": [
                      {"id": 1, "media_type": "tv", "name": "A series", "first_air_date": "2008-01-20",
                       "poster_path": null, "character": "Selfridge", "genre_ids": [18]}
                    ],
                    "crew": [
                      {"id": 27205, "media_type": "movie", "title": "Inception", "release_date": "2010-07-15",
                       "poster_path": "/i.jpg", "job": "Director"}
                    ]
                  }
                }
                """);

        JsonNode response = json(person(token, "525").andExpect(status().isOk()));

        assertThat(response).isEqualTo(objectMapper.readTree("""
                {
                  "tmdbId": "525",
                  "name": "Christopher Nolan",
                  "department": "Directing",
                  "photo": "https://image.tmdb.org/t/p/w342/n.jpg",
                  "acting": [
                    {"tmdbId": "1", "type": "series", "title": "A series", "year": "2008", "poster": null,
                     "department": null}
                  ],
                  "directing": [
                    {"tmdbId": "27205", "type": "movie", "title": "Inception", "year": "2010",
                     "poster": "https://image.tmdb.org/t/p/w342/i.jpg", "department": null}
                  ]
                }
                """));
        assertThat(TMDB.requestedPath()).isEqualTo("/person/525");
        assertThat(TMDB.requestedParameter("language")).isEqualTo("pt-PT");
        assertThat(TMDB.requestedParameter("append_to_response")).isEqualTo("combined_credits");
        assertThat(TMDB.requestedParameter("api_key")).isEqualTo(FAKE_KEY);
    }

    @Test
    void actingLeavesOutAppearancesAsThemselvesAndNewsAndTalkShows() throws Exception {
        String token = registerAndGetAccessToken("acting@example.com");
        answerCredits("""
                {"cast": [
                  {"id": 1, "media_type": "movie", "title": "Self", "character": "Self"},
                  {"id": 2, "media_type": "movie", "title": "Archive", "character": "Himself (archive footage)"},
                  {"id": 3, "media_type": "movie", "title": "Host", "character": " self - Host"},
                  {"id": 4, "media_type": "movie", "title": "Herself", "character": "HERSELF"},
                  {"id": 5, "media_type": "movie", "title": "Themselves", "character": "Themselves"},
                  {"id": 6, "media_type": "tv", "name": "Talk show", "character": "Guest", "genre_ids": [35, 10767]},
                  {"id": 7, "media_type": "tv", "name": "News", "character": "Guest", "genre_ids": [10763]},
                  {"id": 8, "media_type": "tv", "name": "Mr Selfridge", "character": "Selfridge", "genre_ids": [18]}
                ]}
                """);

        JsonNode response = json(person(token, "1").andExpect(status().isOk()));

        assertThat(titles(response, "acting")).containsExactly("Mr Selfridge");
        assertThat(titles(response, "directing")).isEmpty();
    }

    @Test
    void directingHasOnlyTheTitlesDirectedByThePerson() throws Exception {
        String token = registerAndGetAccessToken("directing@example.com");
        answerCredits("""
                {"crew": [
                  {"id": 1, "media_type": "movie", "title": "Produced", "job": "Producer", "vote_count": 99},
                  {"id": 2, "media_type": "movie", "title": "Directed", "job": "Director", "vote_count": 10},
                  {"id": 3, "media_type": "movie", "title": "Written", "job": "Writer", "vote_count": 50},
                  {"id": 4, "media_type": "movie", "title": "Photographed", "job": "Director of Photography"},
                  {"id": 2, "media_type": "movie", "title": "Directed", "job": "Writer", "vote_count": 10}
                ]}
                """);

        JsonNode response = json(person(token, "1").andExpect(status().isOk()));

        assertThat(titles(response, "acting")).isEmpty();
        assertThat(titles(response, "directing")).containsExactly("Directed");
    }

    @Test
    void titlesAppearOnceFromMoreToFewerVotes() throws Exception {
        String token = registerAndGetAccessToken("votes@example.com");
        answerCredits("""
                {
                  "cast": [
                    {"id": 1, "media_type": "movie", "title": "No votes", "character": ""},
                    {"id": 2, "media_type": "movie", "title": "Few votes", "character": "A", "vote_count": 5},
                    {"id": 3, "media_type": "tv", "name": "Two characters", "character": "B", "vote_count": 50},
                    {"id": 4, "media_type": "movie", "title": "Most votes", "character": "C", "vote_count": 900},
                    {"id": 3, "media_type": "tv", "name": "Two characters", "character": "D", "vote_count": 50}
                  ],
                  "crew": [
                    {"id": 5, "media_type": "movie", "title": "Fewer", "job": "Director", "vote_count": 1},
                    {"id": 6, "media_type": "movie", "title": "More", "job": "Director", "vote_count": 2},
                    {"id": 5, "media_type": "movie", "title": "Fewer", "job": "Director", "vote_count": 1}
                  ]
                }
                """);

        JsonNode response = json(person(token, "1").andExpect(status().isOk()));

        assertThat(titles(response, "acting"))
                .containsExactly("Most votes", "Two characters", "Few votes", "No votes");
        assertThat(titles(response, "directing")).containsExactly("More", "Fewer");
    }

    @Test
    void movieAndSeriesWithTheSameIdBothAppear() throws Exception {
        String token = registerAndGetAccessToken("same-id@example.com");
        answerCredits("""
                {"cast": [
                  {"id": 2, "media_type": "movie", "title": "The movie", "character": "A", "vote_count": 9},
                  {"id": 2, "media_type": "tv", "name": "The series", "character": "B", "vote_count": 8}
                ]}
                """);

        JsonNode response = json(person(token, "1").andExpect(status().isOk()));

        assertThat(titles(response, "acting")).containsExactly("The movie", "The series");
    }

    @Test
    void missingAndNullFieldsAndUnknownTypesNeverFail() throws Exception {
        String token = registerAndGetAccessToken("missing@example.com");
        answerCredits("""
                {
                  "cast": [
                    {"id": 1, "media_type": "movie", "title": "Nulls", "character": null, "genre_ids": null,
                     "vote_count": null, "release_date": null, "poster_path": null},
                    {"id": 2, "media_type": "movie", "title": "Nothing else"},
                    {"id": 3, "media_type": "movie", "title": null},
                    {"id": null, "media_type": "movie", "title": "No ID"},
                    {"id": 4, "media_type": null, "title": "No type"},
                    {"id": 5, "media_type": "collection", "name": "Unknown type"},
                    {"id": 6, "media_type": "person", "name": "A person"},
                    {},
                    null
                  ],
                  "crew": [
                    {"id": 7, "media_type": "movie", "title": "No job"},
                    {"id": 8, "media_type": "movie", "title": "Null job", "job": null},
                    {"id": 9, "media_type": "collection", "name": "Unknown type", "job": "Director"},
                    null
                  ]
                }
                """);

        JsonNode response = json(person(token, "1").andExpect(status().isOk()));

        assertThat(titles(response, "acting")).containsExactly("Nulls", "Nothing else");
        assertThat(titles(response, "directing")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\": \"A person\"}",
            "{\"name\": \"A person\", \"combined_credits\": null}",
            "{\"name\": \"A person\", \"combined_credits\": {}}",
            "{\"name\": \"A person\", \"known_for_department\": null, \"profile_path\": null,"
                    + " \"combined_credits\": {\"cast\": null, \"crew\": null}}",
            "{\"name\": \"A person\", \"known_for_department\": \"\", \"profile_path\": \"\","
                    + " \"combined_credits\": {\"cast\": [], \"crew\": []}}"
    })
    void personWithoutCreditsHasEmptyLists(String body) throws Exception {
        String token = registerAndGetAccessToken("no-credits@example.com");
        TMDB.answer(200, body);

        JsonNode response = json(person(token, "7").andExpect(status().isOk()));

        assertThat(response).isEqualTo(objectMapper.readTree("""
                {"tmdbId": "7", "name": "A person", "department": null, "photo": null, "acting": [], "directing": []}
                """));
    }

    @Test
    void unknownPersonIsNotFound() throws Exception {
        String token = registerAndGetAccessToken("unknown@example.com");
        TMDB.answer(404, "{\"status_code\": 34}");

        person(token, "999")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @ParameterizedTest
    @ValueSource(ints = {300, 401, 429, 500, 503})
    void tmdbErrorIsABadGatewayWithoutKeyOrUrl(int tmdbStatus, CapturedOutput output) throws Exception {
        String token = registerAndGetAccessToken("status@example.com");
        TMDB.answer(tmdbStatus, "{\"status_message\": \"" + TMDB.baseUrl() + "?api_key=" + FAKE_KEY + "\"}");

        assertBadGatewayWithoutKeyOrUrl(person(token, "525"), output);
    }

    @Test
    void droppedConnectionIsABadGatewayWithoutKeyOrUrl(CapturedOutput output) throws Exception {
        String token = registerAndGetAccessToken("dropped@example.com");
        TMDB.answerWith(exchange -> exchange.close());

        assertBadGatewayWithoutKeyOrUrl(person(token, "525"), output);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    void invalidIdIsABadRequest(String tmdbId) throws Exception {
        String token = registerAndGetAccessToken("invalid@example.com");

        person(token, tmdbId)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void requestWithoutTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get(PERSON_ENDPOINT, "525"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        assertThat(TMDB.requestCount()).isZero();
    }

    @Test
    void limitIsSharedWithTheTitleEndpoints(CapturedOutput output) throws Exception {
        String token = registerAndGetAccessToken("limited@example.com");
        String otherToken = registerAndGetAccessToken("other@example.com");

        for (int i = 0; i < MAX_CALLS_PER_MINUTE / 3; i++) {
            person(token, "525").andExpect(status().isOk());
            search(token).andExpect(status().isOk());
            imdbId(token).andExpect(status().isOk());
        }

        person(token, "525")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
        search(token).andExpect(status().isTooManyRequests());
        imdbId(token).andExpect(status().isTooManyRequests());

        assertThat(TMDB.requestCount()).isEqualTo(MAX_CALLS_PER_MINUTE);
        assertThat(output.getAll()).doesNotContain(FAKE_KEY, TMDB.address());

        person(otherToken, "525").andExpect(status().isOk());

        given(clock.instant()).willReturn(now.plusSeconds(61));

        person(token, "525").andExpect(status().isOk());
    }

    private void answerCredits(String credits) {
        TMDB.answer(200, "{\"id\": 1, \"name\": \"A person\", \"combined_credits\": " + credits + "}");
    }

    private List<String> titles(JsonNode response, String list) {
        return response.path(list).findValuesAsText("title");
    }

    private ResultActions person(String token, String tmdbId) throws Exception {
        return mockMvc.perform(authorized(get(PERSON_ENDPOINT, tmdbId), token));
    }

    private ResultActions search(String token) throws Exception {
        return mockMvc.perform(authorized(get(SEARCH_ENDPOINT).param("q", "matrix"), token));
    }

    private ResultActions imdbId(String token) throws Exception {
        return mockMvc.perform(authorized(get(IMDB_ID_ENDPOINT, "movie", "603"), token));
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

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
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
