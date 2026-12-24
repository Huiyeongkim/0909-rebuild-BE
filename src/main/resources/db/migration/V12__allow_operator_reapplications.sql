ALTER TABLE operator_applications
    ADD COLUMN rejection_reason VARCHAR(500) NULL;

CREATE INDEX idx_operator_applications_member_latest
    ON operator_applications (member_id, created_at DESC, id DESC);

ALTER TABLE operator_applications
    DROP INDEX uk_operator_applications_member;
