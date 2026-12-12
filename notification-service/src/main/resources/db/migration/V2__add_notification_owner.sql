-- The Keycloak user to notify. Notifications are listed per user, not per account.
-- Rows created before login existed (local dev data only) stay without an owner.
ALTER TABLE notifications ADD COLUMN owner_id VARCHAR(64);

CREATE INDEX idx_notifications_owner ON notifications (owner_id, created_at DESC);
