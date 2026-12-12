package ma.ewallet.account.service;

import ma.ewallet.account.domain.Account;
import ma.ewallet.account.domain.AccountNotFoundException;
import ma.ewallet.account.domain.AccountRepository;
import ma.ewallet.account.domain.CurrencyMismatchException;
import ma.ewallet.account.domain.InvalidTransferException;
import ma.ewallet.account.domain.TransferPosting;
import ma.ewallet.account.domain.TransferPostingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Moves money between two accounts for transfer-service. The debit, the credit and the
 * posting record are saved in one local transaction: either all happen or none does.
 */
@Service
public class TransferPostingService {

    private final AccountRepository accountRepository;
    private final TransferPostingRepository postingRepository;

    public TransferPostingService(AccountRepository accountRepository,
                                  TransferPostingRepository postingRepository) {
        this.accountRepository = accountRepository;
        this.postingRepository = postingRepository;
    }

    @Transactional
    public TransferPosting post(UUID transferId, UUID sourceId, UUID targetId, BigDecimal amount) {
        if (sourceId.equals(targetId)) {
            throw new InvalidTransferException("Source and target accounts must be different");
        }
        Map<UUID, Account> accounts = lockAccounts(sourceId, targetId);

        // Checked after taking the locks: a concurrent retry of the same transfer waits above,
        // then sees the posting committed by the first request instead of applying it again.
        var existing = postingRepository.findById(transferId);
        if (existing.isPresent()) {
            if (!existing.get().matches(sourceId, targetId, amount)) {
                throw new InvalidTransferException(
                        "Transfer " + transferId + " was already posted with different details");
            }
            return existing.get();
        }

        Account source = accounts.get(sourceId);
        Account target = accounts.get(targetId);
        if (!source.getCurrency().equals(target.getCurrency())) {
            throw new CurrencyMismatchException(source.getCurrency(), target.getCurrency());
        }
        source.debit(amount);
        target.credit(amount);
        return postingRepository.save(
                new TransferPosting(transferId, sourceId, targetId, amount, source.getCurrency()));
    }

    private Map<UUID, Account> lockAccounts(UUID sourceId, UUID targetId) {
        Map<UUID, Account> accounts = accountRepository.findAllByIdForUpdate(List.of(sourceId, targetId))
                .stream()
                .collect(Collectors.toMap(Account::getId, Function.identity()));
        for (UUID id : List.of(sourceId, targetId)) {
            if (!accounts.containsKey(id)) {
                throw new AccountNotFoundException(id);
            }
        }
        return accounts;
    }
}
