CREATE TABLE IF NOT EXISTS COLLEGE (
                                       id BIGINT PRIMARY KEY AUTO_INCREMENT,
                                       college_code VARCHAR(32) NOT NULL UNIQUE,
    college_name VARCHAR(100) NOT NULL UNIQUE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
    ) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS SYS_USER (
                                        id BIGINT PRIMARY KEY AUTO_INCREMENT,
                                        login_no VARCHAR(64) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    college_id BIGINT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_sys_user_college
    FOREIGN KEY (college_id) REFERENCES COLLEGE (id),
    CONSTRAINT ck_sys_user_role
    CHECK (role IN ('STUDENT', 'ADMIN', 'SUPER_ADMIN')),
    CONSTRAINT ck_sys_user_college_role
    CHECK (
(role = 'ADMIN' AND college_id IS NOT NULL)
    OR
(role IN ('STUDENT', 'SUPER_ADMIN') AND college_id IS NULL)
    )
    ) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS MAJOR (
                                     id BIGINT PRIMARY KEY AUTO_INCREMENT,
                                     major_code VARCHAR(32) NOT NULL,
    major_name VARCHAR(100) NOT NULL,
    college_id BIGINT NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_major_college
    FOREIGN KEY (college_id) REFERENCES COLLEGE (id),
    CONSTRAINT uq_major_college_code
    UNIQUE (college_id, major_code),
    CONSTRAINT uq_major_college_name
    UNIQUE (college_id, major_name)
    ) ENGINE = InnoDB;