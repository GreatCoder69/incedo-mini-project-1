CREATE TABLE account_status_audit (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account(id),
    actor_id UUID NOT NULL REFERENCES app_user(id),
    action VARCHAR(12) NOT NULL,
    previous_status VARCHAR(16) NOT NULL,
    new_status VARCHAR(16) NOT NULL,
    reason VARCHAR(240) NOT NULL CHECK (length(btrim(reason)) > 0),
    changed_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    CHECK (
        (action = 'FREEZE' AND previous_status = 'ACTIVE' AND new_status = 'FROZEN') OR
        (action = 'UNFREEZE' AND previous_status = 'FROZEN' AND new_status = 'ACTIVE') OR
        (action = 'CLOSE' AND previous_status = 'ACTIVE' AND new_status = 'CLOSED')
    )
);
CREATE INDEX idx_account_status_audit_account ON account_status_audit(account_id, id DESC);
