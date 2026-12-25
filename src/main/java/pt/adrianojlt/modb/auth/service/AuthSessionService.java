package pt.adrianojlt.modb.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pt.adrianojlt.modb.auth.dto.AuthResponse;
import pt.adrianojlt.modb.auth.dto.UserResponse;
import pt.adrianojlt.modb.auth.entity.AuthSession;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.repository.AuthSessionRepository;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.auth.security.AdminRoleResolver;
import pt.adrianojlt.modb.auth.security.JwtService;
import pt.adrianojlt.modb.auth.security.OpaqueTokenService;
import pt.adrianojlt.modb.common.exception.InvalidRefreshTokenException;

@Service
public class AuthSessionService {

    private static final Duration REFRESH_TOKEN_TTL = Duration.ofDays(90);
    private static final Logger log = LoggerFactory.getLogger(AuthSessionService.class);

    private final Clock clock;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final AdminRoleResolver adminRoleResolver;
    private final OpaqueTokenService opaqueTokenService;
    private final AuthSessionRepository authSessionRepository;

    public AuthSessionService(
            Clock clock,
            JwtService jwtService,
            UserRepository userRepository,
            AdminRoleResolver adminRoleResolver,
            OpaqueTokenService opaqueTokenService,
            AuthSessionRepository authSessionRepository) {
        this.clock = clock;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.adminRoleResolver = adminRoleResolver;
        this.opaqueTokenService = opaqueTokenService;
        this.authSessionRepository = authSessionRepository;
    }

    @Transactional
    public AuthResponse createSession(User user, String deviceType, String deviceName) {
        Instant now = clock.instant();
        syncUserOnLogin(user, now);

        String rawRefreshToken = opaqueTokenService.generateOpaqueToken();
        String refreshTokenHash = opaqueTokenService.sha256Hex(rawRefreshToken);
        AuthSession session = new AuthSession(
                user,
                refreshTokenHash,
                normalizeOptional(deviceType),
                normalizeOptional(deviceName),
                now,
                now.plus(REFRESH_TOKEN_TTL));
        authSessionRepository.save(session);

        String accessToken = jwtService.generateAccessToken(user);

        return new AuthResponse(accessToken, rawRefreshToken, UserResponse.from(user));
    }

    @Transactional
    public AuthResponse refreshSession(String rawRefreshToken) {
        Instant now = clock.instant();
        String tokenHash = opaqueTokenService.sha256Hex(rawRefreshToken.trim());
        AuthSession session = authSessionRepository.findByRefreshTokenHash(tokenHash)
                .orElseThrow(() -> {
                    log.warn("refresh_failed_unknown_token");
                    return new InvalidRefreshTokenException();
                });

        if (session.isRevoked() || session.isExpired(now)) {
            log.warn("refresh_failed_inactive_session session_id={}", session.getId());
            throw new InvalidRefreshTokenException();
        }

        String newRawRefreshToken = opaqueTokenService.generateOpaqueToken();
        String newRefreshTokenHash = opaqueTokenService.sha256Hex(newRawRefreshToken);
        session.rotate(newRefreshTokenHash, now, now.plus(REFRESH_TOKEN_TTL));
        authSessionRepository.save(session);

        User user = session.getUser();
        syncUserOnLogin(user, now);

        String accessToken = jwtService.generateAccessToken(user);

        return new AuthResponse(accessToken, newRawRefreshToken, UserResponse.from(user));
    }

    @Transactional
    public void revokeSession(String rawRefreshToken) {
        String tokenHash = opaqueTokenService.sha256Hex(rawRefreshToken.trim());

        authSessionRepository.findByRefreshTokenHash(tokenHash).ifPresent(session -> {
            if (!session.isRevoked()) {
                session.revoke(clock.instant());
                authSessionRepository.save(session);
                log.info("session_revoked session_id={}", session.getId());
            }
        });
    }

    private void syncUserOnLogin(User user, Instant now) {
        user.markSeen(now);

        if (adminRoleResolver.isAdminEmail(user.getEmail())) {
            user.promoteToAdmin();
        }

        userRepository.save(user);
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }
}
