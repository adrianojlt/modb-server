package pt.adrianojlt.modb.auth.security.oauth2;

import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;

@Component
public class VerifiedEmailOidcUserService extends OidcUserService {

    private static final OAuth2Error EMAIL_NOT_VERIFIED = new OAuth2Error(
            "email_not_verified",
            "Google email is not verified",
            null);

    // Runs before the login counts as successful, so a refusal leaves no authenticated HTTP session behind.
    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) {
        OidcUser user = super.loadUser(userRequest);

        if (!Boolean.TRUE.equals(user.getEmailVerified())) {
            throw new OAuth2AuthenticationException(EMAIL_NOT_VERIFIED);
        }

        return user;
    }
}
