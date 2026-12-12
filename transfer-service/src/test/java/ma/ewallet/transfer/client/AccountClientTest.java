package ma.ewallet.transfer.client;

import ma.ewallet.transfer.domain.Transfer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.test.web.client.MockRestServiceServer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RestClientTest(value = {AccountClient.class, ServiceTokenInterceptor.class},
        properties = "account-service.base-url=http://accounts")
class AccountClientTest {

    private static final String POSTINGS_URL = "http://accounts/internal/v1/transfer-postings";

    @Autowired
    private AccountClient client;

    @Autowired
    private MockRestServiceServer server;

    @MockBean
    private OAuth2AuthorizedClientManager authorizedClientManager;

    private final Transfer transfer =
            Transfer.request("user-1", "key-1", UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("25.00"));

    @BeforeEach
    void serviceTokenIsAvailable() {
        ClientRegistration registration = ClientRegistration.withRegistrationId("account-service")
                .clientId("transfer-service")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri("http://keycloak/token")
                .build();
        OAuth2AccessToken token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "service-token",
                Instant.now(), Instant.now().plusSeconds(300));
        when(authorizedClientManager.authorize(any()))
                .thenReturn(new OAuth2AuthorizedClient(registration, "transfer-service", token));
    }

    @Test
    void sendsTheServiceTokenAndTheInitiatorAndReturnsTheOutcome() {
        server.expect(requestTo(POSTINGS_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer service-token"))
                .andExpect(jsonPath("$.transferId").value(transfer.getId().toString()))
                .andExpect(jsonPath("$.initiatedBy").value("user-1"))
                .andExpect(jsonPath("$.amount").value(25.00))
                .andRespond(withSuccess("""
                        {"transferId": "%s", "currency": "MAD", "sourceOwnerId": "user-1", "targetOwnerId": "user-2"}
                        """.formatted(transfer.getId()), MediaType.APPLICATION_JSON));

        assertThat(client.post(transfer)).isEqualTo(new PostingResult.Posted("MAD", "user-2"));
    }

    @Test
    void businessErrorIsARejectionWithTheProblemDetail() {
        server.expect(requestTo(POSTINGS_URL))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("""
                                {"title": "Insufficient funds", "status": 422, "detail": "balance too low"}
                                """));

        assertThat(client.post(transfer)).isEqualTo(new PostingResult.Rejected("balance too low"));
    }

    @Test
    void notOwningTheSourceAccountIsARejection() {
        server.expect(requestTo(POSTINGS_URL))
                .andRespond(withStatus(HttpStatus.FORBIDDEN)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("""
                                {"title": "Access denied", "status": 403, "detail": "You do not have access to account X"}
                                """));

        assertThat(client.post(transfer)).isEqualTo(new PostingResult.Rejected("You do not have access to account X"));
    }

    @Test
    void refusedServiceTokenIsNotTheUsersFaultAndIsRetried() {
        // Spring Security's own 403 has no body: our credentials or role are wrong.
        server.expect(requestTo(POSTINGS_URL)).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> client.post(transfer)).isInstanceOf(AccountServiceUnavailableException.class);
    }

    @Test
    void serverErrorMeansTheOutcomeIsUnknown() {
        server.expect(requestTo(POSTINGS_URL)).andRespond(withServerError());

        assertThatThrownBy(() -> client.post(transfer)).isInstanceOf(AccountServiceUnavailableException.class);
    }
}
