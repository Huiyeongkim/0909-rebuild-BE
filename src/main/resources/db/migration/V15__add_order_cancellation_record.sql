ALTER TABLE orders
    ADD COLUMN cancellation_reason VARCHAR(32) NULL,
    ADD COLUMN cancellation_requested_at DATETIME(6) NULL,
    ADD COLUMN cancellation_completed_at DATETIME(6) NULL,
    ADD COLUMN refund_policy_id VARCHAR(32) NULL,
    ADD COLUMN refund_point_amount BIGINT NULL,
    ADD COLUMN refund_toss_amount BIGINT NULL;
