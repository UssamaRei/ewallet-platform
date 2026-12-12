package ma.ewallet.notification.service;

import ma.ewallet.notification.domain.Notification;
import ma.ewallet.notification.domain.NotificationRepository;
import ma.ewallet.notification.domain.NotificationType;
import ma.ewallet.notification.domain.ProcessedEvent;
import ma.ewallet.notification.domain.ProcessedEventRepository;
import ma.ewallet.notification.messaging.TransferEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notifications;

    @Mock
    private ProcessedEventRepository processedEvents;

    @InjectMocks
    private NotificationService service;

    @Captor
    private ArgumentCaptor<List<Notification>> saved;

    private final UUID source = UUID.fromString("11111111-0000-0000-0000-000000000000");
    private final UUID target = UUID.fromString("22222222-0000-0000-0000-000000000000");

    @Test
    void completedTransferNotifiesSenderAndReceiver() {
        TransferEvent event = event(TransferEvent.TRANSFER_COMPLETED, "MAD", null);
        when(processedEvents.existsById(event.eventId())).thenReturn(false);

        assertThat(service.handle(event)).isTrue();

        verify(notifications).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Notification::getOwnerId, Notification::getAccountId,
                        Notification::getType)
                .containsExactly(
                        tuple("user-1", source, NotificationType.TRANSFER_SENT),
                        tuple("user-2", target, NotificationType.TRANSFER_RECEIVED));
        assertThat(saved.getValue().get(0).getMessage()).isEqualTo("You sent 40.00 MAD to account 22222222.");
        assertThat(saved.getValue().get(1).getMessage()).isEqualTo("You received 40.00 MAD from account 11111111.");
        verify(processedEvents).save(any(ProcessedEvent.class));
    }

    @Test
    void failedTransferNotifiesOnlyTheSenderWithTheReason() {
        TransferEvent event = event(TransferEvent.TRANSFER_FAILED, null, "Insufficient funds");
        when(processedEvents.existsById(event.eventId())).thenReturn(false);

        service.handle(event);

        verify(notifications).saveAll(saved.capture());
        assertThat(saved.getValue()).singleElement().satisfies(notification -> {
            assertThat(notification.getOwnerId()).isEqualTo("user-1");
            assertThat(notification.getAccountId()).isEqualTo(source);
            assertThat(notification.getType()).isEqualTo(NotificationType.TRANSFER_FAILED);
            assertThat(notification.getMessage()).endsWith("failed: Insufficient funds");
        });
    }

    @Test
    void redeliveredEventIsSkipped() {
        TransferEvent event = event(TransferEvent.TRANSFER_COMPLETED, "MAD", null);
        when(processedEvents.existsById(event.eventId())).thenReturn(true);

        assertThat(service.handle(event)).isFalse();

        verify(notifications, never()).saveAll(any());
        verify(processedEvents, never()).save(any());
    }

    @Test
    void unknownEventTypeIsMarkedProcessedWithoutNotifications() {
        TransferEvent event = event("TransferReversed", "MAD", null);
        when(processedEvents.existsById(event.eventId())).thenReturn(false);

        service.handle(event);

        verify(notifications).saveAll(saved.capture());
        assertThat(saved.getValue()).isEmpty();
        verify(processedEvents).save(any(ProcessedEvent.class));
    }

    private TransferEvent event(String type, String currency, String failureReason) {
        return new TransferEvent(UUID.randomUUID(), type, UUID.randomUUID(), "user-1", "user-2", source, target,
                new BigDecimal("40.00"), currency, failureReason, Instant.now());
    }
}
