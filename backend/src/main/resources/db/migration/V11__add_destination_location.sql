-- 去向增加地点：就业为就业地点，升学为升学省市，共用一对省市字段。
ALTER TABLE DESTINATION_SUBMISSION
    ADD COLUMN location_province VARCHAR(50) NULL AFTER study_major,
    ADD COLUMN location_city VARCHAR(50) NULL AFTER location_province;

ALTER TABLE CURRENT_DESTINATION
    ADD COLUMN location_province VARCHAR(50) NULL AFTER study_major,
    ADD COLUMN location_city VARCHAR(50) NULL AFTER location_province;
