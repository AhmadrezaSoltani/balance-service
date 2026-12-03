package ir.mofid.balance.transaction.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StoredTransactionTest {

    @Test
    void identicalPayloadMatches() {
        StoredTransaction stored = stored("TRANSFER", "acc-1", "acc-2", 50L);
        assertThat(stored.samePayload(TransactionType.TRANSFER, "acc-1", "acc-2", 50L)).isTrue();
    }

    @Test
    void differentAmountDoesNotMatch() {
        StoredTransaction stored = stored("DEBIT", "acc-1", null, 50L);
        assertThat(stored.samePayload(TransactionType.DEBIT, "acc-1", null, 51L)).isFalse();
    }

    @Test
    void differentTypeDoesNotMatch() {
        StoredTransaction stored = stored("CREDIT", null, "acc-1", 50L);
        assertThat(stored.samePayload(TransactionType.DEBIT, null, "acc-1", 50L)).isFalse();
    }

    @Test
    void differentAccountsDoNotMatch() {
        StoredTransaction transfer = stored("TRANSFER", "acc-1", "acc-2", 50L);
        assertThat(transfer.samePayload(TransactionType.TRANSFER, "acc-2", "acc-1", 50L)).isFalse();

        StoredTransaction credit = stored("CREDIT", null, "acc-1", 50L);
        assertThat(credit.samePayload(TransactionType.CREDIT, null, "acc-2", 50L)).isFalse();

        StoredTransaction debit = stored("DEBIT", "acc-1", null, 50L);
        assertThat(debit.samePayload(TransactionType.DEBIT, "acc-2", null, 50L)).isFalse();
    }

    private static StoredTransaction stored(String type, String src, String dst, long amount) {
        return new StoredTransaction(type, src, dst, amount, 100L, 200L);
    }
}
