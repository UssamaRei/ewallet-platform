package ma.ewallet.transfer.client;

import ma.ewallet.transfer.domain.Transfer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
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

    public AccountClient(RestClient.Builder builder, @Value("${account-service.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    /**
     * @return {@link PostingResult.Posted} or {@link PostingResult.Rejected} (a business refusal, final)
     * @throws AccountServiceUnavailableException when the outcome is unknown (network error, 5xx):
     *         the caller may retry, account-service ignores a transfer it already posted
     */
    public PostingResult post(Transfer transfer) {
        PostingRequest request = new PostingRequest(transfer.getId(), transfer.getSourceAccountId(),
                transfer.getTargetAccountId(), transfer.getAmount());
        try {
            return restClient.post()
                    .uri(POSTINGS_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .exchange((httpRequest, response) -> {
                        if (response.getStatusCode().is2xxSuccessful()) {
                            PostingResponse body = response.bodyTo(PostingResponse.class);
                            return new PostingResult.Posted(body.currency());
                        }
                        if (response.getStatusCode().is4xxClientError()) {
                            Problem problem = response.bodyTo(Problem.class);
                            return new PostingResult.Rejected(problem == null || problem.detail() == null
                                    ? "Rejected by account-service (" + response.getStatusCode().value() + ")"
                                    : problem.detail());
                        }
                        throw new AccountServiceUnavailableException(
                                "account-service answered " + response.getStatusCode().value());
                    });
        } catch (ResourceAccessException e) {
            throw new AccountServiceUnavailableException("account-service is unreachable", e);
        }
    }

    record PostingRequest(UUID transferId, UUID sourceAccountId, UUID targetAccountId, BigDecimal amount) {
    }

    record PostingResponse(UUID transferId, String currency) {
    }

    /** The fields we read from account-service's RFC 7807 error body. */
    record Problem(String title, String detail) {
    }
}
