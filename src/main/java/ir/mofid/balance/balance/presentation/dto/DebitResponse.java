package ir.mofid.balance.balance.presentation.dto;

public record DebitResponse(String transactionId, String accountId,
                            long resultingBalance, boolean applied) {
}
