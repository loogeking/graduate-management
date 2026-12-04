-- 当前有效去向：每名学生至多一条，审核通过时写入或替换。
CREATE TABLE IF NOT EXISTS CURRENT_DESTINATION (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    student_profile_id BIGINT NOT NULL,
    destination_type VARCHAR(20) NOT NULL,
    employer_or_school VARCHAR(200) NULL,
    study_major VARCHAR(100) NULL,
    employment_date DATE NULL,
    enrollment_date DATE NULL,
    source_submission_id BIGINT NULL,
    deleted_at DATETIME NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_current_destination_student
        UNIQUE (student_profile_id),
    CONSTRAINT fk_current_destination_profile
        FOREIGN KEY (student_profile_id) REFERENCES STUDENT_PROFILE (id),
    CONSTRAINT fk_current_destination_submission
        FOREIGN KEY (source_submission_id) REFERENCES DESTINATION_SUBMISSION (id),
    CONSTRAINT ck_current_destination_type
        CHECK (destination_type IN ('EMPLOYED', 'FURTHER_STUDY', 'UNEMPLOYED')),
    INDEX idx_current_destination_deleted (deleted_at)
) ENGINE = InnoDB;
