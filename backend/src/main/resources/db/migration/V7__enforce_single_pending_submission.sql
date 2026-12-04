-- 同一学生最多只能有一条待审核申请。
-- 先关闭历史上可能出现的重复待审记录（每人保留最新一条），再添加生成列唯一约束。

UPDATE DESTINATION_SUBMISSION s
JOIN (
    SELECT student_profile_id, MAX(id) AS keep_id
    FROM DESTINATION_SUBMISSION
    WHERE status = 'PENDING'
    GROUP BY student_profile_id
    HAVING COUNT(*) > 1
) duplicates
    ON duplicates.student_profile_id = s.student_profile_id
SET s.status = 'RETURNED',
    s.review_comment = '系统迁移：同一学生存在多条待审申请，自动关闭较早记录',
    s.reviewed_at = NOW()
WHERE s.status = 'PENDING'
  AND s.id <> duplicates.keep_id;

ALTER TABLE DESTINATION_SUBMISSION
    ADD COLUMN pending_student_id BIGINT GENERATED ALWAYS AS (
        CASE WHEN status = 'PENDING' THEN student_profile_id ELSE NULL END
    ) STORED,
    ADD CONSTRAINT uq_destination_submission_pending
        UNIQUE (pending_student_id);
