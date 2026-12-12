package ma.ewallet.transfer.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import ma.ewallet.transfer.domain.Transfer;
import ma.ewallet.transfer.domain.TransferStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class TransferDtos {

    private TransferDtos() {
    }

    public record TransferRequest(
            @NotNull UUID sourceAccountId,
            @NotNull UUID targetAccountId,
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount) {
    }

    public record TransferResponse(
            UUID id,
            UUID sourceAccountId,
            UUID targetAccountId,
            BigDecimal amount,
            String currency,
            TransferStatus status,
            String failureReason,
            Instant createdAt,
            Instant updatedAt) {

        public static TransferResponse from(Transfer transfer) {
            return new TransferResponse(transfer.getId(), transfer.getSourceAccountId(),
                    transfer.getTargetAccountId(), transfer.getAmount(), transfer.getCurrency(),
                    transfer.getStatus(), transfer.getFailureReason(), transfer.getCreatedAt(),
                    transfer.getUpdatedAt());
        }
    }
}
