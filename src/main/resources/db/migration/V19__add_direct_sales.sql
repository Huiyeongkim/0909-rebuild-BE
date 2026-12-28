ALTER TABLE products
    ADD COLUMN sale_price BIGINT,
    ADD COLUMN sale_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN stock_quantity INT NOT NULL DEFAULT 0,
    ADD COLUMN reserved_quantity INT NOT NULL DEFAULT 0,
    ADD COLUMN sale_published_at DATETIME(6),
    ADD CONSTRAINT ck_product_stock CHECK (stock_quantity >= reserved_quantity AND reserved_quantity >= 0),
    ADD CONSTRAINT ck_product_sale_price CHECK (sale_price IS NULL OR sale_price > 0);

ALTER TABLE orders
    ADD COLUMN product_id BIGINT,
    ADD COLUMN order_type VARCHAR(20) NOT NULL DEFAULT 'GROUP_BUY',
    MODIFY COLUMN group_buy_id BIGINT NULL;
UPDATE orders o JOIN group_buys g ON o.group_buy_id = g.id SET o.product_id = g.product_id;
ALTER TABLE orders
    MODIFY COLUMN product_id BIGINT NOT NULL,
    ADD CONSTRAINT fk_orders_product FOREIGN KEY (product_id) REFERENCES products(id),
    ADD CONSTRAINT ck_order_sale_type CHECK (
        (order_type = 'DIRECT' AND group_buy_id IS NULL) OR
        (order_type = 'GROUP_BUY' AND group_buy_id IS NOT NULL));
CREATE INDEX idx_orders_product_type ON orders(product_id, order_type);
CREATE INDEX idx_products_sale_published ON products(sale_published_at, archived_at);

ALTER TABLE operator_notifications
    ADD COLUMN product_id BIGINT,
    MODIFY COLUMN group_buy_id BIGINT NULL;
UPDATE operator_notifications n JOIN group_buys g ON n.group_buy_id = g.id SET n.product_id = g.product_id;
ALTER TABLE operator_notifications
    MODIFY COLUMN product_id BIGINT NOT NULL,
    ADD CONSTRAINT fk_notifications_product FOREIGN KEY (product_id) REFERENCES products(id);
