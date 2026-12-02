-- 专业名称改为全局唯一：不同学院也不能使用相同名称。
-- 注意：uq_major_college_name 是外键 fk_major_college 依赖的索引（最左列是 college_id），
-- 直接删除会被 MySQL 拒绝，必须先给 college_id 建独立索引。
-- 全部写成幂等语句，重复执行也不会失败。
-- 若库中已有重名，ADD UNIQUE 仍会报 Duplicate entry 并中止，请先处理：
--   SELECT major_name, COUNT(*) FROM MAJOR GROUP BY major_name HAVING COUNT(*) > 1;

SET @idx := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'MAJOR' AND INDEX_NAME = 'idx_major_college'
);
SET @sql := IF(@idx = 0, 'CREATE INDEX idx_major_college ON MAJOR (college_id)', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'MAJOR' AND INDEX_NAME = 'uq_major_college_name'
);
SET @sql := IF(@idx > 0, 'ALTER TABLE MAJOR DROP INDEX uq_major_college_name', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx := (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'MAJOR' AND INDEX_NAME = 'uq_major_name'
);
SET @sql := IF(@idx = 0, 'ALTER TABLE MAJOR ADD CONSTRAINT uq_major_name UNIQUE (major_name)', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;