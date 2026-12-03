package ir.mofid.balance.shared.exception;

public class DuplicateTransactionException extends BusinessException {

    public DuplicateTransactionException(String transactionId) {
        super("Transaction ID already used with a different payload: " + transactionId);
    }
}
