package ma.ewallet.transfer.client;

import ma.ewallet.transfer.domain.Transfer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RestClientTest(value = AccountClient.class, properties = "account-service.base-url=http://accounts")
class AccountClientTest {

    private static final String POSTINGS_URL = "http://accounts/internal/v1/transfer-postings";

    @Autowired
    private AccountClient client;

    @Autowired
    private MockRestServiceServer server;

    private final Transfer transfer =
            Transfer.request("key-1", UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("25.00"));

    @Test
    void successfulPostingReturnsTheCurrency() {
        server.expect(requestTo(POSTINGS_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.transferId").value(transfer.getId().toString()))
                .andExpect(jsonPath("$.amount").value(25.00))
                .andRespond(withSuccess("""
                        {"transferId": "%s", "currency": "MAD"}
                        """.formatted(transfer.getId()), MediaType.APPLICATION_JSON));

        assertThat(client.post(transfer)).isEqualTo(new PostingResult.Posted("MAD"));
    }

    @Test
    void businessErrorIsARejectionWithTheProblemDetail() {
        server.expect(requestTo(POSTINGS_URL))
                .andRespond(withStatus(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("""
                                {"title": "Insufficient funds", "status": 422, "detail": "balance too low"}
                                """));

        assertThat(client.post(transfer)).isEqualTo(new PostingResult.Rejected("balance too low"));
    }

    @Test
    void serverErrorMeansTheOutcomeIsUnknown() {
        server.expect(requestTo(POSTINGS_URL)).andRespond(withServerError());

        assertThatThrownBy(() -> client.post(transfer)).isInstanceOf(AccountServiceUnavailableException.class);
    }
}
