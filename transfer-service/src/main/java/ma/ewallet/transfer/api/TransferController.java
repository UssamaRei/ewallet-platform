package ma.ewallet.transfer.api;

import jakarta.validation.Valid;
import ma.ewallet.transfer.api.TransferDtos.TransferRequest;
import ma.ewallet.transfer.api.TransferDtos.TransferResponse;
import ma.ewallet.transfer.service.TransferResult;
import ma.ewallet.transfer.service.TransferService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transfers")
public class TransferController {

    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    /**
     * 201 for a new transfer, 200 when the same Idempotency-Key is sent again (the original
     * transfer is returned, money is not moved twice). Check {@code status} in the body:
     * COMPLETED, FAILED (with a reason) or PENDING (account-service unreachable, retried later).
     */
    @PostMapping
    public ResponseEntity<TransferResponse> create(
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        TransferResult result = transferService.create(idempotencyKey, request.sourceAccountId(),
                request.targetAccountId(), request.amount());
        TransferResponse body = TransferResponse.from(result.transfer());
        if (!result.created()) {
            return ResponseEntity.ok(body);
        }
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(body.id())
                .toUri();
        return ResponseEntity.created(location).body(body);
    }

    @GetMapping("/{id}")
    public TransferResponse get(@PathVariable UUID id) {
        return TransferResponse.from(transferService.get(id));
    }

    /** Transfers sent or received by an account, newest first. */
    @GetMapping
    public List<TransferResponse> listByAccount(@RequestParam UUID accountId) {
        return transferService.listByAccount(accountId).stream()
                .map(TransferResponse::from)
                .toList();
    }
}
