package pt.adrianojlt.modb.telemetry;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.EntityManagerFactory;
import pt.adrianojlt.modb.auth.dto.LoginRequest;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.entity.UserRole;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository;
import pt.adrianojlt.modb.telemetry.dto.InstallActivity;
import pt.adrianojlt.modb.telemetry.dto.TelemetryBatchRequest;
import pt.adrianojlt.modb.telemetry.dto.TelemetryEventInput;
import pt.adrianojlt.modb.telemetry.entity.Install;
import pt.adrianojlt.modb.telemetry.repository.InstallRepository;
import pt.adrianojlt.modb.telemetry.repository.TelemetryEventRepository;
import pt.adrianojlt.modb.telemetry.service.RetentionCleanupService;
import pt.adrianojlt.modb.telemetry.service.RetentionCleanupService.CleanupResult;
import pt.adrianojlt.modb.telemetry.service.TelemetryRateLimiter;
import pt.adrianojlt.modb.telemetry.service.TelemetryService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InstallIntegrationTest {

    private static final String PASSWORD = "secretPass123";
    private static final String EVENTS_ENDPOINT = "/api/events";
    private static final String ADMIN_USERS_ENDPOINT = "/api/admin/users";
    private static final String ADMIN_EVENTS_ENDPOINT = "/api/admin/events";
    private static final String ADMIN_OVERVIEW_ENDPOINT = "/api/admin/overview";
    private static final String ADMIN_INSTALLS_ENDPOINT = "/api/admin/installs";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TelemetryService telemetryService;

    @Autowired
    private InstallRepository installRepository;

    @Autowired
    private UserSyncRepository userSyncRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private TelemetryRateLimiter telemetryRateLimiter;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @Autowired
    private RetentionCleanupService retentionCleanupService;

    @Autowired
    private TelemetryEventRepository telemetryEventRepository;

    private String adminToken;

    @BeforeEach
    void cleanDatabaseAndLoginAdmin() throws Exception {
        telemetryRateLimiter.reset();
        installRepository.deleteAll();
        telemetryEventRepository.deleteAll();
        userSyncRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();

        adminToken = createUserAndLogin("admin@example.com", UserRole.ADMIN);
    }

    @Test
    void appOpenWithoutInstallInfoCreatesUnconfirmedInstall() throws Exception {
        String batch = batch(event("app_open", "old-apk", "{\"sdkInt\":33,\"isDebug\":false}"));

        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batch)
                        .with(request -> {
                            request.setRemoteAddr("203.0.113.7");
                            return request;
                        }))
                .andExpect(status().isAccepted());

        Install install = findInstall("old-apk");
        Instant eventTime = telemetryEventRepository.findAll().getFirst().getCreatedAt();

        assertThat(install.isConfirmed()).isFalse();
        assertThat(install.getAppVersion()).isEqualTo("1.120");
        assertThat(install.getDeviceType()).isEqualTo("phone");
        assertThat(install.getLastIp()).isEqualTo("203.0.113.7");
        assertThat(install.getUserId()).isNull();
        assertThat(install.getInfo()).isNull();
        assertThat(install.getFirstSeenAt()).isEqualTo(eventTime);
        assertThat(install.getLastSeenAt()).isEqualTo(eventTime);
    }

    @Test
    void newInstallInfoUpdatesFieldsButNeverLabelConfirmationOrFirstSeen() throws Exception {
        Instant firstSeen = Instant.now().minus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MILLIS);
        seedInstall("joao", "android-1", null, firstSeen);
        updateInstall("joao", "{\"label\":\"Joao\",\"confirmed\":true}").andExpect(status().isOk());
        Instant confirmedAt = findInstall("joao").getConfirmedAt();

        ingest(event("app_open", "joao", """
                {"install":{"userName":"Joao Silva","model":"SM-S921B"}}"""));

        Install install = findInstall("joao");
        assertThat(install.getUserName()).isEqualTo("Joao Silva");
        assertThat(install.getModel()).isEqualTo("SM-S921B");
        assertThat(install.getLastSeenAt()).isAfter(firstSeen);
        assertThat(install.getAndroidId()).isEqualTo("android-1");
        assertThat(install.getLabel()).isEqualTo("Joao");
        assertThat(install.getConfirmedAt()).isEqualTo(confirmedAt);
        assertThat(install.getFirstSeenAt()).isEqualTo(firstSeen);
    }

    @Test
    void unknownEventTypeOrUnsafeInstallIdRejectsTheWholeBatch() throws Exception {
        String valid = event("app_open", "good-install", "{}");
        List<String> invalidEvents = List.of(
                event("vod_play_fallback", "good-install", "{}"),
                event("app_open", "bad/install", "{}"),
                event("app_open", "bad install", "{}"),
                event("app_open", "x".repeat(65), "{}"));

        for (String invalid : invalidEvents) {
            mockMvc.perform(post(EVENTS_ENDPOINT)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(batch(valid, invalid)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        assertThat(telemetryEventRepository.count()).isZero();
        assertThat(installRepository.count()).isZero();
    }

    @Test
    void everyContractEventTypeIsAccepted() throws Exception {
        ingest(
                event("app_open", "all-types", "{}"),
                event("install_info", "all-types", "{}"),
                event("vod_play_ok", "all-types", "{}"),
                event("vod_play_error", "all-types", "{}"),
                event("tv_play_ok", "all-types", "{}"),
                event("tv_play_error", "all-types", "{}"));

        assertThat(telemetryEventRepository.count()).isEqualTo(6);
    }

    @Test
    void badInstallInfoIsIgnoredOrCutAndNeverRejectsTheBatch() throws Exception {
        ingest(event("app_open", "messy", "{\"install\":{\"model\":\"SM-S921B\"}}"));

        ingest(event("app_open", "messy", "{\"install\":{\"ramMb\":\"lots\",\"model\":42,\"deviceName\":\"  \"}}"));
        assertThat(findInstall("messy").getModel()).isEqualTo("SM-S921B");
        assertThat(findInstall("messy").getDeviceName()).isNull();
        assertThat(objectMapper.readTree(findInstall("messy").getInfo()))
                .isEqualTo(objectMapper.readTree("{\"ramMb\":\"lots\",\"model\":42,\"deviceName\":\"  \"}"));

        String longName = "a".repeat(59) + "\uD83D\uDE00" + "b".repeat(20);
        ingest(event("install_info", "messy", "{\"install\":{\"userName\":\"" + longName
                + "\",\"manufacturer\":\"" + "m".repeat(500) + "\"}}"));
        assertThat(findInstall("messy").getUserName()).isEqualTo("a".repeat(59));
        assertThat(findInstall("messy").getManufacturer()).isEqualTo("m".repeat(120));

        String infoBefore = findInstall("messy").getInfo();
        ingest(event("app_open", "messy", "{\"install\":\"not an object\"}"));
        ingest(event("app_open", "messy", "[1,2]"));
        ingest(event("app_open", "messy", "null"));
        assertThat(findInstall("messy").getInfo()).isEqualTo(infoBefore);
    }

    @Test
    void installInfoIsReadOnlyFromAppOpenAndInstallInfo() throws Exception {
        ingest(event("vod_play_ok", "player", "{\"install\":{\"userName\":\"Fake\"}}"));
        assertThat(findInstall("player").getUserName()).isNull();
        assertThat(findInstall("player").getInfo()).isNull();

        ingest(event("install_info", "player", "{\"install\":{\"userName\":\"Real\"}}"));
        assertThat(findInstall("player").getUserName()).isEqualTo("Real");
    }

    @Test
    void severalEventsOfOneInstallInABatchCauseOneUpdate() throws Exception {
        Statistics statistics = enableStatistics();
        ingest(event("app_open", "single", "{}"));
        long statementsForOneEvent = statistics.getPrepareStatementCount();

        statistics.clear();
        ingest(
                event("app_open", "batched", "{\"install\":{\"userName\":\"Old\",\"model\":\"Box\"}}"),
                event("install_info", "batched", "{\"install\":{\"userName\":\"New\"}}"),
                event("vod_play_ok", "batched", "{}"));
        long statementsForThreeEvents = statistics.getPrepareStatementCount();

        assertThat(statementsForThreeEvents - statementsForOneEvent).isEqualTo(2);
        assertThat(findInstall("batched").getUserName()).isEqualTo("New");
        assertThat(findInstall("batched").getModel()).isEqualTo("Box");
        assertThat(findInstall("batched").getInfo()).isEqualTo("{\"userName\":\"New\"}");
    }

    @Test
    void authenticatedBatchSetsUserAndAnonymousBatchKeepsIt() throws Exception {
        String userToken = createUserAndLogin("viewer@example.com", UserRole.USER);
        Long userId = userRepository.findByEmailIgnoreCase("viewer@example.com").orElseThrow().getId();
        String batch = batch(event("app_open", "owned", "{}"));

        perform(post(EVENTS_ENDPOINT).contentType(MediaType.APPLICATION_JSON).content(batch), userToken)
                .andExpect(status().isAccepted());
        assertThat(findInstall("owned").getUserId()).isEqualTo(userId);

        ingest(event("app_open", "owned", "{}"));
        assertThat(findInstall("owned").getUserId()).isEqualTo(userId);
    }

    @Test
    void simultaneousFirstBatchesOfAnInstallKeepAllTelemetry() throws Exception {
        int threads = 4;
        int rounds = 10;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        List<Future<?>> results = new ArrayList<>();

        try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
            for (int thread = 0; thread < threads; thread++) {
                String clientIp = "10.0.0." + thread;

                results.add(executor.submit(() -> {
                    for (int round = 0; round < rounds; round++) {
                        barrier.await();
                        telemetryService.ingest(serviceBatch("race-" + round), null, clientIp);
                    }

                    return null;
                }));
            }

            for (Future<?> result : results) {
                result.get();
            }
        }

        assertThat(installRepository.count()).isEqualTo(rounds);
        assertThat(telemetryEventRepository.count()).isEqualTo((long) threads * rounds);
    }

    @Test
    void overviewCountsOnlyConfirmedInstallsByDefault() throws Exception {
        ingest(event("vod_play_ok", "known", "{}"));
        ingest(event("vod_play_ok", "made-up", "{}"));
        updateInstall("known", "{\"label\":null,\"confirmed\":true}").andExpect(status().isOk());

        performAsAdmin(get(ADMIN_OVERVIEW_ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeInstalls24h").value(1))
                .andExpect(jsonPath("$.activeInstallsPeriod").value(1))
                .andExpect(jsonPath("$.deviceBreakdown.phone").value(1))
                .andExpect(jsonPath("$.versionBreakdown[0].installs").value(1))
                .andExpect(jsonPath("$.vodHealth[0].total").value(1))
                .andExpect(jsonPath("$.dailyActivity[6].totalEvents").value(1))
                .andExpect(jsonPath("$.totalUsers").value(1))
                .andExpect(jsonPath("$.unconfirmedInstalls").value(1));

        performAsAdmin(get(ADMIN_OVERVIEW_ENDPOINT).param("confirmedOnly", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeInstallsPeriod").value(2))
                .andExpect(jsonPath("$.vodHealth[0].total").value(2))
                .andExpect(jsonPath("$.totalUsers").value(1))
                .andExpect(jsonPath("$.unconfirmedInstalls").value(1));
    }

    @Test
    void overviewIgnoresDebugBuilds() throws Exception {
        ingest(event("vod_play_ok", "release", "{}"));
        ingest(event("vod_play_ok", "debug", "{}", "1.120-debug"));
        updateInstall("debug", "{\"label\":null,\"confirmed\":true}").andExpect(status().isOk());

        performAsAdmin(get(ADMIN_OVERVIEW_ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeInstallsPeriod").value(0))
                .andExpect(jsonPath("$.vodHealth").isEmpty());

        performAsAdmin(get(ADMIN_OVERVIEW_ENDPOINT).param("confirmedOnly", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeInstalls24h").value(1))
                .andExpect(jsonPath("$.activeInstallsPeriod").value(1))
                .andExpect(jsonPath("$.deviceBreakdown.phone").value(1))
                .andExpect(jsonPath("$.versionBreakdown[*].appVersion", contains("1.120")))
                .andExpect(jsonPath("$.vodHealth[0].total").value(1))
                .andExpect(jsonPath("$.dailyActivity[6].totalEvents").value(1));
    }

    @Test
    void eventListHidesDebugBuildsUnlessAskedFor() throws Exception {
        ingest(event("vod_play_ok", "no-version", "{}", null));
        ingest(event("vod_play_ok", "release", "{}"));
        ingest(event("vod_play_ok", "debug", "{}", "1.120-debug"));

        performAsAdmin(get(ADMIN_EVENTS_ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[*].installId", contains("release", "no-version")));

        performAsAdmin(get(ADMIN_EVENTS_ENDPOINT).param("includeDebug", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].installId", contains("debug", "release", "no-version")));

        performAsAdmin(get(ADMIN_EVENTS_ENDPOINT).param("installId", "debug"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].installId", contains("debug")));

        performAsAdmin(get(ADMIN_EVENTS_ENDPOINT).param("appVersion", "1.120-debug"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].installId", contains("debug")));
    }

    @Test
    void installDetailShowsOtherInstallsOfTheSameDevice() throws Exception {
        Instant now = Instant.now();
        createUserAndLogin("viewer@example.com", UserRole.USER);
        Long userId = userRepository.findByEmailIgnoreCase("viewer@example.com").orElseThrow().getId();
        seedInstall("before", "android-1", userId, now.minus(2, ChronoUnit.DAYS));
        seedInstall("oldest", "android-1", null, now.minus(9, ChronoUnit.DAYS));
        seedInstall("after", "android-1", null, now);
        seedInstall("other", "android-2", null, now);
        updateInstall("before", "{\"label\":\"Sala\",\"confirmed\":true}").andExpect(status().isOk());

        performAsAdmin(get(ADMIN_INSTALLS_ENDPOINT + "/after"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sameDevice[*].installId", contains("before", "oldest")))
                .andExpect(jsonPath("$.sameDevice[0].displayName").value("Sala"))
                .andExpect(jsonPath("$.sameDevice[0].deviceType").value("tv"))
                .andExpect(jsonPath("$.sameDevice[0].confirmed").value(true))
                .andExpect(jsonPath("$.sameDevice[0].lastSeenAt").isString());

        performAsAdmin(get(ADMIN_INSTALLS_ENDPOINT + "/before"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installId").value("before"))
                .andExpect(jsonPath("$.displayName").value("Sala"))
                .andExpect(jsonPath("$.label").value("Sala"))
                .andExpect(jsonPath("$.confirmed").value(true))
                .andExpect(jsonPath("$.firstSeenAt").isString())
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.userEmail").value("viewer@example.com"))
                .andExpect(jsonPath("$.androidId").value("android-1"))
                .andExpect(jsonPath("$.deviceName").value("TV Box"))
                .andExpect(jsonPath("$.lastIp").value("203.0.113.7"))
                .andExpect(jsonPath("$.info.ramMb").value(2048))
                .andExpect(jsonPath("$.install").doesNotExist());

        assertThat(findInstall("before").isConfirmed()).isTrue();
        assertThat(findInstall("after").isConfirmed()).isFalse();

        ingest(event("app_open", "no-device", "{}"));
        performAsAdmin(get(ADMIN_INSTALLS_ENDPOINT + "/no-device"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value(nullValue()))
                .andExpect(jsonPath("$.info").value(nullValue()))
                .andExpect(jsonPath("$.sameDevice").isEmpty());
    }

    @Test
    void installListFiltersByStatusAndPutsUnconfirmedFirst() throws Exception {
        Instant now = Instant.now();
        seedInstall("confirmed-new", null, null, now);
        seedInstall("confirmed-old", null, null, now.minus(5, ChronoUnit.DAYS));
        seedInstall("waiting-new", null, null, now.minus(1, ChronoUnit.DAYS));
        seedInstall("waiting-old", null, null, now.minus(8, ChronoUnit.DAYS));
        updateInstall("confirmed-new", "{\"confirmed\":true}").andExpect(status().isOk());
        updateInstall("confirmed-old", "{\"confirmed\":true}").andExpect(status().isOk());

        performAsAdmin(get(ADMIN_INSTALLS_ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.items[*].installId", contains(
                        "waiting-new", "waiting-old", "confirmed-new", "confirmed-old")))
                .andExpect(jsonPath("$.items[0].displayName").value("TV Box"));

        performAsAdmin(get(ADMIN_INSTALLS_ENDPOINT).param("status", "unconfirmed"))
                .andExpect(jsonPath("$.items[*].installId", contains("waiting-new", "waiting-old")));

        performAsAdmin(get(ADMIN_INSTALLS_ENDPOINT)
                        .param("status", "confirmed")
                        .param("page", "1")
                        .param("size", "1"))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[*].installId", contains("confirmed-old")));

        performAsAdmin(get(ADMIN_INSTALLS_ENDPOINT).param("status", "blocked"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void updateInstallReplacesLabelAndConfirmationAndValidatesTheBody() throws Exception {
        seedInstall("editable", null, null, Instant.now());

        updateInstall("editable", "{\"label\":\" Joao - telemovel \",\"confirmed\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.label").value("Joao - telemovel"))
                .andExpect(jsonPath("$.displayName").value("Joao - telemovel"))
                .andExpect(jsonPath("$.confirmed").value(true))
                .andExpect(jsonPath("$.sameDevice").isArray());

        updateInstall("editable", "{\"label\":\"x\"}").andExpect(status().isBadRequest());
        updateInstall("editable", "{\"label\":\"" + "x".repeat(121) + "\",\"confirmed\":false}")
                .andExpect(status().isBadRequest());
        assertThat(findInstall("editable").getLabel()).isEqualTo("Joao - telemovel");
        assertThat(findInstall("editable").isConfirmed()).isTrue();

        updateInstall("editable", "{\"label\":\"  \",\"confirmed\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.label").value(nullValue()))
                .andExpect(jsonPath("$.displayName").value("TV Box"))
                .andExpect(jsonPath("$.confirmed").value(false));

        updateInstall("missing", "{\"label\":null,\"confirmed\":true}").andExpect(status().isNotFound());
        performAsAdmin(get(ADMIN_INSTALLS_ENDPOINT + "/missing")).andExpect(status().isNotFound());
    }

    @Test
    void installEndpointsRequireTheAdminRole() throws Exception {
        String userToken = createUserAndLogin("regular@example.com", UserRole.USER);
        seedInstall("private", null, null, Instant.now());

        List<MockHttpServletRequestBuilder> requests = List.of(
                get(ADMIN_INSTALLS_ENDPOINT),
                get(ADMIN_INSTALLS_ENDPOINT + "/private"),
                put(ADMIN_INSTALLS_ENDPOINT + "/private")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Hacked\",\"confirmed\":true}"));

        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
            perform(request, userToken).andExpect(status().isForbidden());
        }

        assertThat(findInstall("private").isConfirmed()).isFalse();
    }

    @Test
    void eventsAreFilteredByInstallAndCarryItsName() throws Exception {
        ingest(event("app_open", "named", "{\"install\":{\"userName\":\"Joao\"}}"));
        ingest(event("app_open", "nameless", "{}"));
        updateInstall("named", "{\"label\":null,\"confirmed\":true}").andExpect(status().isOk());

        performAsAdmin(get(ADMIN_EVENTS_ENDPOINT).param("installId", "named"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].installId").value("named"))
                .andExpect(jsonPath("$.items[0].installName").value("Joao"))
                .andExpect(jsonPath("$.items[0].installConfirmed").value(true));

        installRepository.deleteAll(List.of(findInstall("nameless")));
        performAsAdmin(get(ADMIN_EVENTS_ENDPOINT).param("installId", "nameless"))
                .andExpect(jsonPath("$.items[0].installName").value(nullValue()))
                .andExpect(jsonPath("$.items[0].installConfirmed").value(false));
    }

    @Test
    void usersCarryTheirInstallsMostRecentFirst() throws Exception {
        Instant now = Instant.now();
        createUserAndLogin("viewer@example.com", UserRole.USER);
        Long userId = userRepository.findByEmailIgnoreCase("viewer@example.com").orElseThrow().getId();
        seedInstall("old-phone", null, userId, now.minus(4, ChronoUnit.DAYS));
        seedInstall("new-phone", null, userId, now);

        performAsAdmin(get(ADMIN_USERS_ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].email").value("viewer@example.com"))
                .andExpect(jsonPath("$.items[0].installs[*].installId", contains("new-phone", "old-phone")))
                .andExpect(jsonPath("$.items[0].installs[0].displayName").value("TV Box"))
                .andExpect(jsonPath("$.items[0].installs[0].confirmed").value(false))
                .andExpect(jsonPath("$.items[1].installs").isArray())
                .andExpect(jsonPath("$.items[1].installs").isEmpty());
    }

    @Test
    void adminListsRunTheSameNumberOfQueriesWhateverTheNumberOfRows() throws Exception {
        Statistics statistics = enableStatistics();
        addUserWithInstallAndEvent(1);

        long eventsQueries = countQueries(statistics, ADMIN_EVENTS_ENDPOINT);
        long usersQueries = countQueries(statistics, ADMIN_USERS_ENDPOINT);
        long installsQueries = countQueries(statistics, ADMIN_INSTALLS_ENDPOINT);

        addUserWithInstallAndEvent(2);
        addUserWithInstallAndEvent(3);
        addUserWithInstallAndEvent(4);

        assertThat(countQueries(statistics, ADMIN_EVENTS_ENDPOINT)).isEqualTo(eventsQueries);
        assertThat(countQueries(statistics, ADMIN_USERS_ENDPOINT)).isEqualTo(usersQueries);
        assertThat(countQueries(statistics, ADMIN_INSTALLS_ENDPOINT)).isEqualTo(installsQueries);
    }

    @Test
    void cleanupDeletesOnlyOldUnconfirmedInstalls() throws Exception {
        Instant now = Instant.now();
        seedInstall("old-confirmed", null, null, now.minus(91, ChronoUnit.DAYS));
        seedInstall("old-unconfirmed", null, null, now.minus(91, ChronoUnit.DAYS));
        seedInstall("recent-unconfirmed", null, null, now.minus(89, ChronoUnit.DAYS));
        updateInstall("old-confirmed", "{\"confirmed\":true}").andExpect(status().isOk());

        CleanupResult result = retentionCleanupService.cleanupExpiredData();

        assertThat(result.deletedInstalls()).isEqualTo(1);
        assertThat(installRepository.findAll())
                .extracting(Install::getInstallId)
                .containsExactlyInAnyOrder("old-confirmed", "recent-unconfirmed");
    }

    private void addUserWithInstallAndEvent(int number) throws Exception {
        String token = createUserAndLogin("user" + number + "@example.com", UserRole.USER);
        String batch = batch(event("app_open", "install-" + number, "{}"));

        perform(post(EVENTS_ENDPOINT).contentType(MediaType.APPLICATION_JSON).content(batch), token)
                .andExpect(status().isAccepted());
    }

    private Statistics enableStatistics() {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        return statistics;
    }

    private long countQueries(Statistics statistics, String endpoint) throws Exception {
        statistics.clear();
        performAsAdmin(get(endpoint)).andExpect(status().isOk());

        return statistics.getPrepareStatementCount();
    }

    private void seedInstall(String installId, String androidId, Long userId, Instant seenAt) {
        InstallActivity activity = new InstallActivity(
                installId,
                null,
                androidId,
                "TV Box",
                null,
                null,
                "1.120",
                "tv",
                "203.0.113.7",
                userId,
                "{\"ramMb\":2048}",
                seenAt);

        transactionTemplate.executeWithoutResult(status -> installRepository.recordActivity(activity));
    }

    private Install findInstall(String installId) {
        return installRepository.findByInstallId(installId).orElseThrow();
    }

    private void ingest(String... events) throws Exception {
        mockMvc.perform(post(EVENTS_ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batch(events)))
                .andExpect(status().isAccepted());
    }

    private String batch(String... events) {
        return "{\"events\":[" + String.join(",", events) + "]}";
    }

    private String event(String eventType, String installId, String meta) throws Exception {
        return event(eventType, installId, meta, "1.120");
    }

    private String event(
            String eventType,
            String installId,
            String meta,
            String appVersion) throws Exception {
        Map<String, Object> event = new HashMap<>();
        event.put("eventType", eventType);
        event.put("outcome", eventType.startsWith("vod") ? "ok" : "info");
        event.put("target", "app");
        event.put("appVersion", appVersion);
        event.put("deviceType", "phone");
        event.put("installId", installId);
        event.put("meta", objectMapper.readTree(meta));

        return objectMapper.writeValueAsString(event);
    }

    private TelemetryBatchRequest serviceBatch(String installId) {
        return new TelemetryBatchRequest(List.of(new TelemetryEventInput(
                "app_open",
                "info",
                "app",
                "1.120",
                "phone",
                installId,
                null,
                null)));
    }

    private ResultActions updateInstall(String installId, String body) throws Exception {
        return performAsAdmin(put(ADMIN_INSTALLS_ENDPOINT + "/" + installId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions performAsAdmin(MockHttpServletRequestBuilder request) throws Exception {
        return perform(request, adminToken);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private String createUserAndLogin(String email, UserRole role) throws Exception {
        userRepository.save(new User(email, null, passwordEncoder.encode(PASSWORD), null, role, Instant.now()));

        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest(email, PASSWORD, "web", "Chrome"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode body = objectMapper.readTree(response);

        return body.get("accessToken").asText();
    }
}
