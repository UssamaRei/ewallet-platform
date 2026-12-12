package ma.ewallet.transfer.domain;

/** The client reused an Idempotency-Key for a different transfer. */
public class IdempotencyKeyConflictException extends RuntimeException {

    public IdempotencyKeyConflictException(String idempotencyKey) {
        super("Idempotency-Key '" + idempotencyKey + "' was already used for a different transfer");
    }
}
