package ma.ewallet.account.service;

import ma.ewallet.account.domain.Account;
import ma.ewallet.account.domain.AccountAccessDeniedException;
import ma.ewallet.account.domain.AccountNotFoundException;
import ma.ewallet.account.domain.AccountRepository;
import ma.ewallet.account.domain.CurrencyMismatchException;
import ma.ewallet.account.domain.InsufficientFundsException;
import ma.ewallet.account.domain.InvalidTransferException;
import ma.ewallet.account.domain.TransferPosting;
import ma.ewallet.account.domain.TransferPostingRepository;
import ma.ewallet.account.service.TransferPostingService.PostedTransfer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferPostingServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransferPostingRepository postingRepository;

    @InjectMocks
    private TransferPostingService service;

    private Account source;
    private Account target;
    private final UUID transferId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        source = Account.open("user-1", "Oussama Sina", "MAD", "EW00000000000001");
        target = Account.open("user-2", "Sara Amrani", "MAD", "EW00000000000002");
        source.credit(new BigDecimal("100.00"));
    }

    @Test
    void postMovesMoneyAndRecordsThePosting() {
        when(accountRepository.findAllByIdForUpdate(anyCollection())).thenReturn(List.of(source, target));
        when(postingRepository.findById(transferId)).thenReturn(Optional.empty());
        when(postingRepository.save(any(TransferPosting.class))).thenAnswer(inv -> inv.getArgument(0));

        PostedTransfer posted = service.post(transferId, "user-1", source.getId(), target.getId(), new BigDecimal("40"));

        assertThat(source.getBalance()).isEqualByComparingTo("60.00");
        assertThat(target.getBalance()).isEqualByComparingTo("40.00");
        assertThat(posted.currency()).isEqualTo("MAD");
        assertThat(posted.targetOwnerId()).isEqualTo("user-2");
    }

    @Test
    void replayingTheSameTransferDoesNotMoveMoneyAgain() {
        TransferPosting alreadyPosted = new TransferPosting(
                transferId, source.getId(), target.getId(), new BigDecimal("40.00"), "MAD");
        when(accountRepository.findAllByIdForUpdate(anyCollection())).thenReturn(List.of(source, target));
        when(postingRepository.findById(transferId)).thenReturn(Optional.of(alreadyPosted));

        PostedTransfer posted = service.post(transferId, "user-1", source.getId(), target.getId(), new BigDecimal("40"));

        assertThat(posted.currency()).isEqualTo("MAD");
        assertThat(source.getBalance()).isEqualByComparingTo("100.00");
        verify(postingRepository, never()).save(any());
    }

    @Test
    void replayWithDifferentAmountIsRejected() {
        TransferPosting alreadyPosted = new TransferPosting(
                transferId, source.getId(), target.getId(), new BigDecimal("40.00"), "MAD");
        when(accountRepository.findAllByIdForUpdate(anyCollection())).thenReturn(List.of(source, target));
        when(postingRepository.findById(transferId)).thenReturn(Optional.of(alreadyPosted));

        assertThatThrownBy(() -> service.post(transferId, "user-1", source.getId(), target.getId(), new BigDecimal("41")))
                .isInstanceOf(InvalidTransferException.class);
    }

    @Test
    void onlyTheOwnerCanSendFromTheSourceAccount() {
        when(accountRepository.findAllByIdForUpdate(anyCollection())).thenReturn(List.of(source, target));

        assertThatThrownBy(() -> service.post(transferId, "user-2", source.getId(), target.getId(), BigDecimal.TEN))
                .isInstanceOf(AccountAccessDeniedException.class);
        assertThat(source.getBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    void transferToTheSameAccountIsRejected() {
        assertThatThrownBy(() -> service.post(transferId, "user-1", source.getId(), source.getId(), BigDecimal.TEN))
                .isInstanceOf(InvalidTransferException.class);
    }

    @Test
    void unknownAccountIsRejected() {
        when(accountRepository.findAllByIdForUpdate(anyCollection())).thenReturn(List.of(source));

        assertThatThrownBy(() -> service.post(transferId, "user-1", source.getId(), target.getId(), BigDecimal.TEN))
                .isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void insufficientFundsLeavesBothBalancesUnchanged() {
        when(accountRepository.findAllByIdForUpdate(anyCollection())).thenReturn(List.of(source, target));
        when(postingRepository.findById(transferId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.post(transferId, "user-1", source.getId(), target.getId(), new BigDecimal("100.01")))
                .isInstanceOf(InsufficientFundsException.class);
        assertThat(target.getBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void differentCurrenciesAreRejected() {
        Account euroAccount = Account.open("user-2", "Sara Amrani", "EUR", "EW00000000000003");
        when(accountRepository.findAllByIdForUpdate(anyCollection())).thenReturn(List.of(source, euroAccount));
        when(postingRepository.findById(transferId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.post(transferId, "user-1", source.getId(), euroAccount.getId(), BigDecimal.TEN))
                .isInstanceOf(CurrencyMismatchException.class);
    }
}
