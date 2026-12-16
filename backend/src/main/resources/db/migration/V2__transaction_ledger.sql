CREATE SEQUENCE account_number_seq START WITH 100000000004 MAXVALUE 999999999999;

CREATE TABLE bank_transaction (
    id UUID PRIMARY KEY,
    actor_id UUID NOT NULL REFERENCES app_user(id),
    request_id UUID NOT NULL,
    operation VARCHAR(16) NOT NULL CHECK (operation IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER', 'INTEREST')),
    account_id UUID NOT NULL REFERENCES account(id),
    destination_id UUID REFERENCES account(id),
    amount NUMERIC(19,2) NOT NULL CHECK (amount > 0),
    posted_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    UNIQUE (actor_id, request_id),
    CHECK ((operation = 'TRANSFER') = (destination_id IS NOT NULL)),
    CHECK (destination_id IS NULL OR destination_id <> account_id)
);

CREATE TABLE account_entry (
    entry_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transaction_id UUID NOT NULL REFERENCES bank_transaction(id),
    account_id UUID NOT NULL REFERENCES account(id),
    signed_amount NUMERIC(19,2) NOT NULL CHECK (signed_amount <> 0),
    balance_after NUMERIC(19,2) NOT NULL CHECK (balance_after >= 0),
    UNIQUE (transaction_id, account_id)
);
CREATE INDEX idx_account_entry_statement ON account_entry(account_id, entry_id);
