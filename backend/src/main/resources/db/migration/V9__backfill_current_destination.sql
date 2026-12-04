-- 功能上线前已审核通过、但还没有当前去向的学生，按最近一次通过的申请补一条当前去向。
-- 只补有效档案，且不覆盖已有当前去向。
INSERT INTO CURRENT_DESTINATION (
    student_profile_id, destination_type, employer_or_school, study_major,
    employment_date, enrollment_date, source_submission_id
)
SELECT s.student_profile_id,
       s.destination_type,
       s.employer_or_school,
       s.study_major,
       s.employment_date,
       s.enrollment_date,
       s.id
FROM DESTINATION_SUBMISSION s
JOIN (
    SELECT student_profile_id, MAX(id) AS latest_id
    FROM DESTINATION_SUBMISSION
    WHERE status = 'APPROVED'
    GROUP BY student_profile_id
) latest ON latest.latest_id = s.id
JOIN STUDENT_PROFILE p ON p.id = s.student_profile_id AND p.deleted_at IS NULL
LEFT JOIN CURRENT_DESTINATION c ON c.student_profile_id = s.student_profile_id
WHERE c.id IS NULL;
