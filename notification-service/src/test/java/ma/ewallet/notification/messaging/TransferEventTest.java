package ma.ewallet.notification.messaging;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferEventTest {

    @Test
    void completeEventIsValid() {
        TransferEvent event = new TransferEvent(UUID.randomUUID(), TransferEvent.TRANSFER_COMPLETED,
                UUID.randomUUID(), "user-1", "user-2", UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN, "MAD", null, Instant.now());

        assertThatCode(event::validate).doesNotThrowAnyException();
    }

    @Test
    void eventWithoutIdIsInvalid() {
        TransferEvent event = new TransferEvent(null, TransferEvent.TRANSFER_COMPLETED,
                UUID.randomUUID(), "user-1", "user-2", UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN, "MAD", null, Instant.now());

        assertThatThrownBy(event::validate).isInstanceOf(InvalidEventException.class);
    }
}
