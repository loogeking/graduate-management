-- 去向操作审计：审核通过与管理员直接维护都会追加一条记录。
CREATE TABLE IF NOT EXISTS DESTINATION_AUDIT (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    student_profile_id BIGINT NOT NULL,
    current_destination_id BIGINT NULL,
    source_submission_id BIGINT NULL,
    operator_id BIGINT NOT NULL,
    action_type VARCHAR(30) NOT NULL,
    before_snapshot JSON NULL,
    after_snapshot JSON NULL,
    operated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_destination_audit_profile
        FOREIGN KEY (student_profile_id) REFERENCES STUDENT_PROFILE (id),
    CONSTRAINT fk_destination_audit_current
        FOREIGN KEY (current_destination_id) REFERENCES CURRENT_DESTINATION (id),
    CONSTRAINT fk_destination_audit_submission
        FOREIGN KEY (source_submission_id) REFERENCES DESTINATION_SUBMISSION (id),
    CONSTRAINT fk_destination_audit_operator
        FOREIGN KEY (operator_id) REFERENCES SYS_USER (id),
    CONSTRAINT ck_destination_audit_action
        CHECK (action_type IN ('ADMIN_CREATE', 'ADMIN_UPDATE', 'ADMIN_DELETE', 'STUDENT_APPROVED')),
    INDEX idx_destination_audit_profile (student_profile_id),
    INDEX idx_destination_audit_operated (operated_at)
) ENGINE = InnoDB;
