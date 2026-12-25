package pt.adrianojlt.modb.auth.security.oauth2;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class MobileRedirectCookieSupport {

    public static final String QUERY_PARAM = "mobile_redirect";
    public static final String COOKIE_NAME = "modb_mobile_redirect";

    private static final String COOKIE_PATH = "/";
    private static final String SAME_SITE_LAX = "Lax";
    private static final Duration COOKIE_TTL = Duration.ofMinutes(5);
    private static final Set<String> ALLOWED_REDIRECTS = Set.of("modb://auth", "modb-debug://auth");

    public Optional<String> validate(String candidate) {
        if (candidate == null) {
            return Optional.empty();
        }

        String trimmed = candidate.trim();

        if (!ALLOWED_REDIRECTS.contains(trimmed)) {
            return Optional.empty();
        }

        return Optional.of(trimmed);
    }

    public void saveIfValid(HttpServletRequest request, HttpServletResponse response, String candidate) {
        Optional<String> validated = validate(candidate);

        if (validated.isEmpty()) {
            clear(request, response);
            return;
        }

        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, validated.get())
                .httpOnly(true)
                .secure(request.isSecure())
                .path(COOKIE_PATH)
                .maxAge(COOKIE_TTL)
                .sameSite(SAME_SITE_LAX)
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public Optional<String> consume(HttpServletRequest request, HttpServletResponse response) {
        Optional<String> redirect = readCookie(request).flatMap(this::validate);
        clear(request, response);

        return redirect;
    }

    public void clear(HttpServletRequest request, HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, "")
                .httpOnly(true)
                .secure(request.isSecure())
                .path(COOKIE_PATH)
                .maxAge(Duration.ZERO)
                .sameSite(SAME_SITE_LAX)
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private Optional<String> readCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();

        if (cookies == null) {
            return Optional.empty();
        }

        for (Cookie cookie : cookies) {
            if (COOKIE_NAME.equals(cookie.getName())) {
                return Optional.ofNullable(cookie.getValue());
            }
        }

        return Optional.empty();
    }
}
