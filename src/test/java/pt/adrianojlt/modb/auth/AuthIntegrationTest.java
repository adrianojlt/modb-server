package pt.adrianojlt.modb.auth;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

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

import io.jsonwebtoken.Claims;
import pt.adrianojlt.modb.auth.dto.ExchangeCodeRequest;
import pt.adrianojlt.modb.auth.dto.LoginRequest;
import pt.adrianojlt.modb.auth.dto.LogoutRequest;
import pt.adrianojlt.modb.auth.dto.RefreshRequest;
import pt.adrianojlt.modb.auth.dto.RegisterRequest;
import pt.adrianojlt.modb.auth.entity.AuthExchangeCode;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.entity.UserRole;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.auth.security.JwtService;
import pt.adrianojlt.modb.auth.security.OpaqueTokenService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private OpaqueTokenService opaqueTokenService;

    @Autowired
    private DeviceCodeRepository deviceCodeRepository;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @Autowired
    private AuthExchangeCodeRepository exchangeCodeRepository;

    @BeforeEach
    void cleanDatabase() {
        exchangeCodeRepository.deleteAll();
        deviceCodeRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void providersReturnsGoogleDisabledWhenCredentialsBlank() throws Exception {
        mockMvc.perform(get("/api/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.googleEnabled").value(false))
                .andExpect(jsonPath("$.passwordEnabled").value(true));
    }

    @Test
    void registerCreatesUserAndMeReturnsProfile() throws Exception {
        RegisterRequest request = new RegisterRequest(
                "user@example.com",
                "secretPass123",
                "Jane Doe",
                "web",
                "Chrome");

        MvcResult registerResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("user@example.com"))
                .andExpect(jsonPath("$.user.displayName").value("Jane Doe"))
                .andExpect(jsonPath("$.user.role").value("PENDING"))
                .andReturn();

        JsonNode body = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        String accessToken = body.get("accessToken").asText();

        Claims claims = jwtService.parseClaims(accessToken);
        assertThat(claims.getSubject()).isEqualTo(body.get("user").get("id").asText());
        assertThat(claims.get(JwtService.CLAIM_EMAIL, String.class)).isEqualTo("user@example.com");
        assertThat(claims.get(JwtService.CLAIM_ROLE, String.class)).isEqualTo("PENDING");

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("user@example.com"))
                .andExpect(jsonPath("$.displayName").value("Jane Doe"))
                .andExpect(jsonPath("$.role").value("PENDING"));
    }

    @Test
    void registerRefusesAdminEmailCaseInsensitivelyLikeADuplicate() throws Exception {
        for (String email : List.of("admin@example.com", "ADMIN@example.com")) {
            RegisterRequest request = new RegisterRequest(
                    email,
                    "adminPass123",
                    "Site Admin",
                    "web",
                    "Firefox");

            mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.message").value("Email already registered"))
                    .andExpect(jsonPath("$.path").value("/api/auth/register"));
        }

        assertThat(userRepository.count()).isZero();
    }

    @Test
    void registerRejectsDuplicateEmailWithConflict() throws Exception {
        RegisterRequest request = new RegisterRequest(
                "dup@example.com",
                "secretPass123",
                "First",
                "web",
                null);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Email already registered"))
                .andExpect(jsonPath("$.path").value("/api/auth/register"));
    }

    @Test
    void registerRejectsInvalidPayloadWithBadRequest() throws Exception {
        RegisterRequest request = new RegisterRequest("not-an-email", "short", null, null, null);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/auth/register"));
    }

    @Test
    void loginUpdatesLastSeenKeepsUserRoleAndRejectsInvalidCredentials() throws Exception {
        Instant older = Instant.now().minus(2, ChronoUnit.DAYS);
        User adminCandidate = new User(
                "admin@example.com",
                null,
                passwordEncoder.encode("secretPass123"),
                "Admin User",
                UserRole.USER,
                older);
        userRepository.save(adminCandidate);

        LoginRequest wrongPassword = new LoginRequest("admin@example.com", "wrongPass123", "mobile", "Pixel");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongPassword)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        LoginRequest unknownEmail = new LoginRequest("nobody@example.com", "secretPass123", "mobile", "Pixel");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unknownEmail)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        LoginRequest validLogin = new LoginRequest("ADMIN@example.com", "secretPass123", "mobile", "Pixel");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("USER"));

        User updated = userRepository.findByEmailIgnoreCase("admin@example.com").orElseThrow();
        assertThat(updated.getRole()).isEqualTo(UserRole.USER);
        assertThat(updated.getLastSeenAt()).isAfter(older);
    }

    @Test
    void loginAndRefreshDoNotGiveAdminAccessToUserWithAdminEmail() throws Exception {
        saveAdminEmailUser(UserRole.USER);

        JsonNode loggedIn = loginAdminEmailUser();
        assertThat(loggedIn.get("user").get("role").asText()).isEqualTo("USER");
        assertAdminOverviewStatus(loggedIn.get("accessToken").asText(), 403);

        RefreshRequest refreshRequest = new RefreshRequest(loggedIn.get("refreshToken").asText());
        MvcResult refreshResult = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(refreshRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("USER"))
                .andReturn();

        JsonNode refreshed = objectMapper.readTree(refreshResult.getResponse().getContentAsString());
        assertAdminOverviewStatus(refreshed.get("accessToken").asText(), 403);

        User stored = userRepository.findByEmailIgnoreCase("admin@example.com").orElseThrow();
        assertThat(stored.getRole()).isEqualTo(UserRole.USER);
    }

    @Test
    void loginKeepsStoredAdminRole() throws Exception {
        saveAdminEmailUser(UserRole.ADMIN);

        JsonNode loggedIn = loginAdminEmailUser();

        assertThat(loggedIn.get("user").get("role").asText()).isEqualTo("ADMIN");
        assertAdminOverviewStatus(loggedIn.get("accessToken").asText(), 200);
    }

    @Test
    void meRejectsMissingOrInvalidToken() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/auth/me"));

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void refreshRotatesTokenAndInvalidatesPreviousRefreshToken() throws Exception {
        JsonNode registered = registerUser("rotate@example.com", "secretPass123");
        String firstRefreshToken = registered.get("refreshToken").asText();

        MvcResult refreshedResult = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(firstRefreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("rotate@example.com"))
                .andReturn();

        JsonNode refreshed = objectMapper.readTree(refreshedResult.getResponse().getContentAsString());
        String secondRefreshToken = refreshed.get("refreshToken").asText();

        assertThat(secondRefreshToken).isNotEqualTo(firstRefreshToken);

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(firstRefreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(secondRefreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
    }

    @Test
    void logoutRevokesRefreshToken() throws Exception {
        JsonNode registered = registerUser("logout@example.com", "secretPass123");
        String refreshToken = registered.get("refreshToken").asText();

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LogoutRequest(refreshToken))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(refreshToken))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void exchangeCodeCanBeIssuedExchangedOnceAndRejectsExpiredOrReusedCodes() throws Exception {
        mockMvc.perform(post("/api/auth/exchange/issue"))
                .andExpect(status().isUnauthorized());

        JsonNode registered = registerUser("handoff@example.com", "secretPass123");
        String accessToken = registered.get("accessToken").asText();

        MvcResult issueResult = mockMvc.perform(post("/api/auth/exchange/issue")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").isNotEmpty())
                .andExpect(jsonPath("$.expiresIn").value(120))
                .andReturn();

        String code = objectMapper.readTree(issueResult.getResponse().getContentAsString())
                .get("code")
                .asText();

        ExchangeCodeRequest exchangeRequest = new ExchangeCodeRequest(code, "mobile", "Pixel 9");
        mockMvc.perform(post("/api/auth/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(exchangeRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("handoff@example.com"));

        mockMvc.perform(post("/api/auth/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(exchangeRequest)))
                .andExpect(status().isUnauthorized());

        User user = userRepository.findByEmailIgnoreCase("handoff@example.com").orElseThrow();
        String expiredRawCode = opaqueTokenService.generateOpaqueToken();
        Instant past = Instant.now().minus(5, ChronoUnit.MINUTES);
        exchangeCodeRepository.save(new AuthExchangeCode(
                opaqueTokenService.sha256Hex(expiredRawCode),
                user,
                past.minus(2, ChronoUnit.MINUTES),
                past));

        mockMvc.perform(post("/api/auth/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ExchangeCodeRequest(expiredRawCode, "mobile", "Pixel 9"))))
                .andExpect(status().isUnauthorized());
    }

    private void saveAdminEmailUser(UserRole role) {
        userRepository.save(new User(
                "admin@example.com",
                null,
                passwordEncoder.encode("secretPass123"),
                "Admin User",
                role,
                Instant.now()));
    }

    private JsonNode loginAdminEmailUser() throws Exception {
        LoginRequest request = new LoginRequest("admin@example.com", "secretPass123", "web", "Chrome");
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private void assertAdminOverviewStatus(String accessToken, int expectedStatus) throws Exception {
        mockMvc.perform(get("/api/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().is(expectedStatus));
    }

    private JsonNode registerUser(String email, String password) throws Exception {
        RegisterRequest request = new RegisterRequest(email, password, "Test User", "web", "Test Browser");
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
