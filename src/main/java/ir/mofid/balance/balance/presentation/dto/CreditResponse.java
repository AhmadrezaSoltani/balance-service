package ir.mofid.balance.balance.presentation.dto;

public record CreditResponse(String transactionId, String accountId,
                             long resultingBalance, boolean applied) {
}
