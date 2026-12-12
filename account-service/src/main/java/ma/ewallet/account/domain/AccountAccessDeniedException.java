package ma.ewallet.account.domain;

import java.util.UUID;

public class AccountAccessDeniedException extends RuntimeException {

    public AccountAccessDeniedException(UUID accountId) {
        super("You do not have access to account " + accountId);
    }
}
