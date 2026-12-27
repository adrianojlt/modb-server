package pt.adrianojlt.modb.sync;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pt.adrianojlt.modb.auth.dto.RegisterRequest;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.sync.entity.SyncSection;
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
