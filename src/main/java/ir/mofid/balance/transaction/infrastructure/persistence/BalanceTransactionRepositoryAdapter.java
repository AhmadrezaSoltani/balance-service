package ir.mofid.balance.transaction.infrastructure.persistence;

import ir.mofid.balance.transaction.domain.BalanceTransactionRepository;
import ir.mofid.balance.transaction.domain.StoredTransaction;
import ir.mofid.balance.transaction.domain.TransactionType;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class BalanceTransactionRepositoryAdapter implements BalanceTransactionRepository {

    private final BalanceTransactionJpaRepository jpaRepository;

    public BalanceTransactionRepositoryAdapter(BalanceTransactionJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public boolean claim(String transactionId, TransactionType type,
                         String sourceAccountId, String destinationAccountId, long amount) {
        return jpaRepository.insertClaim(
                transactionId, type.name(), sourceAccountId, destinationAccountId, amount) == 1;
    }

    @Override
    public Optional<StoredTransaction> findByTransactionId(String transactionId) {
        return jpaRepository.findStoredTransaction(transactionId);
    }

    @Override
    public void recordResult(String transactionId, Long resultingSourceBalance, Long resultingDestinationBalance) {
        int updated = jpaRepository.updateResult(transactionId, resultingSourceBalance, resultingDestinationBalance);
        if (updated != 1) {
            throw new IllegalStateException("Claim row missing while recording result: " + transactionId);
        }
    }
}
