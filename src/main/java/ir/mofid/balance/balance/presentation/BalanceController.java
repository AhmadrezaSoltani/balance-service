package ir.mofid.balance.balance.presentation;

import ir.mofid.balance.balance.application.BalanceApplicationService;
import ir.mofid.balance.balance.presentation.dto.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class BalanceController {

    private final BalanceApplicationService balanceService;

    public BalanceController(BalanceApplicationService balanceService) {
        this.balanceService = balanceService;
    }

    @PostMapping("/accounts/{accountId}/credit")
    public CreditResponse credit(@PathVariable String accountId,
                                 @Valid @RequestBody CreditRequest request) {
        return balanceService.credit(accountId, request.transactionId(), request.amount());
    }

    @PostMapping("/accounts/{accountId}/debit")
    public DebitResponse debit(@PathVariable String accountId,
                               @Valid @RequestBody DebitRequest request) {
        return balanceService.debit(accountId, request.transactionId(), request.amount());
    }

    @PostMapping("/transfers")
    public TransferResponse transfer(@Valid @RequestBody TransferRequest request) {
        return balanceService.transfer(request.transactionId(), request.sourceAccountId(),
                request.destinationAccountId(), request.amount());
    }
}
