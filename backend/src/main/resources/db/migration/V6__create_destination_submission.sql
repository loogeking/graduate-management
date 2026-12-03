-- 学生毕业去向申请。首次提交写入 PENDING 状态。
-- 审核通过、退回、当前去向与审计在后续任务接入。
CREATE TABLE IF NOT EXISTS DESTINATION_SUBMISSION (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    student_profile_id BIGINT NOT NULL,
    destination_type VARCHAR(20) NOT NULL,
    employer_or_school VARCHAR(200) NULL,
    study_major VARCHAR(100) NULL,
    employment_date DATE NULL,
    enrollment_date DATE NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    review_comment VARCHAR(500) NULL,
    reviewer_id BIGINT NULL,
    reviewed_at DATETIME NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_destination_submission_profile
        FOREIGN KEY (student_profile_id) REFERENCES STUDENT_PROFILE (id),
    CONSTRAINT fk_destination_submission_reviewer
        FOREIGN KEY (reviewer_id) REFERENCES SYS_USER (id),
    CONSTRAINT ck_destination_submission_type
        CHECK (destination_type IN ('EMPLOYED', 'FURTHER_STUDY', 'UNEMPLOYED')),
    CONSTRAINT ck_destination_submission_status
        CHECK (status IN ('PENDING', 'RETURNED', 'APPROVED')),
    INDEX idx_destination_submission_profile (student_profile_id),
    INDEX idx_destination_submission_status (status),
    INDEX idx_destination_submission_created (created_at)
) ENGINE = InnoDB;
