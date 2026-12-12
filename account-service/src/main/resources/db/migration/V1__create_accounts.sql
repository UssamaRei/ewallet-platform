CREATE TABLE accounts (
    id             UUID           PRIMARY KEY,
    account_number VARCHAR(24)    NOT NULL UNIQUE,
    owner_id       VARCHAR(64)    NOT NULL,
    owner_name     VARCHAR(100)   NOT NULL,
    currency       VARCHAR(3)     NOT NULL,
    balance        NUMERIC(19, 2) NOT NULL CHECK (balance >= 0),
    status         VARCHAR(16)    NOT NULL,
    version        BIGINT         NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_accounts_owner_id ON accounts (owner_id);
