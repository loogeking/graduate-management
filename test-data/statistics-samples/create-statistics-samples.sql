-- ============================================================================
-- D 模块验收样本数据
--
-- 对应《毕业生信息管理系统_开发协作与验收文档》第 8 节和第 15.10 节。
-- 用途：验证校友圈脱敏阈值（4 人隐藏 / 5 人展示）和四类统计
--       （就业 / 升学 / 未就业 / 待确认）。
--
-- 约定：
--   * 全部为虚构数据，学号统一是 2099 开头的 13 位数字，便于识别和清理；
--   * 所有样本账号的初始密码都是 Samples@2026；
--   * D  = 执行本脚本当天的日期（CURDATE()），Y = D 所在年份；
--   * 入学届故意设为「毕业年份 - 4」，用来抓「统计误用 admission_year」的错误。
--
-- 重复执行安全：脚本开头先删除自己上次生成的样本，再重新写入，
-- 因此可以在同一天多次执行，也可以在换一个测试日期后重新执行。
-- ============================================================================

SET NAMES utf8mb4;

START TRANSACTION;

-- ---------------------------------------------------------------------------
-- 0. 清理上次生成的样本
-- ---------------------------------------------------------------------------
DELETE FROM DESTINATION_AUDIT
 WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '2099%');

DELETE FROM CURRENT_DESTINATION
 WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '2099%');

DELETE FROM DESTINATION_SUBMISSION
 WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '2099%');

DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '2099%';

DELETE FROM SYS_USER WHERE login_no LIKE '2099%';

-- ---------------------------------------------------------------------------
-- 1. 基础资料与公共变量
--    学院和专业使用 V3 迁移内置的虚构资料：ISE / SE、SEM / ACC
-- ---------------------------------------------------------------------------
SET @college_ise = (SELECT id FROM COLLEGE WHERE college_code = 'ISE');
SET @college_sem = (SELECT id FROM COLLEGE WHERE college_code = 'SEM');
SET @major_se    = (SELECT id FROM MAJOR WHERE major_code = 'SE');
SET @major_acc   = (SELECT id FROM MAJOR WHERE major_code = 'ACC');

SET @today = CURDATE();
-- Y-1 年 12 月 31 日
SET @last_year_end = STR_TO_DATE(CONCAT(YEAR(@today) - 1, '-12-31'), '%Y-%m-%d');
-- D + 1 天（毕业日期未到）
SET @tomorrow = DATE_ADD(@today, INTERVAL 1 DAY);
-- 样本账号统一密码：Samples@2026
SET @pwd = '$2a$10$OLyXKED.GpzF3S1QNV0d2.MAF2UXlr3zHcGL8aE81oGWr3qtDTqd.';

-- ---------------------------------------------------------------------------
-- 2. 信息学院 / 软件工程 / Y 年毕业：就业 5 人（校友圈阈值的 5 人组）
-- ---------------------------------------------------------------------------

-- T-001 就业
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000001', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000001', '张一', '男', '汉族', '江西省南昌市', '共青团员',
        @college_ise, @major_se, YEAR(@today) - 4, @today, @uid);
SET @pid = LAST_INSERT_ID();
INSERT INTO CURRENT_DESTINATION
    (student_profile_id, destination_type, employer_or_school, study_major,
     location_province, location_city, employment_date)
VALUES (@pid, 'EMPLOYED', '示例科技公司', NULL, '江西省', '南昌市', @today);

-- T-002 就业
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000002', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000002', '李二', '女', '汉族', '江西省鹰潭市', '共青团员',
        @college_ise, @major_se, YEAR(@today) - 4, @today, @uid);
SET @pid = LAST_INSERT_ID();
INSERT INTO CURRENT_DESTINATION
    (student_profile_id, destination_type, employer_or_school, study_major,
     location_province, location_city, employment_date)
VALUES (@pid, 'EMPLOYED', '示例软件股份有限公司', NULL, '江西省', '南昌市', @today);

-- T-003 就业
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000003', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000003', '王三', '男', '汉族', '江西省九江市', '中共预备党员',
        @college_ise, @major_se, YEAR(@today) - 4, @today, @uid);
SET @pid = LAST_INSERT_ID();
INSERT INTO CURRENT_DESTINATION
    (student_profile_id, destination_type, employer_or_school, study_major,
     location_province, location_city, employment_date)
VALUES (@pid, 'EMPLOYED', '示例数据服务有限公司', NULL, '江西省', '南昌市', @today);

