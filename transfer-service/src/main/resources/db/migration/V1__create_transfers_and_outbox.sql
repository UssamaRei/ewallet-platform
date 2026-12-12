CREATE TABLE transfers (
    id                UUID           PRIMARY KEY,
    -- Sent by the client in the Idempotency-Key header: a retried request finds its transfer here.
    idempotency_key   VARCHAR(64)    NOT NULL UNIQUE,
    source_account_id UUID           NOT NULL,
    target_account_id UUID           NOT NULL,
    amount            NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    currency          VARCHAR(3),
    status            VARCHAR(16)    NOT NULL,
    failure_reason    VARCHAR(255),
    version           BIGINT         NOT NULL,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_transfers_source ON transfers (source_account_id);
CREATE INDEX idx_transfers_target ON transfers (target_account_id);
CREATE INDEX idx_transfers_pending ON transfers (created_at) WHERE status = 'PENDING';

-- Transactional outbox: events are written in the same transaction as the transfer,
-- then a poller publishes them to Kafka. No event is lost if Kafka is down.
CREATE TABLE outbox_events (
    id           UUID        PRIMARY KEY,
    aggregate_id UUID        NOT NULL,
    event_type   VARCHAR(64) NOT NULL,
    payload      TEXT        NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_outbox_unpublished ON outbox_events (created_at) WHERE published_at IS NULL;
