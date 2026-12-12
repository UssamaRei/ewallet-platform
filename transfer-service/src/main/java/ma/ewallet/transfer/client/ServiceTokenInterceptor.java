package ma.ewallet.transfer.client;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Adds transfer-service's own access token (client credentials grant) to calls to account-service.
 * The manager caches the token and asks Keycloak for a new one only when it expires.
 */
@Component
public class ServiceTokenInterceptor implements ClientHttpRequestInterceptor {

    static final String REGISTRATION_ID = "account-service";

    private final OAuth2AuthorizedClientManager authorizedClientManager;

    public ServiceTokenInterceptor(OAuth2AuthorizedClientManager authorizedClientManager) {
        this.authorizedClientManager = authorizedClientManager;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        OAuth2AuthorizedClient client = authorizedClientManager.authorize(
                OAuth2AuthorizeRequest.withClientRegistrationId(REGISTRATION_ID)
                        .principal("transfer-service")
                        .build());
        if (client == null) {
            throw new IllegalStateException("No access token for client registration " + REGISTRATION_ID);
        }
        request.getHeaders().setBearerAuth(client.getAccessToken().getTokenValue());
        return execution.execute(request, body);
    }
}
