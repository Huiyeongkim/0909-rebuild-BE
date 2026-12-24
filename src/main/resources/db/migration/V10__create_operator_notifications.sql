CREATE TABLE operator_notifications (
    id BIGINT NOT NULL AUTO_INCREMENT,
    recipient_id BIGINT NOT NULL,
    event_key VARCHAR(80) NOT NULL,
    type VARCHAR(24) NOT NULL,
    group_buy_id BIGINT NOT NULL,
    order_id BIGINT,
    quantity INT,
    paid_quantity INT,
    target_quantity INT,
    read_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_operator_notifications_recipient FOREIGN KEY (recipient_id) REFERENCES members (id),
    CONSTRAINT fk_operator_notifications_group_buy FOREIGN KEY (group_buy_id) REFERENCES group_buys (id),
    CONSTRAINT uk_operator_notifications_event UNIQUE (event_key)
);

CREATE INDEX idx_operator_notifications_recipient_created
    ON operator_notifications (recipient_id, created_at, id);
CREATE INDEX idx_operator_notifications_recipient_read
    ON operator_notifications (recipient_id, read_at);
