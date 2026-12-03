package ir.mofid.balance.account.domain;

import ir.mofid.balance.shared.exception.AmountValidationException;
import ir.mofid.balance.shared.exception.BalanceOverflowException;
import ir.mofid.balance.shared.exception.InsufficientBalanceException;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false, length = 64)
    private String accountId;

    @Column(nullable = false)
    private long balance;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Account() {
        // for JPA
    }

    public Account(String accountId) {
        this.accountId = accountId;
        this.balance = 0L;
        this.createdAt = Instant.now();
    }

    /**
     * Adds a positive amount, guarding against long overflow.
     */
    public void credit(long amount) {
        requirePositive(amount);
        try {
            balance = Math.addExact(balance, amount);
        } catch (ArithmeticException e) {
            throw new BalanceOverflowException(accountId);
        }
    }

    /**
     * Deducts a positive amount; never allows a negative balance.
     */
    public void debit(long amount) {
        requirePositive(amount);
        if (amount > balance) {
            throw new InsufficientBalanceException(accountId, amount, balance);
        }
        balance -= amount;
    }

    private void requirePositive(long amount) {
        if (amount <= 0) {
            throw new AmountValidationException(amount);
        }
    }

    public Long getId() {
        return id;
    }

    public String getAccountId() {
        return accountId;
    }

    public long getBalance() {
        return balance;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}