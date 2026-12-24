ALTER TABLE members ADD COLUMN updated_at DATETIME(6) NULL;
UPDATE members SET updated_at = created_at WHERE updated_at IS NULL;
ALTER TABLE members MODIFY COLUMN updated_at DATETIME(6) NOT NULL;

ALTER TABLE point_transactions ADD COLUMN updated_at DATETIME(6) NULL;
UPDATE point_transactions SET updated_at = created_at WHERE updated_at IS NULL;
ALTER TABLE point_transactions MODIFY COLUMN updated_at DATETIME(6) NOT NULL;
