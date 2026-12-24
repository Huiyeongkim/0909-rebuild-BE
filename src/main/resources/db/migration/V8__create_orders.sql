ALTER TABLE group_buys ADD COLUMN reserved_quantity INT NOT NULL DEFAULT 0;

CREATE TABLE orders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    group_buy_id BIGINT NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL,
    toss_order_id VARCHAR(64) NOT NULL,
    address_id BIGINT NOT NULL,
    product_name VARCHAR(120) NOT NULL,
    thumbnail_image_id BIGINT,
    unit_price BIGINT NOT NULL,
    quantity INT NOT NULL,
    total_price BIGINT NOT NULL,
    point_amount BIGINT NOT NULL,
    toss_amount BIGINT NOT NULL,
    status VARCHAR(24) NOT NULL,
    payment_status VARCHAR(24) NOT NULL,
    payment_expires_at DATETIME(6) NOT NULL,
    recipient_name VARCHAR(100) NOT NULL,
    phone VARCHAR(30) NOT NULL,
    postal_code VARCHAR(20) NOT NULL,
    address_line1 VARCHAR(255) NOT NULL,
    address_line2 VARCHAR(255),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_orders_member FOREIGN KEY (member_id) REFERENCES members (id),
    CONSTRAINT fk_orders_group_buy FOREIGN KEY (group_buy_id) REFERENCES group_buys (id),
    CONSTRAINT uk_orders_member_idempotency UNIQUE (member_id, idempotency_key),
    CONSTRAINT uk_orders_toss_order_id UNIQUE (toss_order_id)
);

CREATE INDEX idx_orders_member_created ON orders (member_id, created_at, id);
CREATE INDEX idx_orders_group_buy_status ON orders (group_buy_id, status);
CREATE INDEX idx_orders_payment_expires ON orders (payment_status, payment_expires_at);
