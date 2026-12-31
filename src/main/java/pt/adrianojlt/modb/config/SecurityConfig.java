package pt.adrianojlt.modb.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pt.adrianojlt.modb.auth.entity.UserRole;
import pt.adrianojlt.modb.auth.security.JwtAuthenticationFilter;
import pt.adrianojlt.modb.auth.security.oauth2.MobileRedirectOAuth2AuthorizationRequestRepository;
import pt.adrianojlt.modb.auth.security.oauth2.OAuth2AuthenticationFailureHandler;
import pt.adrianojlt.modb.auth.security.oauth2.OAuth2AuthenticationSuccessHandler;
import pt.adrianojlt.modb.auth.security.oauth2.VerifiedEmailOidcUserService;
import pt.adrianojlt.modb.common.exception.ErrorResponse;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String CORS_PATH_PATTERN = "/**";
    private static final String HEALTH_ENDPOINT = "/api/health";
    private static final String ADMIN_PATH_PATTERN = "/api/admin/**";
    private static final String PROVIDERS_ENDPOINT = "/api/auth/providers";
    private static final String OAUTH2_AUTHORIZATION_BASE_URI = "/api/oauth2/authorization";
    private static final String OAUTH2_AUTHORIZATION_PATTERN = "/api/oauth2/authorization/**";
    private static final String OAUTH2_CALLBACK_URI = "/api/login/oauth2/code/*";
    private static final String OAUTH2_CALLBACK_PATTERN = "/api/login/oauth2/code/**";
    // What the app needs, so it also works for an account that is still waiting for approval.
    private static final String[] ANY_ACCOUNT_PATH_PATTERNS = {
            "/api/auth/**",
            "/api/sync/**",
            "/api/recommendations/**"
    };
    private static final String[] PUBLIC_POST_ENDPOINTS = {
            "/api/events",
            "/api/auth/register",
            "/api/auth/login",
            "/api/auth/exchange",
            "/api/auth/refresh",
            "/api/auth/logout",
            "/api/auth/device",
            "/api/auth/device/poll"
    };
    private static final List<String> ALLOWED_HEADERS = List.of("*");
    private static final List<String> ALLOWED_METHODS = List.of("GET", "POST", "PUT", "DELETE", "OPTIONS");

    private final String allowedOrigins;
    private final ObjectMapper objectMapper;
    private final VerifiedEmailOidcUserService oidcUserService;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final OAuth2AuthenticationSuccessHandler oauth2SuccessHandler;
    private final OAuth2AuthenticationFailureHandler oauth2FailureHandler;
    private final ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider;
    private final MobileRedirectOAuth2AuthorizationRequestRepository authorizationRequestRepository;

    public SecurityConfig(
            ObjectMapper objectMapper,
            VerifiedEmailOidcUserService oidcUserService,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            OAuth2AuthenticationSuccessHandler oauth2SuccessHandler,
            OAuth2AuthenticationFailureHandler oauth2FailureHandler,
            ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider,
            MobileRedirectOAuth2AuthorizationRequestRepository authorizationRequestRepository,
            @Value("${app.cors.allowed-origins}") String allowedOrigins) {
        this.objectMapper = objectMapper;
        this.allowedOrigins = allowedOrigins;
        this.oidcUserService = oidcUserService;
        this.oauth2SuccessHandler = oauth2SuccessHandler;
        this.oauth2FailureHandler = oauth2FailureHandler;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.clientRegistrationProvider = clientRegistrationProvider;
        this.authorizationRequestRepository = authorizationRequestRepository;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, HEALTH_ENDPOINT, PROVIDERS_ENDPOINT).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST_ENDPOINTS).permitAll()
                        .requestMatchers(OAUTH2_AUTHORIZATION_PATTERN, OAUTH2_CALLBACK_PATTERN).permitAll()
                        .requestMatchers(ADMIN_PATH_PATTERN).hasRole(UserRole.ADMIN.name())
                        .requestMatchers(ANY_ACCOUNT_PATH_PATTERNS).authenticated()
                        .anyRequest().hasAnyRole(UserRole.USER.name(), UserRole.ADMIN.name()))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, ex) ->
                                writeErrorResponse(request, response, HttpStatus.UNAUTHORIZED, "Unauthorized"))
                        .accessDeniedHandler((request, response, ex) ->
                                writeErrorResponse(request, response, HttpStatus.FORBIDDEN, "Access denied")))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        if (clientRegistrationProvider.getIfAvailable() != null) {
            http.oauth2Login(oauth2 -> oauth2
                    .authorizationEndpoint(authorization -> authorization
                            .baseUri(OAUTH2_AUTHORIZATION_BASE_URI)
                            .authorizationRequestRepository(authorizationRequestRepository))
                    .redirectionEndpoint(redirection -> redirection
                            .baseUri(OAUTH2_CALLBACK_URI))
                    .userInfoEndpoint(userInfo -> userInfo
                            .oidcUserService(oidcUserService))
                    .successHandler(oauth2SuccessHandler)
                    .failureHandler(oauth2FailureHandler));
        }

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();

        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(ALLOWED_METHODS);
        configuration.setAllowedHeaders(ALLOWED_HEADERS);
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration(CORS_PATH_PATTERN, configuration);

        return source;
    }

    private void writeErrorResponse(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        ErrorResponse body = new ErrorResponse(status.value(), message, request.getRequestURI());
        objectMapper.writeValue(response.getWriter(), body);
    }
}
