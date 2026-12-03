package ir.mofid.balance.balance.application;

import ir.mofid.balance.account.domain.Account;
import ir.mofid.balance.account.domain.AccountRepository;
import ir.mofid.balance.balance.presentation.dto.CreditResponse;
import ir.mofid.balance.balance.presentation.dto.DebitResponse;
import ir.mofid.balance.balance.presentation.dto.TransferResponse;
import ir.mofid.balance.shared.exception.AccountNotFoundException;
import ir.mofid.balance.shared.exception.DuplicateTransactionException;
import ir.mofid.balance.shared.exception.InsufficientBalanceException;
import ir.mofid.balance.shared.exception.InvalidTransferException;
import ir.mofid.balance.transaction.domain.BalanceTransactionRepository;
import ir.mofid.balance.transaction.domain.StoredTransaction;
import ir.mofid.balance.transaction.domain.TransactionType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BalanceApplicationServiceTest {

    private AccountRepository accountRepository;
    private BalanceTransactionRepository transactionRepository;
    private BalanceApplicationService service;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        transactionRepository = mock(BalanceTransactionRepository.class);
        service = new BalanceApplicationService(accountRepository, transactionRepository);
    }

    @Test
    void creditClaimsBeforeLockingAndRecordsResult() {
        when(transactionRepository.claim(eq("tx-1"), eq(TransactionType.CREDIT),
                isNull(), eq("acc-1"), eq(500L)))
                .thenReturn(true);
        Account account = new Account("acc-1");
        when(accountRepository.findByIdForUpdate("acc-1")).thenReturn(Optional.of(account));

        CreditResponse response = service.credit("acc-1", "tx-1", 500L);

        InOrder order = inOrder(transactionRepository, accountRepository);
        order.verify(transactionRepository).claim("tx-1", TransactionType.CREDIT, null, "acc-1", 500L);
        order.verify(accountRepository).findByIdForUpdate("acc-1");
        order.verify(transactionRepository).recordResult("tx-1", null, 500L);
        assertThat(response.applied()).isTrue();
        assertThat(response.resultingBalance()).isEqualTo(500L);
    }

    @Test
    void debitRecordsResultAfterBalanceChange() {
        when(transactionRepository.claim(eq("tx-2"), eq(TransactionType.DEBIT),
                eq("acc-1"), isNull(), eq(200L)))
                .thenReturn(true);
        Account account = new Account("acc-1");
        account.credit(1000L);
        when(accountRepository.findByIdForUpdate("acc-1")).thenReturn(Optional.of(account));

        DebitResponse response = service.debit("acc-1", "tx-2", 200L);

        verify(transactionRepository).recordResult("tx-2", 800L, null);
        assertThat(response.applied()).isTrue();
        assertThat(response.resultingBalance()).isEqualTo(800L);
    }

    @Test
    void duplicateIdenticalCreditReturnsOriginalResultWithoutLocking() {
        when(transactionRepository.claim(anyString(), any(), any(), any(), anyLong()))
                .thenReturn(false);
        when(transactionRepository.findByTransactionId("tx-3"))
                .thenReturn(Optional.of(new StoredTransaction(
                        "CREDIT", null, "acc-1", 500L, null, 750L)));

        CreditResponse response = service.credit("acc-1", "tx-3", 500L);

        assertThat(response.applied()).isFalse();
        assertThat(response.resultingBalance()).isEqualTo(750L);
        verify(accountRepository, never()).findByIdForUpdate(anyString());
        verify(transactionRepository, never()).recordResult(anyString(), any(), any());
    }

    @Test
    void duplicateDifferentPayloadThrowsConflict() {
        when(transactionRepository.claim(anyString(), any(), any(), any(), anyLong()))
                .thenReturn(false);
        when(transactionRepository.findByTransactionId("tx-4"))
                .thenReturn(Optional.of(new StoredTransaction(
                        "DEBIT", "acc-1", null, 100L, 900L, null)));

        assertThatThrownBy(() -> service.credit("acc-1", "tx-4", 999L))
                .isInstanceOf(DuplicateTransactionException.class);
        verify(accountRepository, never()).findByIdForUpdate(anyString());
    }

    @Test
    void sameAccountTransferRejectedBeforeClaimOrLock() {
        assertThatThrownBy(() -> service.transfer("tx-5", "acc-1", "acc-1", 10L))
                .isInstanceOf(InvalidTransferException.class);
        verify(transactionRepository, never()).claim(anyString(), any(), any(), any(), anyLong());
        verify(accountRepository, never()).findByIdForUpdate(anyString());
    }

    @Test
    void transferLocksAccountsInDeterministicSortedOrder() {
        when(transactionRepository.claim(anyString(), any(), any(), any(), anyLong()))
                .thenReturn(true);
        Account accZ = new Account("acc-z");
        accZ.credit(1000L);
        Account accA = new Account("acc-a");
        when(accountRepository.findByIdForUpdate("acc-z")).thenReturn(Optional.of(accZ));
        when(accountRepository.findByIdForUpdate("acc-a")).thenReturn(Optional.of(accA));

        TransferResponse response = service.transfer("tx-6", "acc-z", "acc-a", 100L);

        InOrder order = inOrder(accountRepository);
        order.verify(accountRepository).findByIdForUpdate("acc-a");
        order.verify(accountRepository).findByIdForUpdate("acc-z");
        assertThat(response.applied()).isTrue();
        assertThat(response.sourceResultingBalance()).isEqualTo(900L);
        assertThat(response.destinationResultingBalance()).isEqualTo(100L);
        verify(transactionRepository).recordResult("tx-6", 900L, 100L);
    }

    @Test
    void transferWithInsufficientBalanceRecordsNoResult() {
        when(transactionRepository.claim(anyString(), any(), any(), any(), anyLong()))
                .thenReturn(true);
        Account poor = new Account("acc-a");
        poor.credit(10L);
        Account rich = new Account("acc-b");
        rich.credit(1000L);
        when(accountRepository.findByIdForUpdate("acc-a")).thenReturn(Optional.of(poor));
        when(accountRepository.findByIdForUpdate("acc-b")).thenReturn(Optional.of(rich));

        assertThatThrownBy(() -> service.transfer("tx-7", "acc-a", "acc-b", 100L))
                .isInstanceOf(InsufficientBalanceException.class);
        verify(transactionRepository, never()).recordResult(anyString(), any(), any());
        assertThat(poor.getBalance()).isEqualTo(10L);
        assertThat(rich.getBalance()).isEqualTo(1000L);
    }

    @Test
    void unknownAccountFailsAfterClaim() {
        when(transactionRepository.claim(anyString(), any(), any(), any(), anyLong()))
                .thenReturn(true);
        when(accountRepository.findByIdForUpdate("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.credit("missing", "tx-8", 10L))
                .isInstanceOf(AccountNotFoundException.class);
        verify(transactionRepository, never()).recordResult(anyString(), any(), any());
    }
}
