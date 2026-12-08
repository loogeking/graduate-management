-- =============================================================================
-- 毕业生信息管理系统 · 2025 届演示数据
-- 仅重建 STUDENT_PROFILE.id 151-300 的去向、申请与审计数据。
-- 不会删除 2026 级（id 1-150）档案；所有单位、院校、姓名均为虚构。
--
-- 执行方式（在项目根目录）：
--   mysql --host=127.0.0.1 --port=3306 --user=root --password=你的密码 `
--     --default-character-set=utf8mb4 graduate_management `
--     < test-data/demo/seed-demo-data.sql
-- =============================================================================

SET NAMES utf8mb4;

START TRANSACTION;

-- -----------------------------------------------------------------------------
-- 1. 演示账号
--    demo_super / Demo@2026        超级管理员
--    demo_admin / Demo@2026        学院管理员（信息与软件工程）
--    2021001010101 / Campus@1010101  学生（孙婧，2025 届）
-- -----------------------------------------------------------------------------

INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
SELECT 'demo_super', '$2a$10$dhbC7s.mJ3i4fkHho5GeouB92LSgWJTZIJT6L5X3CrpV7sqotBEmW', 'SUPER_ADMIN', NULL, TRUE
WHERE NOT EXISTS (SELECT 1 FROM SYS_USER WHERE login_no = 'demo_super');

UPDATE SYS_USER
SET password_hash = '$2a$10$dhbC7s.mJ3i4fkHho5GeouB92LSgWJTZIJT6L5X3CrpV7sqotBEmW',
    role = 'SUPER_ADMIN',
    college_id = NULL,
    enabled = TRUE
WHERE login_no = 'demo_super';

INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
SELECT 'demo_admin', '$2a$10$dhbC7s.mJ3i4fkHho5GeouB92LSgWJTZIJT6L5X3CrpV7sqotBEmW', 'ADMIN', 1, TRUE
WHERE NOT EXISTS (SELECT 1 FROM SYS_USER WHERE login_no = 'demo_admin');

UPDATE SYS_USER
SET password_hash = '$2a$10$dhbC7s.mJ3i4fkHho5GeouB92LSgWJTZIJT6L5X3CrpV7sqotBEmW',
    role = 'ADMIN',
    college_id = 1,
    enabled = TRUE
WHERE login_no = 'demo_admin';

UPDATE SYS_USER
SET password_hash = '$2a$10$3WnsGiYiat8P7S8R5CKcAukJTagc0BwOzdgewBRReVFZYG4DnLiaW',
    enabled = TRUE
WHERE login_no = '2021001010101';

SET @demo_admin_id = (SELECT id FROM SYS_USER WHERE login_no = 'demo_admin');

-- -----------------------------------------------------------------------------
-- 2. 清理 2021 级旧去向数据（先审计，再当前去向，最后申请）
-- -----------------------------------------------------------------------------

DELETE FROM DESTINATION_AUDIT WHERE student_profile_id BETWEEN 151 AND 300;
DELETE FROM CURRENT_DESTINATION WHERE student_profile_id BETWEEN 151 AND 300;
DELETE FROM DESTINATION_SUBMISSION WHERE student_profile_id BETWEEN 151 AND 300;

-- -----------------------------------------------------------------------------
-- 3. 为 150 名 2025 届毕业生分配去向类别
--    就业 85 / 升学 40 / 待业 10 / 待确认 15
--    每专业 25 人，尽量让四类分布到每个专业，统计页更真实。
-- -----------------------------------------------------------------------------

DROP TEMPORARY TABLE IF EXISTS tmp_demo_2021;

