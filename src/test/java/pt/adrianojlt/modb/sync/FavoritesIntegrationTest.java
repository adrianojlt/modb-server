package pt.adrianojlt.modb.sync;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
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
import pt.adrianojlt.modb.sync.service.SyncService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The clock is stopped in all these tests, so every write happens in the same millisecond. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FavoritesIntegrationTest {

    private static final String SYNC_ENDPOINT = "/api/sync";
    private static final String FAVORITES_ENDPOINT = "/api/favorites";
    private static final String ORDER_ENDPOINT = FAVORITES_ENDPOINT + "/order";

    private static final String ID_A = "tt0000001";
    private static final String ID_B = "tt0000002";
    private static final String ID_C = "tt0000003";
    private static final String ID_D = "tt0000004";

    private static final String ITEM_A = item(ID_A, "Title A");
    private static final String ITEM_B = """
            {"id":"tt0000002","title":"Title B","year":"2008\u20132013","type":"series","poster":null,\
            "rating":7.5,"extra":{"tags":["x",null]}}""";
    private static final String ITEM_C = item(ID_C, "Title C");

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

    @BeforeEach
    void cleanDatabaseAndStopClock() {
        given(clock.instant()).willReturn(now);

        userSyncRepository.deleteAll();
        exchangeCodeRepository.deleteAll();
        deviceCodeRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void endpointsRejectRequestsWithoutToken() throws Exception {
        mockMvc.perform(get(FAVORITES_ENDPOINT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(put(FAVORITES_ENDPOINT + "/" + ID_A)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Title A")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(delete(FAVORITES_ENDPOINT + "/" + ID_A))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(put(ORDER_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody(ID_A)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void firstFavoriteIsReturnedAndSyncedWithExactlyTheContractFields() throws Exception {
        String token = registerAndGetAccessToken("first@example.com");

        assertThat(getFavorites(token)).isEqualTo(objectMapper.readTree("[]"));
        assertThat(userSyncRepository.count()).isZero();

        String requestBody = """
                {
                  "id": "tt9999999",
                  "title": "Matrix",
                  "year": "1999",
                  "type": "movie",
                  "poster": "https://image.tmdb.org/t/p/w342/abc.jpg",
                  "other": true
                }
                """;
        JsonNode expected = objectMapper.readTree("""
                [{
                  "id": "tt0133093",
                  "title": "Matrix",
                  "year": "1999",
                  "type": "movie",
                  "poster": "https://image.tmdb.org/t/p/w342/abc.jpg"
                }]
                """);

        assertThat(items(putFavorite(token, "tt0133093", requestBody))).isEqualTo(expected);
        assertThat(getFavorites(token)).isEqualTo(expected);
        assertThat(syncedFavorites(token).get("payload")).isEqualTo(expected);
    }

    @Test
    void favoriteWithoutPosterAndYearIsStoredWithNullAndEmptyText() throws Exception {
        String token = registerAndGetAccessToken("empty-fields@example.com");

        items(putFavorite(
                token,
                "tt1234567890",
                "{\"title\":\"Dark\",\"year\":\"\",\"type\":\"series\",\"poster\":null}"));

        assertThat(syncedFavorites(token).get("payload")).isEqualTo(objectMapper.readTree(
                "[{\"id\":\"tt1234567890\",\"title\":\"Dark\",\"year\":\"\",\"type\":\"series\",\"poster\":null}]"));
    }

    @Test
    void addingAndRemovingLeavesTheOtherItemsAsTheyWere() throws Exception {
        String token = registerAndGetAccessToken("others@example.com");
        syncFavorites(token, "[" + ITEM_A + "," + ITEM_B + "," + ITEM_C + "]");

        putFavorite(token, ID_D, body("Title D")).andExpect(status().isOk());
        JsonNode afterDelete = items(deleteFavorite(token, ID_A));

        String expected = "[" + item(ID_D, "Title D") + "," + ITEM_B + "," + ITEM_C + "]";
        assertThat(afterDelete).isEqualTo(objectMapper.readTree(expected));
        assertThat(syncedFavorites(token).get("payload")).hasToString(expected);
    }

    @Test
    void addingAnExistingFavoriteReplacesItAndMovesItToTheStart() throws Exception {
        String token = registerAndGetAccessToken("replace@example.com");
        syncFavorites(token, "[" + ITEM_A + "," + ITEM_B + "]");

        JsonNode expected = objectMapper.readTree("[" + item(ID_B, "New title") + "," + ITEM_A + "]");

        assertThat(items(putFavorite(token, ID_B, body("New title")))).isEqualTo(expected);
        assertThat(syncedFavorites(token).get("payload")).isEqualTo(expected);
    }

    @Test
    void removingAFavoriteThatIsNotThereWritesNothing() throws Exception {
        String token = registerAndGetAccessToken("not-there@example.com");

        assertThat(items(deleteFavorite(token, ID_A))).isEmpty();
        assertThat(userSyncRepository.count()).isZero();

        syncFavorites(token, "[" + ITEM_A + "]");
        JsonNode before = syncedFavorites(token);

        assertThat(items(deleteFavorite(token, ID_B))).isEqualTo(objectMapper.readTree("[" + ITEM_A + "]"));
        assertThat(syncedFavorites(token)).isEqualTo(before);
    }

    @Test
    void payloadThatIsNotAnArrayCountsAsAnEmptyList() throws Exception {
        String token = registerAndGetAccessToken("not-array@example.com");
        syncFavorites(token, "{\"id\":\"tt0000001\",\"title\":\"Title A\"}");
        JsonNode before = syncedFavorites(token);

        assertThat(getFavorites(token)).isEmpty();
        assertThat(items(deleteFavorite(token, ID_A))).isEmpty();
        assertThat(syncedFavorites(token)).isEqualTo(before);

        JsonNode expected = objectMapper.readTree("[" + ITEM_A + "]");
        assertThat(items(putFavorite(token, ID_A, body("Title A")))).isEqualTo(expected);
        assertThat(syncedFavorites(token).get("payload")).isEqualTo(expected);
    }

    @Test
    void itemsWithoutUsableIdOrTitleAreLeftOutOfTheAnswerButStayStored() throws Exception {
        String token = registerAndGetAccessToken("unusable@example.com");
        String unusable = """
                1,null,"text",[],{},{"id":"tt0000005"},{"title":"No id"},{"id":null,"title":"Null id"},\
                {"id":"","title":"Empty id"},{"id":"tt0000006","title":" "},{"id":"tt0000007","title":null}""";
        syncFavorites(token, "[" + unusable + "," + ITEM_A + "]");

        assertThat(getFavorites(token)).isEqualTo(objectMapper.readTree("[" + ITEM_A + "]"));
        assertThat(items(putFavorite(token, ID_D, body("Title D")))).isEqualTo(
                objectMapper.readTree("[" + item(ID_D, "Title D") + "," + ITEM_A + "]"));
        assertThat(syncedFavorites(token).get("payload")).isEqualTo(
                objectMapper.readTree("[" + item(ID_D, "Title D") + "," + unusable + "," + ITEM_A + "]"));
    }

    @Test
    void updatedAtAlwaysGoesUpWithTheClockAtTheSameMillisecond() throws Exception {
        String token = registerAndGetAccessToken("same-ms@example.com");

        long afterApp = syncFavorites(token, "[" + ITEM_A + "]");
        assertThat(afterApp).isEqualTo(now.toEpochMilli());

        putFavorite(token, ID_B, body("Title B")).andExpect(status().isOk());
        long afterPut = syncedFavorites(token).get("updatedAt").asLong();
        assertThat(afterPut).isGreaterThan(afterApp);

        deleteFavorite(token, ID_B).andExpect(status().isOk());
        long afterDelete = syncedFavorites(token).get("updatedAt").asLong();
        assertThat(afterDelete).isGreaterThan(afterPut);

        long afterSecondApp = syncFavorites(token, "[" + ITEM_C + "]");
        assertThat(afterSecondApp).isGreaterThan(afterDelete);
        assertThat(syncedFavorites(token).get("updatedAt").asLong()).isEqualTo(afterSecondApp);

        long afterBulk = json(perform(token, put(SYNC_ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sections\":{\"favorites\":[]}}")))
                .at("/sections/favorites")
                .asLong();
        assertThat(afterBulk).isGreaterThan(afterSecondApp);
        assertThat(syncedFavorites(token).get("updatedAt").asLong()).isEqualTo(afterBulk);
    }

    @ParameterizedTest
    @ValueSource(strings = {"603", "tt12", "tt123456", "tt12345678901", "TT0133093", "tt0133093x", "xtt0133093", " "})
    void invalidIdReturnsBadRequestAndDoesNotChangeTheList(String id) throws Exception {
        String token = registerAndGetAccessToken("invalid-id@example.com");
        syncFavorites(token, "[" + ITEM_A + "]");
        JsonNode before = syncedFavorites(token);

        perform(token, put(FAVORITES_ENDPOINT + "/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Title")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        perform(token, delete(FAVORITES_ENDPOINT + "/{id}", id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(syncedFavorites(token)).isEqualTo(before);
    }

    @Test
    void invalidBodyReturnsBadRequestAndDoesNotChangeTheList() throws Exception {
        String token = registerAndGetAccessToken("invalid-body@example.com");
        syncFavorites(token, "[" + ITEM_A + "]");
        JsonNode before = syncedFavorites(token);

        List<String> invalidBodies = List.of(
                "",
                "null",
                "[]",
                "{}",
                "{broken",
                bodyWith("title", null),
                bodyWith("title", ""),
                bodyWith("title", "   "),
                bodyWith("title", "x".repeat(301)),
                bodyWith("year", null),
                bodyWith("year", "1".repeat(21)),
                bodyWith("type", null),
                bodyWith("type", "tv"),
                bodyWith("type", "Movie"),
                bodyWith("type", ""),
                bodyWith("poster", ""),
                bodyWith("poster", "javascript:alert(1)"),
                bodyWith("poster", "http://image.tmdb.org/a.jpg"),
                bodyWith("poster", "https://"),
                bodyWith("poster", "https:///a.jpg"),
                bodyWith("poster", "//image.tmdb.org/a.jpg"),
                bodyWith("poster", " https://image.tmdb.org/a.jpg"),
                bodyWith("poster", posterOfLength(501)));

        for (String invalidBody : invalidBodies) {
            MvcResult result = putFavorite(token, ID_B, invalidBody).andReturn();

            assertThat(result.getResponse().getStatus()).as(invalidBody).isEqualTo(400);
        }

        assertThat(syncedFavorites(token)).isEqualTo(before);
    }

    @Test
    void valuesAtTheLimitsAreAccepted() throws Exception {
        String token = registerAndGetAccessToken("limits@example.com");

        putFavorite(token, ID_A, bodyWith("title", "x".repeat(300))).andExpect(status().isOk());
        putFavorite(token, ID_B, bodyWith("year", "1".repeat(20))).andExpect(status().isOk());
        putFavorite(token, ID_C, bodyWith("poster", posterOfLength(500))).andExpect(status().isOk());

        assertThat(getFavorites(token)).hasSize(3);
    }

    @Test
    void favoriteThatExceedsTheSectionLimitReturnsBadRequestAndDoesNotChangeTheList() throws Exception {
        String token = registerAndGetAccessToken("too-big@example.com");
        int overhead = "[{\"id\":\"tt0000001\",\"title\":\"\"}]".length();
        String bigTitle = "x".repeat(SyncService.MAX_SECTION_PAYLOAD_BYTES - overhead);
        syncFavorites(token, "[{\"id\":\"tt0000001\",\"title\":\"" + bigTitle + "\"}]");
        JsonNode before = syncedFavorites(token);

        putFavorite(token, ID_B, body("Title B"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(syncedFavorites(token)).isEqualTo(before);
    }

    @Test
    void orderingMovesOnlyTheRequestedFavoritesAndKeepsAllTheirFields() throws Exception {
        String token = registerAndGetAccessToken("order@example.com");
        String newItem = item(ID_D, "Title D");
        long beforeOrder = syncFavorites(token, "[" + newItem + "," + ITEM_A + "," + ITEM_B + "," + ITEM_C + "]");

        JsonNode answer = items(orderFavorites(token, orderBody(ID_C, ID_A, ID_B)));

        String expected = "[" + newItem + "," + ITEM_C + "," + ITEM_A + "," + ITEM_B + "]";
        assertThat(answer).isEqualTo(objectMapper.readTree(expected));
        assertThat(syncedFavorites(token).get("payload")).hasToString(expected);
        assertThat(syncedFavorites(token).get("updatedAt").asLong()).isGreaterThan(beforeOrder);
    }

    @Test
    void orderingIgnoresUnknownAndRepeatedIds() throws Exception {
        String token = registerAndGetAccessToken("order-ids@example.com");
        syncFavorites(token, "[" + ITEM_A + "," + ITEM_B + "]");

        JsonNode answer = items(orderFavorites(token, orderBody(ID_B, ID_D, ID_A, ID_B)));

        String expected = "[" + ITEM_B + "," + ITEM_A + "]";
        assertThat(answer).isEqualTo(objectMapper.readTree(expected));
        assertThat(syncedFavorites(token).get("payload")).hasToString(expected);
    }

    @Test
    void orderingKeepsUnusableItemsInPlaceAndItemsWithTheSameIdTogether() throws Exception {
        String token = registerAndGetAccessToken("order-unusable@example.com");
        String withoutTitle = "{\"id\":\"tt0000003\"}";
        String anotherA = item(ID_A, "Another A");
        syncFavorites(token, "[" + ITEM_A + ",null," + withoutTitle + "," + ITEM_B
                + ",7," + anotherA + "," + ITEM_C + "]");

        orderFavorites(token, orderBody(ID_C, ID_A, ID_B)).andExpect(status().isOk());

        assertThat(syncedFavorites(token).get("payload")).hasToString(
                "[" + ITEM_C + ",null," + withoutTitle + "," + ITEM_A + ",7," + anotherA + "," + ITEM_B + "]");
    }

    @Test
    void orderThatIsAlreadyStoredWritesNothing() throws Exception {
        String token = registerAndGetAccessToken("order-same@example.com");

        assertThat(items(orderFavorites(token, orderBody(ID_A)))).isEmpty();
        assertThat(userSyncRepository.count()).isZero();

        syncFavorites(token, "[" + ITEM_A + "," + ITEM_B + "]");
        JsonNode before = syncedFavorites(token);

        assertThat(items(orderFavorites(token, orderBody(ID_A, ID_B)))).isEqualTo(before.get("payload"));
        assertThat(items(orderFavorites(token, orderBody()))).isEqualTo(before.get("payload"));
        assertThat(syncedFavorites(token)).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "{}", "{\"ids\":null}", "{\"ids\":\"tt0000002\"}", "{\"ids\":[\"tt0000002\",null]}",
            "{\"ids\":[\"tt0000002\",\"\"]}"})
    void invalidOrderReturnsBadRequestAndDoesNotChangeTheList(String requestBody) throws Exception {
        String token = registerAndGetAccessToken("order-invalid@example.com");
        syncFavorites(token, "[" + ITEM_A + "," + ITEM_B + "]");
        JsonNode before = syncedFavorites(token);

        orderFavorites(token, requestBody)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(syncedFavorites(token)).isEqualTo(before);
    }

    @Test
    void usersOnlyChangeTheirOwnFavorites() throws Exception {
        String tokenA = registerAndGetAccessToken("user-a@example.com");
        String tokenB = registerAndGetAccessToken("user-b@example.com");
        syncFavorites(tokenA, "[" + ITEM_A + "]");
        syncFavorites(tokenB, "[" + ITEM_A + "," + ITEM_B + "]");
        JsonNode beforeB = syncedFavorites(tokenB);

        putFavorite(tokenA, ID_C, body("Title C")).andExpect(status().isOk());
        deleteFavorite(tokenA, ID_A).andExpect(status().isOk());
        orderFavorites(tokenA, orderBody(ID_B, ID_A)).andExpect(status().isOk());

        assertThat(getFavorites(tokenA)).isEqualTo(objectMapper.readTree("[" + ITEM_C + "]"));
        assertThat(syncedFavorites(tokenB)).isEqualTo(beforeB);
    }

    @Test
    void simultaneousFirstFavoritesAreAllKept() throws Exception {
        int rounds = 5;
        int requests = 8;

        for (int round = 0; round < rounds; round++) {
            String token = registerAndGetAccessToken("race-" + round + "@example.com");
            List<String> ids = new ArrayList<>();
            List<Callable<Integer>> calls = new ArrayList<>();

            for (int request = 0; request < requests; request++) {
                String id = "tt100000" + request;
                ids.add(id);
                calls.add(() -> putFavorite(token, id, body("Title")).andReturn().getResponse().getStatus());
            }

            assertThat(runAtTheSameTime(calls)).containsOnly(200);
            assertThat(getFavorites(token).findValuesAsText("id")).containsExactlyInAnyOrderElementsOf(ids);
        }
    }

    @Test
    void simultaneousWritesFromTheAppAndTheWebDoNotFail() throws Exception {
        int rounds = 5;

        for (int round = 0; round < rounds; round++) {
            String token = registerAndGetAccessToken("app-web-" + round + "@example.com");

            List<Callable<Integer>> calls = List.of(
                    () -> putFavorite(token, ID_A, body("Title A")).andReturn().getResponse().getStatus(),
                    () -> putFavorite(token, ID_B, body("Title B")).andReturn().getResponse().getStatus(),
                    () -> perform(token, put(SYNC_ENDPOINT + "/favorites")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"payload\":[" + ITEM_C + "]}")).andReturn().getResponse().getStatus(),
                    () -> perform(token, put(SYNC_ENDPOINT)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sections\":{\"settings\":{},\"favorites\":[" + ITEM_C + "]}}"))
                            .andReturn().getResponse().getStatus());

            assertThat(runAtTheSameTime(calls)).containsOnly(200);
            assertThat(getFavorites(token).findValuesAsText("id")).contains(ID_C);
            assertThat(syncedFavorites(token).get("updatedAt").asLong()).isEqualTo(now.toEpochMilli() + 3);
        }
    }

    private List<Integer> runAtTheSameTime(List<Callable<Integer>> calls) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(calls.size());
        List<Future<Integer>> futures = new ArrayList<>();
        List<Integer> results = new ArrayList<>();

        try (ExecutorService executor = Executors.newFixedThreadPool(calls.size())) {
            for (Callable<Integer> call : calls) {
                futures.add(executor.submit(() -> {
                    barrier.await();
                    return call.call();
                }));
            }

            for (Future<Integer> future : futures) {
                results.add(future.get());
            }
        }

        return results;
    }

    private static String item(String id, String title) {
        return "{\"id\":\"" + id + "\",\"title\":\"" + title + "\",\"year\":\"1999\",\"type\":\"movie\","
                + "\"poster\":\"https://image.tmdb.org/t/p/w342/abc.jpg\"}";
    }

    private String body(String title) throws Exception {
        return bodyWith("title", title);
    }

    private String bodyWith(String field, String value) throws Exception {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("title", "Title");
        fields.put("year", "1999");
        fields.put("type", "movie");
        fields.put("poster", "https://image.tmdb.org/t/p/w342/abc.jpg");
        fields.put(field, value);

        return objectMapper.writeValueAsString(fields);
    }

    private String posterOfLength(int length) {
        String base = "https://image.tmdb.org/";

        return base + "a".repeat(length - base.length());
    }

    private ResultActions perform(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions putFavorite(String token, String id, String requestBody) throws Exception {
        return perform(token, put(FAVORITES_ENDPOINT + "/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody));
    }

    private ResultActions deleteFavorite(String token, String id) throws Exception {
        return perform(token, delete(FAVORITES_ENDPOINT + "/{id}", id));
    }

    private String orderBody(String... ids) throws Exception {
        return objectMapper.writeValueAsString(Map.of("ids", List.of(ids)));
    }

    private ResultActions orderFavorites(String token, String requestBody) throws Exception {
        return perform(token, put(ORDER_ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody));
    }

    private JsonNode getFavorites(String token) throws Exception {
        return items(perform(token, get(FAVORITES_ENDPOINT)));
    }

    private JsonNode items(ResultActions actions) throws Exception {
        return json(actions).get("items");
    }

    private JsonNode syncedFavorites(String token) throws Exception {
        return json(perform(token, get(SYNC_ENDPOINT))).at("/sections/favorites");
    }

    private long syncFavorites(String token, String payload) throws Exception {
        return json(perform(token, put(SYNC_ENDPOINT + "/favorites")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"payload\":" + payload + "}")))
                .get("updatedAt")
                .asLong();
    }

    private JsonNode json(ResultActions actions) throws Exception {
        byte[] content = actions.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();

        return objectMapper.readTree(content);
    }

    private String registerAndGetAccessToken(String email) throws Exception {
        RegisterRequest request = new RegisterRequest(
                email,
                "secretPass123",
                "Favorites User",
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
