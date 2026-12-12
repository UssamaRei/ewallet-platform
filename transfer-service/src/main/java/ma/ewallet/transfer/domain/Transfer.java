package ma.ewallet.transfer.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A request to move money from one account to another. It starts PENDING and ends
 * COMPLETED or FAILED exactly once; the {@code version} column stops two concurrent
 * attempts from both finishing it.
 */
@Entity
@Table(name = "transfers")
public class Transfer {

    private static final int SCALE = 2;
    private static final int MAX_REASON_LENGTH = 255;
    private static final int MAX_KEY_LENGTH = 64;

    @Id
    private UUID id;

    /** Keycloak id of the user who asked for the transfer. Idempotency keys are unique per user. */
    @Column(name = "initiated_by", nullable = false, length = 64)
    private String initiatedBy;

    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    @Column(name = "source_account_id", nullable = false)
    private UUID sourceAccountId;

    @Column(name = "target_account_id", nullable = false)
    private UUID targetAccountId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    /** Known once account-service has posted the transfer. */
    @Column(length = 3)
    private String currency;

    /** Known once account-service has posted the transfer: used to notify the receiver. */
    @Column(name = "target_owner_id", length = 64)
    private String targetOwnerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TransferStatus status;

    @Column(name = "failure_reason")
    private String failureReason;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Transfer() {
        // for JPA
    }

    public static Transfer request(String initiatedBy, String idempotencyKey, UUID sourceAccountId,
                                   UUID targetAccountId, BigDecimal amount) {
        Objects.requireNonNull(initiatedBy, "initiatedBy");
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > MAX_KEY_LENGTH) {
            throw new InvalidTransferException("Idempotency-Key must be 1 to " + MAX_KEY_LENGTH + " characters");
        }
        Objects.requireNonNull(sourceAccountId, "sourceAccountId");
        Objects.requireNonNull(targetAccountId, "targetAccountId");
        if (sourceAccountId.equals(targetAccountId)) {
            throw new InvalidTransferException("Source and target accounts must be different");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new InvalidTransferException("Amount must be greater than zero");
        }
        if (amount.stripTrailingZeros().scale() > SCALE) {
            throw new InvalidTransferException("Amount cannot have more than " + SCALE + " decimal places");
        }
        Transfer transfer = new Transfer();
        transfer.id = UUID.randomUUID();
        transfer.initiatedBy = initiatedBy;
        transfer.idempotencyKey = idempotencyKey;
        transfer.sourceAccountId = sourceAccountId;
        transfer.targetAccountId = targetAccountId;
        transfer.amount = amount.setScale(SCALE);
        transfer.status = TransferStatus.PENDING;
        transfer.createdAt = Instant.now();
        transfer.updatedAt = transfer.createdAt;
        return transfer;
    }

    /** True if a retried request (same idempotency key) asks for the same transfer. */
    public boolean matches(UUID sourceAccountId, UUID targetAccountId, BigDecimal amount) {
        return this.sourceAccountId.equals(sourceAccountId)
                && this.targetAccountId.equals(targetAccountId)
                && amount != null
                && this.amount.compareTo(amount) == 0;
    }

    public void complete(String currency, String targetOwnerId) {
        requirePending();
        this.currency = Objects.requireNonNull(currency, "currency");
        this.targetOwnerId = targetOwnerId;
        this.status = TransferStatus.COMPLETED;
        this.updatedAt = Instant.now();
    }

    public void fail(String reason) {
        requirePending();
        this.failureReason = reason == null || reason.length() <= MAX_REASON_LENGTH
                ? reason
                : reason.substring(0, MAX_REASON_LENGTH);
        this.status = TransferStatus.FAILED;
        this.updatedAt = Instant.now();
    }

    /** The sender, the receiver and admins may see a transfer. */
    public boolean isVisibleTo(String userId, boolean admin) {
        return admin || initiatedBy.equals(userId) || userId.equals(targetOwnerId);
    }

    public boolean isPending() {
        return status == TransferStatus.PENDING;
    }

    private void requirePending() {
        if (!isPending()) {
            throw new IllegalStateException("Transfer " + id + " is already " + status);
        }
    }

    public UUID getId() {
        return id;
    }

    public String getInitiatedBy() {
        return initiatedBy;
    }

    public String getTargetOwnerId() {
        return targetOwnerId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public UUID getSourceAccountId() {
        return sourceAccountId;
    }

    public UUID getTargetAccountId() {
        return targetAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
