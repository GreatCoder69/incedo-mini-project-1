ALTER TABLE bank_transaction ALTER COLUMN actor_id DROP NOT NULL;
ALTER TABLE bank_transaction ADD CONSTRAINT transaction_actor_by_operation
    CHECK ((operation = 'INTEREST') = (actor_id IS NULL));

CREATE TABLE interest_period (
    period DATE PRIMARY KEY CHECK (EXTRACT(DAY FROM period) = 1),
    annual_rate NUMERIC(9,8) NOT NULL CHECK (annual_rate BETWEEN 0 AND 1)
);

CREATE TABLE interest_run (
    id UUID PRIMARY KEY,
    period DATE NOT NULL REFERENCES interest_period(period),
    requested_by UUID REFERENCES app_user(id),
    started_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    finished_at TIMESTAMPTZ,
    status VARCHAR(12) NOT NULL CHECK (status IN ('RUNNING','COMPLETED','PARTIAL','FAILED','INTERRUPTED')),
    credited_count INTEGER NOT NULL DEFAULT 0 CHECK (credited_count >= 0),
    failed_count INTEGER NOT NULL DEFAULT 0 CHECK (failed_count >= 0)
);
CREATE INDEX idx_interest_run_period ON interest_run(period, started_at DESC, id);

CREATE TABLE interest_result (
    period DATE NOT NULL REFERENCES interest_period(period),
    account_id UUID NOT NULL REFERENCES account(id),
    basis NUMERIC(19,2) CHECK (basis >= 0),
    credited_amount NUMERIC(19,2) NOT NULL DEFAULT 0 CHECK (credited_amount >= 0),
    outcome VARCHAR(16) NOT NULL CHECK (outcome IN ('CREDITED','ZERO','DEFERRED','CLOSED','NOT_ELIGIBLE')),
    transaction_id UUID UNIQUE REFERENCES bank_transaction(id),
    processed_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (period, account_id),
    CHECK ((outcome = 'CREDITED') = (transaction_id IS NOT NULL)),
    CHECK ((outcome = 'CREDITED') = (credited_amount > 0)),
    CHECK (outcome NOT IN ('CREDITED','ZERO','DEFERRED') OR basis IS NOT NULL)
);

CREATE INDEX idx_transaction_posted_operation ON bank_transaction(posted_at, operation, id);
