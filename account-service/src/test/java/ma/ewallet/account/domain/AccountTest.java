package ma.ewallet.account.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTest {

    private Account account;

    @BeforeEach
    void setUp() {
        account = Account.open("user-1", "Oussama Sina", "MAD", "EW00000000000001");
    }

    @Test
    void newAccountIsActiveWithZeroBalance() {
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.getBalance()).isEqualByComparingTo("0.00");
        assertThat(account.getId()).isNotNull();
    }

    @Test
    void creditAndDebitUpdateBalance() {
        account.credit(new BigDecimal("150.50"));
        account.debit(new BigDecimal("50.25"));

        assertThat(account.getBalance()).isEqualByComparingTo("100.25");
    }

    @Test
    void debitMoreThanBalanceIsRejected() {
        account.credit(new BigDecimal("10"));

        assertThatThrownBy(() -> account.debit(new BigDecimal("10.01")))
                .isInstanceOf(InsufficientFundsException.class);
        assertThat(account.getBalance()).isEqualByComparingTo("10.00");
    }

    @Test
    void zeroOrNegativeAmountsAreRejected() {
        assertThatThrownBy(() -> account.credit(BigDecimal.ZERO)).isInstanceOf(InvalidAmountException.class);
        assertThatThrownBy(() -> account.credit(new BigDecimal("-5"))).isInstanceOf(InvalidAmountException.class);
        assertThatThrownBy(() -> account.credit(null)).isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void amountsWithMoreThanTwoDecimalsAreRejected() {
        assertThatThrownBy(() -> account.credit(new BigDecimal("1.005")))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void frozenAccountCannotMoveMoney() {
        account.credit(new BigDecimal("20"));
        account.freeze();

        assertThatThrownBy(() -> account.debit(new BigDecimal("5"))).isInstanceOf(AccountNotActiveException.class);
        assertThatThrownBy(() -> account.credit(new BigDecimal("5"))).isInstanceOf(AccountNotActiveException.class);

        account.activate();
        account.debit(new BigDecimal("5"));
        assertThat(account.getBalance()).isEqualByComparingTo("15.00");
    }
}
