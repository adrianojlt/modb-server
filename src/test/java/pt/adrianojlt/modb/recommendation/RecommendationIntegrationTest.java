package pt.adrianojlt.modb.recommendation;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.LongStream;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.EntityManagerFactory;
import pt.adrianojlt.modb.auth.dto.LoginRequest;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.entity.UserRole;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.recommendation.repository.RecommendationRepository;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The clock only moves when a test moves it. */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecommendationIntegrationTest {

    private static final long UNKNOWN_ID = 999_999L;
    private static final String PASSWORD = "secretPass123";
    private static final String ANA_EMAIL = "ana@example.com";
    private static final String RUI_EMAIL = "rui@example.com";
    private static final String ADMIN_EMAIL = "admin@example.com";
    private static final String ENDPOINT = "/api/recommendations";
    private static final String ADMIN_ENDPOINT = "/api/admin/recommendations";

    private static final String MOVIE = "movie";
    private static final String SERIES = "series";
    private static final String MOVIE_ID = "tt0110912";
    private static final String SERIES_ID = "tt0903747";
    private static final String MESSAGE = "Vê isto, vais gostar";

    private Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    private Long anaId;
    private Long ruiId;
    private Long adminId;
    private String anaToken;
    private String ruiToken;
    private String adminToken;

    @MockitoBean
    private Clock clock;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserSyncRepository userSyncRepository;

    @Autowired
    private DeviceCodeRepository deviceCodeRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @Autowired
    private AuthExchangeCodeRepository exchangeCodeRepository;

    @Autowired
    private RecommendationRepository recommendationRepository;

    @BeforeEach
    void createAccounts() throws Exception {
        given(clock.instant()).willAnswer(invocation -> now);

        recommendationRepository.deleteAll();
        userSyncRepository.deleteAll();
        exchangeCodeRepository.deleteAll();
        deviceCodeRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();

        adminId = saveUser(ADMIN_EMAIL, "Adriano", UserRole.ADMIN);
        anaId = saveUser(ANA_EMAIL, "Ana", UserRole.USER);
        ruiId = saveUser(RUI_EMAIL, null, UserRole.USER);
        adminToken = login(ADMIN_EMAIL);
        anaToken = login(ANA_EMAIL);
        ruiToken = login(RUI_EMAIL);
    }

    @Test
    void eachChosenUserGetsTheTitleWithExactlyTheContractFields() throws Exception {
        assertThat(received(anaToken)).isEmpty();

        send(body(MOVIE_ID, MOVIE, "  " + MESSAGE + "  ", anaId, ruiId))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        JsonNode expected = objectMapper.readTree("""
                {"items": [{
                  "id": "tt0110912",
                  "title": "Pulp Fiction",
                  "year": "1994",
                  "type": "movie",
                  "poster": "https://example.com/p.jpg",
                  "message": "Vê isto, vais gostar",
                  "recommendedBy": "Adriano"
                }]}""");

        assertThat(json(perform(anaToken, get(ENDPOINT)))).isEqualTo(expected);
        assertThat(json(perform(ruiToken, get(ENDPOINT)))).isEqualTo(expected);
        assertThat(received(adminToken)).isEmpty();
    }

    @Test
    void adminCanRecommendToThemselves() throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, adminId));

        assertThat(received(adminToken)).singleElement()
                .satisfies(item -> assertThat(item.get("id").asText()).isEqualTo(MOVIE_ID));
    }

    @Test
    void repeatedUserCountsOnceAndABlankMessageIsNull() throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, "   ", anaId, anaId));

        assertThat(recommendationRepository.count()).isEqualTo(1);
        assertThat(received(anaToken).get(0).get("message").isNull()).isTrue();
    }

    @Test
    void senderWithoutANameIsNullAndNeverTheEmail() throws Exception {
        Long namelessId = saveUser("nameless@example.com", null, UserRole.ADMIN);

        perform(login("nameless@example.com"), withBody(
                post(ADMIN_ENDPOINT),
                body(MOVIE_ID, MOVIE, null, namelessId, anaId)))
                .andExpect(status().isNoContent());

        assertThat(received(anaToken).get(0).get("recommendedBy").isNull()).isTrue();
    }

    @Test
    void newestRecommendationComesFirst() throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, null, anaId));
        advanceClock();
        sendOk(body(SERIES_ID, SERIES, null, anaId));

        assertThat(received(anaToken).findValuesAsText("id")).containsExactly(SERIES_ID, MOVIE_ID);
        assertThat(listed().findValuesAsText("id")).containsExactly(SERIES_ID, MOVIE_ID);

        advanceClock();
        sendOk(body(MOVIE_ID, MOVIE, null, anaId));

        assertThat(received(anaToken).findValuesAsText("id")).containsExactly(MOVIE_ID, SERIES_ID);
        assertThat(listed().findValuesAsText("id")).containsExactly(MOVIE_ID, SERIES_ID);
    }

    @Test
    void unknownUserIsNotFoundAndNobodyGetsTheTitle() throws Exception {
        send(body(MOVIE_ID, MOVIE, MESSAGE, anaId, UNKNOWN_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        assertThat(recommendationRepository.count()).isZero();
        assertThat(received(anaToken)).isEmpty();
    }

    @Test
    void invalidRequestsAreRefusedAndStoreNothing() throws Exception {
        List<String> invalidBodies = List.of(
                body(MOVIE_ID, MOVIE, "a".repeat(201), anaId),
                body("tt123", MOVIE, MESSAGE, anaId),
                body("tt12345678901", MOVIE, MESSAGE, anaId),
                body("0110912", MOVIE, MESSAGE, anaId),
                body(MOVIE_ID, "person", MESSAGE, anaId),
                body(MOVIE_ID, MOVIE, MESSAGE),
                bodyWith("id", null),
                bodyWith("title", " "),
                bodyWith("title", "a".repeat(301)),
                bodyWith("year", null),
                bodyWith("type", null),
                bodyWith("poster", "http://example.com/p.jpg"),
                bodyWith("userIds", null),
                bodyWith("userIds", Arrays.asList(anaId, null)),
                bodyWith("userIds", LongStream.rangeClosed(1, 201).boxed().toList()),
                "{");

        for (String invalidBody : invalidBodies) {
            send(invalidBody)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        assertThat(recommendationRepository.count()).isZero();
    }

    @Test
    void longestMessageFitsWithoutTheSpacesAroundIt() throws Exception {
        String longest = "é".repeat(200);

        sendOk(body(MOVIE_ID, MOVIE, " " + longest + " ", anaId));

        assertThat(received(anaToken).get(0).get("message").asText()).isEqualTo(longest);
    }

    @Test
    void onlyAnAdminManagesRecommendations() throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId));
        long recommendationId = listed().get(0).get("recommendationId").asLong();
        saveUser("pending@example.com", "Pending", UserRole.PENDING);
        String pendingToken = login("pending@example.com");

        for (MockHttpServletRequestBuilder request : adminRequests(recommendationId)) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401));
        }

        for (String token : List.of(anaToken, pendingToken)) {
            for (MockHttpServletRequestBuilder request : adminRequests(recommendationId)) {
                perform(token, request)
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.status").value(403));
            }
        }

        assertThat(recommendationRepository.count()).isEqualTo(1);
    }

    @Test
    void receivedRecommendationsNeedAToken() throws Exception {
        mockMvc.perform(get(ENDPOINT)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(ENDPOINT + "/" + MOVIE_ID + "/dismiss")).andExpect(status().isUnauthorized());
    }

    @Test
    void pendingAccountGetsAndDismissesItsRecommendations() throws Exception {
        Long pendingId = saveUser("pending@example.com", "Pending", UserRole.PENDING);
        String pendingToken = login("pending@example.com");
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, pendingId));

        assertThat(received(pendingToken).findValuesAsText("id")).containsExactly(MOVIE_ID);

        dismiss(pendingToken, MOVIE_ID).andExpect(status().isNoContent());

        assertThat(received(pendingToken)).isEmpty();
    }

    @Test
    void dismissedTitleLeavesOnlyTheListOfThatUser() throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId, ruiId));
        sync(anaToken, "progress", "{\"movie:tt0110912\":{\"pos\":2400,\"dur\":6000,\"at\":1}}");
        assertThat(listedFor(anaId).get("dismissedAt").isNull()).isTrue();

        advanceClock();
        Instant dismissedAt = now;
        dismiss(anaToken, MOVIE_ID)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        advanceClock();
        dismiss(anaToken, MOVIE_ID).andExpect(status().isNoContent());

        assertThat(received(anaToken)).isEmpty();
        assertThat(received(ruiToken).findValuesAsText("id")).containsExactly(MOVIE_ID);
        assertThat(listedFor(ruiId).get("dismissedAt").isNull()).isTrue();
        assertThat(instantOf(listedFor(anaId), "dismissedAt")).isEqualTo(dismissedAt);
        assertThat(listedFor(anaId).get("status").asText()).isEqualTo("STARTED");
        assertThat(listedFor(anaId).get("progressPercent").asInt()).isEqualTo(40);
    }

    @Test
    void dismissOfAnUnknownTitleIsAcceptedAndOfAnInvalidIdIsNot() throws Exception {
        dismiss(anaToken, MOVIE_ID).andExpect(status().isNoContent());

        for (String id : List.of("tt123", "abc", "tt12345678901")) {
            dismiss(anaToken, id)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
    }

    @Test
    void startingToWatchDoesNotTakeTheRecommendationAway() throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId));

        sync(anaToken, "watched", "{\"movies\":[{\"id\":\"tt0110912\"}],\"episodes\":[]}");

        assertThat(received(anaToken).findValuesAsText("id")).containsExactly(MOVIE_ID);
    }

    @Test
    void recommendingADismissedTitleAgainReactivatesTheSameRecommendation() throws Exception {
        Long otherAdminId = saveUser("other@example.com", "Outro", UserRole.ADMIN);
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId));
        long recommendationId = listedFor(anaId).get("recommendationId").asLong();
        dismiss(anaToken, MOVIE_ID).andExpect(status().isNoContent());
        sync(anaToken, "progress", "{\"movie:tt0110912\":{\"pos\":2400,\"dur\":6000,\"at\":1}}");

        advanceClock();
        perform(login("other@example.com"), withBody(
                post(ADMIN_ENDPOINT),
                body(MOVIE_ID, MOVIE, "Outra mensagem", anaId, otherAdminId)))
                .andExpect(status().isNoContent());

        JsonNode item = listedFor(anaId);
        assertThat(recommendationRepository.count()).isEqualTo(2);
        assertThat(item.get("recommendationId").asLong()).isEqualTo(recommendationId);
        assertThat(item.get("message").asText()).isEqualTo("Outra mensagem");
        assertThat(item.get("dismissedAt").isNull()).isTrue();
        assertThat(item.get("previousStatus").asText()).isEqualTo("STARTED");
        assertThat(instantOf(item, "recommendedAt")).isEqualTo(now);
        assertThat(received(anaToken)).singleElement().satisfies(received -> {
            assertThat(received.get("message").asText()).isEqualTo("Outra mensagem");
            assertThat(received.get("recommendedBy").asText()).isEqualTo("Outro");
        });
    }

    @Test
    void recommendingAnActiveTitleAgainUpdatesTheMessageAndTheDate() throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId));
        advanceClock();
        sendOk(body(MOVIE_ID, MOVIE, null, anaId));

        assertThat(listed()).singleElement().satisfies(item -> {
            assertThat(item.get("message").isNull()).isTrue();
            assertThat(instantOf(item, "recommendedAt")).isEqualTo(now);
        });
    }

    @Test
    void simultaneousRequestsForTheSameUserStoreOneRecommendation() throws Exception {
        int requestCount = 4;
        CyclicBarrier barrier = new CyclicBarrier(requestCount);
        List<Future<Integer>> futures = new ArrayList<>();

        try (ExecutorService executor = Executors.newFixedThreadPool(requestCount)) {
            for (int i = 0; i < requestCount; i++) {
                futures.add(executor.submit(() -> {
                    barrier.await();
                    return send(body(MOVIE_ID, MOVIE, MESSAGE, anaId, ruiId)).andReturn().getResponse().getStatus();
                }));
            }

            for (Future<Integer> future : futures) {
                assertThat(future.get()).isEqualTo(204);
            }
        }

        assertThat(recommendationRepository.count()).isEqualTo(2);
    }

    @Test
    void movieGoesFromStartedToWatched() throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId));
        sync(anaToken, "progress", "{\"movie:tt0110912\":{\"pos\":2400,\"dur\":6000,\"at\":1}}");

        assertThat(listed().get(0)).isEqualTo(objectMapper.readTree("""
                {
                  "recommendationId": %d,
                  "userId": %d,
                  "userEmail": "ana@example.com",
                  "userDisplayName": "Ana",
                  "id": "tt0110912",
                  "title": "Pulp Fiction",
                  "year": "1994",
                  "type": "movie",
                  "poster": "https://example.com/p.jpg",
                  "message": "Vê isto, vais gostar",
                  "recommendedAt": "%s",
                  "dismissedAt": null,
                  "status": "STARTED",
                  "previousStatus": "NOT_STARTED",
                  "progressPercent": 40,
                  "lastSeason": null,
                  "lastEpisode": null,
                  "watchedEpisodes": null
                }""".formatted(recommendationRepository.findAll().getFirst().getId(), anaId, now)));

        sync(anaToken, "progress", "{}");
        sync(anaToken, "watched", "{\"movies\":[{\"id\":\"tt0110912\"}],\"episodes\":[]}");

        JsonNode item = listed().get(0);
        assertThat(item.get("status").asText()).isEqualTo("WATCHED");
        assertThat(item.get("progressPercent").asInt()).isEqualTo(100);
        assertThat(item.get("previousStatus").asText()).isEqualTo("NOT_STARTED");
    }

    @Test
    void seriesShowsItsLastEpisodeAndHowManyWereWatched() throws Exception {
        sendOk(body(SERIES_ID, SERIES, null, anaId));
        assertThat(listed().get(0).get("watchedEpisodes").asInt(-1)).isZero();

        sync(anaToken, "watched", "{\"movies\":[],\"episodes\":[\"tv:tt0903747:1:1\",\"tv:tt0903747:1:2\"]}");
        sync(anaToken, "progress", "{\"tv:tt0903747:1:3\":{\"pos\":1200,\"dur\":3000,\"at\":1}}");

        JsonNode item = listed().get(0);
        assertThat(item.get("status").asText()).isEqualTo("STARTED");
        assertThat(item.get("lastSeason").asInt()).isEqualTo(1);
        assertThat(item.get("lastEpisode").asInt()).isEqualTo(3);
        assertThat(item.get("progressPercent").asInt()).isEqualTo(40);
        assertThat(item.get("watchedEpisodes").asInt()).isEqualTo(2);
    }

    @Test
    void movieWatchedBeforeTheRecommendationIsMarked() throws Exception {
        sync(anaToken, "watched", "{\"movies\":[{\"id\":\"tt0110912\"}],\"episodes\":[]}");
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId, ruiId));

        assertThat(listedFor(anaId).get("previousStatus").asText()).isEqualTo("WATCHED");
        assertThat(listedFor(ruiId).get("previousStatus").asText()).isEqualTo("NOT_STARTED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"[1, 2]", "\"text\"", "{\"movie:tt0110912\": 5}", "{\"movie\": {}}"})
    void userWithoutUsableProgressHasNotStarted(String progress) throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId, ruiId));
        sync(anaToken, "progress", progress);
        sync(anaToken, "watched", "[]");

        for (Long userId : List.of(anaId, ruiId)) {
            JsonNode item = listedFor(userId);
            assertThat(item.get("status").asText()).isEqualTo("NOT_STARTED");
            assertThat(item.get("progressPercent").isNull()).isTrue();
        }
    }

    @Test
    void sectionsOfAUserAreReadOnceForAPage() throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);

        try {
            sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId));
            statistics.clear();
            listed();
            long statementsForOne = statistics.getPrepareStatementCount();

            sendOk(body(SERIES_ID, SERIES, MESSAGE, anaId));
            sendOk(body("tt0000001", MOVIE, MESSAGE, anaId));
            statistics.clear();
            assertThat(listed()).hasSize(3);

            // The user has no sections, so each read would be a statement of its own.
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(statementsForOne);
        } finally {
            statistics.setStatisticsEnabled(false);
        }
    }

    @Test
    void adminListIsPaged() throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, null, anaId));
        advanceClock();
        sendOk(body(SERIES_ID, SERIES, null, anaId));

        perform(adminToken, get(ADMIN_ENDPOINT + "?page=1&size=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(MOVIE_ID))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));

        perform(adminToken, get(ADMIN_ENDPOINT + "?page=-1&size=1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(200));
    }

    @Test
    void removedRecommendationLeavesBothLists() throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId));
        long recommendationId = listed().get(0).get("recommendationId").asLong();

        perform(adminToken, delete(ADMIN_ENDPOINT + "/" + recommendationId))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(listed()).isEmpty();
        assertThat(received(anaToken)).isEmpty();
        perform(adminToken, delete(ADMIN_ENDPOINT + "/" + recommendationId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
        dismiss(anaToken, MOVIE_ID).andExpect(status().isNoContent());
    }

    @Test
    void recommendationsLeaveWithTheirUserAndStayWithoutTheirSender() throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId, ruiId, adminId));

        userRepository.deleteById(ruiId);

        assertThat(recommendationRepository.count()).isEqualTo(2);

        userRepository.deleteById(adminId);

        assertThat(recommendationRepository.count()).isEqualTo(1);
        assertThat(received(anaToken)).singleElement().satisfies(item -> {
            assertThat(item.get("message").asText()).isEqualTo(MESSAGE);
            assertThat(item.get("recommendedBy").isNull()).isTrue();
        });
    }

    @Test
    void logsHaveOnlyIds(CapturedOutput output) throws Exception {
        sendOk(body(MOVIE_ID, MOVIE, MESSAGE, anaId));
        dismiss(anaToken, MOVIE_ID).andExpect(status().isNoContent());
        perform(adminToken, delete(ADMIN_ENDPOINT + "/" + listed().get(0).get("recommendationId").asLong()))
                .andExpect(status().isNoContent());

        assertThat(output.toString().lines().filter(line -> line.contains(" recommendation_")))
                .hasSize(3)
                .allSatisfy(line -> assertThat(line)
                        .doesNotContain("@")
                        .doesNotContain(MESSAGE)
                        .doesNotContain("Pulp Fiction"));
    }

    private void advanceClock() {
        now = now.plus(Duration.ofMinutes(1));
    }

    private Long saveUser(String email, String displayName, UserRole role) {
        return userRepository.save(new User(
                email,
                null,
                passwordEncoder.encode(PASSWORD),
                displayName,
                role,
                now)).getId();
    }

    private String login(String email) throws Exception {
        String loginBody = objectMapper.writeValueAsString(new LoginRequest(email, PASSWORD, "web", "Chrome"));

        return json(mockMvc.perform(withBody(post("/api/auth/login"), loginBody)))
                .get("accessToken")
                .asText();
    }

    private String body(String id, String type, String message, Long... userIds) throws Exception {
        Map<String, Object> fields = validFields();
        fields.put("id", id);
        fields.put("type", type);
        fields.put("message", message);
        fields.put("userIds", userIds);

        return objectMapper.writeValueAsString(fields);
    }

    private String bodyWith(String field, Object value) throws Exception {
        Map<String, Object> fields = validFields();
        fields.put(field, value);

        return objectMapper.writeValueAsString(fields);
    }

    private Map<String, Object> validFields() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("id", MOVIE_ID);
        fields.put("title", "Pulp Fiction");
        fields.put("year", "1994");
        fields.put("type", MOVIE);
        fields.put("poster", "https://example.com/p.jpg");
        fields.put("message", MESSAGE);
        fields.put("userIds", List.of(anaId));

        return fields;
    }

    private List<MockHttpServletRequestBuilder> adminRequests(long recommendationId) throws Exception {
        return List.of(
                get(ADMIN_ENDPOINT),
                withBody(post(ADMIN_ENDPOINT), body(SERIES_ID, SERIES, MESSAGE, anaId)),
                delete(ADMIN_ENDPOINT + "/" + recommendationId));
    }

    private ResultActions send(String requestBody) throws Exception {
        return perform(adminToken, withBody(post(ADMIN_ENDPOINT), requestBody));
    }

    private void sendOk(String requestBody) throws Exception {
        send(requestBody).andExpect(status().isNoContent());
    }

    private ResultActions dismiss(String token, String id) throws Exception {
        return perform(token, post(ENDPOINT + "/{id}/dismiss", id));
    }

    private void sync(String token, String section, String payload) throws Exception {
        perform(token, withBody(put("/api/sync/" + section), "{\"payload\":" + payload + "}"))
                .andExpect(status().isOk());
    }

    private JsonNode received(String token) throws Exception {
        return json(perform(token, get(ENDPOINT))).get("items");
    }

    private JsonNode listed() throws Exception {
        return json(perform(adminToken, get(ADMIN_ENDPOINT))).get("items");
    }

    private JsonNode listedFor(Long userId) throws Exception {
        for (JsonNode item : listed()) {
            if (item.get("userId").asLong() == userId) {
                return item;
            }
        }

        throw new AssertionError("No recommendation for user " + userId);
    }

    private static Instant instantOf(JsonNode item, String field) {
        return Instant.parse(item.get(field).asText());
    }

    private ResultActions perform(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private static MockHttpServletRequestBuilder withBody(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private JsonNode json(ResultActions actions) throws Exception {
        byte[] response = actions.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();

        return objectMapper.readTree(response);
    }
}
