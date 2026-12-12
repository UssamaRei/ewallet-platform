package ma.ewallet.account.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import ma.ewallet.account.service.TransferPostingService;
import ma.ewallet.account.service.TransferPostingService.PostedTransfer;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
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

    /** Idempotent: posting the same transferId again changes nothing and returns the same answer. */
    @PostMapping
    public PostedTransfer post(@Valid @RequestBody PostingRequest request) {
        return postingService.post(request.transferId(), request.initiatedBy(), request.sourceAccountId(),
                request.targetAccountId(), request.amount());
    }

    /**
     * @param initiatedBy the user who asked for the transfer. transfer-service is trusted to pass it
     *                    (only it holds the transfer-poster role); account-service checks ownership.
     */
    public record PostingRequest(
            @NotNull UUID transferId,
            @NotBlank String initiatedBy,
            @NotNull UUID sourceAccountId,
            @NotNull UUID targetAccountId,
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount) {
    }
}
