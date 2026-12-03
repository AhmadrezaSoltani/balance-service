package ir.mofid.balance.account.application;

import ir.mofid.balance.account.domain.Account;
import ir.mofid.balance.account.domain.AccountRepository;
import ir.mofid.balance.shared.exception.AccountNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountApplicationService {

    private final AccountRepository accountRepository;

    public AccountApplicationService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Transactional
    public Account createAccount(String accountId) {
        return accountRepository.save(new Account(accountId));
    }

    @Transactional
    public Account getAccount(String accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }
}
