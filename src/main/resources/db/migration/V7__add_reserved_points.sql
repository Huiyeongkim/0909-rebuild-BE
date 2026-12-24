ALTER TABLE members ADD COLUMN reserved_points BIGINT NOT NULL DEFAULT 0;

CREATE INDEX idx_point_transactions_member_created ON point_transactions (member_id, created_at, id);