CREATE TEMPORARY TABLE tmp_demo_2021 AS
SELECT profile_id, major_id, rn,
       CASE
         WHEN major_id IN (1, 3, 4, 5, 6) AND rn <= 14 THEN 'EMPLOYED'
         WHEN major_id = 2 AND rn <= 15 THEN 'EMPLOYED'
         WHEN major_id IN (1, 3, 6) AND rn <= 21 THEN 'FURTHER_STUDY'
         WHEN major_id = 2 AND rn <= 22 THEN 'FURTHER_STUDY'
         WHEN major_id IN (4, 5) AND rn <= 20 THEN 'FURTHER_STUDY'
         WHEN major_id IN (1, 3) AND rn <= 23 THEN 'UNEMPLOYED'
         WHEN major_id = 2 AND rn <= 23 THEN 'UNEMPLOYED'
         WHEN major_id = 6 AND rn <= 22 THEN 'UNEMPLOYED'
         WHEN major_id IN (4, 5) AND rn <= 22 THEN 'UNEMPLOYED'
         ELSE 'UNCONFIRMED'
       END AS category
FROM (
  SELECT p.id AS profile_id,
         p.major_id,
         ROW_NUMBER() OVER (PARTITION BY p.major_id ORDER BY p.id) AS rn
  FROM STUDENT_PROFILE p
  WHERE p.id BETWEEN 151 AND 300
    AND p.deleted_at IS NULL
) ranked;

-- -----------------------------------------------------------------------------
-- 4. 已通过申请（135 条）——就业、升学、待业各一条
-- -----------------------------------------------------------------------------

INSERT INTO DESTINATION_SUBMISSION (
  student_profile_id, destination_type, employer_or_school, study_major,
  location_province, location_city, employment_date, enrollment_date,
  status, review_comment, reviewer_id, reviewed_at, created_at, updated_at
)
SELECT
  t.profile_id,
  t.category,
  CASE t.category
    WHEN 'EMPLOYED' THEN
      CASE t.major_id
        WHEN 1 THEN ELT(1 + MOD(t.rn, 3), '江西云帆科技有限公司', '南昌启明软件有限公司', '江西智联数据服务有限公司')
        WHEN 2 THEN ELT(1 + MOD(t.rn, 3), '江西启明软件有限公司', '南昌云帆信息技术有限公司', '江西联创软件服务有限公司')
        WHEN 3 THEN ELT(1 + MOD(t.rn, 3), '南昌轨道交通集团', '江西省交通设计研究院', '江西长运物流有限公司')
        WHEN 4 THEN ELT(1 + MOD(t.rn, 3), '中铁二十四局集团', '中国铁路南昌局集团', '江西路桥建设有限公司')
        WHEN 5 THEN ELT(1 + MOD(t.rn, 3), '江西正信会计师事务所', '南昌万华财务咨询有限公司', '江西赣商企业管理有限公司')
        ELSE ELT(1 + MOD(t.rn, 3), '招商银行南昌分行', '江西银行南昌分行', '南昌农村商业银行')
      END
    WHEN 'FURTHER_STUDY' THEN
      CASE t.major_id
        WHEN 1 THEN ELT(1 + MOD(t.rn, 3), '华东交通大学', '南昌大学', '江西财经大学')
        WHEN 2 THEN ELT(1 + MOD(t.rn, 3), '华东交通大学', '北京交通大学', '西南交通大学')
        WHEN 3 THEN ELT(1 + MOD(t.rn, 3), '华东交通大学', '西南交通大学', '北京交通大学')
        WHEN 4 THEN ELT(1 + MOD(t.rn, 3), '华东交通大学', '西南交通大学', '中南大学')
        WHEN 5 THEN ELT(1 + MOD(t.rn, 3), '江西财经大学', '南昌大学', '华东交通大学')
        ELSE ELT(1 + MOD(t.rn, 3), '江西财经大学', '南昌大学', '复旦大学')
      END
    ELSE NULL
  END,
  CASE WHEN t.category = 'FURTHER_STUDY' THEN
      CASE t.major_id
        WHEN 1 THEN ELT(1 + MOD(t.rn, 3), '计算机科学与技术', '软件工程', '人工智能')
        WHEN 2 THEN ELT(1 + MOD(t.rn, 3), '软件工程', '计算机技术', '电子信息')
        WHEN 3 THEN ELT(1 + MOD(t.rn, 3), '交通运输工程', '物流工程', '交通信息工程')
        WHEN 4 THEN ELT(1 + MOD(t.rn, 3), '铁道工程', '土木工程', '桥梁与隧道工程')
        WHEN 5 THEN ELT(1 + MOD(t.rn, 3), '会计学', '审计学', '财务管理')
        ELSE ELT(1 + MOD(t.rn, 3), '金融学', '应用经济学', '统计学')
      END
    ELSE NULL
  END,
  CASE WHEN t.category <> 'UNEMPLOYED' THEN ELT(1 + MOD(t.rn, 4), '江西省', '广东省', '上海市', '浙江省') END,
  CASE WHEN t.category <> 'UNEMPLOYED' THEN ELT(1 + MOD(t.rn, 4), '南昌市', '深圳市', '上海市', '杭州市') END,
  CASE WHEN t.category = 'EMPLOYED' THEN DATE_ADD('2025-06-01', INTERVAL MOD(t.rn * 5, 45) DAY) END,
  CASE WHEN t.category = 'FURTHER_STUDY' THEN DATE_ADD('2025-09-01', INTERVAL MOD(t.rn * 2, 20) DAY) END,
  'APPROVED',
  '演示数据：材料齐全，审核通过',
  @demo_admin_id,
  TIMESTAMP('2025-07-01 09:30:00') + INTERVAL t.rn MINUTE,
  TIMESTAMP('2025-06-25 10:00:00') + INTERVAL t.rn MINUTE,
  TIMESTAMP('2025-07-01 09:30:00') + INTERVAL t.rn MINUTE
