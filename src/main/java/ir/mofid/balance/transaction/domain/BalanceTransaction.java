package ir.mofid.balance.transaction.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "balance_transactions")
public class BalanceTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transaction_id", nullable = false, length = 64)
    private String transactionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 16)
    private TransactionType transactionType;

    @Column(name = "source_account_id", length = 64)
    private String sourceAccountId;

    @Column(name = "destination_account_id", length = 64)
    private String destinationAccountId;

    @Column(name = "amount", nullable = false)
    private long amount;

    @Column(name = "resulting_source_balance")
    private Long resultingSourceBalance;

    @Column(name = "resulting_destination_balance")
    private Long resultingDestinationBalance;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected BalanceTransaction() {
        // for JPA
    }

    public Long getId() {
        return id;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public TransactionType getTransactionType() {
        return transactionType;
    }

    public String getSourceAccountId() {
        return sourceAccountId;
    }

    public String getDestinationAccountId() {
        return destinationAccountId;
    }

    public long getAmount() {
        return amount;
    }

    public Long getResultingSourceBalance() {
        return resultingSourceBalance;
    }

    public Long getResultingDestinationBalance() {
        return resultingDestinationBalance;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
