package ir.mofid.balance.transaction.infrastructure.persistence;

import ir.mofid.balance.transaction.domain.BalanceTransaction;
import ir.mofid.balance.transaction.domain.StoredTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface BalanceTransactionJpaRepository extends JpaRepository<BalanceTransaction, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO balance_transactions
                (transaction_id, transaction_type, source_account_id, destination_account_id, amount)
            VALUES (:transactionId, :type, :sourceAccountId, :destinationAccountId, :amount)
            ON CONFLICT (transaction_id) DO NOTHING
            """, nativeQuery = true)
    int insertClaim(@Param("transactionId") String transactionId,
                    @Param("type") String type,
                    @Param("sourceAccountId") String sourceAccountId,
                    @Param("destinationAccountId") String destinationAccountId,
                    @Param("amount") long amount);

    @Query(value = """
            SELECT transaction_type AS transactionType,
                   source_account_id AS sourceAccountId,
                   destination_account_id AS destinationAccountId,
                   amount AS amount,
                   resulting_source_balance AS resultingSourceBalance,
                   resulting_destination_balance AS resultingDestinationBalance
            FROM balance_transactions
            WHERE transaction_id = :transactionId
            """, nativeQuery = true)
    Optional<StoredTransaction> findStoredTransaction(@Param("transactionId") String transactionId);

    @Modifying
    @Query(value = """
            UPDATE balance_transactions
            SET resulting_source_balance = :sourceBalance,
                resulting_destination_balance = :destinationBalance
            WHERE transaction_id = :transactionId
              AND resulting_source_balance IS NULL
              AND resulting_destination_balance IS NULL
            """, nativeQuery = true)
    int updateResult(@Param("transactionId") String transactionId,
                     @Param("sourceBalance") Long sourceBalance,
                     @Param("destinationBalance") Long destinationBalance);
}