FROM tmp_demo_2021 t
WHERE t.category IN ('EMPLOYED', 'FURTHER_STUDY', 'UNEMPLOYED');

-- -----------------------------------------------------------------------------
-- 5. 已退回申请（6 条，展示退回原因与重新提交流程）
-- -----------------------------------------------------------------------------

INSERT INTO DESTINATION_SUBMISSION (
  student_profile_id, destination_type, employer_or_school, study_major,
  location_province, location_city, employment_date, enrollment_date,
  status, review_comment, reviewer_id, reviewed_at, created_at, updated_at
)
SELECT
  t.profile_id,
  CASE WHEN t.profile_id IN (298, 300) THEN 'FURTHER_STUDY' ELSE 'EMPLOYED' END,
  CASE WHEN t.profile_id IN (298, 300) THEN '华东交通大学'
       ELSE ELT(1 + MOD(t.profile_id, 3), '南昌示例科技有限公司', '江西新程实业有限公司', '南昌远航信息技术有限公司') END,
  CASE WHEN t.profile_id IN (298, 300) THEN '软件工程' ELSE NULL END,
  '江西省',
  '南昌市',
  CASE WHEN t.profile_id IN (298, 300) THEN NULL ELSE '2025-07-15' END,
  CASE WHEN t.profile_id IN (298, 300) THEN '2025-09-01' ELSE NULL END,
  'RETURNED',
  ELT(1 + MOD(t.profile_id, 3),
      '就业协议缺失，请补充后重新提交',
      '单位名称与证明材料不一致，请核对后重新提交',
      '升学信息缺少录取专业，请补充后重新提交'),
  @demo_admin_id,
  TIMESTAMP('2025-06-12 15:00:00'),
  TIMESTAMP('2025-06-08 09:00:00'),
  TIMESTAMP('2025-06-12 15:00:00')
FROM tmp_demo_2021 t
WHERE t.profile_id IN (151, 250, 273, 298, 299, 300);

-- -----------------------------------------------------------------------------
-- 6. 待审核申请（10 条：3 名待确认学生 + 7 名已就业/升学学生的变更申请）
-- -----------------------------------------------------------------------------

