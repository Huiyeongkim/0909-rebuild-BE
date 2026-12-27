ALTER TABLE products ADD COLUMN archived_at DATETIME(6) NULL;

CREATE INDEX idx_products_owner_archived ON products (owner_id, archived_at);
