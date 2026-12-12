package ma.ewallet.account.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Record of a transfer that was applied to the balances (debit + credit). */
@Entity
@Table(name = "transfer_postings")
public class TransferPosting {

    @Id
    @Column(name = "transfer_id")
    private UUID transferId;

    @Column(name = "source_account_id", nullable = false)
    private UUID sourceAccountId;

    @Column(name = "target_account_id", nullable = false)
    private UUID targetAccountId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "posted_at", nullable = false, updatable = false)
    private Instant postedAt;

    protected TransferPosting() {
        // for JPA
    }

    public TransferPosting(UUID transferId, UUID sourceAccountId, UUID targetAccountId,
                           BigDecimal amount, String currency) {
        this.transferId = transferId;
        this.sourceAccountId = sourceAccountId;
        this.targetAccountId = targetAccountId;
        this.amount = amount;
        this.currency = currency;
        this.postedAt = Instant.now();
    }

    /** True if a replayed request describes the same transfer as the one already posted. */
    public boolean matches(UUID sourceAccountId, UUID targetAccountId, BigDecimal amount) {
        return this.sourceAccountId.equals(sourceAccountId)
                && this.targetAccountId.equals(targetAccountId)
                && this.amount.compareTo(amount) == 0;
    }

    public UUID getTransferId() {
        return transferId;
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

    public Instant getPostedAt() {
        return postedAt;
    }
}
