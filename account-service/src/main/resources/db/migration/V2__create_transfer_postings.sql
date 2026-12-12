-- One row per transfer already applied to the balances. The primary key on transfer_id
-- is what makes posting idempotent: a retried transfer can never move money twice.
CREATE TABLE transfer_postings (
    transfer_id       UUID           PRIMARY KEY,
    source_account_id UUID           NOT NULL REFERENCES accounts (id),
    target_account_id UUID           NOT NULL REFERENCES accounts (id),
    amount            NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    currency          VARCHAR(3)     NOT NULL,
    posted_at         TIMESTAMP WITH TIME ZONE NOT NULL
);
