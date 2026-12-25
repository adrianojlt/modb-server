package pt.adrianojlt.modb.auth.security;

import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.entity.UserRole;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET = "test-secret-key-that-is-at-least-32-characters-long-for-hs256";

    @Test
    void generateAndParseAccessTokenIncludesExpectedClaims() throws Exception {
        Instant fixedTime = Instant.parse("2026-12-25T10:00:00Z");
        Clock clock = Clock.fixed(fixedTime, ZoneOffset.UTC);
        JwtService jwtService = new JwtService(clock, TEST_SECRET, 3600L);
        User user = createUser(42L, "alice@example.com", UserRole.ADMIN, fixedTime);

        String token = jwtService.generateAccessToken(user);
        Claims claims = jwtService.parseClaims(token);

        assertThat(claims.getSubject()).isEqualTo("42");
        assertThat(claims.get(JwtService.CLAIM_EMAIL, String.class)).isEqualTo("alice@example.com");
        assertThat(claims.get(JwtService.CLAIM_ROLE, String.class)).isEqualTo("ADMIN");
        assertThat(jwtService.extractUserId(token)).isEqualTo(42L);
    }

    @Test
    void parseClaimsRejectsExpiredToken() throws Exception {
        Instant issuedAt = Instant.parse("2026-12-25T10:00:00Z");
        JwtService issuer = new JwtService(Clock.fixed(issuedAt, ZoneOffset.UTC), TEST_SECRET, 60L);
        JwtService verifier = new JwtService(
                Clock.fixed(issuedAt.plusSeconds(120), ZoneOffset.UTC),
                TEST_SECRET,
                60L);
        User user = createUser(7L, "bob@example.com", UserRole.USER, issuedAt);

        String token = issuer.generateAccessToken(user);

        assertThatThrownBy(() -> verifier.parseClaims(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void parseClaimsRejectsTamperedToken() throws Exception {
        Instant fixedTime = Instant.parse("2026-12-25T10:00:00Z");
        JwtService jwtService = new JwtService(Clock.fixed(fixedTime, ZoneOffset.UTC), TEST_SECRET, 3600L);
        User user = createUser(9L, "carol@example.com", UserRole.USER, fixedTime);

        String token = jwtService.generateAccessToken(user);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> jwtService.parseClaims(tampered))
                .isInstanceOf(JwtException.class);
    }

    private User createUser(Long id, String email, UserRole role, Instant now) throws Exception {
        User user = new User(email, null, "hash", "Test User", role, now);
        Field idField = User.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(user, id);

        return user;
    }
}
