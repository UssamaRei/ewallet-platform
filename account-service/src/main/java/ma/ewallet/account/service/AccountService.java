package ma.ewallet.account.service;

import ma.ewallet.account.domain.Account;
import ma.ewallet.account.domain.AccountAccessDeniedException;
import ma.ewallet.account.domain.AccountNotFoundException;
import ma.ewallet.account.domain.AccountRepository;
import ma.ewallet.account.security.CurrentUser;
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

    /** The account belongs to the logged-in user: owner id and name come from the token, not the request. */
    @Transactional
    public Account open(CurrentUser user, String currency) {
        String accountCurrency = currency == null ? DEFAULT_CURRENCY : currency;
        Account account = Account.open(user.id(), user.name(), accountCurrency, nextFreeAccountNumber());
        return repository.save(account);
    }

    @Transactional(readOnly = true)
    public Account get(CurrentUser user, UUID accountId) {
        return accessible(user, accountId);
    }

    @Transactional(readOnly = true)
    public List<Account> listByOwner(String ownerId) {
        return repository.findByOwnerIdOrderByCreatedAtAsc(ownerId);
    }

    /** Top-up from outside the platform (card, bank transfer). Transfers go through transfer-service. */
    @Transactional
    public Account deposit(CurrentUser user, UUID accountId, BigDecimal amount) {
        Account account = accessible(user, accountId);
        account.credit(amount);
        return account;
    }

    @Transactional
    public Account freeze(CurrentUser user, UUID accountId) {
        Account account = accessible(user, accountId);
        account.freeze();
        return account;
    }

    /** Admin only: enforced by {@code SecurityConfig}. */
    @Transactional
    public Account activate(UUID accountId) {
        Account account = find(accountId);
        account.activate();
        return account;
    }

    /** The account, if the user owns it or is an admin. */
    private Account accessible(CurrentUser user, UUID accountId) {
        Account account = find(accountId);
        if (!user.admin() && !account.isOwnedBy(user.id())) {
            throw new AccountAccessDeniedException(accountId);
        }
        return account;
    }

    private Account find(UUID accountId) {
        return repository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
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
