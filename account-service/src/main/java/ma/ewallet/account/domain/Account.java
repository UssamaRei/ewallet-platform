package ma.ewallet.account.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A wallet account. All balance changes go through {@link #credit} and {@link #debit},
 * so the business rules (positive amounts, no overdraft, active account) live in one place.
 * The {@code version} column gives optimistic locking: two concurrent updates of the same
 * account cannot both succeed silently.
 */
@Entity
@Table(name = "accounts")
public class Account {

    private static final int SCALE = 2;

    @Id
    private UUID id;

    @Column(name = "account_number", nullable = false, unique = true, length = 24)
    private String accountNumber;

    @Column(name = "owner_id", nullable = false, length = 64)
    private String ownerId;

    @Column(name = "owner_name", nullable = false, length = 100)
    private String ownerName;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AccountStatus status;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Account() {
        // for JPA
    }

    public static Account open(String ownerId, String ownerName, String currency, String accountNumber) {
        Account account = new Account();
        account.id = UUID.randomUUID();
        account.ownerId = Objects.requireNonNull(ownerId, "ownerId");
        account.ownerName = Objects.requireNonNull(ownerName, "ownerName");
        account.currency = Objects.requireNonNull(currency, "currency");
        account.accountNumber = Objects.requireNonNull(accountNumber, "accountNumber");
        account.balance = BigDecimal.ZERO.setScale(SCALE);
        account.status = AccountStatus.ACTIVE;
        account.createdAt = Instant.now();
        return account;
    }

    public void credit(BigDecimal amount) {
        requireActive();
        BigDecimal value = requirePositive(amount);
        balance = balance.add(value);
    }

    public void debit(BigDecimal amount) {
        requireActive();
        BigDecimal value = requirePositive(amount);
        if (balance.compareTo(value) < 0) {
            throw new InsufficientFundsException(id, balance, value);
        }
        balance = balance.subtract(value);
    }

    public void freeze() {
        if (status == AccountStatus.CLOSED) {
            throw new AccountNotActiveException(id, status);
        }
        status = AccountStatus.FROZEN;
    }

    public void activate() {
        if (status == AccountStatus.CLOSED) {
            throw new AccountNotActiveException(id, status);
        }
        status = AccountStatus.ACTIVE;
    }

    public boolean isOwnedBy(String userId) {
        return ownerId.equals(userId);
    }

    private void requireActive() {
        if (status != AccountStatus.ACTIVE) {
            throw new AccountNotActiveException(id, status);
        }
    }

    private static BigDecimal requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new InvalidAmountException("Amount must be greater than zero");
        }
        if (amount.stripTrailingZeros().scale() > SCALE) {
            throw new InvalidAmountException("Amount cannot have more than " + SCALE + " decimal places");
        }
        return amount.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    public UUID getId() {
        return id;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
