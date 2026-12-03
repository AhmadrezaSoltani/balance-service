package ir.mofid.balance.balance.presentation.dto;

public record TransferResponse(String transactionId,
                               long sourceResultingBalance,
                               long destinationResultingBalance,
                               boolean applied) {
}
