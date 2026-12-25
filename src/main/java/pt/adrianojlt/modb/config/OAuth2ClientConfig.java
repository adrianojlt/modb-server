package pt.adrianojlt.modb.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

@Configuration
public class OAuth2ClientConfig {

    public static final String GOOGLE_REGISTRATION_ID = "google";

    private static final String REDIRECT_URI_TEMPLATE = "{baseUrl}/api/login/oauth2/code/{registrationId}";

    @Bean
    @Conditional(GoogleOAuth2EnabledCondition.class)
    public ClientRegistrationRepository clientRegistrationRepository(
            @Value("${app.security.oauth2.google.client-id}") String clientId,
            @Value("${app.security.oauth2.google.client-secret}") String clientSecret) {
        ClientRegistration google = CommonOAuth2Provider.GOOGLE
                .getBuilder(GOOGLE_REGISTRATION_ID)
                .clientId(clientId.trim())
                .clientSecret(clientSecret.trim())
                .redirectUri(REDIRECT_URI_TEMPLATE)
                .scope("openid", "profile", "email")
                .build();

        return new InMemoryClientRegistrationRepository(google);
    }
}
