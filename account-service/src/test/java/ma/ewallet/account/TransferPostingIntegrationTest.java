package ma.ewallet.account;

import ma.ewallet.account.domain.Account;
import ma.ewallet.account.domain.AccountRepository;
import ma.ewallet.account.domain.InsufficientFundsException;
import ma.ewallet.account.security.CurrentUser;
import ma.ewallet.account.service.AccountService;
import ma.ewallet.account.service.TransferPostingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs against a real PostgreSQL in Docker: checks the Flyway schema and the row locking. */
@SpringBootTest
@Testcontainers
class TransferPostingIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final String OWNER = "user-1";

    @Autowired
    private AccountService accountService;

    @Autowired
    private TransferPostingService postingService;

    @Autowired
    private AccountRepository accountRepository;

    @Test
    void retriedTransferIsAppliedOnlyOnce() {
        Account source = openAccountWith("100.00");
        Account target = openAccountWith("0.00");
        UUID transferId = UUID.randomUUID();

        postingService.post(transferId, OWNER, source.getId(), target.getId(), new BigDecimal("30.00"));
        postingService.post(transferId, OWNER, source.getId(), target.getId(), new BigDecimal("30.00"));

        assertThat(balanceOf(source)).isEqualByComparingTo("70.00");
        assertThat(balanceOf(target)).isEqualByComparingTo("30.00");
    }

    @Test
    void concurrentTransfersNeverOverdrawTheAccount() throws Exception {
        Account source = openAccountWith("100.00");
        Account target = openAccountWith("0.00");

        // 10 transfers of 30 race for a balance of 100: exactly 3 can succeed.
        List<Callable<Boolean>> transfers = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            transfers.add(() -> {
                try {
                    postingService.post(UUID.randomUUID(), OWNER, source.getId(), target.getId(), new BigDecimal("30.00"));
                    return true;
                } catch (InsufficientFundsException e) {
                    return false;
                }
            });
        }
        ExecutorService pool = Executors.newFixedThreadPool(10);
        int succeeded = 0;
        try {
            for (Future<Boolean> result : pool.invokeAll(transfers)) {
                if (result.get()) {
                    succeeded++;
                }
            }
        } finally {
            pool.shutdown();
        }

        assertThat(succeeded).isEqualTo(3);
        assertThat(balanceOf(source)).isEqualByComparingTo("10.00");
        assertThat(balanceOf(target)).isEqualByComparingTo("90.00");
    }

    private Account openAccountWith(String balance) {
        Account account = accountService.open(new CurrentUser(OWNER, "Test User", false), null);
        BigDecimal amount = new BigDecimal(balance);
        if (amount.signum() > 0) {
            accountService.deposit(new CurrentUser(OWNER, "Test User", false), account.getId(), amount);
        }
        return account;
    }

    private BigDecimal balanceOf(Account account) {
        return accountRepository.findById(account.getId()).orElseThrow().getBalance();
    }
}
