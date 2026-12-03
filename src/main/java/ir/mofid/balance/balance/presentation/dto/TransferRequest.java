package ir.mofid.balance.balance.presentation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record TransferRequest(@NotBlank @Size(max = 64) String transactionId,
                              @NotBlank @Size(max = 64) String sourceAccountId,
                              @NotBlank @Size(max = 64) String destinationAccountId,
                              @Positive long amount) {
}
