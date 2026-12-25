package pt.adrianojlt.modb.auth.security.oauth2;

import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class MobileRedirectOAuth2AuthorizationRequestRepository
        implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    private final MobileRedirectCookieSupport cookieSupport;
    private final HttpSessionOAuth2AuthorizationRequestRepository delegate;

    public MobileRedirectOAuth2AuthorizationRequestRepository(MobileRedirectCookieSupport cookieSupport) {
        this.cookieSupport = cookieSupport;
        this.delegate = new HttpSessionOAuth2AuthorizationRequestRepository();
    }

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        return delegate.loadAuthorizationRequest(request);
    }

    @Override
    public void saveAuthorizationRequest(
            OAuth2AuthorizationRequest authorizationRequest,
            HttpServletRequest request,
            HttpServletResponse response) {
        delegate.saveAuthorizationRequest(authorizationRequest, request, response);

        if (authorizationRequest == null) {
            cookieSupport.clear(request, response);
            return;
        }

        String mobileRedirect = request.getParameter(MobileRedirectCookieSupport.QUERY_PARAM);
        cookieSupport.saveIfValid(request, response, mobileRedirect);
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(
            HttpServletRequest request,
            HttpServletResponse response) {
        return delegate.removeAuthorizationRequest(request, response);
    }
}