-- T-004 就业
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000004', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000004', '赵四', '女', '汉族', '江西省赣州市', '共青团员',
        @college_ise, @major_se, YEAR(@today) - 4, @today, @uid);
SET @pid = LAST_INSERT_ID();
INSERT INTO CURRENT_DESTINATION
    (student_profile_id, destination_type, employer_or_school, study_major,
     location_province, location_city, employment_date)
VALUES (@pid, 'EMPLOYED', '示例网络科技有限公司', NULL, '江西省', '南昌市', @today);

-- T-005 就业（删除该生当前去向可把同组人数从 5 降到 4，用于验证阈值变化）
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000005', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000005', '钱五', '男', '汉族', '江西省上饶市', '共青团员',
        @college_ise, @major_se, YEAR(@today) - 4, @today, @uid);
SET @pid = LAST_INSERT_ID();
INSERT INTO CURRENT_DESTINATION
    (student_profile_id, destination_type, employer_or_school, study_major,
     location_province, location_city, employment_date)
VALUES (@pid, 'EMPLOYED', '示例信息技术有限公司', NULL, '江西省', '南昌市', @today);

-- ---------------------------------------------------------------------------
-- 3. 信息学院 / 软件工程 / Y 年毕业：升学 1 人、未就业 1 人、无去向 1 人
-- ---------------------------------------------------------------------------

-- T-006 升学
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000006', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000006', '孙六', '女', '汉族', '江西省宜春市', '中共党员',
        @college_ise, @major_se, YEAR(@today) - 4, @today, @uid);
SET @pid = LAST_INSERT_ID();
INSERT INTO CURRENT_DESTINATION
    (student_profile_id, destination_type, employer_or_school, study_major,
     location_province, location_city, enrollment_date)
VALUES (@pid, 'FURTHER_STUDY', '示例大学', '软件工程',
        '江西省', '南昌市', STR_TO_DATE(CONCAT(YEAR(@today) + 1, '-09-01'), '%Y-%m-%d'));

-- T-007 未就业
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000007', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000007', '周七', '男', '汉族', '江西省抚州市', '群众',
        @college_ise, @major_se, YEAR(@today) - 4, @today, @uid);
SET @pid = LAST_INSERT_ID();
INSERT INTO CURRENT_DESTINATION
    (student_profile_id, destination_type)
VALUES (@pid, 'UNEMPLOYED');

-- T-008 无当前去向（统计计入「待确认」）
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000008', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000008', '吴八', '女', '汉族', '江西省吉安市', '共青团员',
        @college_ise, @major_se, YEAR(@today) - 4, @today, @uid);

-- ---------------------------------------------------------------------------
-- 4. 经管学院 / 会计学 / Y 年毕业：就业 1 人、待审 1 人、已退回 1 人
-- ---------------------------------------------------------------------------

-- T-009 就业
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000009', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000009', '郑九', '男', '汉族', '江西省萍乡市', '共青团员',
        @college_sem, @major_acc, YEAR(@today) - 4, @today, @uid);
SET @pid = LAST_INSERT_ID();
INSERT INTO CURRENT_DESTINATION
    (student_profile_id, destination_type, employer_or_school, study_major,
     location_province, location_city, employment_date)
VALUES (@pid, 'EMPLOYED', '示例会计师事务所', NULL, '江西省', '南昌市', @today);

-- T-010 首次申请待审，尚无当前去向（统计计入「待确认」）
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000010', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000010', '冯十', '女', '汉族', '江西省新余市', '共青团员',
        @college_sem, @major_acc, YEAR(@today) - 4, @today, @uid);
SET @pid = LAST_INSERT_ID();
INSERT INTO DESTINATION_SUBMISSION
    (student_profile_id, destination_type, employer_or_school, location_province, location_city, status)
VALUES (@pid, 'EMPLOYED', '示例咨询有限公司', '江西省', '南昌市', 'PENDING');

-- T-011 首次申请被退回，尚无当前去向（统计计入「待确认」）
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000011', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000011', '陈十一', '男', '汉族', '江西省景德镇市', '群众',
        @college_sem, @major_acc, YEAR(@today) - 4, @today, @uid);
SET @pid = LAST_INSERT_ID();
INSERT INTO DESTINATION_SUBMISSION
    (student_profile_id, destination_type, employer_or_school, location_province, location_city,
     status, review_comment, reviewed_at)
VALUES (@pid, 'EMPLOYED', '示例贸易有限公司', '江西省', '南昌市',
        'RETURNED', '请补充就业单位的具体地址和岗位信息，以及就业日期', NOW());

