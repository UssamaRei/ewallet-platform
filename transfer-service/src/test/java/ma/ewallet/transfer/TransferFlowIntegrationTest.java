package ma.ewallet.transfer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.ewallet.transfer.client.AccountClient;
import ma.ewallet.transfer.client.PostingResult;
import ma.ewallet.transfer.domain.OutboxEventRepository;
import ma.ewallet.transfer.domain.TransferStatus;
import ma.ewallet.transfer.service.TransferResult;
import ma.ewallet.transfer.service.TransferService;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.kafka.KafkaContainer;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * End to end inside transfer-service, with real PostgreSQL and Kafka in Docker.
 * Only account-service is mocked.
 */
@SpringBootTest(properties = "transfers.outbox-poll-interval-ms=200")
class TransferFlowIntegrationTest {

    // Started once for the whole JVM and removed by Testcontainers when it exits. Kafka must
    // outlive the Spring context: the producer waits for the broker when the context closes.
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

    @MockBean
    private AccountClient accountClient;

    @Autowired
    private TransferService transferService;

    @Autowired
    private OutboxEventRepository outbox;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void completedTransferIsPublishedToKafka() throws Exception {
        when(accountClient.post(any())).thenReturn(new PostingResult.Posted("MAD", "user-2"));

        TransferResult result = transferService.create("user-1",
                "it-" + UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("75.00"));
        UUID transferId = result.transfer().getId();

        assertThat(result.transfer().getStatus()).isEqualTo(TransferStatus.COMPLETED);
        JsonNode event = objectMapper.readTree(awaitEventFor(transferId).value());
        assertThat(event.get("eventType").asText()).isEqualTo("TransferCompleted");
        assertThat(event.get("amount").decimalValue()).isEqualByComparingTo("75.00");
        assertThat(event.get("currency").asText()).isEqualTo("MAD");
        assertThat(event.get("initiatedBy").asText()).isEqualTo("user-1");
        assertThat(event.get("targetOwnerId").asText()).isEqualTo("user-2");
        await().atMost(Duration.ofSeconds(10)).until(() -> outbox.countByPublishedAtIsNull() == 0);
    }

    @Test
    void concurrentRequestsWithTheSameKeyCreateOneTransfer() throws Exception {
        when(accountClient.post(any())).thenReturn(new PostingResult.Posted("MAD", "user-2"));
        String user = "user-" + UUID.randomUUID();
        String key = "it-" + UUID.randomUUID();
        UUID source = UUID.randomUUID();
        UUID target = UUID.randomUUID();

        List<Callable<TransferResult>> requests = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            requests.add(() -> transferService.create(user, key, source, target, new BigDecimal("10.00")));
        }
        ExecutorService pool = Executors.newFixedThreadPool(5);
        List<UUID> returnedIds = new ArrayList<>();
        int created = 0;
        try {
            for (var future : pool.invokeAll(requests)) {
                TransferResult result = future.get();
                returnedIds.add(result.transfer().getId());
                if (result.created()) {
                    created++;
                }
            }
        } finally {
            pool.shutdown();
        }

        assertThat(created).isEqualTo(1);
        assertThat(returnedIds).containsOnly(returnedIds.get(0));
        assertThat(transferService.listForUser(user)).hasSize(1);
    }

    private ConsumerRecord<String, String> awaitEventFor(UUID transferId) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (var consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of("transfer-events"));
            List<ConsumerRecord<String, String>> received = new ArrayList<>();
            await().atMost(Duration.ofSeconds(20)).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(received::add);
                return received.stream().anyMatch(r -> r.key().equals(transferId.toString()));
            });
            return received.stream().filter(r -> r.key().equals(transferId.toString())).findFirst().orElseThrow();
        }
    }
}
