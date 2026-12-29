package pt.adrianojlt.modb.auth;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import pt.adrianojlt.modb.auth.dto.DeviceApproveRequest;
import pt.adrianojlt.modb.auth.dto.DeviceCodeRequest;
import pt.adrianojlt.modb.auth.dto.DevicePollRequest;
import pt.adrianojlt.modb.auth.dto.ExchangeCodeRequest;
import pt.adrianojlt.modb.auth.dto.LoginRequest;
import pt.adrianojlt.modb.auth.dto.RefreshRequest;
import pt.adrianojlt.modb.auth.dto.RegisterRequest;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.entity.UserRole;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountApprovalIntegrationTest {

    private static final long UNKNOWN_USER_ID = 999_999L;
    private static final String PASSWORD = "secretPass123";
    private static final String ADMIN_EMAIL = "admin@example.com";
    private static final String MEMBER_EMAIL = "member@example.com";
    private static final String PENDING_EMAIL = "pending@example.com";
    private static final String SYNC_ENDPOINT = "/api/sync";
    private static final String FAVORITES_ENDPOINT = "/api/favorites";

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
    void pendingAccountSyncsLikeAnApprovedOne() throws Exception {
        String token = accessToken(register());

        perform(token, withBody(put(SYNC_ENDPOINT + "/favorites"), "{\"payload\":[1]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedAt").isNumber());

        perform(token, withBody(put(SYNC_ENDPOINT), "{\"sections\":{\"settings\":{\"theme\":\"dark\"}}}"))
                .andExpect(status().isOk());

        perform(token, get(SYNC_ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections.favorites.payload[0]").value(1))
                .andExpect(jsonPath("$.sections.settings.payload.theme").value("dark"));

        assertThat(storedRole(PENDING_EMAIL)).isEqualTo(UserRole.PENDING);
    }

    @Test
    void pendingAccountRefreshesAndHandsTheSessionOverToTheApp() throws Exception {
        JsonNode session = register();

        JsonNode refreshed = json(postJson(
                "/api/auth/refresh",
                new RefreshRequest(session.get("refreshToken").asText())));
        assertThat(refreshed.get("user").get("role").asText()).isEqualTo("PENDING");

        JsonNode issued = json(perform(accessToken(refreshed), post("/api/auth/exchange/issue")));
        JsonNode exchanged = json(postJson(
                "/api/auth/exchange",
                new ExchangeCodeRequest(issued.get("code").asText(), "mobile", "Pixel 9")));

        assertThat(exchanged.get("user").get("role").asText()).isEqualTo("PENDING");
        perform(accessToken(exchanged), get(SYNC_ENDPOINT)).andExpect(status().isOk());
    }

    @Test
    void pendingAccountAuthorizesATv() throws Exception {
        String token = accessToken(register());
        JsonNode started = json(postJson("/api/auth/device", new DeviceCodeRequest("tv", "Living Room")));

        perform(token, withBody(
                post("/api/auth/device/approve"),
                objectMapper.writeValueAsString(new DeviceApproveRequest(started.get("userCode").asText()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("approved"));

        JsonNode polled = json(postJson(
                "/api/auth/device/poll",
                new DevicePollRequest(started.get("deviceCode").asText())));

        assertThat(polled.get("status").asText()).isEqualTo("approved");
        perform(accessToken(polled), get(SYNC_ENDPOINT)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            FAVORITES_ENDPOINT,
            "/api/lists",
            "/api/watched",
            "/api/titles/search?q=matrix",
            "/api/people/287",
            "/api/playback/sources",
            "/api/admin/users",
            "/api/an-endpoint-added-later"
    })
    void closedEndpointsRefuseAPendingAccountAndARequestWithoutToken(String endpoint) throws Exception {
        String token = accessToken(register());
        String path = endpoint.split("\\?")[0];

        perform(token, get(endpoint))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Access denied"))
                .andExpect(jsonPath("$.path").value(path));

        mockMvc.perform(get(endpoint))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value(path));
    }

    @ParameterizedTest
    @ValueSource(strings = {SYNC_ENDPOINT, "/api/auth/me"})
    void endpointsOpenToAnyAccountStillNeedAToken(String endpoint) throws Exception {
        mockMvc.perform(get(endpoint))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void approvalOpensTheWebAreaToTheTokenTheAccountAlreadyHad(CapturedOutput output) throws Exception {
        String pendingToken = accessToken(register());
        String adminToken = saveAndLogin(ADMIN_EMAIL, UserRole.ADMIN);
        Long pendingId = idOf(PENDING_EMAIL);

        perform(pendingToken, get(FAVORITES_ENDPOINT)).andExpect(status().isForbidden());

        approve(adminToken, pendingId)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(storedRole(PENDING_EMAIL)).isEqualTo(UserRole.USER);
        perform(pendingToken, get(FAVORITES_ENDPOINT)).andExpect(status().isOk());

        approve(adminToken, pendingId).andExpect(status().isNoContent());

        assertThat(storedRole(PENDING_EMAIL)).isEqualTo(UserRole.USER);
        assertThat(output.toString().lines().filter(line -> line.contains("admin_user_approved")))
                .singleElement()
                .satisfies(line -> assertThat(line)
                        .contains("user_id=" + pendingId)
                        .doesNotContain(PENDING_EMAIL));
    }

    @Test
    void approvalDoesNotChangeAUserOrAnAdmin() throws Exception {
        String adminToken = saveAndLogin(ADMIN_EMAIL, UserRole.ADMIN);
        saveAndLogin(MEMBER_EMAIL, UserRole.USER);

        approve(adminToken, idOf(MEMBER_EMAIL)).andExpect(status().isNoContent());
        approve(adminToken, idOf(ADMIN_EMAIL)).andExpect(status().isNoContent());

        assertThat(storedRole(MEMBER_EMAIL)).isEqualTo(UserRole.USER);
        assertThat(storedRole(ADMIN_EMAIL)).isEqualTo(UserRole.ADMIN);
    }

    @Test
    void approvalOfAnUnknownUserIsNotFound() throws Exception {
        String adminToken = saveAndLogin(ADMIN_EMAIL, UserRole.ADMIN);

        approve(adminToken, UNKNOWN_USER_ID)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"PENDING", "USER"})
    void onlyAnAdminApproves(UserRole role) throws Exception {
        register();
        String token = saveAndLogin(MEMBER_EMAIL, role);

        for (Long userId : List.of(idOf(PENDING_EMAIL), idOf(MEMBER_EMAIL))) {
            approve(token, userId).andExpect(status().isForbidden());
            mockMvc.perform(post(approvePath(userId))).andExpect(status().isUnauthorized());
        }

        assertThat(storedRole(PENDING_EMAIL)).isEqualTo(UserRole.PENDING);
        assertThat(storedRole(MEMBER_EMAIL)).isEqualTo(role);
    }

    @Test
    void userCreatedBeforeApprovalsExistedKeepsTheWebArea() throws Exception {
        String token = saveAndLogin(MEMBER_EMAIL, UserRole.USER);

        for (String endpoint : List.of(
                FAVORITES_ENDPOINT,
                "/api/lists",
                "/api/watched",
                "/api/playback/sources",
                SYNC_ENDPOINT)) {
            perform(token, get(endpoint)).andExpect(status().isOk());
        }

        assertThat(storedRole(MEMBER_EMAIL)).isEqualTo(UserRole.USER);
    }

    private JsonNode register() throws Exception {
        RegisterRequest request = new RegisterRequest(PENDING_EMAIL, PASSWORD, "Pending User", "web", "Chrome");
        ResultActions result = postJson("/api/auth/register", request).andExpect(status().isCreated());

        return read(result);
    }

    private String saveAndLogin(String email, UserRole role) throws Exception {
        userRepository.save(new User(
                email,
                null,
                passwordEncoder.encode(PASSWORD),
                "Test User",
                role,
                Instant.now()));

        return accessToken(json(postJson("/api/auth/login", new LoginRequest(email, PASSWORD, "web", "Chrome"))));
    }

    private ResultActions approve(String token, Long userId) throws Exception {
        return perform(token, post(approvePath(userId)));
    }

    private static String approvePath(Long userId) {
        return "/api/admin/users/" + userId + "/approve";
    }

    private Long idOf(String email) {
        return userRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
    }

    private UserRole storedRole(String email) {
        return userRepository.findByEmailIgnoreCase(email).orElseThrow().getRole();
    }

    private ResultActions perform(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions postJson(String path, Object body) throws Exception {
        return mockMvc.perform(withBody(post(path), objectMapper.writeValueAsString(body)));
    }

    private static MockHttpServletRequestBuilder withBody(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private JsonNode json(ResultActions result) throws Exception {
        return read(result.andExpect(status().isOk()));
    }

    private JsonNode read(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static String accessToken(JsonNode session) {
        return session.get("accessToken").asText();
    }
}
