package ma.ewallet.transfer.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.ewallet.transfer.client.AccountClient;
import ma.ewallet.transfer.client.AccountServiceUnavailableException;
import ma.ewallet.transfer.client.PostingResult;
import ma.ewallet.transfer.domain.IdempotencyKeyConflictException;
import ma.ewallet.transfer.domain.OutboxEvent;
import ma.ewallet.transfer.domain.OutboxEventRepository;
import ma.ewallet.transfer.domain.Transfer;
import ma.ewallet.transfer.domain.TransferNotFoundException;
import ma.ewallet.transfer.domain.TransferRepository;
import ma.ewallet.transfer.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Runs a transfer in three steps, so no database transaction stays open during the HTTP call:
 * <ol>
 *   <li>save the transfer as PENDING (the unique idempotency key blocks duplicates);</li>
 *   <li>ask account-service to move the money;</li>
 *   <li>save the outcome and its outbox event in one transaction.</li>
 * </ol>
 * If step 2 fails because account-service is unreachable, the transfer stays PENDING and is
 * processed again later; account-service ignores a transfer it already applied, so a retry is safe.
 */
@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);

    private final TransferRepository transfers;
    private final OutboxEventRepository outbox;
    private final AccountClient accountClient;
    private final TransactionTemplate transaction;
    private final ObjectMapper objectMapper;

    public TransferService(TransferRepository transfers, OutboxEventRepository outbox,
                           AccountClient accountClient, TransactionTemplate transaction,
                           ObjectMapper objectMapper) {
        this.transfers = transfers;
        this.outbox = outbox;
        this.accountClient = accountClient;
        this.transaction = transaction;
        this.objectMapper = objectMapper;
    }

    /**
     * @param userId the logged-in user; account-service checks that they own the source account
     */
    public TransferResult create(String userId, String idempotencyKey, UUID sourceId, UUID targetId,
                                 BigDecimal amount) {
        var existing = transfers.findByInitiatedByAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), idempotencyKey, sourceId, targetId, amount);
        }

        Transfer transfer = Transfer.request(userId, idempotencyKey, sourceId, targetId, amount);
        try {
            transaction.executeWithoutResult(status -> transfers.saveAndFlush(transfer));
        } catch (DataIntegrityViolationException e) {
            // A concurrent request with the same key inserted first: behave like a retry of it.
            Transfer winner = transfers.findByInitiatedByAndIdempotencyKey(userId, idempotencyKey)
                    .orElseThrow(() -> e);
            return replay(winner, idempotencyKey, sourceId, targetId, amount);
        }
        return new TransferResult(process(transfer.getId()), true);
    }

    /** Moves the money for a PENDING transfer and records the outcome. No-op once it is finished. */
    public Transfer process(UUID transferId) {
        Transfer transfer = get(transferId);
        if (!transfer.isPending()) {
            return transfer;
        }

        PostingResult result;
        try {
            result = accountClient.post(transfer);
        } catch (AccountServiceUnavailableException e) {
            log.warn("Transfer {} left PENDING, will retry: {}", transferId, e.getMessage());
            return transfer;
        }

        try {
            return transaction.execute(status -> recordOutcome(transferId, result));
        } catch (ObjectOptimisticLockingFailureException e) {
            // Another thread (a client retry or the retry job) recorded the outcome first.
            return get(transferId);
        }
    }

    /** A transfer the user sent or received (admins see all). Others get a 404, as if it did not exist. */
    public Transfer get(CurrentUser user, UUID transferId) {
        Transfer transfer = get(transferId);
        if (!transfer.isVisibleTo(user.id(), user.admin())) {
            throw new TransferNotFoundException(transferId);
        }
        return transfer;
    }

    /** The 100 latest transfers the user sent or received. */
    public List<Transfer> listForUser(String userId) {
        return transfers.findTop100ByInitiatedByOrTargetOwnerIdOrderByCreatedAtDesc(userId, userId);
    }

    private Transfer get(UUID transferId) {
        return transfers.findById(transferId).orElseThrow(() -> new TransferNotFoundException(transferId));
    }

    private TransferResult replay(Transfer transfer, String idempotencyKey,
                                  UUID sourceId, UUID targetId, BigDecimal amount) {
        if (!transfer.matches(sourceId, targetId, amount)) {
            throw new IdempotencyKeyConflictException(idempotencyKey);
        }
        Transfer current = transfer.isPending() ? process(transfer.getId()) : transfer;
        return new TransferResult(current, false);
    }

    private Transfer recordOutcome(UUID transferId, PostingResult result) {
        Transfer transfer = get(transferId);
        if (!transfer.isPending()) {
            return transfer;
        }
        switch (result) {
            case PostingResult.Posted posted -> transfer.complete(posted.currency(), posted.targetOwnerId());
            case PostingResult.Rejected rejected -> transfer.fail(rejected.reason());
        }
        TransferEvent event = TransferEvent.of(UUID.randomUUID(), transfer);
        outbox.save(new OutboxEvent(event.eventId(), transfer.getId(), event.eventType(), toJson(event)));
        return transfer; // managed entity: JPA writes the change when the transaction commits
    }

    private String toJson(TransferEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize " + event, e);
        }
    }
}
