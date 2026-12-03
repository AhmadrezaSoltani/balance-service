package ir.mofid.balance.account.presentation;

import ir.mofid.balance.account.application.AccountApplicationService;
import ir.mofid.balance.account.presentation.dto.AccountRequest;
import ir.mofid.balance.account.presentation.dto.AccountResponse;
import ir.mofid.balance.account.presentation.dto.BalanceResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountApplicationService accountService;

    public AccountController(AccountApplicationService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody AccountRequest request) {
        var account = accountService.createAccount(request.accountId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new AccountResponse(account.getAccountId(), account.getBalance()));
    }

    @GetMapping("/{accountId}/balance")
    public BalanceResponse balance(@PathVariable String accountId) {
        var account = accountService.getAccount(accountId);
        return new BalanceResponse(account.getAccountId(), account.getBalance());
    }
}
