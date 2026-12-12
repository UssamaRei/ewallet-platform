package ma.ewallet.account.service;

import ma.ewallet.account.domain.Account;
import ma.ewallet.account.domain.AccountNotFoundException;
import ma.ewallet.account.domain.AccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository repository;

    @Mock
    private AccountNumberGenerator numberGenerator;

    @InjectMocks
    private AccountService service;

    @Test
    void openRetriesUntilAccountNumberIsFree() {
        when(numberGenerator.generate()).thenReturn("EW00000000000001", "EW00000000000002");
        when(repository.existsByAccountNumber("EW00000000000001")).thenReturn(true);
        when(repository.existsByAccountNumber("EW00000000000002")).thenReturn(false);
        when(repository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Account account = service.open("user-1", "Oussama Sina", null);

        assertThat(account.getAccountNumber()).isEqualTo("EW00000000000002");
        assertThat(account.getCurrency()).isEqualTo(AccountService.DEFAULT_CURRENCY);
        assertThat(account.getBalance()).isEqualByComparingTo("0");
    }

    @Test
    void getUnknownAccountThrows() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(id)).isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void depositCreditsTheAccount() {
        Account account = Account.open("user-1", "Oussama Sina", "MAD", "EW00000000000001");
        when(repository.findById(account.getId())).thenReturn(Optional.of(account));

        service.deposit(account.getId(), new BigDecimal("200"));

        assertThat(account.getBalance()).isEqualByComparingTo("200.00");
    }
}
