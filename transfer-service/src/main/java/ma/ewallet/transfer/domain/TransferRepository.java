package ma.ewallet.transfer.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransferRepository extends JpaRepository<Transfer, UUID> {

    Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

    List<Transfer> findBySourceAccountIdOrTargetAccountIdOrderByCreatedAtDesc(UUID sourceAccountId,
                                                                             UUID targetAccountId);

    List<Transfer> findTop50ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(TransferStatus status,
                                                                          Instant createdBefore);
}
