CREATE TABLE notifications (
    id          UUID         PRIMARY KEY,
    account_id  UUID         NOT NULL,
    transfer_id UUID         NOT NULL,
    type        VARCHAR(32)  NOT NULL,
    message     VARCHAR(500) NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_notifications_account ON notifications (account_id, created_at DESC);

-- Idempotent consumer: Kafka may deliver an event more than once, the primary key
-- on event_id makes sure it is handled only once.
CREATE TABLE processed_events (
    event_id     UUID PRIMARY KEY,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL
);
