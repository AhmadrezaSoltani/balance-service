package ir.mofid.balance.shared.exception;

public class InsufficientBalanceException extends BusinessException {

    public InsufficientBalanceException(String accountId, long amount, long balance) {
        super("Insufficient balance for account " + accountId
                + ": requested " + amount + ", available " + balance);
    }
}
