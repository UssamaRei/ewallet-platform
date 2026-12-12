package ma.ewallet.account.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.ewallet.account.domain.Account;
import ma.ewallet.account.domain.AccountStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class AccountDtos {

    private AccountDtos() {
    }

    public record OpenAccountRequest(
            @NotBlank @Size(max = 64) String ownerId,
            @NotBlank @Size(max = 100) String ownerName,
            @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO code, e.g. MAD") String currency) {
    }

    public record MoneyRequest(
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount) {
    }

    public record AccountResponse(
            UUID id,
            String accountNumber,
            String ownerId,
            String ownerName,
            String currency,
            BigDecimal balance,
            AccountStatus status,
            Instant createdAt) {

        public static AccountResponse from(Account account) {
            return new AccountResponse(
                    account.getId(),
                    account.getAccountNumber(),
                    account.getOwnerId(),
                    account.getOwnerName(),
                    account.getCurrency(),
                    account.getBalance(),
                    account.getStatus(),
                    account.getCreatedAt());
        }
    }
}
