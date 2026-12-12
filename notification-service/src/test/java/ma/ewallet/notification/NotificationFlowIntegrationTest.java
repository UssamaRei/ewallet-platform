package ma.ewallet.notification;

import ma.ewallet.notification.domain.NotificationRepository;
import ma.ewallet.notification.domain.NotificationType;
import ma.ewallet.notification.domain.ProcessedEventRepository;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** Publishes real JSON events to Kafka and checks what the running consumer does with them. */
@SpringBootTest
class NotificationFlowIntegrationTest {

    // Singleton containers: they outlive the Spring context, see TransferFlowIntegrationTest.
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    static KafkaContainer kafka = new KafkaContainer("apache/kafka:3.8.1");

    static {
        postgres.start();
        kafka.start();
    }

    @DynamicPropertySource
    static void kafkaProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private NotificationRepository notifications;

    @Autowired
    private ProcessedEventRepository processedEvents;

    @Test
    void completedTransferCreatesTwoNotificationsEvenIfDeliveredTwice() throws Exception {
        UUID eventId = UUID.randomUUID();
        String sender = "user-" + UUID.randomUUID();
        String receiver = "user-" + UUID.randomUUID();
        String payload = """
                {"eventId": "%s", "eventType": "TransferCompleted", "transferId": "%s",
                 "initiatedBy": "%s", "targetOwnerId": "%s",
                 "sourceAccountId": "%s", "targetAccountId": "%s", "amount": 40.00,
                 "currency": "MAD", "status": "COMPLETED", "occurredAt": "2026-12-12T10:00:00Z"}
                """.formatted(eventId, UUID.randomUUID(), sender, receiver, UUID.randomUUID(), UUID.randomUUID());

        // At-least-once delivery: the same event can arrive twice.
        kafkaTemplate.send("transfer-events", eventId.toString(), payload).get();
        kafkaTemplate.send("transfer-events", eventId.toString(), payload).get();

        await().atMost(Duration.ofSeconds(20)).until(() -> processedEvents.existsById(eventId));
        // Leave time for the duplicate to be consumed, then check it changed nothing.
        Thread.sleep(2000);
        assertThat(notifications.findTop50ByOwnerIdOrderByCreatedAtDesc(sender))
                .singleElement()
                .satisfies(n -> assertThat(n.getType()).isEqualTo(NotificationType.TRANSFER_SENT));
        assertThat(notifications.findTop50ByOwnerIdOrderByCreatedAtDesc(receiver))
                .singleElement()
                .satisfies(n -> assertThat(n.getMessage()).startsWith("You received 40.00 MAD"));
    }

    @Test
    void malformedEventGoesToTheDeadLetterTopic() throws Exception {
        String key = "broken-" + UUID.randomUUID();
        kafkaTemplate.send("transfer-events", key, "{not valid json").get();

        ConsumerRecord<String, String> deadLetter = awaitRecord("transfer-events.DLT", key);
        assertThat(deadLetter.value()).isEqualTo("{not valid json");
    }

    private ConsumerRecord<String, String> awaitRecord(String topic, String key) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (var consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            List<ConsumerRecord<String, String>> received = new ArrayList<>();
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(received::add);
                return received.stream().anyMatch(r -> key.equals(r.key()));
            });
            return received.stream().filter(r -> key.equals(r.key())).findFirst().orElseThrow();
        }
    }
}
