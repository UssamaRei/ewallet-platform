package ma.ewallet.notification.service;

import ma.ewallet.notification.domain.Notification;
import ma.ewallet.notification.domain.NotificationRepository;
import ma.ewallet.notification.domain.NotificationType;
import ma.ewallet.notification.domain.ProcessedEvent;
import ma.ewallet.notification.domain.ProcessedEventRepository;
import ma.ewallet.notification.messaging.TransferEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final ProcessedEventRepository processedEvents;

    public NotificationService(NotificationRepository notifications, ProcessedEventRepository processedEvents) {
        this.notifications = notifications;
        this.processedEvents = processedEvents;
    }

    /**
     * Creates the notifications for an event and marks it processed, in one transaction.
     *
     * @return false if the event was already handled (a Kafka redelivery), true otherwise
     */
    @Transactional
    public boolean handle(TransferEvent event) {
        if (processedEvents.existsById(event.eventId())) {
            log.info("Skipping event {}: already processed", event.eventId());
            return false;
        }
        notifications.saveAll(notificationsFor(event));
        // If two copies race past the check above, this insert fails for one of them
        // (primary key) and its whole transaction is rolled back.
        processedEvents.save(new ProcessedEvent(event.eventId()));
        return true;
    }

    @Transactional(readOnly = true)
    public List<Notification> listForUser(String userId) {
        return notifications.findTop50ByOwnerIdOrderByCreatedAtDesc(userId);
    }

    private List<Notification> notificationsFor(TransferEvent event) {
        String amount = format(event.amount(), event.currency());
        return switch (event.eventType()) {
            case TransferEvent.TRANSFER_COMPLETED -> List.of(
                    new Notification(event.initiatedBy(), event.sourceAccountId(), event.transferId(),
                            NotificationType.TRANSFER_SENT,
                            "You sent " + amount + " to account " + shortId(event.targetAccountId()) + "."),
                    new Notification(event.targetOwnerId(), event.targetAccountId(), event.transferId(),
                            NotificationType.TRANSFER_RECEIVED,
                            "You received " + amount + " from account " + shortId(event.sourceAccountId()) + "."));
            case TransferEvent.TRANSFER_FAILED -> List.of(
                    new Notification(event.initiatedBy(), event.sourceAccountId(), event.transferId(),
                            NotificationType.TRANSFER_FAILED,
                            "Your transfer of " + amount + " to account " + shortId(event.targetAccountId())
                                    + " failed: " + event.failureReason()));
            default -> {
                // A newer event type this version does not know: ignore it rather than fail.
                log.warn("Ignoring unknown event type {} ({})", event.eventType(), event.eventId());
                yield List.of();
            }
        };
    }

    private static String format(BigDecimal amount, String currency) {
        String value = amount.setScale(2, RoundingMode.HALF_EVEN).toPlainString();
        return currency == null ? value : value + " " + currency;
    }

    /** First block of the UUID: enough for a person to recognise the account. */
    private static String shortId(UUID id) {
        return id.toString().substring(0, 8);
    }
}
