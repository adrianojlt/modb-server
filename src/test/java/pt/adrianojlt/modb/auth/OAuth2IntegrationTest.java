package pt.adrianojlt.modb.auth;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.Cookie;
import pt.adrianojlt.modb.auth.dto.ExchangeCodeRequest;
import pt.adrianojlt.modb.auth.dto.LoginRequest;
import pt.adrianojlt.modb.auth.dto.RefreshRequest;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.entity.UserRole;
import pt.adrianojlt.modb.auth.repository.AuthExchangeCodeRepository;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.DeviceCodeRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.auth.security.oauth2.GoogleOAuth2UserService;
import pt.adrianojlt.modb.auth.security.oauth2.MobileRedirectCookieSupport;
import pt.adrianojlt.modb.auth.security.oauth2.OAuth2AuthenticationFailureHandler;
import pt.adrianojlt.modb.auth.security.oauth2.OAuth2AuthenticationSuccessHandler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.security.oauth2.google.client-id=test-google-client-id",
        "app.security.oauth2.google.client-secret=test-google-client-secret"
})
class OAuth2IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private DeviceCodeRepository deviceCodeRepository;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @Autowired
    private GoogleOAuth2UserService googleOAuth2UserService;

    @Autowired
    private AuthExchangeCodeRepository exchangeCodeRepository;

    @Autowired
    private OAuth2AuthenticationSuccessHandler oauth2SuccessHandler;

    @Autowired
    private OAuth2AuthenticationFailureHandler oauth2FailureHandler;

    @BeforeEach
    void cleanDatabase() {
        exchangeCodeRepository.deleteAll();
        deviceCodeRepository.deleteAll();
        authSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void providersReturnsGoogleEnabledWhenCredentialsConfigured() throws Exception {
        mockMvc.perform(get("/api/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.googleEnabled").value(true))
                .andExpect(jsonPath("$.passwordEnabled").value(true));
    }

    @Test
    void authorizationEndpointRedirectsToGoogleAndStoresAllowlistedMobileRedirectCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/oauth2/authorization/google")
                        .param("mobile_redirect", "modb://auth"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        String location = result.getResponse().getRedirectedUrl();
        assertThat(location)
                .startsWith("https://accounts.google.com/o/oauth2/v2/auth")
                .contains("/api/login/oauth2/code/google");

        List<String> setCookies = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(setCookies)
                .anyMatch(header -> header.contains("modb_mobile_redirect=modb://auth")
                        && header.contains("HttpOnly"));
    }

    @Test
    void authorizationEndpointIgnoresNonAllowlistedMobileRedirect() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/oauth2/authorization/google")
                        .param("mobile_redirect", "https://evil.example/steal"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        List<String> setCookies = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(setCookies).noneMatch(header -> header.contains("evil.example"));
    }

    @Test
    void googleUserServiceLinksExistingPasswordAccountAndPromotesAdmin() {
        User localUser = new User(
                "admin@example.com",
                null,
                passwordEncoder.encode("secretPass123"),
                null,
                UserRole.USER,
                Instant.now());
        userRepository.save(localUser);

        User linked = googleOAuth2UserService.findOrLinkOrCreateUser(
                "google-sub-123",
                "ADMIN@EXAMPLE.COM",
                "Google Admin");

        assertThat(linked.getId()).isEqualTo(localUser.getId());
        assertThat(linked.getGoogleSub()).isEqualTo("google-sub-123");
        assertThat(linked.getDisplayName()).isEqualTo("Google Admin");
        assertThat(linked.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(userRepository.count()).isEqualTo(1);

        User returning = googleOAuth2UserService.findOrLinkOrCreateUser(
                "google-sub-123",
                "admin@example.com",
                "Ignored Name");

        assertThat(returning.getId()).isEqualTo(localUser.getId());
        assertThat(returning.getDisplayName()).isEqualTo("Google Admin");
    }

    @Test
    void googleLinkThatPromotesToAdminRevokesPasswordAndSessions() throws Exception {
        savePasswordUser("admin@example.com", UserRole.USER);
        String refreshToken = loginAndGetRefreshToken("admin@example.com");

        User linked = googleOAuth2UserService.findOrLinkOrCreateUser(
                "google-sub-123",
                "admin@example.com",
                "Google Admin");

        assertThat(linked.getRole()).isEqualTo(UserRole.ADMIN);
        assertLoginAndRefreshStatus("admin@example.com", refreshToken, 401);

        User stored = userRepository.findByEmailIgnoreCase("admin@example.com").orElseThrow();
        assertThat(stored.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(stored.getPasswordHash()).isNull();
    }

    @Test
    void googleLinkKeepsPasswordAndSessionsOfNonAdminEmail() throws Exception {
        savePasswordUser("user@example.com", UserRole.USER);
        String refreshToken = loginAndGetRefreshToken("user@example.com");

        User linked = googleOAuth2UserService.findOrLinkOrCreateUser(
                "google-sub-456",
                "user@example.com",
                "Google User");

        assertThat(linked.getRole()).isEqualTo(UserRole.USER);
        assertLoginAndRefreshStatus("user@example.com", refreshToken, 200);
    }

    @Test
    void googleLinkKeepsPasswordAndSessionsOfExistingAdmin() throws Exception {
        savePasswordUser("admin@example.com", UserRole.ADMIN);
        String refreshToken = loginAndGetRefreshToken("admin@example.com");

        User linked = googleOAuth2UserService.findOrLinkOrCreateUser(
                "google-sub-123",
                "admin@example.com",
                "Google Admin");

        assertThat(linked.getRole()).isEqualTo(UserRole.ADMIN);
        assertLoginAndRefreshStatus("admin@example.com", refreshToken, 200);
    }

    @Test
    void oauth2SuccessHandlerIssuesExchangeCodeAndPreservesMobileRedirect() throws Exception {
        OidcIdToken idToken = new OidcIdToken(
                "token-value",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of(
                        "sub", "google-sub-777",
                        "email", "oauthuser@example.com",
                        "name", "OAuth User"));
        DefaultOidcUser oidcUser = new DefaultOidcUser(List.of(), idToken);
        TestingAuthenticationToken authentication = new TestingAuthenticationToken(oidcUser, null);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(MobileRedirectCookieSupport.COOKIE_NAME, "modb-debug://auth"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        oauth2SuccessHandler.onAuthenticationSuccess(request, response, authentication);

        String redirectedUrl = response.getRedirectedUrl();
        assertThat(redirectedUrl).startsWith("http://localhost:5173/portal/auth/callback?");
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");

        var uri = UriComponentsBuilder.fromUriString(redirectedUrl).build();
        String code = uri.getQueryParams().getFirst("code");
        String mobileRedirect = uri.getQueryParams().getFirst("mobile_redirect");

        assertThat(code).isNotBlank();
        assertThat(mobileRedirect).isEqualTo("modb-debug://auth");

        mockMvc.perform(post("/api/auth/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ExchangeCodeRequest(code, "mobile", "Android Phone"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("oauthuser@example.com"))
                .andExpect(jsonPath("$.user.displayName").value("OAuth User"));
    }

    @Test
    void oauth2FailureHandlerClearsCookieAndRedirectsWithError() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(MobileRedirectCookieSupport.COOKIE_NAME, "modb://auth"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        oauth2FailureHandler.onAuthenticationFailure(request, response, new BadCredentialsException("denied"));

        assertThat(response.getRedirectedUrl())
                .isEqualTo("http://localhost:5173/portal/auth/callback?error=oauth2_authentication_failed");
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
    }

    private void savePasswordUser(String email, UserRole role) {
        userRepository.save(new User(
                email,
                null,
                passwordEncoder.encode("secretPass123"),
                null,
                role,
                Instant.now()));
    }

    private String loginAndGetRefreshToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest(email, "secretPass123", "web", "Chrome"))))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("refreshToken")
                .asText();
    }

    private void assertLoginAndRefreshStatus(String email, String refreshToken, int expectedStatus) throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest(email, "secretPass123", "web", "Chrome"))))
                .andExpect(status().is(expectedStatus));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(refreshToken))))
                .andExpect(status().is(expectedStatus));
    }
}
