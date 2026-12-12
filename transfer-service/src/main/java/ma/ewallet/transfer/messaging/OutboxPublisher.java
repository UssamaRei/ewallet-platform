package ma.ewallet.transfer.messaging;

import ma.ewallet.transfer.domain.OutboxEvent;
import ma.ewallet.transfer.domain.OutboxEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Sends outbox events to Kafka. An event is marked published only after Kafka acknowledged it,
 * so a crash or a Kafka outage delays events but never loses them. The price is that an event
 * can be sent twice (at-least-once delivery): consumers deduplicate on the event id.
 */
@Component
public class OutboxPublisher {

    private static final int BATCH_SIZE = 100;
    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final OutboxEventRepository outbox;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;

    public OutboxPublisher(OutboxEventRepository outbox, KafkaTemplate<String, String> kafkaTemplate,
                           @Value("${transfers.topic}") String topic) {
        this.outbox = outbox;
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    @Scheduled(fixedDelayString = "${transfers.outbox-poll-interval-ms}")
    @Transactional
    public void publishPendingEvents() {
        for (OutboxEvent event : outbox.lockNextUnpublished(BATCH_SIZE)) {
            send(event);
            event.markPublished();
        }
    }

    private void send(OutboxEvent event) {
        try {
            kafkaTemplate.send(topic, event.getAggregateId().toString(), event.getPayload())
                    .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing event " + event.getId(), e);
        } catch (ExecutionException | TimeoutException e) {
            // Rolls back the batch: unsent events stay unpublished and are retried on the next poll.
            throw new IllegalStateException("Could not publish event " + event.getId(), e);
        }
    }
}
