package ma.ewallet.transfer.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferTest {

    private final UUID source = UUID.randomUUID();
    private final UUID target = UUID.randomUUID();

    @Test
    void newTransferIsPending() {
        Transfer transfer = Transfer.request("key-1", source, target, new BigDecimal("12.5"));

        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.PENDING);
        assertThat(transfer.getAmount()).isEqualByComparingTo("12.50");
        assertThat(transfer.getCurrency()).isNull();
    }

    @Test
    void transferToSameAccountIsRejected() {
        assertThatThrownBy(() -> Transfer.request("key-1", source, source, BigDecimal.TEN))
                .isInstanceOf(InvalidTransferException.class);
    }

    @Test
    void blankOrTooLongIdempotencyKeyIsRejected() {
        assertThatThrownBy(() -> Transfer.request(" ", source, target, BigDecimal.TEN))
                .isInstanceOf(InvalidTransferException.class);
        assertThatThrownBy(() -> Transfer.request("k".repeat(65), source, target, BigDecimal.TEN))
                .isInstanceOf(InvalidTransferException.class);
    }

    @Test
    void invalidAmountsAreRejected() {
        assertThatThrownBy(() -> Transfer.request("key-1", source, target, BigDecimal.ZERO))
                .isInstanceOf(InvalidTransferException.class);
        assertThatThrownBy(() -> Transfer.request("key-1", source, target, new BigDecimal("1.001")))
                .isInstanceOf(InvalidTransferException.class);
    }

    @Test
    void matchesComparesAmountsByValue() {
        Transfer transfer = Transfer.request("key-1", source, target, new BigDecimal("10"));

        assertThat(transfer.matches(source, target, new BigDecimal("10.00"))).isTrue();
        assertThat(transfer.matches(source, target, new BigDecimal("10.01"))).isFalse();
        assertThat(transfer.matches(target, source, new BigDecimal("10"))).isFalse();
    }

    @Test
    void aFinishedTransferCannotChangeAgain() {
        Transfer transfer = Transfer.request("key-1", source, target, BigDecimal.TEN);
        transfer.complete("MAD");

        assertThat(transfer.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThatThrownBy(() -> transfer.fail("late failure")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void longFailureReasonsAreTruncatedToFitTheColumn() {
        Transfer transfer = Transfer.request("key-1", source, target, BigDecimal.TEN);
        transfer.fail("x".repeat(300));

        assertThat(transfer.getFailureReason()).hasSize(255);
    }
}
