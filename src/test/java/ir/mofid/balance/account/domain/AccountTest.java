package ir.mofid.balance.account.domain;

import ir.mofid.balance.shared.exception.AmountValidationException;
import ir.mofid.balance.shared.exception.BalanceOverflowException;
import ir.mofid.balance.shared.exception.InsufficientBalanceException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTest {

    @Test
    void creditIncreasesBalance() {
        Account account = new Account("acc-1");
        account.credit(500L);
        account.credit(250L);
        assertThat(account.getBalance()).isEqualTo(750L);
    }

    @Test
    void debitDecreasesBalance() {
        Account account = new Account("acc-1");
        account.credit(1000L);
        account.debit(400L);
        assertThat(account.getBalance()).isEqualTo(600L);
    }

    @Test
    void debitBeyondBalanceThrowsAndKeepsBalance() {
        Account account = new Account("acc-1");
        account.credit(100L);
        assertThatThrownBy(() -> account.debit(101L))
                .isInstanceOf(InsufficientBalanceException.class);
        assertThat(account.getBalance()).isEqualTo(100L);
    }

    @Test
    void debitEqualToBalanceIsAllowed() {
        Account account = new Account("acc-1");
        account.credit(100L);
        account.debit(100L);
        assertThat(account.getBalance()).isZero();
    }

    @Test
    void zeroOrNegativeAmountsAreRejected() {
        Account account = new Account("acc-1");
        assertThatThrownBy(() -> account.credit(0L))
                .isInstanceOf(AmountValidationException.class);
        assertThatThrownBy(() -> account.credit(-1L))
                .isInstanceOf(AmountValidationException.class);
        assertThatThrownBy(() -> account.debit(0L))
                .isInstanceOf(AmountValidationException.class);
        assertThatThrownBy(() -> account.debit(-5L))
                .isInstanceOf(AmountValidationException.class);
        assertThat(account.getBalance()).isZero();
    }

    @Test
    void creditOverflowThrowsInsteadOfWrapping() {
        Account account = new Account("acc-1");
        account.credit(Long.MAX_VALUE);
        assertThatThrownBy(() -> account.credit(1L))
                .isInstanceOf(BalanceOverflowException.class);
        assertThat(account.getBalance()).isEqualTo(Long.MAX_VALUE);
    }

    @Test
    void balanceNeverGoesNegative() {
        Account account = new Account("acc-1");
        account.credit(50L);
        assertThatThrownBy(() -> account.debit(51L))
                .isInstanceOf(InsufficientBalanceException.class);
        assertThat(account.getBalance()).isNotNegative();
    }
}
