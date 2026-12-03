package ir.mofid.balance.shared.exception;

public class AmountValidationException extends BusinessException {

    public AmountValidationException(long amount) {
        super("Amount must be positive: " + amount);
    }
}
