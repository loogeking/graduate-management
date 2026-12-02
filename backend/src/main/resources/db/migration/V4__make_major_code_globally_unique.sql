-- 专业编号改为全局唯一：不同学院也不能使用相同编号。
-- 若库中已有重复编号，本迁移会报 Duplicate entry 并中止，请先按下面语句查出冲突并改名或删除：
--   SELECT major_code, COUNT(*) FROM MAJOR GROUP BY major_code HAVING COUNT(*) > 1;
ALTER TABLE MAJOR DROP INDEX uq_major_college_code;

ALTER TABLE MAJOR ADD CONSTRAINT uq_major_code UNIQUE (major_code);