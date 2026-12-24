ALTER TABLE orders
    ADD COLUMN recovery_attempts INT NOT NULL DEFAULT 0,
    ADD COLUMN recovery_started_at DATETIME(6) NULL,
    ADD COLUMN next_recovery_attempt_at DATETIME(6) NULL,
    ADD COLUMN recovery_error_code VARCHAR(32) NULL;

UPDATE orders SET recovery_started_at = created_at,
    next_recovery_attempt_at = payment_expires_at
WHERE status = 'PAYMENT_PENDING';

UPDATE orders SET recovery_started_at = updated_at,
    next_recovery_attempt_at = updated_at
WHERE status = 'CANCEL_REQUESTED';

CREATE INDEX idx_orders_recovery_due
    ON orders (status, next_recovery_attempt_at, id);
