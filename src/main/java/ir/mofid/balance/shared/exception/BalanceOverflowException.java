package ir.mofid.balance.shared.exception;

public class BalanceOverflowException extends BusinessException {

    public BalanceOverflowException(String accountId) {
        super("Balance overflow for account: " + accountId);
    }
}
