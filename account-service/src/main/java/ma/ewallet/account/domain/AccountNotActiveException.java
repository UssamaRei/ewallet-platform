package ma.ewallet.account.domain;

import java.util.UUID;

public class AccountNotActiveException extends RuntimeException {

    public AccountNotActiveException(UUID accountId, AccountStatus status) {
        super("Account " + accountId + " is " + status);
    }
}
