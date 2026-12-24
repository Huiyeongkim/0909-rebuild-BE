ALTER TABLE orders
    ADD COLUMN shipment_status VARCHAR(24),
    ADD COLUMN next_shipment_transition_at DATETIME(6);

CREATE INDEX idx_orders_shipment_due
    ON orders (shipment_status, next_shipment_transition_at);
