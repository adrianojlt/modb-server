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
class ListsIntegrationTest {

    private static final String SYNC_ENDPOINT = "/api/sync";
    private static final String LISTS_ENDPOINT = "/api/lists";
    private static final String WATCHED_ENDPOINT = "/api/watched";
    private static final String NAMED_LIST = LISTS_ENDPOINT + "?name={name}";
    private static final String LIST_ITEM = LISTS_ENDPOINT + "/items/{id}?name={name}";
    private static final String WATCH_LIST_ITEM = LISTS_ENDPOINT + "/watch-list/{id}";
    private static final String LIST_ORDER = LISTS_ENDPOINT + "/items/order?name={name}";
    private static final String WATCH_LIST_ORDER = LISTS_ENDPOINT + "/watch-list/order";

    private static final String LISTS_SECTION = "lists";
    private static final String WATCHED_SECTION = "watched";

    private static final String ID_A = "tt0000001";
    private static final String ID_B = "tt0000002";
    private static final String ID_C = "tt0000003";
    private static final String ID_D = "tt0000004";

    private static final String ITEM_A = item(ID_A, "Title A");
    private static final String ITEM_B = """
            {"id":"tt0000002","title":"Title B","year":"2008\u20132013","type":"series","poster":null,\
            "rating":7.5,"extra":{"tags":["x",null]}}""";
    private static final String ITEM_C = item(ID_C, "Title C");
    private static final String ITEM_D = item(ID_D, "Title D");

