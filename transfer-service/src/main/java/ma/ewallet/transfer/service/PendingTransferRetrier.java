package ma.ewallet.transfer.service;

import ma.ewallet.transfer.domain.Transfer;
import ma.ewallet.transfer.domain.TransferRepository;
import ma.ewallet.transfer.domain.TransferStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Finishes transfers left PENDING because account-service was unreachable, so they never stay
 * stuck even if the client does not retry. Only old ones are picked, to leave in-flight
 * requests alone.
 */
@Component
public class PendingTransferRetrier {

    private final TransferRepository transfers;
    private final TransferService transferService;
    private final Duration retryAfter;

    public PendingTransferRetrier(TransferRepository transfers, TransferService transferService,
                                  @Value("${transfers.retry-after-seconds}") long retryAfterSeconds) {
        this.transfers = transfers;
        this.transferService = transferService;
        this.retryAfter = Duration.ofSeconds(retryAfterSeconds);
    }

    @Scheduled(fixedDelayString = "${transfers.retry-interval-ms}",
               initialDelayString = "${transfers.retry-interval-ms}")
    public void retryPendingTransfers() {
        Instant cutoff = Instant.now().minus(retryAfter);
        for (Transfer transfer : transfers.findTop50ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                TransferStatus.PENDING, cutoff)) {
            transferService.process(transfer.getId());
        }
    }
}
