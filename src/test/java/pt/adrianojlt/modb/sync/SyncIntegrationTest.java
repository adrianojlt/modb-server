package pt.adrianojlt.modb.sync;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pt.adrianojlt.modb.auth.TestAccounts;
import pt.adrianojlt.modb.auth.dto.RegisterRequest;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.sync.entity.SyncSection;
import pt.adrianojlt.modb.sync.entity.UserSync;
import pt.adrianojlt.modb.sync.entity.UserSyncId;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository;
import pt.adrianojlt.modb.sync.service.SyncService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SyncIntegrationTest {

    private static final String SYNC_ENDPOINT = "/api/sync";
    private static final String APP_ITEMS =
            "[{\"id\":\"tt0000001\",\"title\":\"App\",\"year\":\"1999\",\"type\":\"movie\",\"poster\":null}]";
    private static final String OTHER_ITEMS =
            "[{\"id\":\"tt0000003\",\"title\":\"Other\",\"year\":\"1999\",\"type\":\"movie\",\"poster\":null}]";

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
    void cleanDatabase() {
        userSyncRepository.deleteAll();
        exchangeCodeRepository.deleteAll();
        deviceCodeRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void syncEndpointsRejectUnauthenticatedAndInvalidTokenRequests() throws Exception {
        mockMvc.perform(get(SYNC_ENDPOINT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(put(SYNC_ENDPOINT + "/favorites")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":[]}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(put(SYNC_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sections\":{\"favorites\":[]}}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void singleSectionUpsertUpdateAndGetReturnsExactPayloadsAndUpdatesLastSeen() throws Exception {
        String token = registerAndGetAccessToken("sync-user@example.com");

        mockMvc.perform(get(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections").isEmpty());

        User user = userRepository.findByEmailIgnoreCase("sync-user@example.com").orElseThrow();
        Instant older = Instant.now().minus(3, ChronoUnit.DAYS);
        user.markSeen(older);
        userRepository.save(user);

        String favoritesJson = """
                {
                  "payload": [
                    {"id": 101, "type": "movie", "title": "Arrival"},
                    {"id": 202, "type": "tv", "title": "Severance"}
                  ],
                  "clientUpdatedAt": 1700000000000
                }
                """;
        String settingsJson = """
                {
                  "payload": {
                    "theme": "dark",
                    "autoplayNext": true,
                    "subtitleLang": "en"
                  }
                }
                """;

        MvcResult favResult = mockMvc.perform(put(SYNC_ENDPOINT + "/favorites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(favoritesJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.section").value("favorites"))
                .andExpect(jsonPath("$.updatedAt").isNumber())
                .andReturn();

        MvcResult settingsResult = mockMvc.perform(put(SYNC_ENDPOINT + "/settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(settingsJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.section").value("settings"))
                .andExpect(jsonPath("$.updatedAt").isNumber())
                .andReturn();

        long favUpdatedAt = objectMapper.readTree(favResult.getResponse().getContentAsString())
                .get("updatedAt")
                .asLong();
        long settingsUpdatedAt = objectMapper.readTree(settingsResult.getResponse().getContentAsString())
                .get("updatedAt")
                .asLong();

        MvcResult getResult = mockMvc.perform(get(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode sections = objectMapper.readTree(getResult.getResponse().getContentAsString()).get("sections");
        assertThat(sections.size()).isEqualTo(2);
        assertThat(sections.get("favorites").get("updatedAt").asLong()).isEqualTo(favUpdatedAt);
        assertThat(sections.get("favorites").get("payload")).isEqualTo(
                objectMapper.readTree("[{\"id\":101,\"type\":\"movie\",\"title\":\"Arrival\"},{\"id\":202,\"type\":\"tv\",\"title\":\"Severance\"}]"));
        assertThat(sections.get("settings").get("updatedAt").asLong()).isEqualTo(settingsUpdatedAt);
        assertThat(sections.get("settings").get("payload")).isEqualTo(
                objectMapper.readTree("{\"theme\":\"dark\",\"autoplayNext\":true,\"subtitleLang\":\"en\"}"));

        User refreshedUser = userRepository.findByEmailIgnoreCase("sync-user@example.com").orElseThrow();
        assertThat(refreshedUser.getLastSeenAt()).isAfter(older);

        String updatedFavoritesJson = """
                {
                  "payload": [
                    {"id": 303, "type": "movie", "title": "Dune"}
                  ]
                }
                """;

        MvcResult favUpdateResult = mockMvc.perform(put(SYNC_ENDPOINT + "/favorites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatedFavoritesJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.section").value("favorites"))
                .andReturn();

        long favSecondUpdatedAt = objectMapper.readTree(favUpdateResult.getResponse().getContentAsString())
                .get("updatedAt")
                .asLong();
        assertThat(favSecondUpdatedAt).isGreaterThanOrEqualTo(favUpdatedAt);

        MvcResult getAfterUpdate = mockMvc.perform(get(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode updatedSections = objectMapper.readTree(getAfterUpdate.getResponse().getContentAsString())
                .get("sections");
        assertThat(updatedSections.get("favorites").get("payload")).isEqualTo(
                objectMapper.readTree("[{\"id\":303,\"type\":\"movie\",\"title\":\"Dune\"}]"));
        assertThat(updatedSections.get("favorites").get("updatedAt").asLong()).isEqualTo(favSecondUpdatedAt);
        assertThat(updatedSections.get("settings").get("payload").get("theme").asText()).isEqualTo("dark");
    }

    @Test
    void bulkUpsertPersistsAllValidSectionsAndUpdatesLastSeen() throws Exception {
        String token = registerAndGetAccessToken("bulk-user@example.com");

        User user = userRepository.findByEmailIgnoreCase("bulk-user@example.com").orElseThrow();
        Instant older = Instant.now().minus(2, ChronoUnit.DAYS);
        user.markSeen(older);
        userRepository.save(user);

        String bulkBody = """
                {
                  "sections": {
                    "favorites": [1, 2, 3],
                    "tv_channels": [{"id": "rtp1", "name": "RTP 1"}],
                    "watch_history": [{"id": 99, "at": 1700000100000}],
                    "progress": {"movie:99": 1245},
                    "watched": ["movie:10", "tv:20:1:1"],
                    "lists": {"watch_list": [{"id": "tt1"}], "lists": [{"name": "Terror", "items": []}]},
                    "settings": {"player": "exo"}
                  }
                }
                """;

        MvcResult bulkResult = mockMvc.perform(put(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bulkBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode bulkSections = objectMapper.readTree(bulkResult.getResponse().getContentAsString()).get("sections");
        assertThat(bulkSections.size()).isEqualTo(SyncSection.values().length);

        for (SyncSection section : SyncSection.values()) {
            assertThat(bulkSections.has(section.key())).isTrue();
            assertThat(bulkSections.get(section.key()).asLong()).isPositive();
        }

        MvcResult getResult = mockMvc.perform(get(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode storedSections = objectMapper.readTree(getResult.getResponse().getContentAsString()).get("sections");
        assertThat(storedSections.size()).isEqualTo(SyncSection.values().length);
        assertThat(storedSections.get("favorites").get("payload")).isEqualTo(objectMapper.readTree("[1,2,3]"));
        assertThat(storedSections.get("progress").get("payload").get("movie:99").asInt()).isEqualTo(1245);
        assertThat(storedSections.get("lists").get("payload")).isEqualTo(
                objectMapper.readTree("{\"watch_list\":[{\"id\":\"tt1\"}],\"lists\":[{\"name\":\"Terror\",\"items\":[]}]}"));
        assertThat(storedSections.get("settings").get("updatedAt").asLong())
                .isEqualTo(bulkSections.get("settings").asLong());

        User refreshedUser = userRepository.findByEmailIgnoreCase("bulk-user@example.com").orElseThrow();
        assertThat(refreshedUser.getLastSeenAt()).isAfter(older);

        mockMvc.perform(put(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sections\":{}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections").isEmpty());
    }

    @Test
    void usersAreStrictlyIsolatedFromEachOther() throws Exception {
        String tokenA = registerAndGetAccessToken("user-a@example.com");
        String tokenB = registerAndGetAccessToken("user-b@example.com");

        mockMvc.perform(put(SYNC_ENDPOINT + "/favorites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":[{\"id\":1,\"title\":\"User A Movie\"}]}"))
                .andExpect(status().isOk());

        mockMvc.perform(put(SYNC_ENDPOINT + "/settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":{\"theme\":\"dark\"}}"))
                .andExpect(status().isOk());

        mockMvc.perform(get(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections").isEmpty());

        mockMvc.perform(put(SYNC_ENDPOINT + "/favorites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":[{\"id\":2,\"title\":\"User B Movie\"}]}"))
                .andExpect(status().isOk());

        MvcResult resultA = mockMvc.perform(get(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult resultB = mockMvc.perform(get(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode sectionsA = objectMapper.readTree(resultA.getResponse().getContentAsString()).get("sections");
        JsonNode sectionsB = objectMapper.readTree(resultB.getResponse().getContentAsString()).get("sections");

        assertThat(sectionsA.size()).isEqualTo(2);
        assertThat(sectionsA.get("favorites").get("payload").get(0).get("id").asInt()).isEqualTo(1);
        assertThat(sectionsB.size()).isEqualTo(1);
        assertThat(sectionsB.get("favorites").get("payload").get(0).get("id").asInt()).isEqualTo(2);
    }

    @Test
    void invalidSectionsMalformedJsonAndNullPayloadsReturnBadRequestWithoutPersisting() throws Exception {
        String token = registerAndGetAccessToken("invalid-sync@example.com");

        mockMvc.perform(put(SYNC_ENDPOINT + "/unknown_thing")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":{\"a\":1}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put(SYNC_ENDPOINT + "/FAVORITES")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put(SYNC_ENDPOINT + "/favorites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\": {broken json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put(SYNC_ENDPOINT + "/favorites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put(SYNC_ENDPOINT + "/favorites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\": null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sections\":{\"favorites\":[1],\"unknown_thing\":[2]}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sections\":{\"favorites\":[1],\"settings\":null}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(userSyncRepository.count()).isZero();
    }

    @Test
    void oversizedSingleAndBulkPayloadsReturnBadRequestWithoutPersisting() throws Exception {
        String token = registerAndGetAccessToken("size-limit@example.com");

        String exactLimitPayload = buildJsonStringOfExactBytes(SyncService.MAX_SECTION_PAYLOAD_BYTES);
        assertThat(exactLimitPayload.getBytes(StandardCharsets.UTF_8)).hasSize(SyncService.MAX_SECTION_PAYLOAD_BYTES);

        mockMvc.perform(put(SYNC_ENDPOINT + "/favorites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":" + exactLimitPayload + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.section").value("favorites"));

        String overSingleLimitPayload = buildJsonStringOfExactBytes(SyncService.MAX_SECTION_PAYLOAD_BYTES + 1);
        assertThat(overSingleLimitPayload.getBytes(StandardCharsets.UTF_8))
                .hasSize(SyncService.MAX_SECTION_PAYLOAD_BYTES + 1);

        mockMvc.perform(put(SYNC_ENDPOINT + "/settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":" + overSingleLimitPayload + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(userSyncRepository.count()).isEqualTo(1);

        String largeChunk = "x".repeat(450 * 1024);
        Map<String, Object> oversizedBulkSections = new LinkedHashMap<>();
        oversizedBulkSections.put("favorites", Map.of("data", largeChunk));
        oversizedBulkSections.put("tv_channels", Map.of("data", largeChunk));
        oversizedBulkSections.put("watch_history", Map.of("data", largeChunk));
        oversizedBulkSections.put("progress", Map.of("data", largeChunk));
        oversizedBulkSections.put("watched", Map.of("data", largeChunk));

        String bulkOverLimitBody = objectMapper.writeValueAsString(Map.of("sections", oversizedBulkSections));

        mockMvc.perform(put(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bulkOverLimitBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(put(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sections\":{\"settings\":" + overSingleLimitPayload + "}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(userSyncRepository.count()).isEqualTo(1);
    }

    @Test
    void oldBaseVersionIsRefusedUntilTheAppSendsTheNewOne() throws Exception {
        String token = registerAndGetAccessToken("stale@example.com");
        TestAccounts.approve(userRepository, "stale@example.com");
        long appVersion = writtenAt(putSection(token, "favorites", APP_ITEMS, null));

        changeFavoritesOnTheWeb(token);
        JsonNode webVersion = storedSection(token, "favorites");
        Instant lastSeen = lastSeenOf("stale@example.com");

        assertThat(webVersion.get("updatedAt").asLong()).isGreaterThan(appVersion);

        putSection(token, "favorites", OTHER_ITEMS, String.valueOf(appVersion))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Section favorites has changed since the given version"))
                .andExpect(jsonPath("$.path").value(SYNC_ENDPOINT + "/favorites"));

        assertThat(storedSection(token, "favorites")).isEqualTo(webVersion);
        assertThat(lastSeenOf("stale@example.com")).isEqualTo(lastSeen);

        String newBase = webVersion.get("updatedAt").asText();
        long updatedAt = writtenAt(putSection(token, "favorites", OTHER_ITEMS, newBase));

        assertThat(updatedAt).isGreaterThan(webVersion.get("updatedAt").asLong());
        assertStored(token, "favorites", OTHER_ITEMS, updatedAt);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "null")
    void withoutBaseVersionTheLastWriteWins(String baseUpdatedAt) throws Exception {
        String token = registerAndGetAccessToken("old-app@example.com");
        TestAccounts.approve(userRepository, "old-app@example.com");
        putSection(token, "favorites", APP_ITEMS, null).andExpect(status().isOk());
        changeFavoritesOnTheWeb(token);

        long updatedAt = writtenAt(putSection(token, "favorites", OTHER_ITEMS, baseUpdatedAt));

        assertStored(token, "favorites", OTHER_ITEMS, updatedAt);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "1766840000000", "-1"})
    void anyBaseVersionIsAcceptedWhenTheSectionIsNotStored(String baseUpdatedAt) throws Exception {
        String token = registerAndGetAccessToken("not-stored@example.com");
        putSection(token, "settings", "{}", null).andExpect(status().isOk());

        long updatedAt = writtenAt(putSection(token, "favorites", APP_ITEMS, baseUpdatedAt));

        assertStored(token, "favorites", APP_ITEMS, updatedAt);
    }

    @ParameterizedTest
    @EnumSource(SyncSection.class)
    void baseVersionIsCheckedInEverySection(SyncSection section) throws Exception {
        String token = registerAndGetAccessToken("every-section@example.com");
        long updatedAt = writtenAt(putSection(token, section.key(), "{\"a\":1}", null));

        for (long wrongBase : List.of(0L, updatedAt - 1, updatedAt + 1)) {
            putSection(token, section.key(), "{\"a\":2}", String.valueOf(wrongBase))
                    .andExpect(status().isConflict());
        }

        assertStored(token, section.key(), "{\"a\":1}", updatedAt);

        putSection(token, section.key(), "{\"a\":2}", String.valueOf(updatedAt))
                .andExpect(status().isOk());
    }

    @Test
    void baseVersionIsComparedInMilliseconds() throws Exception {
        String token = registerAndGetAccessToken("millis@example.com");
        Long userId = userRepository.findByEmailIgnoreCase("millis@example.com").orElseThrow().getId();
        Instant storedAt = Instant.parse("2026-01-02T03:04:05.678912Z");
        userSyncRepository.save(new UserSync(new UserSyncId(userId, "favorites"), APP_ITEMS, storedAt));

        String base = storedSection(token, "favorites").get("updatedAt").asText();

        putSection(token, "favorites", OTHER_ITEMS, base).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"\"",
            "\" \"",
            "\"abc\"",
            "\"BASE\"",
            "true",
            "false",
            "{}",
            "[]",
            "[BASE]",
            "BASE.0",
            "BASE.5",
            "1e3",
            "99999999999999999999"})
    void baseVersionThatIsNotAnIntegerReturnsBadRequest(String template) throws Exception {
        String token = registerAndGetAccessToken("not-number@example.com");
        long updatedAt = writtenAt(putSection(token, "favorites", APP_ITEMS, null));

        putSection(token, "favorites", OTHER_ITEMS, template.replace("BASE", String.valueOf(updatedAt)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertStored(token, "favorites", APP_ITEMS, updatedAt);
    }

    @Test
    void onlyOneOfTwoSimultaneousWritesWithTheSameBaseVersionIsAccepted() throws Exception {
        String token = registerAndGetAccessToken("simultaneous@example.com");
        int rounds = 20;
        long base = 0L;

        for (int round = 0; round < rounds; round++) {
            List<String> payloads = List.of("[" + round + ",\"first\"]", "[" + round + ",\"second\"]");
            List<Integer> statuses = putAtTheSameTime(token, payloads, String.valueOf(base));

            assertThat(statuses).containsExactlyInAnyOrder(200, 409);

            JsonNode stored = storedSection(token, "favorites");
            String accepted = payloads.get(statuses.indexOf(200));

            assertThat(stored.get("payload")).isEqualTo(objectMapper.readTree(accepted));
            assertThat(stored.get("updatedAt").asLong()).isGreaterThan(base);

            base = stored.get("updatedAt").asLong();
        }
    }

    private List<Integer> putAtTheSameTime(String token, List<String> payloads, String baseUpdatedAt)
            throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(payloads.size());
        List<Future<Integer>> futures = new ArrayList<>();
        List<Integer> statuses = new ArrayList<>();

        try (ExecutorService executor = Executors.newFixedThreadPool(payloads.size())) {
            for (String payload : payloads) {
                futures.add(executor.submit(() -> {
                    barrier.await();
                    return putSection(token, "favorites", payload, baseUpdatedAt)
                            .andReturn()
                            .getResponse()
                            .getStatus();
                }));
            }

            for (Future<Integer> future : futures) {
                statuses.add(future.get());
            }
        }

        return statuses;
    }

    /** Leaves {@code baseUpdatedAt} out of the body when it is null, as the old apps do. */
    private ResultActions putSection(
            String token,
            String section,
            String payload,
            String baseUpdatedAt) throws Exception {
        String base = baseUpdatedAt == null ? "" : ",\"baseUpdatedAt\":" + baseUpdatedAt;

        return mockMvc.perform(put(SYNC_ENDPOINT + "/" + section)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"payload\":" + payload + ",\"clientUpdatedAt\":1700000000000" + base + "}"));
    }

    private long writtenAt(ResultActions result) throws Exception {
        String body = result.andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return objectMapper.readTree(body).get("updatedAt").asLong();
    }

    private void changeFavoritesOnTheWeb(String token) throws Exception {
        mockMvc.perform(put("/api/favorites/tt0000002")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Web\",\"year\":\"1999\",\"type\":\"movie\",\"poster\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2));
    }

    private JsonNode storedSection(String token, String section) throws Exception {
        MvcResult result = mockMvc.perform(get(SYNC_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("sections")
                .get(section);
    }

    private void assertStored(
            String token,
            String section,
            String payload,
            long updatedAt) throws Exception {
        JsonNode stored = storedSection(token, section);

        assertThat(stored.get("payload")).isEqualTo(objectMapper.readTree(payload));
        assertThat(stored.get("updatedAt").asLong()).isEqualTo(updatedAt);
    }

    private Instant lastSeenOf(String email) {
        return userRepository.findByEmailIgnoreCase(email).orElseThrow().getLastSeenAt();
    }

    private String buildJsonStringOfExactBytes(int targetBytes) {
        return "\"" + "a".repeat(targetBytes - 2) + "\"";
    }

    private String registerAndGetAccessToken(String email) throws Exception {
        RegisterRequest request = new RegisterRequest(
                email,
                "secretPass123",
                "Sync User",
                "mobile",
                "Pixel");
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }
}
