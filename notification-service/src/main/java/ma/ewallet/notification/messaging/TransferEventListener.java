package ma.ewallet.notification.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.ewallet.notification.service.NotificationService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class TransferEventListener {

    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;

    public TransferEventListener(ObjectMapper objectMapper, NotificationService notificationService) {
        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
    }

    /**
     * The offset is committed only after this method returns, so a crash before the database
     * commit means the event is delivered again: NotificationService skips it if already handled.
     */
    @KafkaListener(topics = "${notifications.topic}")
    public void onTransferEvent(String payload) throws JsonProcessingException {
        TransferEvent event = objectMapper.readValue(payload, TransferEvent.class);
        event.validate();
        notificationService.handle(event);
    }
}
