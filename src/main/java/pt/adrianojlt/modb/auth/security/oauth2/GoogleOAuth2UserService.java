package pt.adrianojlt.modb.auth.security.oauth2;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.entity.UserRole;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.auth.security.AdminRoleResolver;
import pt.adrianojlt.modb.auth.service.AuthSessionService;

@Service
public class GoogleOAuth2UserService {

    private static final String FALLBACK_EMAIL_DOMAIN = "@google.local";
    private static final Logger log = LoggerFactory.getLogger(GoogleOAuth2UserService.class);

    private final Clock clock;
    private final UserRepository userRepository;
    private final AdminRoleResolver adminRoleResolver;
    private final AuthSessionService authSessionService;

    public GoogleOAuth2UserService(
            Clock clock,
            UserRepository userRepository,
            AdminRoleResolver adminRoleResolver,
            AuthSessionService authSessionService) {
        this.clock = clock;
        this.userRepository = userRepository;
        this.adminRoleResolver = adminRoleResolver;
        this.authSessionService = authSessionService;
    }

    @Transactional
    public User findOrLinkOrCreateUser(String googleSub, String email, String displayName) {
        Instant now = clock.instant();
        Optional<User> bySub = userRepository.findByGoogleSub(googleSub);

        if (bySub.isPresent()) {
            User existing = bySub.get();
            refreshUser(existing, displayName, now);
            log.info("google_login_existing_user user_id={}", existing.getId());

            return userRepository.save(existing);
        }

        String normalizedEmail = normalizeEmail(email, googleSub);
        Optional<User> byEmail = userRepository.findByEmailIgnoreCase(normalizedEmail);

        if (byEmail.isPresent()) {
            User linked = byEmail.get();

            // The account creator never proved they own this email, so their access must not survive the promotion.
            if (linked.getRole() != UserRole.ADMIN && adminRoleResolver.isAdminEmail(linked.getEmail())) {
                linked.clearPasswordHash();
                authSessionService.revokeActiveSessions(linked);
            }

            linked.linkGoogleSub(googleSub);
            refreshUser(linked, displayName, now);
            log.info("google_login_linked_user user_id={}", linked.getId());

            return userRepository.save(linked);
        }

        UserRole role = adminRoleResolver.resolveRole(normalizedEmail, UserRole.USER);
        User created = new User(
                normalizedEmail,
                googleSub,
                null,
                normalizeDisplayName(displayName),
                role,
                now);
        User saved = userRepository.save(created);
        log.info("google_login_created_user user_id={} role={}", saved.getId(), saved.getRole());

        return saved;
    }

    private void refreshUser(User user, String displayName, Instant now) {
        user.markSeen(now);
        user.updateDisplayNameIfBlank(displayName);

        if (adminRoleResolver.isAdminEmail(user.getEmail())) {
            user.promoteToAdmin();
        }
    }

    private String normalizeEmail(String email, String googleSub) {
        if (email == null || email.isBlank()) {
            return googleSub.trim() + FALLBACK_EMAIL_DOMAIN;
        }

        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeDisplayName(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            return null;
        }

        return displayName.trim();
    }
}
