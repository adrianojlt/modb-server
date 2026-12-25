package pt.adrianojlt.modb.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

public class GoogleOAuth2EnabledCondition implements Condition {

    private static final String CLIENT_ID_PROPERTY = "app.security.oauth2.google.client-id";
    private static final String CLIENT_SECRET_PROPERTY = "app.security.oauth2.google.client-secret";

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String clientId = context.getEnvironment().getProperty(CLIENT_ID_PROPERTY);
        String clientSecret = context.getEnvironment().getProperty(CLIENT_SECRET_PROPERTY);

        return isNonBlank(clientId) && isNonBlank(clientSecret);
    }

    private boolean isNonBlank(String value) {
        return value != null && !value.isBlank();
    }
}
