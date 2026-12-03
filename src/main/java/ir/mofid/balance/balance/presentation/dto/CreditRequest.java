package ir.mofid.balance.balance.presentation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreditRequest(@NotBlank @Size(max = 64) String transactionId,
                            @Positive long amount) {
}
