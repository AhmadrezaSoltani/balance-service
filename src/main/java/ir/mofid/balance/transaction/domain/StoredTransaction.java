package ir.mofid.balance.transaction.domain;

public record StoredTransaction(
        String transactionType,
        String sourceAccountId,
        String destinationAccountId,
        long amount,
        Long resultingSourceBalance,
        Long resultingDestinationBalance) {

    /**
     * True when the incoming payload matches the originally committed operation.
     */
    public boolean samePayload(TransactionType type, String sourceAccountId, String destinationAccountId, long amount) {
        return this.transactionType.equals(type.name())
                && java.util.Objects.equals(this.sourceAccountId, sourceAccountId)
                && java.util.Objects.equals(this.destinationAccountId, destinationAccountId)
                && this.amount == amount;
    }
}