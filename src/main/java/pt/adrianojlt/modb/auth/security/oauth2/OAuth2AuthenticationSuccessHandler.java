package pt.adrianojlt.modb.auth.security.oauth2;

import java.io.IOException;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.service.AuthExchangeCodeService;

@Component
public class OAuth2AuthenticationSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private static final String CODE_PARAM = "code";
    private static final String CALLBACK_PATH = "/portal/auth/callback";
    private static final String ATTRIBUTE_SUB = "sub";
    private static final String ATTRIBUTE_NAME = "name";
    private static final String ATTRIBUTE_EMAIL = "email";
    private static final Logger log = LoggerFactory.getLogger(OAuth2AuthenticationSuccessHandler.class);

    private final String callbackUrl;
    private final GoogleOAuth2UserService googleOAuth2UserService;
    private final AuthExchangeCodeService authExchangeCodeService;
    private final MobileRedirectCookieSupport mobileRedirectCookieSupport;

    public OAuth2AuthenticationSuccessHandler(
            GoogleOAuth2UserService googleOAuth2UserService,
            AuthExchangeCodeService authExchangeCodeService,
            MobileRedirectCookieSupport mobileRedirectCookieSupport,
            @Value("${app.public-base-url}") String publicBaseUrl) {
        this.googleOAuth2UserService = googleOAuth2UserService;
        this.authExchangeCodeService = authExchangeCodeService;
        this.mobileRedirectCookieSupport = mobileRedirectCookieSupport;
        this.callbackUrl = stripTrailingSlash(publicBaseUrl) + CALLBACK_PATH;
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication) throws IOException {
        OAuth2Identity identity = extractIdentity(authentication.getPrincipal());
        User user = googleOAuth2UserService.findOrLinkOrCreateUser(
                identity.subject(),
                identity.email(),
                identity.displayName());
        String exchangeCode = authExchangeCodeService.issueCodeForUser(user);
        Optional<String> mobileRedirect = mobileRedirectCookieSupport.consume(request, response);

        UriComponentsBuilder redirectBuilder = UriComponentsBuilder.fromUriString(callbackUrl)
                .queryParam(CODE_PARAM, exchangeCode);

        mobileRedirect.ifPresent(value -> redirectBuilder.queryParam(MobileRedirectCookieSupport.QUERY_PARAM, value));

        String redirectUrl = redirectBuilder.build().encode().toUriString();
        log.info("oauth2_login_redirect user_id={} mobile_redirect={}", user.getId(), mobileRedirect.isPresent());

        getRedirectStrategy().sendRedirect(request, response, redirectUrl);
    }

    private OAuth2Identity extractIdentity(Object principal) {
        if (principal instanceof OidcUser oidcUser) {
            return new OAuth2Identity(
                    oidcUser.getSubject(),
                    oidcUser.getEmail(),
                    oidcUser.getFullName());
        }

        if (principal instanceof OAuth2User oauth2User) {
            return new OAuth2Identity(
                    oauth2User.getAttribute(ATTRIBUTE_SUB),
                    oauth2User.getAttribute(ATTRIBUTE_EMAIL),
                    oauth2User.getAttribute(ATTRIBUTE_NAME));
        }

        throw new IllegalStateException("Unsupported OAuth2 principal type: " + principal.getClass().getName());
    }

    private String stripTrailingSlash(String url) {
        String trimmed = url.trim();

        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }

        return trimmed;
    }

    private record OAuth2Identity(String subject, String email, String displayName) {
    }
}
