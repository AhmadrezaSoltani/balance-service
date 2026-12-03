package ir.mofid.balance;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class FinancialOperationsIntegrationTest extends AbstractPostgresIntegrationTest {

    @Test
    void successfulCreditDebitAndTransfer() {
        createAccount("acc-1");
        createAccount("acc-2");

        ResponseEntity<Map<String, Object>> credit = post("/api/v1/accounts/acc-1/credit",
                Map.of("transactionId", "tx-100", "amount", 1000));
        assertThat(credit.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(credit.getBody().get("applied")).isEqualTo(true);
        assertThat(((Number) credit.getBody().get("resultingBalance")).longValue()).isEqualTo(1000L);
        assertThat(balanceOf("acc-1")).isEqualTo(1000L);

        ResponseEntity<Map<String, Object>> debit = post("/api/v1/accounts/acc-1/debit",
                Map.of("transactionId", "tx-101", "amount", 300));
        assertThat(debit.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((Number) debit.getBody().get("resultingBalance")).longValue()).isEqualTo(700L);
        assertThat(balanceOf("acc-1")).isEqualTo(700L);

        ResponseEntity<Map<String, Object>> transfer = post("/api/v1/transfers",
                Map.of("transactionId", "tx-102",
                        "sourceAccountId", "acc-1",
                        "destinationAccountId", "acc-2",
                        "amount", 200));
        assertThat(transfer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(transfer.getBody().get("applied")).isEqualTo(true);
        assertThat(((Number) transfer.getBody().get("sourceResultingBalance")).longValue()).isEqualTo(500L);
        assertThat(((Number) transfer.getBody().get("destinationResultingBalance")).longValue()).isEqualTo(200L);
        assertThat(balanceOf("acc-1")).isEqualTo(500L);
        assertThat(balanceOf("acc-2")).isEqualTo(200L);
        assertThat(balanceViaApi("acc-1")).isEqualTo(500L);
    }

    @Test
    void failedTransferRollsBackEverythingIncludingClaim() {
        createAccount("acc-a");
        createAccount("acc-b");
        post("/api/v1/accounts/acc-a/credit",
                Map.of("transactionId", "tx-seed", "amount", 100));

        ResponseEntity<Map<String, Object>> failed = post("/api/v1/transfers",
                Map.of("transactionId", "tx-fail",
                        "sourceAccountId", "acc-a",
                        "destinationAccountId", "acc-b",
                        "amount", 5000));
        assertThat(failed.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(failed.getBody().get("code")).isEqualTo("INSUFFICIENT_BALANCE");
        assertThat(balanceOf("acc-a")).isEqualTo(100L);
        assertThat(balanceOf("acc-b")).isZero();
        assertThat(claimCount("tx-fail")).isZero();
    }

    @Test
    void unknownAccountsReturn404WithoutPersistingClaim() {
        ResponseEntity<Map<String, Object>> response = post("/api/v1/accounts/ghost/credit",
                Map.of("transactionId", "tx-ghost", "amount", 10));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().get("code")).isEqualTo("ACCOUNT_NOT_FOUND");
        assertThat(claimCount("tx-ghost")).isZero();
    }

    @Test
    void sameAccountTransferRejectedBeforeClaim() {
        createAccount("acc-s");
        ResponseEntity<Map<String, Object>> response = post("/api/v1/transfers",
                Map.of("transactionId", "tx-same",
                        "sourceAccountId", "acc-s",
                        "destinationAccountId", "acc-s",
                        "amount", 1));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(claimCount("tx-same")).isZero();
    }

    @Test
    void duplicateCreditReturnsOriginalResultWithAppliedFalse() {
        createAccount("acc-i");
        ResponseEntity<Map<String, Object>> first = post("/api/v1/accounts/acc-i/credit",
                Map.of("transactionId", "tx-idem", "amount", 500));
        assertThat(((Number) first.getBody().get("resultingBalance")).longValue()).isEqualTo(500L);

        ResponseEntity<Map<String, Object>> duplicate = post("/api/v1/accounts/acc-i/credit",
                Map.of("transactionId", "tx-idem", "amount", 500));
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(duplicate.getBody().get("applied")).isEqualTo(false);
        assertThat(((Number) duplicate.getBody().get("resultingBalance")).longValue()).isEqualTo(500L);
        assertThat(balanceOf("acc-i")).isEqualTo(500L);
        assertThat(claimCount("tx-idem")).isEqualTo(1);
    }

    @Test
    void duplicateDebitAndTransferAreIdempotentToo() {
        createAccount("acc-d1");
        createAccount("acc-d2");
        post("/api/v1/accounts/acc-d1/credit",
                Map.of("transactionId", "tx-seed2", "amount", 1000));
        post("/api/v1/accounts/acc-d1/debit",
                Map.of("transactionId", "tx-debit", "amount", 100));

        ResponseEntity<Map<String, Object>> debitDup = post("/api/v1/accounts/acc-d1/debit",
                Map.of("transactionId", "tx-debit", "amount", 100));
        assertThat(debitDup.getBody().get("applied")).isEqualTo(false);
        assertThat(((Number) debitDup.getBody().get("resultingBalance")).longValue()).isEqualTo(900L);
        assertThat(balanceOf("acc-d1")).isEqualTo(900L);

        post("/api/v1/transfers",
                Map.of("transactionId", "tx-tr",
                        "sourceAccountId", "acc-d1",
                        "destinationAccountId", "acc-d2",
                        "amount", 50));

        ResponseEntity<Map<String, Object>> transferDup = post("/api/v1/transfers",
                Map.of("transactionId", "tx-tr",
                        "sourceAccountId", "acc-d1",
                        "destinationAccountId", "acc-d2",
                        "amount", 50));
        assertThat(transferDup.getBody().get("applied")).isEqualTo(false);
        assertThat(((Number) transferDup.getBody().get("sourceResultingBalance")).longValue()).isEqualTo(850L);
        assertThat(((Number) transferDup.getBody().get("destinationResultingBalance")).longValue()).isEqualTo(50L);
        assertThat(balanceOf("acc-d1")).isEqualTo(850L);
        assertThat(balanceOf("acc-d2")).isEqualTo(50L);
    }

    @Test
    void sameTransactionIdWithDifferentPayloadReturns409() {
        createAccount("acc-p");
        post("/api/v1/accounts/acc-p/credit",
                Map.of("transactionId", "tx-pay", "amount", 100));

        ResponseEntity<Map<String, Object>> amountConflict = post("/api/v1/accounts/acc-p/credit",
                Map.of("transactionId", "tx-pay", "amount", 999));
        assertThat(amountConflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(amountConflict.getBody().get("code")).isEqualTo("DUPLICATE_TRANSACTION_CONFLICT");

        ResponseEntity<Map<String, Object>> typeConflict = post("/api/v1/accounts/acc-p/debit",
                Map.of("transactionId", "tx-pay", "amount", 100));
        assertThat(typeConflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        createAccount("acc-p2");
        ResponseEntity<Map<String, Object>> accountConflict = post("/api/v1/accounts/acc-p2/credit",
                Map.of("transactionId", "tx-pay", "amount", 100));
        assertThat(accountConflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        assertThat(balanceOf("acc-p")).isEqualTo(100L);
        assertThat(balanceOf("acc-p2")).isZero();
    }

    @Test
    void replayReturnsOriginalResultEvenAfterLaterOperations() {
        createAccount("acc-r");
        ResponseEntity<Map<String, Object>> original = post("/api/v1/accounts/acc-r/credit",
                Map.of("transactionId", "tx-orig", "amount", 500));
        long originalResult = ((Number) original.getBody().get("resultingBalance")).longValue();
        assertThat(originalResult).isEqualTo(500L);

        post("/api/v1/accounts/acc-r/credit",
                Map.of("transactionId", "tx-later", "amount", 1000));
        post("/api/v1/accounts/acc-r/debit",
                Map.of("transactionId", "tx-later2", "amount", 700));
        assertThat(balanceOf("acc-r")).isEqualTo(800L);

        ResponseEntity<Map<String, Object>> replay = post("/api/v1/accounts/acc-r/credit",
                Map.of("transactionId", "tx-orig", "amount", 500));
        assertThat(replay.getBody().get("applied")).isEqualTo(false);
        assertThat(((Number) replay.getBody().get("resultingBalance")).longValue()).isEqualTo(originalResult);
    }

    @Test
    void everyCommittedTransactionHasResultingBalancesPopulated() {
        createAccount("acc-c1");
        createAccount("acc-c2");
        post("/api/v1/accounts/acc-c1/credit",
                Map.of("transactionId", "tx-c1", "amount", 400));
        post("/api/v1/accounts/acc-c1/debit",
                Map.of("transactionId", "tx-c2", "amount", 100));
        post("/api/v1/transfers",
                Map.of("transactionId", "tx-c3",
                        "sourceAccountId", "acc-c1",
                        "destinationAccountId", "acc-c2",
                        "amount", 50));

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT transaction_id, transaction_type, resulting_source_balance, resulting_destination_balance FROM balance_transactions ORDER BY id");
        assertThat(rows).hasSize(3);

        Map<String, Object> credit = rows.get(0);
        assertThat(credit.get("transaction_type")).isEqualTo("CREDIT");
        assertThat(credit.get("resulting_source_balance")).isNull();
        assertThat(credit.get("resulting_destination_balance")).isEqualTo(400L);

        Map<String, Object> debit = rows.get(1);
        assertThat(debit.get("transaction_type")).isEqualTo("DEBIT");
        assertThat(debit.get("resulting_source_balance")).isEqualTo(300L);
        assertThat(debit.get("resulting_destination_balance")).isNull();

        Map<String, Object> transfer = rows.get(2);
        assertThat(transfer.get("transaction_type")).isEqualTo("TRANSFER");
        assertThat(transfer.get("resulting_source_balance")).isEqualTo(250L);
        assertThat(transfer.get("resulting_destination_balance")).isEqualTo(50L);

        assertThat(balanceOf("acc-c1")).isEqualTo(250L);
    }

    @Test
    void databaseConstraintsAreEnforced() {
        createAccount("acc-db");

        assertThatThrownBy(() -> jdbc.update("UPDATE accounts SET balance = -1 WHERE account_id = 'acc-db'"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO accounts (account_id, balance) VALUES ('acc-db', 0)"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> {
            jdbc.update("INSERT INTO balance_transactions (transaction_id, transaction_type, destination_account_id, amount, resulting_destination_balance) VALUES ('tx-dup', 'CREDIT', 'acc-db', 1, 1)");
            jdbc.update("INSERT INTO balance_transactions (transaction_id, transaction_type, destination_account_id, amount, resulting_destination_balance) VALUES ('tx-dup', 'CREDIT', 'acc-db', 1, 1)");
        }).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO balance_transactions (transaction_id, transaction_type, destination_account_id, amount) VALUES ('tx-neg', 'CREDIT', 'acc-db', 0)"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO balance_transactions (transaction_id, transaction_type, source_account_id, destination_account_id, amount) VALUES ('tx-bad', 'CREDIT', 'acc-db', 'acc-db', 1)"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void duplicateAccountCreationReturns409() {
        createAccount("acc-dup");
        ResponseEntity<Map<String, Object>> response = rest.exchange("/api/v1/accounts",
                HttpMethod.POST, json(Map.of("accountId", "acc-dup")), MAP_TYPE);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().get("code")).isEqualTo("ACCOUNT_ALREADY_EXISTS");
    }

    @Test
    void validationFailuresReturn400() {
        ResponseEntity<Map<String, Object>> missingId = rest.exchange("/api/v1/accounts",
                HttpMethod.POST, json(Map.of()), MAP_TYPE);
        assertThat(missingId.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(missingId.getBody().get("code")).isEqualTo("VALIDATION_FAILED");

        createAccount("acc-v");
        ResponseEntity<Map<String, Object>> nonPositive = post("/api/v1/accounts/acc-v/credit",
                Map.of("transactionId", "tx-v", "amount", 0));
        assertThat(nonPositive.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
