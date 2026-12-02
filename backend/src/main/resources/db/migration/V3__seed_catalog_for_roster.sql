-- 名册导入依赖的基础资料（全部为虚构数据）。
-- 名册按编号匹配学院和专业，因此这里写入的编号必须与名册模板一致。
INSERT IGNORE INTO COLLEGE (college_code, college_name, enabled) VALUES
    ('ISE', '信息与软件工程', TRUE),
    ('TTE', '交通运输工程学院', TRUE),
    ('SEM', '经济管理学院', TRUE);

INSERT IGNORE INTO MAJOR (major_code, major_name, college_id, enabled)
SELECT 'CS', '计算机科学与技术', c.id, TRUE FROM COLLEGE c WHERE c.college_code = 'ISE';

INSERT IGNORE INTO MAJOR (major_code, major_name, college_id, enabled)
SELECT 'SE', '软件工程', c.id, TRUE FROM COLLEGE c WHERE c.college_code = 'ISE';

INSERT IGNORE INTO MAJOR (major_code, major_name, college_id, enabled)
SELECT 'TR', '交通运输', c.id, TRUE FROM COLLEGE c WHERE c.college_code = 'TTE';

INSERT IGNORE INTO MAJOR (major_code, major_name, college_id, enabled)
SELECT 'RE', '铁道工程', c.id, TRUE FROM COLLEGE c WHERE c.college_code = 'TTE';

INSERT IGNORE INTO MAJOR (major_code, major_name, college_id, enabled)
SELECT 'ACC', '会计学', c.id, TRUE FROM COLLEGE c WHERE c.college_code = 'SEM';

INSERT IGNORE INTO MAJOR (major_code, major_name, college_id, enabled)
SELECT 'FIN', '金融学', c.id, TRUE FROM COLLEGE c WHERE c.college_code = 'SEM';