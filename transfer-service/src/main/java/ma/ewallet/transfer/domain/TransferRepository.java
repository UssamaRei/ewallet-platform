package ma.ewallet.transfer.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransferRepository extends JpaRepository<Transfer, UUID> {

    Optional<Transfer> findByInitiatedByAndIdempotencyKey(String initiatedBy, String idempotencyKey);

    /** Transfers a user sent or received, newest first. */
    List<Transfer> findTop100ByInitiatedByOrTargetOwnerIdOrderByCreatedAtDesc(String initiatedBy,
                                                                              String targetOwnerId);

    List<Transfer> findTop50ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(TransferStatus status,
                                                                          Instant createdBefore);
}
