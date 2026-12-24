ALTER TABLE orders
    ADD COLUMN delivered_at DATETIME(6) NULL,
    ADD COLUMN return_status VARCHAR(24) NULL,
    ADD COLUMN return_reason VARCHAR(500) NULL,
    ADD COLUMN return_rejection_reason VARCHAR(500) NULL,
    ADD COLUMN return_requested_at DATETIME(6) NULL;

UPDATE orders SET delivered_at = updated_at WHERE shipment_status = 'DELIVERED';
