package ir.mofid.balance.shared.exception;

public class AccountNotFoundException extends BusinessException {

    public AccountNotFoundException(String accountId) {
        super("Account not found: " + accountId);
    }
}
