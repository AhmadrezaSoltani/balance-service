package ir.mofid.balance.account.domain;

import java.util.Optional;

public interface AccountRepository {

    Optional<Account> findById(String accountId);

    Optional<Account> findByIdForUpdate(String accountId);

    Account save(Account account);
}
