package ir.mofid.balance.balance.application;

import ir.mofid.balance.account.domain.Account;
import ir.mofid.balance.account.domain.AccountRepository;
import ir.mofid.balance.balance.presentation.dto.CreditResponse;
import ir.mofid.balance.balance.presentation.dto.DebitResponse;
import ir.mofid.balance.balance.presentation.dto.TransferResponse;
import ir.mofid.balance.shared.exception.AccountNotFoundException;
import ir.mofid.balance.shared.exception.DuplicateTransactionException;
import ir.mofid.balance.shared.exception.InvalidTransferException;
import ir.mofid.balance.transaction.domain.BalanceTransactionRepository;
import ir.mofid.balance.transaction.domain.StoredTransaction;
import ir.mofid.balance.transaction.domain.TransactionType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class BalanceApplicationService {

    private final AccountRepository accountRepository;
    private final BalanceTransactionRepository balanceTransactionRepository;

    public BalanceApplicationService(AccountRepository accountRepository,
                                     BalanceTransactionRepository balanceTransactionRepository) {
        this.accountRepository = accountRepository;
        this.balanceTransactionRepository = balanceTransactionRepository;
    }

    @Transactional
    public CreditResponse credit(String accountId, String transactionId, long amount) {
        Optional<StoredTransaction> duplicate =
                claimOrLoadDuplicate(transactionId, TransactionType.CREDIT, null, accountId, amount);
        if (duplicate.isPresent()) {
            StoredTransaction stored = duplicate.get();
            requireResultRecorded(stored, transactionId);
            return new CreditResponse(transactionId, accountId,
                    stored.resultingDestinationBalance(), false);
        }

        Account account = lockAccount(accountId);
        account.credit(amount);
        balanceTransactionRepository.recordResult(transactionId, null, account.getBalance());
        return new CreditResponse(transactionId, accountId, account.getBalance(), true);
    }

    @Transactional
    public DebitResponse debit(String accountId, String transactionId, long amount) {
        Optional<StoredTransaction> duplicate =
                claimOrLoadDuplicate(transactionId, TransactionType.DEBIT, accountId, null, amount);
        if (duplicate.isPresent()) {
            StoredTransaction stored = duplicate.get();
            requireResultRecorded(stored, transactionId);
            return new DebitResponse(transactionId, accountId,
                    stored.resultingSourceBalance(), false);
        }

        Account account = lockAccount(accountId);
        account.debit(amount);
        balanceTransactionRepository.recordResult(transactionId, account.getBalance(), null);
        return new DebitResponse(transactionId, accountId, account.getBalance(), true);
    }

    @Transactional
    public TransferResponse transfer(String transactionId, String sourceAccountId,
                                     String destinationAccountId, long amount) {
        // Prevent NullPointerException when source or destination account IDs are null.
        if (sourceAccountId == null || destinationAccountId == null) {
            throw new InvalidTransferException(
                    "Source and destination account IDs must not be null");
        }
        // Rejected before claiming or locking — a same-account transfer is never persisted.
        if (sourceAccountId.equals(destinationAccountId)) {
            throw new InvalidTransferException(
                    "Source and destination accounts must be different: " + sourceAccountId);
        }

        Optional<StoredTransaction> duplicate = claimOrLoadDuplicate(
                transactionId, TransactionType.TRANSFER, sourceAccountId, destinationAccountId, amount);
        if (duplicate.isPresent()) {
            StoredTransaction stored = duplicate.get();
            requireResultRecorded(stored, transactionId);
            return new TransferResponse(transactionId,
                    stored.resultingSourceBalance(), stored.resultingDestinationBalance(), false);
        }

        // Deterministic sequential locking: both accounts are locked one at a time,
        // always in ascending account-ID order, within this same transaction.
        Account source;
        Account destination;
        if (sourceAccountId.compareTo(destinationAccountId) < 0) {
            source = lockAccount(sourceAccountId);
            destination = lockAccount(destinationAccountId);
        } else {
            destination = lockAccount(destinationAccountId);
            source = lockAccount(sourceAccountId);
        }

        source.debit(amount);   // throws InsufficientBalanceException -> full rollback
        destination.credit(amount); // throws BalanceOverflowException -> full rollback
        balanceTransactionRepository.recordResult(
                transactionId, source.getBalance(), destination.getBalance());
        return new TransferResponse(transactionId,
                source.getBalance(), destination.getBalance(), true);
    }

    private Optional<StoredTransaction> claimOrLoadDuplicate(String transactionId, TransactionType type,
                                                             String sourceAccountId, String destinationAccountId,
                                                             long amount) {
        boolean claimed = balanceTransactionRepository.claim(
                transactionId, type, sourceAccountId, destinationAccountId, amount);
        if (claimed) {
            return Optional.empty();
        }
        StoredTransaction stored = balanceTransactionRepository.findByTransactionId(transactionId)
                .orElseThrow(() -> new IllegalStateException(
                        "Transaction row disappeared after insert conflict: " + transactionId));
        if (!stored.samePayload(type, sourceAccountId, destinationAccountId, amount)) {
            throw new DuplicateTransactionException(transactionId);
        }
        return Optional.of(stored);
    }

    private Account lockAccount(String accountId) {
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    /**
     * A committed transaction always has its result recorded; anything else is a bug.
     */
    private void requireResultRecorded(StoredTransaction stored, String transactionId) {
        boolean recorded = switch (stored.transactionType()) {
            case "CREDIT" -> stored.resultingDestinationBalance() != null;
            case "DEBIT" -> stored.resultingSourceBalance() != null;
            case "TRANSFER" -> stored.resultingSourceBalance() != null
                    && stored.resultingDestinationBalance() != null;
            default -> false;
        };
        if (!recorded) {
            throw new IllegalStateException(
                    "Committed transaction has no recorded result: " + transactionId);
        }
    }
}
