CREATE TABLE group_buys (
    id BIGINT NOT NULL AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    title VARCHAR(120) NOT NULL,
    unit_price BIGINT NOT NULL,
    target_quantity INT NOT NULL,
    max_quantity INT NOT NULL,
    paid_quantity INT NOT NULL DEFAULT 0,
    final_paid_quantity INT,
    starts_at DATETIME(6) NOT NULL,
    ends_at DATETIME(6) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_group_buys_product FOREIGN KEY (product_id) REFERENCES products (id)
);

CREATE INDEX idx_group_buys_product ON group_buys (product_id);
CREATE INDEX idx_group_buys_status_created ON group_buys (status, created_at);
CREATE INDEX idx_group_buys_ends_at ON group_buys (ends_at);