INSERT INTO DESTINATION_SUBMISSION (
  student_profile_id, destination_type, employer_or_school, study_major,
  location_province, location_city, employment_date, enrollment_date,
  status, review_comment, reviewer_id, reviewed_at, created_at, updated_at
)
SELECT
  t.profile_id,
  CASE WHEN t.profile_id IN (174, 176, 201, 252) THEN 'FURTHER_STUDY' ELSE 'EMPLOYED' END,
  CASE WHEN t.profile_id IN (174, 176, 201, 252) THEN '华东交通大学'
       ELSE ELT(1 + MOD(t.profile_id, 3), '南昌新程数字科技有限公司', '江西拓维软件有限公司', '南昌城市发展集团有限公司') END,
  CASE WHEN t.profile_id IN (174, 176, 201, 252) THEN '交通运输工程' ELSE NULL END,
  '江西省',
  '南昌市',
  CASE WHEN t.profile_id IN (174, 176, 201, 252) THEN NULL ELSE '2026-11-01' END,
  CASE WHEN t.profile_id IN (174, 176, 201, 252) THEN '2027-09-01' ELSE NULL END,
  'PENDING',
  NULL,
  NULL,
  NULL,
  TIMESTAMP('2026-11-20 10:00:00') + INTERVAL MOD(t.profile_id, 9) DAY,
  TIMESTAMP('2026-11-20 10:00:00') + INTERVAL MOD(t.profile_id, 9) DAY
FROM tmp_demo_2021 t
WHERE t.profile_id IN (174, 199, 224, 176, 177, 201, 226, 251, 252, 276);

-- -----------------------------------------------------------------------------
-- 7. 当前有效去向（135 条，关联每人最新一条通过申请）
-- -----------------------------------------------------------------------------

INSERT INTO CURRENT_DESTINATION (
  student_profile_id, destination_type, employer_or_school, study_major,
  location_province, location_city, employment_date, enrollment_date,
  source_submission_id, created_at, updated_at
)
SELECT
  s.student_profile_id, s.destination_type, s.employer_or_school, s.study_major,
  s.location_province, s.location_city, s.employment_date, s.enrollment_date,
  s.id, s.reviewed_at, s.reviewed_at
FROM DESTINATION_SUBMISSION s
JOIN tmp_demo_2021 t ON t.profile_id = s.student_profile_id
WHERE s.status = 'APPROVED';

-- -----------------------------------------------------------------------------
-- 8. 审核通过审计（135 条）
-- -----------------------------------------------------------------------------

INSERT INTO DESTINATION_AUDIT (
  student_profile_id, current_destination_id, source_submission_id,
  operator_id, action_type, before_snapshot, after_snapshot, operated_at
)
SELECT
  c.student_profile_id,
  c.id,
  c.source_submission_id,
  @demo_admin_id,
  'STUDENT_APPROVED',
  NULL,
  JSON_OBJECT(
    'destinationType', c.destination_type,
    'employerOrSchool', c.employer_or_school,
    'studyMajor', c.study_major,
    'locationProvince', c.location_province,
    'locationCity', c.location_city,
    'employmentDate', c.employment_date,
    'enrollmentDate', c.enrollment_date
  ),
  c.created_at
FROM CURRENT_DESTINATION c
JOIN tmp_demo_2021 t ON t.profile_id = c.student_profile_id
WHERE c.deleted_at IS NULL;

-- -----------------------------------------------------------------------------
COMMIT;

-- 9. 自检
-- -----------------------------------------------------------------------------

SELECT '演示账号' AS item, login_no, role, college_id, enabled
FROM SYS_USER
WHERE login_no IN ('demo_super', 'demo_admin', '2021001010101')
ORDER BY role, login_no;

SELECT '2025 届去向分布' AS item,
       SUM(category = 'EMPLOYED') AS employed,
       SUM(category = 'FURTHER_STUDY') AS further_study,
       SUM(category = 'UNEMPLOYED') AS unemployed,
       SUM(category = 'UNCONFIRMED') AS unconfirmed,
       COUNT(*) AS total
FROM tmp_demo_2021;

SELECT '申请状态' AS item, status, COUNT(*) AS n
FROM DESTINATION_SUBMISSION
WHERE student_profile_id BETWEEN 151 AND 300
GROUP BY status
ORDER BY status;

SELECT '当前有效去向' AS item, destination_type, COUNT(*) AS n
FROM CURRENT_DESTINATION
WHERE student_profile_id BETWEEN 151 AND 300
  AND deleted_at IS NULL
GROUP BY destination_type
ORDER BY destination_type;

SELECT '审计记录' AS item, action_type, COUNT(*) AS n
FROM DESTINATION_AUDIT
WHERE student_profile_id BETWEEN 151 AND 300
GROUP BY action_type;