    private static final String TERROR =
            "{\"name\":\"Terror\",\"color\":{\"dark\":[1,null]},\"items\":[" + ITEM_B + "," + ITEM_A + "]}";
    private static final String EMPTY_CONTENT = "{\"watch_list\":[],\"lists\":[]}";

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
        List<MockHttpServletRequestBuilder> requests = List.of(
                get(LISTS_ENDPOINT),
                withBody(post(LISTS_ENDPOINT), nameBody("Terror")),
                withBody(put(NAMED_LIST, "Terror"), nameBody("Natal")),
                delete(NAMED_LIST, "Terror"),
                withBody(put(LIST_ITEM, ID_A, "Terror"), body("Title A")),
                delete(LIST_ITEM, ID_A, "Terror"),
                withBody(put(WATCH_LIST_ITEM, ID_A), body("Title A")),
                delete(WATCH_LIST_ITEM, ID_A),
                withBody(put(LIST_ORDER, "Terror"), orderBody(ID_A)),
                withBody(put(WATCH_LIST_ORDER), orderBody(ID_A)),
                get(WATCHED_ENDPOINT));

        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401));
        }
    }

    @Test
    void firstWatchListItemIsReturnedAndSyncedWithExactlyTheContractFields() throws Exception {
        String token = registerAndGetAccessToken("first@example.com");

        assertThat(getLists(token)).isEqualTo(objectMapper.readTree("{\"watchList\":[],\"lists\":[]}"));
        assertThat(userSyncRepository.count()).isZero();

        String requestBody = """
                {
                  "id": "tt9999999",
                  "title": "Title A",
                  "year": "1999",
                  "type": "movie",
                  "poster": "https://image.tmdb.org/t/p/w342/abc.jpg",
                  "other": true
                }
                """;
        JsonNode expected = objectMapper.readTree("{\"watchList\":[" + ITEM_A + "],\"lists\":[]}");

        assertThat(json(putWatchListItem(token, ID_A, requestBody))).isEqualTo(expected);
        assertThat(getLists(token)).isEqualTo(expected);
        assertThat(syncedPayload(token)).hasToString("{\"watch_list\":[" + ITEM_A + "],\"lists\":[]}");
    }

    @Test
    void watchListItemsAreReplacedMovedToTheStartAndRemovedLeavingTheOthers() throws Exception {
        String token = registerAndGetAccessToken("watch-list@example.com");
        syncLists(token, "{\"v\":2,\"watch_list\":[" + ITEM_B + "," + ITEM_A + "],\"lists\":[" + TERROR + "]}");

        putWatchListItem(token, ID_A, body("New title")).andExpect(status().isOk());
        assertThat(syncedPayload(token)).hasToString(
                "{\"v\":2,\"watch_list\":[" + item(ID_A, "New title") + "," + ITEM_B + "],\"lists\":[" + TERROR + "]}");

        JsonNode afterDelete = json(perform(token, delete(WATCH_LIST_ITEM, ID_A)));
        assertThat(afterDelete.get("watchList")).isEqualTo(objectMapper.readTree("[" + ITEM_B + "]"));
        assertThat(syncedPayload(token)).hasToString(
                "{\"v\":2,\"watch_list\":[" + ITEM_B + "],\"lists\":[" + TERROR + "]}");
    }

    @Test
    void changingAListLeavesEverythingElseAsItWas() throws Exception {
        String token = registerAndGetAccessToken("others@example.com");
        String others = "{\"items\":[" + ITEM_A + "],\"note\":\"no name\"},7";
        syncLists(token, "{\"version\":3,\"watch_list\":[" + ITEM_C + ",\"text\"],\"lists\":["
                + "{\"icon\":\"tree\",\"name\":\"Natal\",\"items\":[" + ITEM_B + "],\"at\":12},"
                + others + "," + TERROR + "]}");

        putListItem(token, "Natal", ID_D, body("Title D")).andExpect(status().isOk());
        JsonNode answer = json(renameList(token, "Natal", "Natal 2026"));

        assertThat(syncedPayload(token)).hasToString(
                "{\"version\":3,\"watch_list\":[" + ITEM_C + ",\"text\"],\"lists\":["
                        + "{\"icon\":\"tree\",\"name\":\"Natal 2026\",\"items\":[" + ITEM_D + "," + ITEM_B + "],\"at\":12},"
                        + others + "," + TERROR + "]}");
        assertThat(answer).isEqualTo(objectMapper.readTree(
                "{\"watchList\":[" + ITEM_C + "],\"lists\":["
                        + "{\"name\":\"Natal 2026\",\"items\":[" + ITEM_D + "," + ITEM_B + "]},"
                        + "{\"name\":\"Terror\",\"items\":[" + ITEM_B + "," + ITEM_A + "]}]}"));
    }

    @Test
    void listItemsAreReplacedMovedToTheStartAndRemoved() throws Exception {
        String token = registerAndGetAccessToken("list-items@example.com");
        syncLists(token, "{\"watch_list\":[],\"lists\":[" + TERROR + "]}");

        JsonNode afterPut = json(putListItem(token, "Terror", ID_A, body("New title")));
        assertThat(afterPut.at("/lists/0/items")).isEqualTo(
                objectMapper.readTree("[" + item(ID_A, "New title") + "," + ITEM_B + "]"));

        JsonNode afterDelete = json(perform(token, delete(LIST_ITEM, ID_A, "Terror")));
        assertThat(afterDelete.at("/lists/0/items")).isEqualTo(objectMapper.readTree("[" + ITEM_B + "]"));
        assertThat(syncedPayload(token).at("/lists/0/items")).isEqualTo(afterDelete.at("/lists/0/items"));
    }

    @Test
    void newListsAreEmptyAndGoToTheEnd() throws Exception {
        String token = registerAndGetAccessToken("create@example.com");

        createList(token, "Terror").andExpect(status().isOk());
        JsonNode answer = json(createList(token, "  Natal  "));

        assertThat(answer).isEqualTo(objectMapper.readTree(
                "{\"watchList\":[],\"lists\":[{\"name\":\"Terror\",\"items\":[]},{\"name\":\"Natal\",\"items\":[]}]}"));
        assertThat(syncedPayload(token)).hasToString(
                "{\"watch_list\":[],\"lists\":[{\"name\":\"Terror\",\"items\":[]},{\"name\":\"Natal\",\"items\":[]}]}");
    }

    @Test
    void deletingAListLeavesTheOthersInOrder() throws Exception {
        String token = registerAndGetAccessToken("delete@example.com");
        String first = "{\"name\":\"First\",\"items\":[],\"x\":1}";
        syncLists(token, "{\"watch_list\":[" + ITEM_A + "],\"lists\":["
                + first + ",{\"name\":\"Natal\",\"items\":[]}," + TERROR + "]}");

        JsonNode answer = json(deleteList(token, "Natal"));

        assertThat(answer.get("lists").findValuesAsText("name")).containsExactly("First", "Terror");
        assertThat(syncedPayload(token)).hasToString(
                "{\"watch_list\":[" + ITEM_A + "],\"lists\":[" + first + "," + TERROR + "]}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"A/B; 100% \"x\" & \u00e9", "a+b=c?#[]\\", "um, dois", "..", "%2F", "\ud83c\udf83 <b>"})
    void anyNameWorksInTheQuery(String name) throws Exception {
        String token = registerAndGetAccessToken("special@example.com");
        String renamed = name + "!";
        createList(token, "Terror").andExpect(status().isOk());
        createList(token, name).andExpect(status().isOk());

        JsonNode afterPut = json(putListItem(token, name, ID_A, body("Title A")));
        assertThat(afterPut.at("/lists/1/name").textValue()).isEqualTo(name);
        assertThat(afterPut.at("/lists/1/items")).isEqualTo(objectMapper.readTree("[" + ITEM_A + "]"));

        JsonNode afterRename = json(renameList(token, name, renamed));
        assertThat(afterRename.at("/lists/1/name").textValue()).isEqualTo(renamed);
        assertThat(afterRename.at("/lists/1/items")).isEqualTo(objectMapper.readTree("[" + ITEM_A + "]"));

        JsonNode afterItemDelete = json(perform(token, delete(LIST_ITEM, ID_A, renamed)));
        assertThat(afterItemDelete.at("/lists/1/items")).isEmpty();

        JsonNode afterDelete = json(deleteList(token, renamed));
        assertThat(afterDelete.get("lists").findValuesAsText("name")).containsExactly("Terror");
    }

    @Test
    void nameOfTheQueryMustBeExactlyTheStoredOne() throws Exception {
        String token = registerAndGetAccessToken("exact@example.com");
        syncLists(token, "{\"watch_list\":[],\"lists\":[{\"name\":\" Terror \",\"items\":[]}]}");
        JsonNode before = syncedLists(token);

        assertNotFoundInAnyCall(token, "Terror");
        assertNotFoundInAnyCall(token, " terror ");
        assertThat(syncedLists(token)).isEqualTo(before);

        putListItem(token, " Terror ", ID_A, body("Title A")).andExpect(status().isOk());
        assertThat(syncedPayload(token)).hasToString(
                "{\"watch_list\":[],\"lists\":[{\"name\":\" Terror \",\"items\":[" + ITEM_A + "]}]}");

        JsonNode answer = json(renameList(token, " Terror ", "Terror"));
        assertThat(answer.at("/lists/0/name").textValue()).isEqualTo("Terror");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Terror", "terror", " TERROR ", "\u00a0Terror\u00a0", "vistos", "Watch List", " watch list", "FAVORITOS",
            "Recentes"})
    void takenNameReturnsConflictAndChangesNothing(String name) throws Exception {
        String token = registerAndGetAccessToken("taken@example.com");
        syncLists(token, "{\"watch_list\":[],\"lists\":[" + TERROR + ",{\"name\":\"Natal\",\"items\":[]}]}");
        JsonNode before = syncedLists(token);

        createList(token, name)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
        renameList(token, "Natal", name)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        assertThat(syncedLists(token)).isEqualTo(before);
    }

    @Test
    void aListCanChangeOnlyTheCaseOfItsName() throws Exception {
        String token = registerAndGetAccessToken("case@example.com");
        syncLists(token, "{\"watch_list\":[],\"lists\":[" + TERROR + "]}");

        JsonNode answer = json(renameList(token, "Terror", "TERROR"));

        assertThat(answer.at("/lists/0/name").textValue()).isEqualTo("TERROR");
        assertThat(syncedPayload(token)).hasToString(
                "{\"watch_list\":[],\"lists\":[" + TERROR.replace("Terror", "TERROR") + "]}");
    }

    @Test
    void invalidNameReturnsBadRequestAndChangesNothing() throws Exception {
        String token = registerAndGetAccessToken("invalid-name@example.com");
        syncLists(token, "{\"watch_list\":[],\"lists\":[" + TERROR + "]}");
        JsonNode before = syncedLists(token);

        List<String> invalidBodies = List.of(
                "",
                "null",
                "[]",
                "{}",
                "{broken",
                nameBody(null),
                nameBody(""),
                nameBody("   "),
                nameBody("\t\u00a0"),
                nameBody("x".repeat(41)),
                nameBody("a\nb"),
                nameBody("a\rb"),
                nameBody("a\u2028b"),
                nameBody("Natal\n"));

        for (String invalidBody : invalidBodies) {
            assertThat(statusOf(perform(token, withBody(post(LISTS_ENDPOINT), invalidBody))))
                    .as("create %s", invalidBody)
                    .isEqualTo(400);
            assertThat(statusOf(perform(token, withBody(put(NAMED_LIST, "Terror"), invalidBody))))
                    .as("rename %s", invalidBody)
                    .isEqualTo(400);
        }

        assertThat(syncedLists(token)).isEqualTo(before);
    }

    @Test
    void nameLengthIsMeasuredWithoutTheSpacesAroundIt() throws Exception {
        String token = registerAndGetAccessToken("name-limit@example.com");
        String name = "x".repeat(40);

        JsonNode answer = json(createList(token, "  " + name + "  "));

        assertThat(answer.at("/lists/0/name").textValue()).isEqualTo(name);
    }

    @Test
    void oldNameOfAListRenamedByTheAppReturnsNotFoundAndCreatesNothing() throws Exception {
        String token = registerAndGetAccessToken("renamed@example.com");
        syncLists(token, "{\"watch_list\":[],\"lists\":[" + TERROR + "]}");
        syncLists(token, "{\"watch_list\":[],\"lists\":[" + TERROR.replace("Terror", "Medo") + "]}");
        JsonNode before = syncedLists(token);

        assertNotFoundInAnyCall(token, "Terror");

        assertThat(syncedLists(token)).isEqualTo(before);
    }

    @Test
    void missingNameInTheQueryReturnsBadRequest() throws Exception {
        String token = registerAndGetAccessToken("missing-name@example.com");

        perform(token, withBody(put(LISTS_ENDPOINT), nameBody("Natal"))).andExpect(status().isBadRequest());
        perform(token, delete(LISTS_ENDPOINT)).andExpect(status().isBadRequest());
        perform(token, withBody(put(LISTS_ENDPOINT + "/items/" + ID_A), body("Title A")))
                .andExpect(status().isBadRequest());
        perform(token, delete(LISTS_ENDPOINT + "/items/" + ID_A)).andExpect(status().isBadRequest());
        perform(token, withBody(put(LISTS_ENDPOINT + "/items/order"), orderBody(ID_A)))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"603", "tt123456", "tt12345678901", "TT0133093", " "})
    void invalidIdReturnsBadRequestAndChangesNothing(String id) throws Exception {
        String token = registerAndGetAccessToken("invalid-id@example.com");
        syncLists(token, "{\"watch_list\":[" + ITEM_A + "],\"lists\":[" + TERROR + "]}");
        JsonNode before = syncedLists(token);

        putWatchListItem(token, id, body("Title")).andExpect(status().isBadRequest());
        perform(token, delete(WATCH_LIST_ITEM, id)).andExpect(status().isBadRequest());
        putListItem(token, "Terror", id, body("Title")).andExpect(status().isBadRequest());
        perform(token, delete(LIST_ITEM, id, "Terror")).andExpect(status().isBadRequest());

        assertThat(syncedLists(token)).isEqualTo(before);
    }

    @Test
    void invalidItemReturnsBadRequestAndChangesNothing() throws Exception {
        String token = registerAndGetAccessToken("invalid-item@example.com");
        syncLists(token, "{\"watch_list\":[" + ITEM_A + "],\"lists\":[" + TERROR + "]}");
        JsonNode before = syncedLists(token);

        List<String> invalidBodies = List.of(
                "{}",
                bodyWith("title", " "),
                bodyWith("year", null),
                bodyWith("type", "tv"),
                bodyWith("poster", "http://image.tmdb.org/a.jpg"));

        for (String invalidBody : invalidBodies) {
            assertThat(statusOf(putWatchListItem(token, ID_D, invalidBody))).as(invalidBody).isEqualTo(400);
            assertThat(statusOf(putListItem(token, "Terror", ID_D, invalidBody))).as(invalidBody).isEqualTo(400);
        }

        assertThat(syncedLists(token)).isEqualTo(before);
    }

    @Test
    void orderingMovesOnlyTheRequestedItemsOfThatList() throws Exception {
        String token = registerAndGetAccessToken("order@example.com");
        String others = "{\"items\":[" + ITEM_B + "," + ITEM_A + "],\"note\":\"no name\"},7";
        String natal = "{\"icon\":\"tree\",\"name\":\"Natal\",\"items\":[" + ITEM_A + "," + ITEM_B + "],\"at\":12}";
        String unusable = "{\"id\":\"tt0000002\",\"title\":\" \"}";
        String start = "{\"version\":3,\"watch_list\":[";
        syncLists(token, start + ITEM_D + "," + ITEM_A + ",\"text\"," + ITEM_B + "," + unusable + "," + ITEM_C
                + "],\"lists\":[" + natal + "," + others + "," + TERROR + "]}");

        JsonNode afterWatchList = json(orderWatchList(token, orderBody(ID_C, ID_A, ID_B)));

        String orderedWatchList =
                ITEM_D + "," + ITEM_C + ",\"text\"," + ITEM_A + "," + unusable + "," + ITEM_B + "],\"lists\":[";
        assertThat(syncedPayload(token)).hasToString(
                start + orderedWatchList + natal + "," + others + "," + TERROR + "]}");
        assertThat(afterWatchList.get("watchList")).isEqualTo(
                objectMapper.readTree("[" + ITEM_D + "," + ITEM_C + "," + ITEM_A + "," + ITEM_B + "]"));

        JsonNode afterList = json(orderList(token, "Terror", orderBody(ID_A, ID_B)));

        String orderedTerror = TERROR.replace(ITEM_B + "," + ITEM_A, ITEM_A + "," + ITEM_B);
        assertThat(syncedPayload(token)).hasToString(
                start + orderedWatchList + natal + "," + others + "," + orderedTerror + "]}");
        assertThat(afterList.at("/lists/1")).isEqualTo(
                objectMapper.readTree("{\"name\":\"Terror\",\"items\":[" + ITEM_A + "," + ITEM_B + "]}"));
    }

    @Test
    void orderThatIsAlreadyStoredWritesNothing() throws Exception {
        String token = registerAndGetAccessToken("order-same@example.com");
        syncLists(token, "{\"watch_list\":[" + ITEM_C + "," + ITEM_D + "],\"lists\":[" + TERROR + "]}");
        JsonNode before = syncedLists(token);

        orderWatchList(token, orderBody(ID_C, ID_D)).andExpect(status().isOk());
        orderList(token, "Terror", orderBody(ID_B, ID_A)).andExpect(status().isOk());

        assertThat(syncedLists(token)).isEqualTo(before);
    }

    @Test
    void itemsWithoutAnImdbIdCanBeOrdered() throws Exception {
        String token = registerAndGetAccessToken("order-other-id@example.com");
        String other = item("tmdb:603", "Other");
        syncLists(token, "{\"watch_list\":[" + ITEM_A + "," + other + "],"
                + "\"lists\":[{\"name\":\"Terror\",\"items\":[" + ITEM_A + "," + ITEM_B + "," + other + "]}]}");

        JsonNode afterWatchList = json(orderWatchList(token, orderBody("tmdb:603", ID_A)));
        JsonNode afterList = json(orderList(token, "Terror", orderBody(ID_B, "tmdb:603", ID_A)));

        assertThat(afterWatchList.get("watchList")).isEqualTo(objectMapper.readTree("[" + other + "," + ITEM_A + "]"));
        assertThat(afterList.at("/lists/0/items")).isEqualTo(
                objectMapper.readTree("[" + ITEM_B + "," + other + "," + ITEM_A + "]"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"ids\":null}", "{\"ids\":[\"tt0000001\",null]}", "{\"ids\":[\"tt0000001\",\"\"]}"})
    void invalidOrderReturnsBadRequestAndChangesNothing(String requestBody) throws Exception {
        String token = registerAndGetAccessToken("order-invalid@example.com");
        syncLists(token, "{\"watch_list\":[" + ITEM_B + "," + ITEM_A + "],\"lists\":[" + TERROR + "]}");
        JsonNode before = syncedLists(token);

        orderWatchList(token, requestBody).andExpect(status().isBadRequest());
        orderList(token, "Terror", requestBody).andExpect(status().isBadRequest());

        assertThat(syncedLists(token)).isEqualTo(before);
    }

    @Test
    void callsThatChangeNothingWriteNothing() throws Exception {
        String token = registerAndGetAccessToken("no-change@example.com");

        perform(token, delete(WATCH_LIST_ITEM, ID_A)).andExpect(status().isOk());
        orderWatchList(token, orderBody(ID_A)).andExpect(status().isOk());
        assertThat(userSyncRepository.count()).isZero();

        syncLists(token, "{\"lists\":[" + TERROR + ",{\"name\":\"Natal\"}]}");
        JsonNode before = syncedLists(token);

        perform(token, delete(WATCH_LIST_ITEM, ID_A)).andExpect(status().isOk());
        perform(token, delete(LIST_ITEM, ID_D, "Terror")).andExpect(status().isOk());
        perform(token, delete(LIST_ITEM, ID_D, "Natal")).andExpect(status().isOk());
        renameList(token, "Terror", "Terror").andExpect(status().isOk());
        renameList(token, "Terror", " Terror ").andExpect(status().isOk());
        orderWatchList(token, orderBody(ID_A)).andExpect(status().isOk());
        orderList(token, "Terror", orderBody(ID_B, ID_A)).andExpect(status().isOk());
        orderList(token, "Natal", orderBody(ID_A)).andExpect(status().isOk());

        assertThat(syncedLists(token)).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "[]", "\"text\"", "5", "{}", "{\"watch_list\":[]}", "{\"lists\":[]}", "{\"watch_list\":null,\"lists\":{}}"})
    void payloadWithoutTheExpectedShapeCountsAsEmptyAndIsCompletedOnWrite(String payload) throws Exception {
        String token = registerAndGetAccessToken("shape@example.com");
        syncLists(token, payload);
        JsonNode before = syncedLists(token);

        assertThat(getLists(token)).isEqualTo(objectMapper.readTree("{\"watchList\":[],\"lists\":[]}"));
        assertNotFoundInAnyCall(token, "Terror");
        assertThat(syncedLists(token)).isEqualTo(before);

        createList(token, "Terror").andExpect(status().isOk());
        assertThat(syncedPayload(token)).isEqualTo(objectMapper.readTree(
                "{\"watch_list\":[],\"lists\":[{\"name\":\"Terror\",\"items\":[]}]}"));

        syncLists(token, payload);
        putWatchListItem(token, ID_A, body("Title A")).andExpect(status().isOk());
        assertThat(syncedPayload(token)).isEqualTo(objectMapper.readTree(
                "{\"watch_list\":[" + ITEM_A + "],\"lists\":[]}"));
    }

    @Test
    void unusableListsAndItemsAreLeftOutOfTheAnswerButStayStored() throws Exception {
        String token = registerAndGetAccessToken("unusable@example.com");
        String lists = "1,null,\"text\",[],{},{\"items\":[" + ITEM_A + "]},{\"name\":null},{\"name\":\"\"},"
                + "{\"name\":\" \",\"items\":[]},{\"name\":5},{\"name\":\"No items\"},{\"name\":\"Bad items\",\"items\":{}}";
        String items = "1,null,{\"id\":\"tt0000005\"},{\"title\":\"No id\"},{\"id\":\"tt0000006\",\"title\":\" \"}";
        String terror = "{\"name\":\"Terror\",\"items\":[" + items + "," + ITEM_A + "]}";
        syncLists(token, "{\"watch_list\":[" + items + "," + ITEM_B + "],\"lists\":[" + lists + "," + terror + "]}");

        assertThat(getLists(token)).isEqualTo(objectMapper.readTree(
                "{\"watchList\":[" + ITEM_B + "],\"lists\":[{\"name\":\"No items\",\"items\":[]},"
                        + "{\"name\":\"Bad items\",\"items\":[]},{\"name\":\"Terror\",\"items\":[" + ITEM_A + "]}]}"));
        assertNotFoundInAnyCall(token, "");
        assertNotFoundInAnyCall(token, " ");

        putWatchListItem(token, ID_D, body("Title D")).andExpect(status().isOk());
        assertThat(syncedPayload(token)).hasToString(
                "{\"watch_list\":[" + ITEM_D + "," + items + "," + ITEM_B + "],\"lists\":[" + lists + "," + terror + "]}");

        JsonNode answer = json(putListItem(token, "Bad items", ID_D, body("Title D")));
        assertThat(answer.at("/lists/1/items")).isEqualTo(objectMapper.readTree("[" + ITEM_D + "]"));
    }

    @Test
    void changesThatExceedTheSectionLimitReturnBadRequestAndChangeNothing() throws Exception {
        String token = registerAndGetAccessToken("too-big@example.com");
        String prefix = "{\"watch_list\":[],\"lists\":[{\"name\":\"Terror\",\"items\":[]}],\"x\":\"";
        String suffix = "\"}";
        String filler = "x".repeat(SyncService.MAX_SECTION_PAYLOAD_BYTES - prefix.length() - suffix.length());
        syncLists(token, prefix + filler + suffix);
        JsonNode before = syncedLists(token);

        List<ResultActions> calls = List.of(
                putWatchListItem(token, ID_A, body("Title A")),
                putListItem(token, "Terror", ID_A, body("Title A")),
                createList(token, "Natal"),
                renameList(token, "Terror", "Terror 2"));

        for (ResultActions call : calls) {
            call.andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        }

        assertThat(syncedLists(token)).isEqualTo(before);
    }

    @Test
    void updatedAtGoesUpWithEveryChange() throws Exception {
        String token = registerAndGetAccessToken("same-ms@example.com");
        long previous = syncLists(token, EMPTY_CONTENT);

        List<MockHttpServletRequestBuilder> changes = List.of(
                withBody(post(LISTS_ENDPOINT), nameBody("Terror")),
                withBody(put(NAMED_LIST, "Terror"), nameBody("Natal")),
                withBody(put(LIST_ITEM, ID_A, "Natal"), body("Title A")),
                delete(LIST_ITEM, ID_A, "Natal"),
                withBody(put(WATCH_LIST_ITEM, ID_A), body("Title A")),
                delete(WATCH_LIST_ITEM, ID_A),
                delete(NAMED_LIST, "Natal"));

        for (MockHttpServletRequestBuilder change : changes) {
            perform(token, change).andExpect(status().isOk());
            long updatedAt = syncedLists(token).get("updatedAt").asLong();

            assertThat(updatedAt).isGreaterThan(previous);
            previous = updatedAt;
        }

        assertThat(syncedPayload(token)).hasToString(EMPTY_CONTENT);
    }

    @Test
    void usersOnlyChangeTheirOwnLists() throws Exception {
        String tokenA = registerAndGetAccessToken("user-a@example.com");
        String tokenB = registerAndGetAccessToken("user-b@example.com");
        String payload = "{\"watch_list\":[" + ITEM_A + "],\"lists\":[" + TERROR + "]}";
        syncLists(tokenA, payload);
        syncLists(tokenB, payload);
        JsonNode beforeB = syncedLists(tokenB);

        putWatchListItem(tokenA, ID_C, body("Title C")).andExpect(status().isOk());
        putListItem(tokenA, "Terror", ID_C, body("Title C")).andExpect(status().isOk());
        createList(tokenA, "Natal").andExpect(status().isOk());
        deleteList(tokenA, "Terror").andExpect(status().isOk());

        assertThat(getLists(tokenA)).isEqualTo(objectMapper.readTree(
                "{\"watchList\":[" + ITEM_C + "," + ITEM_A + "],\"lists\":[{\"name\":\"Natal\",\"items\":[]}]}"));
        assertThat(syncedLists(tokenB)).isEqualTo(beforeB);
    }

    @Test
    void simultaneousFirstWatchListItemsAreAllKept() throws Exception {
        int rounds = 5;
        int requests = 8;

        for (int round = 0; round < rounds; round++) {
            String token = registerAndGetAccessToken("race-" + round + "@example.com");
            List<String> ids = new ArrayList<>();
            List<Callable<Integer>> calls = new ArrayList<>();

            for (int request = 0; request < requests; request++) {
                String id = "tt100000" + request;
                ids.add(id);
                calls.add(() -> statusOf(putWatchListItem(token, id, body("Title"))));
            }

            assertThat(runAtTheSameTime(calls)).containsOnly(200);
            assertThat(getLists(token).get("watchList").findValuesAsText("id"))
                    .containsExactlyInAnyOrderElementsOf(ids);
        }
    }

    @Test
    void watchedReturnsOnlyTheMoviesInTheStoredOrder() throws Exception {
        String token = registerAndGetAccessToken("watched@example.com");

        assertThat(getWatched(token)).isEqualTo(objectMapper.readTree("{\"items\":[]}"));

        syncSection(
                token,
                WATCHED_SECTION,
                "{\"movies\":[" + ITEM_C + ",{\"id\":\"tt0000005\"}," + ITEM_A + "],\"episodes\":[\"tt0000002:1:1\"]}");

        assertThat(getWatched(token)).isEqualTo(objectMapper.readTree("{\"items\":[" + ITEM_C + "," + ITEM_A + "]}"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"[]", "{}", "\"text\"", "{\"movies\":{}}", "{\"episodes\":[\"tt0000002:1:1\"]}"})
    void watchedWithoutMoviesReturnsAnEmptyList(String payload) throws Exception {
        String token = registerAndGetAccessToken("watched-shape@example.com");
        syncSection(token, WATCHED_SECTION, payload);

        assertThat(getWatched(token)).isEqualTo(objectMapper.readTree("{\"items\":[]}"));
    }

    private void assertNotFoundInAnyCall(String token, String name) throws Exception {
        List<ResultActions> calls = List.of(
                renameList(token, name, "Another"),
                deleteList(token, name),
                putListItem(token, name, ID_A, body("Title A")),
                perform(token, delete(LIST_ITEM, ID_A, name)),
                orderList(token, name, orderBody(ID_A)));

        for (ResultActions call : calls) {
            call.andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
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

    private String nameBody(String name) {
        return objectMapper.createObjectNode().put("name", name).toString();
    }

    private MockHttpServletRequestBuilder withBody(MockHttpServletRequestBuilder request, String requestBody) {
        return request.contentType(MediaType.APPLICATION_JSON).content(requestBody);
    }

    private ResultActions perform(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private int statusOf(ResultActions actions) {
        return actions.andReturn().getResponse().getStatus();
    }

    private ResultActions createList(String token, String name) throws Exception {
        return perform(token, withBody(post(LISTS_ENDPOINT), nameBody(name)));
    }

    private ResultActions renameList(String token, String name, String newName) throws Exception {
        return perform(token, withBody(put(NAMED_LIST, name), nameBody(newName)));
    }

    private ResultActions deleteList(String token, String name) throws Exception {
        return perform(token, delete(NAMED_LIST, name));
    }

    private ResultActions putListItem(
            String token,
            String name,
            String id,
            String requestBody) throws Exception {
        return perform(token, withBody(put(LIST_ITEM, id, name), requestBody));
    }

    private ResultActions putWatchListItem(String token, String id, String requestBody) throws Exception {
        return perform(token, withBody(put(WATCH_LIST_ITEM, id), requestBody));
    }

    private String orderBody(String... ids) throws Exception {
        return objectMapper.writeValueAsString(Map.of("ids", List.of(ids)));
    }

    private ResultActions orderList(String token, String name, String requestBody) throws Exception {
        return perform(token, withBody(put(LIST_ORDER, name), requestBody));
    }

    private ResultActions orderWatchList(String token, String requestBody) throws Exception {
        return perform(token, withBody(put(WATCH_LIST_ORDER), requestBody));
    }

    private JsonNode getLists(String token) throws Exception {
        return json(perform(token, get(LISTS_ENDPOINT)));
    }

    private JsonNode getWatched(String token) throws Exception {
        return json(perform(token, get(WATCHED_ENDPOINT)));
    }

    private JsonNode syncedLists(String token) throws Exception {
        return json(perform(token, get(SYNC_ENDPOINT))).at("/sections/lists");
    }

    private JsonNode syncedPayload(String token) throws Exception {
        return syncedLists(token).get("payload");
    }

    private long syncLists(String token, String payload) throws Exception {
        return syncSection(token, LISTS_SECTION, payload);
    }

    private long syncSection(String token, String section, String payload) throws Exception {
        return json(perform(token, withBody(put(SYNC_ENDPOINT + "/" + section), "{\"payload\":" + payload + "}")))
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
                "Lists User",
                "web",
                "Browser");
        MvcResult result = mockMvc.perform(withBody(
                        post("/api/auth/register"),
                        objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();
        TestAccounts.approve(userRepository, email);

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }
}
