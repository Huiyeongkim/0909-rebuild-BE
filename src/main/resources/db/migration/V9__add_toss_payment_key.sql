ALTER TABLE orders ADD COLUMN payment_key VARCHAR(200) NULL;
ALTER TABLE orders ADD CONSTRAINT uk_orders_payment_key UNIQUE (payment_key);
