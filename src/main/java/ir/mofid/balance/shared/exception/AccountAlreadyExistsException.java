package ir.mofid.balance.shared.exception;

public class AccountAlreadyExistsException extends BusinessException {

    public AccountAlreadyExistsException(String accountId) {
        super("Account already exists: " + accountId);
    }
}
