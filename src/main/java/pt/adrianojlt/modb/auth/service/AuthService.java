package pt.adrianojlt.modb.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pt.adrianojlt.modb.auth.dto.AuthProvidersResponse;
import pt.adrianojlt.modb.auth.dto.AuthResponse;
import pt.adrianojlt.modb.auth.dto.ExchangeCodeIssueResponse;
import pt.adrianojlt.modb.auth.dto.ExchangeCodeRequest;
import pt.adrianojlt.modb.auth.dto.LoginRequest;
import pt.adrianojlt.modb.auth.dto.LogoutRequest;
import pt.adrianojlt.modb.auth.dto.RefreshRequest;
import pt.adrianojlt.modb.auth.dto.RegisterRequest;
import pt.adrianojlt.modb.auth.dto.UserResponse;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.entity.UserRole;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.auth.security.AdminRoleResolver;
import pt.adrianojlt.modb.common.exception.EmailAlreadyRegisteredException;
import pt.adrianojlt.modb.common.exception.InvalidCredentialsException;
import pt.adrianojlt.modb.common.exception.UserNotFoundException;
import pt.adrianojlt.modb.config.OAuth2ClientConfig;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final Clock clock;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminRoleResolver adminRoleResolver;
    private final AuthSessionService authSessionService;
    private final AuthExchangeCodeService exchangeCodeService;
    private final ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider;

    public AuthService(
            Clock clock,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AdminRoleResolver adminRoleResolver,
            AuthSessionService authSessionService,
            AuthExchangeCodeService exchangeCodeService,
            ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider) {
        this.clock = clock;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminRoleResolver = adminRoleResolver;
        this.authSessionService = authSessionService;
        this.exchangeCodeService = exchangeCodeService;
        this.clientRegistrationProvider = clientRegistrationProvider;
    }

    public AuthProvidersResponse getProviders() {
        ClientRegistrationRepository repository = clientRegistrationProvider.getIfAvailable();
        boolean googleEnabled = repository != null
                && repository.findByRegistrationId(OAuth2ClientConfig.GOOGLE_REGISTRATION_ID) != null;

        return new AuthProvidersResponse(googleEnabled, true);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new EmailAlreadyRegisteredException();
        }

        Instant now = clock.instant();
        UserRole role = adminRoleResolver.resolveRole(normalizedEmail, UserRole.USER);
        String passwordHash = passwordEncoder.encode(request.password());
        User user = new User(
                normalizedEmail,
                null,
                passwordHash,
                normalizeOptional(request.displayName()),
                role,
                now);
        User saved = userRepository.save(user);
        log.info("user_registered user_id={} role={}", saved.getId(), saved.getRole());

        return authSessionService.createSession(saved, request.deviceType(), request.deviceName());
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> {
                    log.warn("login_failed_unknown_email");
                    return new InvalidCredentialsException();
                });

        if (user.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.warn("login_failed_wrong_password user_id={}", user.getId());
            throw new InvalidCredentialsException();
        }

        log.info("user_logged_in user_id={}", user.getId());

        return authSessionService.createSession(user, request.deviceType(), request.deviceName());
    }

    @Transactional
    public AuthResponse exchange(ExchangeCodeRequest request) {
        User user = exchangeCodeService.consumeCode(request.code());
        log.info("exchange_code_consumed user_id={}", user.getId());

        return authSessionService.createSession(user, request.deviceType(), request.deviceName());
    }

    @Transactional
    public ExchangeCodeIssueResponse issueExchangeCode(Long userId) {
        return exchangeCodeService.issueCodeForUserId(userId);
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest request) {
        return authSessionService.refreshSession(request.refreshToken());
    }

    @Transactional
    public void logout(LogoutRequest request) {
        authSessionService.revokeSession(request.refreshToken());
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(UserNotFoundException::new);

        return UserResponse.from(user);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }
}
