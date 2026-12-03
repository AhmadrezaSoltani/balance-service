package ir.mofid.balance.transaction.domain;

import java.util.Optional;

public interface BalanceTransactionRepository {

    boolean claim(String transactionId, TransactionType type,
                  String sourceAccountId, String destinationAccountId, long amount);

    /**
     * Reads the committed transaction row via a native SELECT (bypasses the JPA cache).
     */
    Optional<StoredTransaction> findByTransactionId(String transactionId);

    void recordResult(String transactionId, Long resultingSourceBalance, Long resultingDestinationBalance);
}