-- Who asked for the transfer (Keycloak user id) and who owns the target account.
ALTER TABLE transfers ADD COLUMN initiated_by VARCHAR(64);
-- Transfers made before login existed (local dev data only) have no known initiator.
UPDATE transfers SET initiated_by = 'unknown' WHERE initiated_by IS NULL;
ALTER TABLE transfers ALTER COLUMN initiated_by SET NOT NULL;
ALTER TABLE transfers ADD COLUMN target_owner_id VARCHAR(64);

-- An idempotency key is unique per user, not globally: two users may pick the same key.
ALTER TABLE transfers DROP CONSTRAINT transfers_idempotency_key_key;
ALTER TABLE transfers ADD CONSTRAINT uk_transfers_initiator_key UNIQUE (initiated_by, idempotency_key);

CREATE INDEX idx_transfers_target_owner ON transfers (target_owner_id);
