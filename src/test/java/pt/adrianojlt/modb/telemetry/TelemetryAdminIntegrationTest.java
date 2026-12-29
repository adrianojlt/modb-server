package pt.adrianojlt.modb.telemetry;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pt.adrianojlt.modb.auth.dto.LoginRequest;
import pt.adrianojlt.modb.auth.dto.RefreshRequest;
import pt.adrianojlt.modb.auth.dto.RegisterRequest;
import pt.adrianojlt.modb.auth.entity.AuthExchangeCode;
import pt.adrianojlt.modb.auth.entity.AuthSession;
import pt.adrianojlt.modb.auth.entity.DeviceCode;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.entity.UserRole;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository;
import pt.adrianojlt.modb.telemetry.entity.TelemetryEvent;
import pt.adrianojlt.modb.telemetry.repository.InstallRepository;
import pt.adrianojlt.modb.telemetry.repository.TelemetryEventRepository;
import pt.adrianojlt.modb.telemetry.service.RetentionCleanupService;
import pt.adrianojlt.modb.telemetry.service.RetentionCleanupService.CleanupResult;
import pt.adrianojlt.modb.telemetry.service.TelemetryRateLimiter;
import pt.adrianojlt.modb.telemetry.service.TelemetryService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TelemetryAdminIntegrationTest {

    private static final String EVENTS_ENDPOINT = "/api/events";
    private static final String ADMIN_USERS_ENDPOINT = "/api/admin/users";
    private static final String ADMIN_EVENTS_ENDPOINT = "/api/admin/events";
    private static final String ADMIN_OVERVIEW_ENDPOINT = "/api/admin/overview";
    private static final String ADMIN_SESSIONS_ENDPOINT = "/api/admin/sessions";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private InstallRepository installRepository;

    @Autowired
    private UserSyncRepository userSyncRepository;

    @Autowired
    private DeviceCodeRepository deviceCodeRepository;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @Autowired
    private TelemetryRateLimiter telemetryRateLimiter;

    @Autowired
    private RetentionCleanupService retentionCleanupService;

    @Autowired
    private TelemetryEventRepository telemetryEventRepository;

    @Autowired
    private AuthExchangeCodeRepository exchangeCodeRepository;

    @BeforeEach
    void cleanDatabaseAndRateLimiter() {
        telemetryRateLimiter.reset();
        installRepository.deleteAll();
        telemetryEventRepository.deleteAll();
        userSyncRepository.deleteAll();
        exchangeCodeRepository.deleteAll();
        deviceCodeRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void anonymousAndAuthenticatedIngestionPersistEventsCorrectly() throws Exception {
        String anonymousBatch = """
                {
                  "events": [
                    {
                      "eventType": "app_open",
                      "outcome": "info",
                      "target": "app",
                      "appVersion": "1.4.0",
                      "deviceType": "tv",
                      "installId": "anon-install-1",
                      "clientTimestampMs": 1735123456000,
                      "meta": {"sdkInt": 33, "isDebug": false}
                    },
                    {
                      "eventType": "vod_play_ok",
                      "outcome": "ok",
                      "target": "vidsrc",
                      "appVersion": "1.4.0",
                      "deviceType": "tv",
                      "installId": "anon-install-1",
                      "meta": {"imdbId": "tt1234567"}
                    },
                    {
                      "eventType": "tv_play_error",
                      "outcome": "error",
                      "target": "channel:rtp1",
                      "appVersion": "1.4.0",
                      "deviceType": "tv",
                      "installId": "anon-install-1",
                      "meta": {"channelName": "RTP 1", "reason": "timeout"}
                    }
                  ]
                }
                """;

        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(anonymousBatch))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.accepted").value(3));

        List<TelemetryEvent> storedAnonymous = telemetryEventRepository.findAll();
        assertThat(storedAnonymous).hasSize(3);
        assertThat(storedAnonymous).allSatisfy(event -> {
            assertThat(event.getUserId()).isNull();
            assertThat(event.getInstallId()).isEqualTo("anon-install-1");
            assertThat(event.getCreatedAt()).isNotNull();
        });

        JsonNode registered = registerUser("viewer@example.com", "secretPass123", "Viewer", "phone", "Pixel 9");
        long userId = registered.get("user").get("id").asLong();
        String accessToken = registered.get("accessToken").asText();

        String authenticatedBatch = """
                {
                  "events": [
                    {
                      "eventType": "vod_play_ok",
                      "outcome": "ok",
                      "target": "vidlink",
                      "appVersion": "1.4.1",
                      "deviceType": "phone",
                      "installId": "auth-install-1"
                    }
                  ]
                }
                """;

        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(authenticatedBatch))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.accepted").value(1));

        List<TelemetryEvent> allEvents = telemetryEventRepository.findAll();
        assertThat(allEvents).hasSize(4);
        TelemetryEvent authEvent = allEvents.stream()
                .filter(e -> "auth-install-1".equals(e.getInstallId()))
                .findFirst()
                .orElseThrow();
        assertThat(authEvent.getUserId()).isEqualTo(userId);
        assertThat(authEvent.getMeta()).isNull();
    }

    @Test
    void ingestionValidationRejectsInvalidPayloadsWithoutPersisting() throws Exception {
        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"events\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        List<Map<String, Object>> fiftyOneEvents = new ArrayList<>();

        for (int i = 0; i < 51; i++) {
            fiftyOneEvents.add(validEventMap("app_open", "info", "app", "tv", "inst-over"));
        }

        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("events", fiftyOneEvents))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("events", List.of(
                                validEventMap("vod_play_ok", "invalid_outcome", "vidsrc", "tv", "inst-1"))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("events", List.of(
                                validEventMap("vod_play_ok", "ok", "vidsrc", "tablet", "inst-1"))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        Map<String, Object> oversizedMetaEvent = new LinkedHashMap<>(
                validEventMap("tv_play_error", "error", "channel:1", "tv", "inst-1"));
        oversizedMetaEvent.put("meta", Map.of("blob", "x".repeat(TelemetryService.MAX_META_BYTES)));

        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("events", List.of(oversizedMetaEvent)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertThat(telemetryEventRepository.count()).isZero();
    }

    @Test
    void rateLimiterReturnsTooManyRequestsWhenBurstExceedsLimit() throws Exception {
        List<Map<String, Object>> batchOf50 = new ArrayList<>();

        for (int i = 0; i < 50; i++) {
            batchOf50.add(validEventMap("app_open", "info", "app", "phone", "burst-install"));
        }

        String payload = objectMapper.writeValueAsString(Map.of("events", batchOf50));

        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.accepted").value(50));

        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.accepted").value(50));

        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));

        assertThat(telemetryEventRepository.count()).isEqualTo(100);
    }

    @Test
    void retentionCleanupDeletesExpiredDataAndPreservesRecentRows() throws Exception {
        JsonNode registered = registerUser("cleanup@example.com", "secretPass123", "Cleanup User", "web", "Chrome");
        User user = userRepository.findById(registered.get("user").get("id").asLong()).orElseThrow();
        Instant now = Instant.now();

        telemetryEventRepository.saveAll(List.of(
                new TelemetryEvent(
                        now.minus(91, ChronoUnit.DAYS),
                        "app_open",
                        "info",
                        "app",
                        "1.0.0",
                        "tv",
                        "old-install",
                        null,
                        null),
                new TelemetryEvent(
                        now.minus(5, ChronoUnit.DAYS),
                        "app_open",
                        "info",
                        "app",
                        "1.4.0",
                        "tv",
                        "recent-install",
                        user.getId(),
                        null)));

        deviceCodeRepository.saveAll(List.of(
                new DeviceCode(
                        "EXPRD1",
                        "hash-device-expired",
                        "tv",
                        "Old TV",
                        now.minus(2, ChronoUnit.HOURS),
                        now.minus(1, ChronoUnit.HOURS)),
                new DeviceCode(
                        "VALID1",
                        "hash-device-valid",
                        "tv",
                        "Active TV",
                        now.minus(1, ChronoUnit.MINUTES),
                        now.plus(10, ChronoUnit.MINUTES))));

        exchangeCodeRepository.saveAll(List.of(
                new AuthExchangeCode(
                        "hash-exchange-expired",
                        user,
                        now.minus(10, ChronoUnit.MINUTES),
                        now.minus(5, ChronoUnit.MINUTES)),
                new AuthExchangeCode(
                        "hash-exchange-valid",
                        user,
                        now.minus(10, ChronoUnit.SECONDS),
                        now.plus(2, ChronoUnit.MINUTES))));

        CleanupResult result = retentionCleanupService.cleanupExpiredData();

        assertThat(result.deletedTelemetryEvents()).isEqualTo(1);
        assertThat(result.deletedDeviceCodes()).isEqualTo(1);
        assertThat(result.deletedExchangeCodes()).isEqualTo(1);

        assertThat(telemetryEventRepository.findAll())
                .extracting(TelemetryEvent::getInstallId)
                .containsExactly("recent-install");
        assertThat(deviceCodeRepository.findAll())
                .extracting(DeviceCode::getUserCode)
                .containsExactly("VALID1");
        assertThat(exchangeCodeRepository.findAll())
                .extracting(AuthExchangeCode::getCodeHash)
                .containsExactly("hash-exchange-valid");
    }

    @Test
    void adminEndpointsEnforceRoleAdminRbac() throws Exception {
        mockMvc.perform(get(ADMIN_OVERVIEW_ENDPOINT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get(ADMIN_EVENTS_ENDPOINT))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(ADMIN_USERS_ENDPOINT))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete(ADMIN_SESSIONS_ENDPOINT + "/1"))
                .andExpect(status().isUnauthorized());

        String userToken = registerUser("regular@example.com", "secretPass123", "Regular", "web", "Chrome")
                .get("accessToken")
                .asText();

        mockMvc.perform(get(ADMIN_OVERVIEW_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get(ADMIN_EVENTS_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(ADMIN_USERS_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete(ADMIN_SESSIONS_ENDPOINT + "/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isForbidden());

        String adminToken = createAdminAndLogin();

        mockMvc.perform(get(ADMIN_OVERVIEW_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(7));

        mockMvc.perform(get(ADMIN_EVENTS_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());

        mockMvc.perform(get(ADMIN_USERS_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }

    @Test
    void adminOverviewAggregatesInstallsBreakdownsHealthAndDailyActivity() throws Exception {
        String adminToken = createAdminAndLogin();
        String syncedUserToken = registerUser("synced@example.com", "secretPass123", "Synced", "phone", "Pixel")
                .get("accessToken")
                .asText();

        mockMvc.perform(put("/api/sync/favorites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + syncedUserToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":[1,2]}"))
                .andExpect(status().isOk());

        Instant now = Instant.now();
        Instant recent = now.minus(2, ChronoUnit.HOURS);
        Instant twoDaysAgo = now.minus(2, ChronoUnit.DAYS);
        Instant outsidePeriod = now.minus(12, ChronoUnit.DAYS);

        telemetryEventRepository.saveAll(List.of(
                new TelemetryEvent(
                        recent,
                        "vod_play_ok",
                        "ok",
                        "vidsrc",
                        "1.4.0",
                        "tv",
                        "inst-tv-1",
                        null,
                        null),
                new TelemetryEvent(
                        recent.plusSeconds(10),
                        "vod_play_ok",
                        "ok",
                        "vidsrc",
                        "1.4.0",
                        "tv",
                        "inst-tv-1",
                        null,
                        null),
                new TelemetryEvent(
                        recent.plusSeconds(20),
                        "vod_play_error",
                        "error",
                        "vidsrc",
                        "1.4.0",
                        "phone",
                        "inst-phone-1",
                        null,
                        null),
                new TelemetryEvent(
                        recent.plusSeconds(30),
                        "vod_play_ok",
                        "fallback",
                        "vidsrc",
                        "1.4.0",
                        "phone",
                        "inst-phone-1",
                        null,
                        null),
                new TelemetryEvent(
                        twoDaysAgo,
                        "vod_play_ok",
                        "ok",
                        "vidlink",
                        "1.3.0",
                        "unknown",
                        "inst-unknown-1",
                        null,
                        null),
                new TelemetryEvent(
                        twoDaysAgo.plusSeconds(5),
                        "tv_play_error",
                        "error",
                        "channel:rtp1",
                        "1.3.0",
                        "tv",
                        "inst-tv-2",
                        null,
                        "{\"name\":\"RTP 1 Old\"}"),
                new TelemetryEvent(
                        recent.plusSeconds(40),
                        "tv_play_error",
                        "error",
                        "channel:rtp1",
                        "1.4.0",
                        "tv",
                        "inst-tv-1",
                        null,
                        "{\"channelName\":\"RTP 1 HD\"}"),
                new TelemetryEvent(
                        recent.plusSeconds(50),
                        "tv_play_ok",
                        "ok",
                        "channel:rtp1",
                        "1.4.0",
                        "tv",
                        "inst-tv-1",
                        null,
                        "{\"channelName\":\"RTP 1 HD\"}"),
                new TelemetryEvent(
                        recent.plusSeconds(60),
                        "tv_play_ok",
                        "ok",
                        "channel:sic",
                        "1.4.0",
                        "phone",
                        "inst-phone-1",
                        null,
                        "{\"name\":\"SIC\"}"),
                new TelemetryEvent(
                        outsidePeriod,
                        "app_open",
                        "info",
                        "app",
                        "1.0.0",
                        "tv",
                        "inst-old",
                        null,
                        null)));

        MvcResult result = mockMvc.perform(get(ADMIN_OVERVIEW_ENDPOINT)
                        .param("days", "7")
                        .param("confirmedOnly", "false")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());

        assertThat(body.get("days").asInt()).isEqualTo(7);
        assertThat(body.get("activeInstalls24h").asLong()).isEqualTo(2);
        assertThat(body.get("activeInstallsPeriod").asLong()).isEqualTo(4);
        assertThat(body.get("totalUsers").asLong()).isEqualTo(2);
        assertThat(body.get("syncedUsers").asLong()).isEqualTo(1);

        assertThat(body.get("deviceBreakdown").get("tv").asLong()).isEqualTo(2);
        assertThat(body.get("deviceBreakdown").get("phone").asLong()).isEqualTo(1);
        assertThat(body.get("deviceBreakdown").get("unknown").asLong()).isEqualTo(1);

        JsonNode versions = body.get("versionBreakdown");
        assertThat(versions).hasSize(2);
        assertThat(versions.get(0).get("appVersion").asText()).isEqualTo("1.3.0");
        assertThat(versions.get(0).get("installs").asLong()).isEqualTo(2);
        assertThat(versions.get(1).get("appVersion").asText()).isEqualTo("1.4.0");
        assertThat(versions.get(1).get("installs").asLong()).isEqualTo(2);

        JsonNode vodHealth = body.get("vodHealth");
        assertThat(vodHealth).hasSize(2);
        assertThat(vodHealth.get(0).get("target").asText()).isEqualTo("vidsrc");
        assertThat(vodHealth.get(0).get("ok").asLong()).isEqualTo(2);
        assertThat(vodHealth.get(0).get("error").asLong()).isEqualTo(1);
        assertThat(vodHealth.get(0).get("fallback").asLong()).isEqualTo(1);
        assertThat(vodHealth.get(0).get("total").asLong()).isEqualTo(4);
        assertThat(vodHealth.get(0).get("successRate").asDouble()).isEqualTo(50.0);
        assertThat(vodHealth.get(1).get("target").asText()).isEqualTo("vidlink");
        assertThat(vodHealth.get(1).get("successRate").asDouble()).isEqualTo(100.0);

        JsonNode tvHealth = body.get("tvHealth");
        assertThat(tvHealth).hasSize(2);
        assertThat(tvHealth.get(0).get("target").asText()).isEqualTo("channel:rtp1");
        assertThat(tvHealth.get(0).get("channelName").asText()).isEqualTo("RTP 1 HD");
        assertThat(tvHealth.get(0).get("ok").asLong()).isEqualTo(1);
        assertThat(tvHealth.get(0).get("error").asLong()).isEqualTo(2);
        assertThat(tvHealth.get(0).get("total").asLong()).isEqualTo(3);
        assertThat(tvHealth.get(0).get("successRate").asDouble()).isEqualTo(33.33);
        assertThat(tvHealth.get(1).get("target").asText()).isEqualTo("channel:sic");
        assertThat(tvHealth.get(1).get("channelName").asText()).isEqualTo("SIC");
        assertThat(tvHealth.get(1).get("error").asLong()).isEqualTo(0);

        JsonNode dailyActivity = body.get("dailyActivity");
        assertThat(dailyActivity).hasSize(7);
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
        assertThat(dailyActivity.get(0).get("date").asText()).isEqualTo(today.minusDays(6).toString());
        assertThat(dailyActivity.get(6).get("date").asText()).isEqualTo(today.toString());

        long totalDailyEvents = 0;
        long totalDailyErrors = 0;

        for (JsonNode day : dailyActivity) {
            totalDailyEvents += day.get("totalEvents").asLong();
            totalDailyErrors += day.get("errors").asLong();
        }

        assertThat(totalDailyEvents).isEqualTo(9);
        assertThat(totalDailyErrors).isEqualTo(3);

        mockMvc.perform(get(ADMIN_OVERVIEW_ENDPOINT)
                        .param("days", "0")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(1));

        mockMvc.perform(get(ADMIN_OVERVIEW_ENDPOINT)
                        .param("days", "500")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(90));
    }

    @Test
    void adminEventsSupportsFilteringPaginationAndMetaParsing() throws Exception {
        String adminToken = createAdminAndLogin();
        Instant now = Instant.now();

        telemetryEventRepository.saveAll(List.of(
                new TelemetryEvent(
                        now.minus(3, ChronoUnit.HOURS),
                        "tv_play_error",
                        "error",
                        "channel:rtp1",
                        "1.4.0",
                        "tv",
                        "inst-1",
                        null,
                        "{\"channelName\":\"RTP 1\",\"reason\":\"timeout\"}"),
                new TelemetryEvent(
                        now.minus(2, ChronoUnit.HOURS),
                        "tv_play_error",
                        "error",
                        "channel:RTP2",
                        "1.4.0",
                        "tv",
                        "inst-2",
                        null,
                        "{\"channelName\":\"RTP 2\"}"),
                new TelemetryEvent(
                        now.minus(1, ChronoUnit.HOURS),
                        "vod_play_ok",
                        "ok",
                        "vidsrc",
                        "1.3.0",
                        "phone",
                        "inst-3",
                        null,
                        null),
                new TelemetryEvent(
                        now.minus(10, ChronoUnit.DAYS),
                        "tv_play_error",
                        "error",
                        "channel:rtp3",
                        "1.4.0",
                        "tv",
                        "inst-4",
                        null,
                        null)));

        MvcResult filteredResult = mockMvc.perform(get(ADMIN_EVENTS_ENDPOINT)
                        .param("eventType", "tv_play_error")
                        .param("outcome", "error")
                        .param("target", "rtp")
                        .param("appVersion", "1.4.0")
                        .param("deviceType", "tv")
                        .param("days", "7")
                        .param("page", "0")
                        .param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode page0 = objectMapper.readTree(filteredResult.getResponse().getContentAsString());
        assertThat(page0.get("totalElements").asLong()).isEqualTo(2);
        assertThat(page0.get("totalPages").asInt()).isEqualTo(2);
        assertThat(page0.get("page").asInt()).isEqualTo(0);
        assertThat(page0.get("size").asInt()).isEqualTo(1);
        assertThat(page0.get("items")).hasSize(1);
        assertThat(page0.get("items").get(0).get("target").asText()).isEqualTo("channel:RTP2");
        assertThat(page0.get("items").get(0).get("meta").get("channelName").asText()).isEqualTo("RTP 2");

        MvcResult page1Result = mockMvc.perform(get(ADMIN_EVENTS_ENDPOINT)
                        .param("eventType", "tv_play_error")
                        .param("target", "rtp")
                        .param("days", "7")
                        .param("page", "1")
                        .param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode page1 = objectMapper.readTree(page1Result.getResponse().getContentAsString());
        assertThat(page1.get("items")).hasSize(1);
        assertThat(page1.get("items").get(0).get("target").asText()).isEqualTo("channel:rtp1");
        assertThat(page1.get("items").get(0).get("meta").get("reason").asText()).isEqualTo("timeout");
    }

    @Test
    void adminUsersListsSyncStatsActiveSessionsAndRevocationBlocksRefresh() throws Exception {
        String adminToken = createAdminAndLogin();
        JsonNode viewerReg = registerUser("viewer@example.com", "secretPass123", "Viewer", "tv", "Shield TV");
        String viewerAccessToken = viewerReg.get("accessToken").asText();
        String viewerRefreshToken = viewerReg.get("refreshToken").asText();
        Long viewerId = viewerReg.get("user").get("id").asLong();

        mockMvc.perform(put("/api/sync/favorites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":[1]}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/sync/settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payload\":{\"theme\":\"dark\"}}"))
                .andExpect(status().isOk());

        User viewerUser = userRepository.findById(viewerId).orElseThrow();
        Instant past = Instant.now().minus(2, ChronoUnit.DAYS);
        authSessionRepository.save(new AuthSession(
                viewerUser,
                "expired-session-hash",
                "phone",
                "Old Phone",
                past.minus(1, ChronoUnit.DAYS),
                past));

        MvcResult usersResult = mockMvc.perform(get(ADMIN_USERS_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode usersBody = objectMapper.readTree(usersResult.getResponse().getContentAsString());
        assertThat(usersBody.get("totalElements").asLong()).isEqualTo(2);

        JsonNode viewerItem = null;

        for (JsonNode item : usersBody.get("items")) {
            if ("viewer@example.com".equals(item.get("email").asText())) {
                viewerItem = item;
                break;
            }
        }

        assertThat(viewerItem).isNotNull();
        assertThat(viewerItem.get("displayName").asText()).isEqualTo("Viewer");
        assertThat(viewerItem.get("role").asText()).isEqualTo("PENDING");
        assertThat(viewerItem.get("syncedSectionsCount").asLong()).isEqualTo(2);
        assertThat(viewerItem.get("lastSyncAt").isTextual()).isTrue();
        assertThat(viewerItem.get("sessions")).hasSize(1);

        JsonNode activeSession = viewerItem.get("sessions").get(0);
        long sessionId = activeSession.get("id").asLong();
        assertThat(activeSession.get("deviceType").asText()).isEqualTo("tv");
        assertThat(activeSession.get("deviceName").asText()).isEqualTo("Shield TV");

        mockMvc.perform(delete(ADMIN_SESSIONS_ENDPOINT + "/" + sessionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete(ADMIN_SESSIONS_ENDPOINT + "/999999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(viewerRefreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        MvcResult afterRevoke = mockMvc.perform(get(ADMIN_USERS_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode afterRevokeBody = objectMapper.readTree(afterRevoke.getResponse().getContentAsString());
        JsonNode viewerAfter = null;

        for (JsonNode item : afterRevokeBody.get("items")) {
            if ("viewer@example.com".equals(item.get("email").asText())) {
                viewerAfter = item;
                break;
            }
        }

        assertThat(viewerAfter).isNotNull();
        assertThat(viewerAfter.get("sessions")).isEmpty();
    }

    private Map<String, Object> validEventMap(
            String eventType,
            String outcome,
            String target,
            String deviceType,
            String installId) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventType", eventType);
        event.put("outcome", outcome);
        event.put("target", target);
        event.put("appVersion", "1.4.0");
        event.put("deviceType", deviceType);
        event.put("installId", installId);
        return event;
    }

    private String createAdminAndLogin() throws Exception {
        String email = "admin@example.com";
        String password = "adminPass123";
        userRepository.save(new User(
                email,
                null,
                passwordEncoder.encode(password),
                "Admin",
                UserRole.ADMIN,
                Instant.now()));

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest(email, password, "web", "Chrome"))))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }

    private JsonNode registerUser(
            String email,
            String password,
            String displayName,
            String deviceType,
            String deviceName) throws Exception {
        RegisterRequest request = new RegisterRequest(email, password, displayName, deviceType, deviceName);
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
