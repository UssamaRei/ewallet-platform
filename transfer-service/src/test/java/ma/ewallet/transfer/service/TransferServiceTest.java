package ma.ewallet.transfer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import ma.ewallet.transfer.client.AccountClient;
import ma.ewallet.transfer.client.AccountServiceUnavailableException;
import ma.ewallet.transfer.client.PostingResult;
import ma.ewallet.transfer.domain.IdempotencyKeyConflictException;
import ma.ewallet.transfer.domain.OutboxEvent;
import ma.ewallet.transfer.domain.OutboxEventRepository;
import ma.ewallet.transfer.domain.Transfer;
import ma.ewallet.transfer.domain.TransferRepository;
import ma.ewallet.transfer.domain.TransferStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    private TransferRepository transfers;

    @Mock
    private OutboxEventRepository outbox;

    @Mock
    private AccountClient accountClient;

    private TransferService service;

    private final UUID source = UUID.randomUUID();
    private final UUID target = UUID.randomUUID();
    private final BigDecimal amount = new BigDecimal("50.00");

    @BeforeEach
    void setUp() {
        // A template over a mock transaction manager just runs the callback: enough for unit tests.
        TransactionTemplate transaction = new TransactionTemplate(mock(PlatformTransactionManager.class));
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        service = new TransferService(transfers, outbox, accountClient, transaction, objectMapper);
    }

    @Test
    void newTransferIsCompletedAndAnEventIsWrittenToTheOutbox() {
        when(transfers.findByInitiatedByAndIdempotencyKey("user-1", "key-1")).thenReturn(Optional.empty());
        Transfer[] saved = new Transfer[1];
        when(transfers.saveAndFlush(any(Transfer.class))).thenAnswer(inv -> saved[0] = inv.getArgument(0));
        when(transfers.findById(any())).thenAnswer(inv -> Optional.of(saved[0]));
        when(accountClient.post(any())).thenReturn(new PostingResult.Posted("MAD", "user-2"));

        TransferResult result = service.create("user-1", "key-1", source, target, amount);

        assertThat(result.created()).isTrue();
        assertThat(result.transfer().getStatus()).isEqualTo(TransferStatus.COMPLETED);
        assertThat(result.transfer().getCurrency()).isEqualTo("MAD");
        ArgumentCaptor<OutboxEvent> event = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outbox).save(event.capture());
        assertThat(event.getValue().getEventType()).isEqualTo(TransferEvent.TRANSFER_COMPLETED);
        assertThat(event.getValue().getPayload()).contains(result.transfer().getId().toString());
    }

    @Test
    void rejectedTransferFailsWithTheReason() {
        when(transfers.findByInitiatedByAndIdempotencyKey("user-1", "key-1")).thenReturn(Optional.empty());
        Transfer[] saved = new Transfer[1];
        when(transfers.saveAndFlush(any(Transfer.class))).thenAnswer(inv -> saved[0] = inv.getArgument(0));
        when(transfers.findById(any())).thenAnswer(inv -> Optional.of(saved[0]));
        when(accountClient.post(any())).thenReturn(new PostingResult.Rejected("Insufficient funds"));

        TransferResult result = service.create("user-1", "key-1", source, target, amount);

        assertThat(result.transfer().getStatus()).isEqualTo(TransferStatus.FAILED);
        assertThat(result.transfer().getFailureReason()).isEqualTo("Insufficient funds");
        verify(outbox).save(any(OutboxEvent.class));
    }

    @Test
    void sameKeyReturnsTheExistingTransferWithoutCallingAccountServiceAgain() {
        Transfer completed = Transfer.request("user-1", "key-1", source, target, amount);
        completed.complete("MAD", "user-2");
        when(transfers.findByInitiatedByAndIdempotencyKey("user-1", "key-1")).thenReturn(Optional.of(completed));

        TransferResult result = service.create("user-1", "key-1", source, target, amount);

        assertThat(result.created()).isFalse();
        assertThat(result.transfer()).isSameAs(completed);
        verify(accountClient, never()).post(any());
    }

    @Test
    void sameKeyForADifferentTransferIsRejected() {
        Transfer existing = Transfer.request("user-1", "key-1", source, target, amount);
        when(transfers.findByInitiatedByAndIdempotencyKey("user-1", "key-1")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.create("user-1", "key-1", source, target, new BigDecimal("99.00")))
                .isInstanceOf(IdempotencyKeyConflictException.class);
    }

    @Test
    void unreachableAccountServiceLeavesTheTransferPendingWithoutEvent() {
        when(transfers.findByInitiatedByAndIdempotencyKey("user-1", "key-1")).thenReturn(Optional.empty());
        Transfer[] saved = new Transfer[1];
        when(transfers.saveAndFlush(any(Transfer.class))).thenAnswer(inv -> saved[0] = inv.getArgument(0));
        when(transfers.findById(any())).thenAnswer(inv -> Optional.of(saved[0]));
        when(accountClient.post(any())).thenThrow(new AccountServiceUnavailableException("down"));

        TransferResult result = service.create("user-1", "key-1", source, target, amount);

        assertThat(result.transfer().getStatus()).isEqualTo(TransferStatus.PENDING);
        verify(outbox, never()).save(any());
    }

    @Test
    void retryingAPendingTransferFinishesIt() {
        Transfer pending = Transfer.request("user-1", "key-1", source, target, amount);
        when(transfers.findByInitiatedByAndIdempotencyKey("user-1", "key-1")).thenReturn(Optional.of(pending));
        when(transfers.findById(pending.getId())).thenReturn(Optional.of(pending));
        when(accountClient.post(pending)).thenReturn(new PostingResult.Posted("MAD", "user-2"));

        TransferResult result = service.create("user-1", "key-1", source, target, amount);

        assertThat(result.created()).isFalse();
        assertThat(result.transfer().getStatus()).isEqualTo(TransferStatus.COMPLETED);
    }
}
