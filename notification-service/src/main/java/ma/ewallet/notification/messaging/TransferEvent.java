package ma.ewallet.notification.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * The JSON published by transfer-service on {@code transfer-events}. Each service keeps its own
 * copy of the contract instead of sharing a library, so they can be deployed independently;
 * unknown fields are ignored, so transfer-service can add fields without breaking this consumer.
 * {@code initiatedBy} and {@code targetOwnerId} are the Keycloak ids of the people to notify.
 */
public record TransferEvent(
        UUID eventId,
        String eventType,
        UUID transferId,
        String initiatedBy,
        String targetOwnerId,
        UUID sourceAccountId,
        UUID targetAccountId,
        BigDecimal amount,
        String currency,
        String failureReason,
        Instant occurredAt) {

    public static final String TRANSFER_COMPLETED = "TransferCompleted";
    public static final String TRANSFER_FAILED = "TransferFailed";

    /** Fields every event must have; an event without them can never be processed. */
    public void validate() {
        if (eventId == null || eventType == null || transferId == null
                || sourceAccountId == null || targetAccountId == null || amount == null) {
            throw new InvalidEventException("Transfer event is missing required fields: " + this);
        }
    }
}
