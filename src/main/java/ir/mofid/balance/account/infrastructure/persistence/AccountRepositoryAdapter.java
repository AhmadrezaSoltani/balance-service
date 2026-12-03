package ir.mofid.balance.account.infrastructure.persistence;

import ir.mofid.balance.account.domain.Account;
import ir.mofid.balance.account.domain.AccountRepository;
import ir.mofid.balance.shared.exception.AccountAlreadyExistsException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import java.sql.SQLException;
import java.util.Optional;

@Repository
public class AccountRepositoryAdapter implements AccountRepository {

    private final AccountJpaRepository jpaRepository;

    public AccountRepositoryAdapter(AccountJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Optional<Account> findById(String accountId) {
        return jpaRepository.findByAccountId(accountId);
    }

    @Override
    public Optional<Account> findByIdForUpdate(String accountId) {
        return jpaRepository.findWithLockByAccountId(accountId);
    }

    @Override
    public Account save(Account account) {
        try {
            return jpaRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            Throwable cause = e.getMostSpecificCause();
            String sqlState = cause instanceof SQLException sqlException
                    ? sqlException.getSQLState()
                    : "";
            if ("23505".equals(sqlState)) {
                throw new AccountAlreadyExistsException(account.getAccountId());
            }
            throw e;
        }
    }
}
