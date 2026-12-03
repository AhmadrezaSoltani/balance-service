package ir.mofid.balance.account.presentation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AccountRequest(@NotBlank @Size(max = 64) String accountId) {
}
