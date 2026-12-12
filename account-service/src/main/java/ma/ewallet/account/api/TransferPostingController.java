package ma.ewallet.account.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import ma.ewallet.account.domain.TransferPosting;
import ma.ewallet.account.service.TransferPostingService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Called by transfer-service only. The "/internal" prefix keeps it out of the public API:
 * the gateway (stage 4) will not route it.
 */
@RestController
@RequestMapping("/internal/v1/transfer-postings")
public class TransferPostingController {

    private final TransferPostingService postingService;

    public TransferPostingController(TransferPostingService postingService) {
        this.postingService = postingService;
    }

    /** Idempotent: posting the same transferId again returns the existing posting, 200 both times. */
    @PostMapping
    public PostingResponse post(@Valid @RequestBody PostingRequest request) {
        TransferPosting posting = postingService.post(request.transferId(), request.sourceAccountId(),
                request.targetAccountId(), request.amount());
        return PostingResponse.from(posting);
    }

    public record PostingRequest(
            @NotNull UUID transferId,
            @NotNull UUID sourceAccountId,
            @NotNull UUID targetAccountId,
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount) {
    }

    public record PostingResponse(
            UUID transferId,
            UUID sourceAccountId,
            UUID targetAccountId,
            BigDecimal amount,
            String currency,
            Instant postedAt) {

        static PostingResponse from(TransferPosting posting) {
            return new PostingResponse(posting.getTransferId(), posting.getSourceAccountId(),
                    posting.getTargetAccountId(), posting.getAmount(), posting.getCurrency(),
                    posting.getPostedAt());
        }
    }
}
