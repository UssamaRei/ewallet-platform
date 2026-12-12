package ma.ewallet.account.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TransferPostingRepository extends JpaRepository<TransferPosting, UUID> {
}
