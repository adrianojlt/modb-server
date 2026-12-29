package pt.adrianojlt.modb.auth;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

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
import pt.adrianojlt.modb.sync.entity.SyncSection;
import pt.adrianojlt.modb.sync.entity.UserSync;
import pt.adrianojlt.modb.sync.entity.UserSyncId;
import pt.adrianojlt.modb.sync.repository.UserSyncRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.security.oauth2.google.client-id=test-google-client-id",
        "app.security.oauth2.google.client-secret=test-google-client-secret"
})
class OAuth2IntegrationTest {

    private static final String CALLBACK_URL = "http://localhost:5173/portal/auth/callback";
    private static final String FAILURE_URL = CALLBACK_URL + "?error=oauth2_authentication_failed";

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
    private GoogleOAuth2UserService googleOAuth2UserService;

    @Autowired
    private AuthExchangeCodeRepository exchangeCodeRepository;

    @Autowired
    private OAuth2AuthenticationSuccessHandler oauth2SuccessHandler;

    @Autowired
    private OAuth2AuthenticationFailureHandler oauth2FailureHandler;

    @MockitoBean
    private JwtDecoderFactory<ClientRegistration> jwtDecoderFactory;

    @MockitoBean
    private OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> tokenResponseClient;

    @BeforeEach
    void cleanDatabase() {
        userSyncRepository.deleteAll();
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
    void googleLinkRevokesPasswordAndSessionsOfNonAdminEmail() throws Exception {
        savePasswordUser("user@example.com", UserRole.USER);
        String refreshToken = loginAndGetRefreshToken("user@example.com");

        User linked = googleOAuth2UserService.findOrLinkOrCreateUser(
                "google-sub-456",
                "user@example.com",
                "Google User");

        assertThat(linked.getRole()).isEqualTo(UserRole.USER);
        assertLoginAndRefreshStatus("user@example.com", refreshToken, 401);
    }

    @Test
    void googleLinkRevokesPasswordAndSessionsOfExistingAdmin() throws Exception {
        savePasswordUser("admin@example.com", UserRole.ADMIN);
        String refreshToken = loginAndGetRefreshToken("admin@example.com");

        User linked = googleOAuth2UserService.findOrLinkOrCreateUser(
                "google-sub-123",
                "admin@example.com",
                "Google Admin");

        assertThat(linked.getRole()).isEqualTo(UserRole.ADMIN);
        assertLoginAndRefreshStatus("admin@example.com", refreshToken, 401);
    }

    @Test
    void returningGoogleLoginKeepsPasswordAndSessions() throws Exception {
        saveUser("user@example.com", "google-sub-456", UserRole.USER);
        String refreshToken = loginAndGetRefreshToken("user@example.com");

        GoogleLogin login = loginWithGoogle("google-sub-456", "user@example.com", true, null);

        assertThat(login.redirectParams().getFirst("code")).isNotBlank();
        assertLoginAndRefreshStatus("user@example.com", refreshToken, 200);
    }

    @Test
    void verifiedGoogleLoginLinksAccountAndKeepsSyncedData() throws Exception {
        User user = savePasswordUser("user@example.com", UserRole.USER);
        UserSyncId syncId = new UserSyncId(user.getId(), SyncSection.FAVORITES.key());
        userSyncRepository.save(new UserSync(syncId, "[]", Instant.now()));
        String refreshToken = loginAndGetRefreshToken("user@example.com");

        GoogleLogin login = loginWithGoogle("google-sub-456", "user@example.com", true, null);

        assertThat(login.redirectUrl()).startsWith(CALLBACK_URL + "?code=");
        assertThat(login.redirectParams()).containsOnlyKeys("code");
        assertThat(login.securityContext()).isNotNull();

        User linked = userRepository.findByGoogleSub("google-sub-456").orElseThrow();
        assertThat(linked.getId()).isEqualTo(user.getId());
        assertThat(linked.getRole()).isEqualTo(UserRole.USER);
        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(userSyncRepository.findById(syncId)).isPresent();
        assertLoginAndRefreshStatus("user@example.com", refreshToken, 401);
    }

    @Test
    void verifiedGoogleLoginCreatesUserAndPreservesMobileRedirect() throws Exception {
        GoogleLogin login = loginWithGoogle("google-sub-789", "new@example.com", true, "modb://auth");

        assertThat(login.redirectUrl()).startsWith(CALLBACK_URL + "?code=");
        assertThat(login.redirectParams().getFirst("mobile_redirect")).isEqualTo("modb://auth");
        assertThat(userRepository.findByGoogleSub("google-sub-789").orElseThrow().getRole())
                .isEqualTo(UserRole.PENDING);

        mockMvc.perform(post("/api/auth/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ExchangeCodeRequest(
                                login.redirectParams().getFirst("code"),
                                "mobile",
                                "Android Phone"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("new@example.com"))
                .andExpect(jsonPath("$.user.role").value("PENDING"));
    }

    @Test
    void firstGoogleLoginWithAdminEmailCreatesAdmin() throws Exception {
        loginWithGoogle("google-sub-123", "admin@example.com", true, null);

        assertThat(userRepository.findByGoogleSub("google-sub-123").orElseThrow().getRole())
                .isEqualTo(UserRole.ADMIN);
    }

    @Test
    void googleLoginDoesNotApproveAPendingAccount() throws Exception {
        User pending = savePasswordUser("user@example.com", UserRole.PENDING);

        loginWithGoogle("google-sub-456", "user@example.com", true, null);
        User linked = userRepository.findByGoogleSub("google-sub-456").orElseThrow();
        assertThat(linked.getId()).isEqualTo(pending.getId());
        assertThat(linked.getRole()).isEqualTo(UserRole.PENDING);

        loginWithGoogle("google-sub-456", "user@example.com", true, null);
        assertThat(userRepository.findByGoogleSub("google-sub-456").orElseThrow().getRole())
                .isEqualTo(UserRole.PENDING);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(booleans = false)
    void unverifiedGoogleLoginIsRefusedAndChangesNothing(Boolean emailVerified, CapturedOutput output)
            throws Exception {
        savePasswordUser("user@example.com", UserRole.USER);
        savePasswordUser("admin@example.com", UserRole.USER);
        saveUser("linked@example.com", "google-sub-linked", UserRole.USER);
        String userRefreshToken = loginAndGetRefreshToken("user@example.com");
        String adminRefreshToken = loginAndGetRefreshToken("admin@example.com");

        assertGoogleLoginRefused("google-sub-456", "user@example.com", emailVerified);
        assertGoogleLoginRefused("google-sub-123", "admin@example.com", emailVerified);
        assertGoogleLoginRefused("google-sub-linked", "linked@example.com", emailVerified);
        assertGoogleLoginRefused("google-sub-789", "new@example.com", emailVerified);

        assertThat(userRepository.count()).isEqualTo(3);
        assertThat(exchangeCodeRepository.count()).isZero();
        assertThat(userRepository.findByGoogleSub("google-sub-456")).isEmpty();
        assertThat(userRepository.findByGoogleSub("google-sub-123")).isEmpty();
        assertThat(userRepository.findByEmailIgnoreCase("admin@example.com").orElseThrow().getRole())
                .isEqualTo(UserRole.USER);
        assertThat(output.toString().lines().filter(line -> line.contains("oauth2_login_failed")))
                .hasSize(4)
                .allMatch(line -> line.contains("Google email is not verified"))
                .noneMatch(line -> line.contains("@example.com"));

        assertLoginAndRefreshStatus("user@example.com", userRefreshToken, 200);
        assertLoginAndRefreshStatus("admin@example.com", adminRefreshToken, 200);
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

    private void assertGoogleLoginRefused(String subject, String email, Boolean emailVerified) throws Exception {
        GoogleLogin login = loginWithGoogle(subject, email, emailVerified, "modb://auth");

        assertThat(login.redirectUrl()).isEqualTo(FAILURE_URL);
        assertThat(login.setCookie()).contains(MobileRedirectCookieSupport.COOKIE_NAME).contains("Max-Age=0");
        assertThat(login.securityContext()).isNull();
    }

    /** Runs the real login filters, with only the calls to Google replaced. */
    private GoogleLogin loginWithGoogle(String subject, String email, Boolean emailVerified, String mobileRedirect)
            throws Exception {
        MockHttpSession session = new MockHttpSession();
        MockHttpServletRequestBuilder start = get("/api/oauth2/authorization/google").session(session);

        if (mobileRedirect != null) {
            start.param("mobile_redirect", mobileRedirect);
        }

        String authorizationUrl = mockMvc.perform(start).andReturn().getResponse().getRedirectedUrl();
        MultiValueMap<String, String> authorizationParams = queryParams(authorizationUrl);
        stubGoogleResponse(subject, email, emailVerified, authorizationParams.getFirst("nonce"));

        MockHttpServletRequestBuilder callback = get("/api/login/oauth2/code/google")
                .session(session)
                .param("code", "google-code")
                .param("state", UriUtils.decode(authorizationParams.getFirst("state"), StandardCharsets.UTF_8));

        if (mobileRedirect != null) {
            callback.cookie(new Cookie(MobileRedirectCookieSupport.COOKIE_NAME, mobileRedirect));
        }

        MockHttpServletResponse response = mockMvc.perform(callback)
                .andExpect(status().is3xxRedirection())
                .andReturn()
                .getResponse();

        return new GoogleLogin(
                response.getRedirectedUrl(),
                response.getHeader(HttpHeaders.SET_COOKIE),
                session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY));
    }

    private void stubGoogleResponse(String subject, String email, Boolean emailVerified, String nonce) {
        Map<String, Object> claims = new HashMap<>(Map.of(
                "sub", subject,
                "email", email,
                "name", "Google User",
                "nonce", nonce));

        if (emailVerified != null) {
            claims.put("email_verified", emailVerified);
        }

        Jwt idToken = Jwt.withTokenValue("id-token")
                .header("alg", "RS256")
                .claims(target -> target.putAll(claims))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();

        // With only the openid scope granted, Spring Security does not call the Google user info endpoint.
        OAuth2AccessTokenResponse tokenResponse = OAuth2AccessTokenResponse.withToken("access-token")
                .tokenType(OAuth2AccessToken.TokenType.BEARER)
                .expiresIn(60)
                .scopes(Set.of("openid"))
                .additionalParameters(Map.of("id_token", "id-token"))
                .build();

        when(jwtDecoderFactory.createDecoder(any())).thenReturn(token -> idToken);
        when(tokenResponseClient.getTokenResponse(any())).thenReturn(tokenResponse);
    }

    private static MultiValueMap<String, String> queryParams(String url) {
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams();
    }

    private User savePasswordUser(String email, UserRole role) {
        return saveUser(email, null, role);
    }

    private User saveUser(String email, String googleSub, UserRole role) {
        return userRepository.save(new User(
                email,
                googleSub,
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

    private record GoogleLogin(String redirectUrl, String setCookie, Object securityContext) {

        MultiValueMap<String, String> redirectParams() {
            return queryParams(redirectUrl);
        }
    }
}
