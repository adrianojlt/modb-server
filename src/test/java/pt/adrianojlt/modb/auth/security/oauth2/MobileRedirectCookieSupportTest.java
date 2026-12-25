package pt.adrianojlt.modb.auth.security.oauth2;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.http.Cookie;

import static org.assertj.core.api.Assertions.assertThat;

class MobileRedirectCookieSupportTest {

    private final MobileRedirectCookieSupport cookieSupport = new MobileRedirectCookieSupport();

    @Test
    void validateAllowsOnlyAllowlistedMobileSchemes() {
        assertThat(cookieSupport.validate("modb://auth")).contains("modb://auth");
        assertThat(cookieSupport.validate("modb-debug://auth")).contains("modb-debug://auth");
        assertThat(cookieSupport.validate("https://evil.example")).isEmpty();
        assertThat(cookieSupport.validate("modb://other")).isEmpty();
        assertThat(cookieSupport.validate("javascript:alert(1)")).isEmpty();
        assertThat(cookieSupport.validate(null)).isEmpty();
    }

    @Test
    void saveAndConsumeCookiePreservesAllowlistedValueAndClearsCookie() {
        MockHttpServletRequest saveRequest = new MockHttpServletRequest();
        MockHttpServletResponse saveResponse = new MockHttpServletResponse();

        cookieSupport.saveIfValid(saveRequest, saveResponse, "modb://auth");

        String setCookieHeader = saveResponse.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookieHeader)
                .contains("modb_mobile_redirect=modb://auth")
                .contains("HttpOnly")
                .contains("SameSite=Lax");

        MockHttpServletRequest callbackRequest = new MockHttpServletRequest();
        callbackRequest.setCookies(new Cookie(MobileRedirectCookieSupport.COOKIE_NAME, "modb://auth"));
        MockHttpServletResponse callbackResponse = new MockHttpServletResponse();

        Optional<String> consumed = cookieSupport.consume(callbackRequest, callbackResponse);

        assertThat(consumed).contains("modb://auth");
        assertThat(callbackResponse.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
    }

    @Test
    void consumeDropsNonAllowlistedCookieValue() {
        MockHttpServletRequest callbackRequest = new MockHttpServletRequest();
        callbackRequest.setCookies(new Cookie(MobileRedirectCookieSupport.COOKIE_NAME, "https://evil.example"));
        MockHttpServletResponse callbackResponse = new MockHttpServletResponse();

        Optional<String> consumed = cookieSupport.consume(callbackRequest, callbackResponse);

        assertThat(consumed).isEmpty();
        assertThat(callbackResponse.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
    }
}
