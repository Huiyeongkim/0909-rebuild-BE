CREATE TABLE operator_applications (
    id BIGINT NOT NULL AUTO_INCREMENT,
    member_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_operator_applications_member UNIQUE (member_id),
    CONSTRAINT fk_operator_applications_member FOREIGN KEY (member_id) REFERENCES members (id)
);
