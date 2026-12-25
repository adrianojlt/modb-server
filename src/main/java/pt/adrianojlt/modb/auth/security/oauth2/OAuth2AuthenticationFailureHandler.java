package pt.adrianojlt.modb.auth.security.oauth2;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class OAuth2AuthenticationFailureHandler extends SimpleUrlAuthenticationFailureHandler {

    private static final String ERROR_PARAM = "error";
    private static final String CALLBACK_PATH = "/portal/auth/callback";
    private static final String ERROR_CODE = "oauth2_authentication_failed";
    private static final Logger log = LoggerFactory.getLogger(OAuth2AuthenticationFailureHandler.class);

    private final String callbackUrl;
    private final MobileRedirectCookieSupport mobileRedirectCookieSupport;

    public OAuth2AuthenticationFailureHandler(
            MobileRedirectCookieSupport mobileRedirectCookieSupport,
            @Value("${app.public-base-url}") String publicBaseUrl) {
        this.mobileRedirectCookieSupport = mobileRedirectCookieSupport;
        this.callbackUrl = stripTrailingSlash(publicBaseUrl) + CALLBACK_PATH;
    }

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        mobileRedirectCookieSupport.clear(request, response);
        log.error("oauth2_login_failed reason={}", exception.getMessage());

        String redirectUrl = UriComponentsBuilder.fromUriString(callbackUrl)
                .queryParam(ERROR_PARAM, ERROR_CODE)
                .build()
                .encode()
                .toUriString();

        getRedirectStrategy().sendRedirect(request, response, redirectUrl);
    }

    private String stripTrailingSlash(String url) {
        String trimmed = url.trim();

        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }

        return trimmed;
    }
}
