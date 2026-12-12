package ma.ewallet.transfer.service;

import ma.ewallet.transfer.domain.Transfer;
import ma.ewallet.transfer.domain.TransferStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Published to the {@code transfer-events} Kafka topic. Delivery is at-least-once, so consumers
 * must ignore an {@code eventId} they have already handled.
 */
public record TransferEvent(
        UUID eventId,
        String eventType,
        UUID transferId,
        UUID sourceAccountId,
        UUID targetAccountId,
        BigDecimal amount,
        String currency,
        TransferStatus status,
        String failureReason,
        Instant occurredAt) {

    public static final String TRANSFER_COMPLETED = "TransferCompleted";
    public static final String TRANSFER_FAILED = "TransferFailed";

    static TransferEvent of(UUID eventId, Transfer transfer) {
        String type = transfer.getStatus() == TransferStatus.COMPLETED ? TRANSFER_COMPLETED : TRANSFER_FAILED;
        return new TransferEvent(eventId, type, transfer.getId(), transfer.getSourceAccountId(),
                transfer.getTargetAccountId(), transfer.getAmount(), transfer.getCurrency(),
                transfer.getStatus(), transfer.getFailureReason(), transfer.getUpdatedAt());
    }
}
