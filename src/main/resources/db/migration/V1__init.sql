CREATE TABLE accounts (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id  VARCHAR(64)  NOT NULL,
    balance     BIGINT       NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_accounts_account_id UNIQUE (account_id),
    CONSTRAINT chk_accounts_balance_non_negative CHECK (balance >= 0)
);

CREATE TABLE balance_transactions (
    id                            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transaction_id                VARCHAR(64)  NOT NULL,
    transaction_type              VARCHAR(16)  NOT NULL,
    source_account_id             VARCHAR(64),
    destination_account_id        VARCHAR(64),
    amount                        BIGINT       NOT NULL,
    resulting_source_balance      BIGINT,
    resulting_destination_balance BIGINT,
    created_at                    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_balance_transactions_tx_id UNIQUE (transaction_id),
    CONSTRAINT chk_bt_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_bt_resulting_non_negative CHECK (
        (resulting_source_balance IS NULL OR resulting_source_balance >= 0)
        AND (resulting_destination_balance IS NULL OR resulting_destination_balance >= 0)),
    CONSTRAINT chk_bt_type CHECK (transaction_type IN ('CREDIT','DEBIT','TRANSFER')),
    CONSTRAINT chk_bt_credit_shape CHECK (
        transaction_type <> 'CREDIT'
        OR (source_account_id IS NULL AND destination_account_id IS NOT NULL)),
    CONSTRAINT chk_bt_debit_shape CHECK (
        transaction_type <> 'DEBIT'
        OR (source_account_id IS NOT NULL AND destination_account_id IS NULL)),
    CONSTRAINT chk_bt_transfer_shape CHECK (
        transaction_type <> 'TRANSFER'
        OR (source_account_id IS NOT NULL AND destination_account_id IS NOT NULL)),

    CONSTRAINT chk_bt_result_shape CHECK (
        (resulting_source_balance IS NULL AND resulting_destination_balance IS NULL)
     OR (transaction_type = 'CREDIT'
            AND resulting_source_balance IS NULL
            AND resulting_destination_balance IS NOT NULL)
     OR (transaction_type = 'DEBIT'
            AND resulting_source_balance IS NOT NULL
            AND resulting_destination_balance IS NULL)
     OR (transaction_type = 'TRANSFER'
            AND resulting_source_balance IS NOT NULL
            AND resulting_destination_balance IS NOT NULL))
);
