package ma.ewallet.transfer.client;

import ma.ewallet.transfer.domain.Transfer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.UUID;

/** Asks account-service to apply a transfer to the balances. */
@Component
public class AccountClient {

    private static final String POSTINGS_PATH = "/internal/v1/transfer-postings";

    private final RestClient restClient;

    public AccountClient(RestClient.Builder builder, ServiceTokenInterceptor serviceToken,
                         @Value("${account-service.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).requestInterceptor(serviceToken).build();
    }

    /**
     * @return {@link PostingResult.Posted} or {@link PostingResult.Rejected} (a business refusal, final)
     * @throws AccountServiceUnavailableException when the outcome is unknown (network error, 5xx):
     *         the caller may retry, account-service ignores a transfer it already posted
     */
    public PostingResult post(Transfer transfer) {
        PostingRequest request = new PostingRequest(transfer.getId(), transfer.getInitiatedBy(),
                transfer.getSourceAccountId(), transfer.getTargetAccountId(), transfer.getAmount());
        try {
            return restClient.post()
                    .uri(POSTINGS_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .exchange((httpRequest, response) -> {
                        if (response.getStatusCode().is2xxSuccessful()) {
                            PostingResponse body = response.bodyTo(PostingResponse.class);
                            return new PostingResult.Posted(body.currency(), body.targetOwnerId());
                        }
                        if (response.getStatusCode().is4xxClientError()) {
                            Problem problem = response.bodyTo(Problem.class); // null if the body is empty
                            if (problem != null && problem.detail() != null) {
                                return new PostingResult.Rejected(problem.detail());
                            }
                            // No problem body: Spring Security refused our service token (bad secret,
                            // missing role). That is a configuration issue, not the user's fault: retry later.
                            throw new AccountServiceUnavailableException(
                                    "account-service refused the request (" + response.getStatusCode().value() + ")");
                        }
                        throw new AccountServiceUnavailableException(
                                "account-service answered " + response.getStatusCode().value());
                    });
        } catch (ResourceAccessException e) {
            throw new AccountServiceUnavailableException("account-service is unreachable", e);
        } catch (OAuth2AuthorizationException e) {
            throw new AccountServiceUnavailableException("could not get a token from Keycloak", e);
        }
    }

    record PostingRequest(UUID transferId, String initiatedBy, UUID sourceAccountId, UUID targetAccountId,
                          BigDecimal amount) {
    }

    record PostingResponse(UUID transferId, String currency, String sourceOwnerId, String targetOwnerId) {
    }

    /** The fields we read from account-service's RFC 7807 error body. */
    record Problem(String title, String detail) {
    }
}
