package ma.ewallet.account.service;

import ma.ewallet.account.domain.Account;
import ma.ewallet.account.domain.AccountNotFoundException;
import ma.ewallet.account.domain.AccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class AccountService {

    static final String DEFAULT_CURRENCY = "MAD";
    private static final int MAX_NUMBER_ATTEMPTS = 5;

    private final AccountRepository repository;
    private final AccountNumberGenerator numberGenerator;

    public AccountService(AccountRepository repository, AccountNumberGenerator numberGenerator) {
        this.repository = repository;
        this.numberGenerator = numberGenerator;
    }

    @Transactional
    public Account open(String ownerId, String ownerName, String currency) {
        String accountCurrency = currency == null ? DEFAULT_CURRENCY : currency;
        Account account = Account.open(ownerId, ownerName, accountCurrency, nextFreeAccountNumber());
        return repository.save(account);
    }

    @Transactional(readOnly = true)
    public Account get(UUID accountId) {
        return repository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    @Transactional(readOnly = true)
    public List<Account> listByOwner(String ownerId) {
        return repository.findByOwnerIdOrderByCreatedAtAsc(ownerId);
    }

    /** Top-up from outside the platform (card, bank transfer). Real transfers come in stage 2. */
    @Transactional
    public Account deposit(UUID accountId, BigDecimal amount) {
        Account account = get(accountId);
        account.credit(amount);
        return account;
    }

    @Transactional
    public Account freeze(UUID accountId) {
        Account account = get(accountId);
        account.freeze();
        return account;
    }

    @Transactional
    public Account activate(UUID accountId) {
        Account account = get(accountId);
        account.activate();
        return account;
    }

    private String nextFreeAccountNumber() {
        for (int attempt = 0; attempt < MAX_NUMBER_ATTEMPTS; attempt++) {
            String candidate = numberGenerator.generate();
            if (!repository.existsByAccountNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique account number");
    }
}