-- ---------------------------------------------------------------------------
-- 5. 边界样本：Y-1 年毕业、D+1 天毕业、已删除档案
-- ---------------------------------------------------------------------------

-- T-012 信息学院 / 软件工程 / Y-1 年 12 月 31 日毕业 / 就业
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000012', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000012', '褚十二', '女', '汉族', '江西省南昌市', '共青团员',
        @college_ise, @major_se, YEAR(@today) - 5, @last_year_end, @uid);
SET @pid = LAST_INSERT_ID();
INSERT INTO CURRENT_DESTINATION
    (student_profile_id, destination_type, employer_or_school, study_major,
     location_province, location_city, employment_date)
VALUES (@pid, 'EMPLOYED', '示例集团股份有限公司', NULL, '江西省', '南昌市', @last_year_end);

-- T-013 毕业日期为 D+1，尚未毕业：不进入毕业生统计，但可以浏览校友圈
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000013', @pwd, 'STUDENT', NULL, TRUE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id)
VALUES ('2099000000013', '卫十三', '男', '汉族', '江西省南昌市', '共青团员',
        @college_ise, @major_se, YEAR(@today) - 3, @tomorrow, @uid);

-- T-014 档案已逻辑删除、账号停用，但保留历史就业去向
INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
VALUES ('2099000000014', @pwd, 'STUDENT', NULL, FALSE);
SET @uid = LAST_INSERT_ID();
INSERT INTO STUDENT_PROFILE
    (student_no, student_name, gender, ethnicity, native_place, political_status,
     college_id, major_id, admission_year, graduation_date, user_id, deleted_at)
VALUES ('2099000000014', '蒋十四', '女', '汉族', '江西省南昌市', '共青团员',
        @college_ise, @major_se, YEAR(@today) - 4, @today, @uid, NOW());
SET @pid = LAST_INSERT_ID();
INSERT INTO CURRENT_DESTINATION
    (student_profile_id, destination_type, employer_or_school, study_major,
     location_province, location_city, employment_date)
VALUES (@pid, 'EMPLOYED', '示例集团（历史记录）', NULL, '江西省', '南昌市', @today);

COMMIT;

-- ---------------------------------------------------------------------------
-- 6. 自检：四类统计
--
--    预期结果（Y = 执行脚本的年份）：
--      有效毕业生总数 12，就业 7，升学 1，未就业 1，待确认 3
--
--    T-013 尚未到毕业日期、T-014 档案已删除，两人都不计入。
-- ---------------------------------------------------------------------------
SELECT
    COUNT(*)                                                        AS total,
    SUM(CASE WHEN d.destination_type = 'EMPLOYED'      THEN 1 ELSE 0 END) AS employed,
    SUM(CASE WHEN d.destination_type = 'FURTHER_STUDY' THEN 1 ELSE 0 END) AS further_study,
    SUM(CASE WHEN d.destination_type = 'UNEMPLOYED'    THEN 1 ELSE 0 END) AS unemployed,
    SUM(CASE WHEN d.id IS NULL                         THEN 1 ELSE 0 END) AS unconfirmed
FROM STUDENT_PROFILE p
LEFT JOIN CURRENT_DESTINATION d
       ON d.student_profile_id = p.id
      AND d.deleted_at IS NULL
WHERE p.student_no LIKE '2099%'
  AND p.deleted_at IS NULL
  AND p.graduation_date <= CURDATE();

-- ---------------------------------------------------------------------------
-- 7. 自检：校友圈分组人数（脱敏阈值用）
--
--    信息学院 / 软件工程 / Y 年 / 就业 = 5 人，达到展示阈值；
--    其余分组均不足 5 人，单位或院校应被隐藏。
-- ---------------------------------------------------------------------------
SELECT
    YEAR(p.graduation_date) AS graduation_year,
    c.college_name,
    m.major_name,
    d.destination_type,
    COUNT(*) AS group_size
FROM STUDENT_PROFILE p
JOIN COLLEGE c ON c.id = p.college_id
JOIN MAJOR   m ON m.id = p.major_id
LEFT JOIN CURRENT_DESTINATION d
       ON d.student_profile_id = p.id
      AND d.deleted_at IS NULL
WHERE p.student_no LIKE '2099%'
  AND p.deleted_at IS NULL
  AND d.id IS NOT NULL
GROUP BY YEAR(p.graduation_date), c.college_name, m.major_name, d.destination_type
ORDER BY group_size DESC, graduation_year DESC, c.college_name, m.major_name;
