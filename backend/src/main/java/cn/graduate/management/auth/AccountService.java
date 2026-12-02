package cn.graduate.management.auth;

import cn.graduate.management.common.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public AccountService(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public CreatedAccount createStudentAccount(String loginNo, String rawPassword) {
        validateAccountInput(loginNo, rawPassword);
        return insertAccount(loginNo.strip(), rawPassword, "STUDENT", null);
    }

    @Transactional
    public CreatedAccount createAdminAccount(
            String loginNo,
            String rawPassword,
            Long collegeId
    ) {
        validateAccountInput(loginNo, rawPassword);
        String normalizedLoginNo = loginNo.strip();
        if (rawPassword.length() < 8) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_FAILED",
                    "管理员密码至少需要 8 个字符"
            );
        }
        boolean collegeAvailable = Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM COLLEGE WHERE id = ? AND enabled = TRUE)",
                Boolean.class,
                collegeId
        ));
        if (!collegeAvailable) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_FAILED",
                    "请选择有效且启用的学院"
            );
        }
        if (loginNoExists(normalizedLoginNo)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "STATE_CONFLICT",
                    "管理员编号「" + normalizedLoginNo + "」已存在，请换一个编号"
            );
        }
        try {
            return insertAccount(normalizedLoginNo, rawPassword, "ADMIN", collegeId);
        } catch (org.springframework.dao.DuplicateKeyException exception) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "STATE_CONFLICT",
                    "管理员编号「" + normalizedLoginNo + "」已存在，请换一个编号"
            );
        }
    }

    private boolean loginNoExists(String loginNo) {
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM SYS_USER WHERE login_no = ?)",
                Boolean.class,
                loginNo
        );
        return Boolean.TRUE.equals(exists);
    }

    @Transactional
    public boolean createInitialSuperAdmin(String loginNo, String rawPassword) {
        validateAccountInput(loginNo, rawPassword);
        if (rawPassword.length() < 8) {
            throw new IllegalArgumentException("初始超级管理员密码至少需要 8 个字符");
        }
        Integer existingCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SYS_USER WHERE role = 'SUPER_ADMIN'",
                Integer.class
        );
        if (existingCount != null && existingCount > 0) {
            return false;
        }
        insertAccount(loginNo.strip(), rawPassword, "SUPER_ADMIN", null);
        return true;
    }

    private CreatedAccount insertAccount(
            String loginNo,
            String rawPassword,
            String role,
            Long collegeId
    ) {
        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, ?, ?, TRUE)
                """,
                loginNo,
                passwordEncoder.encode(rawPassword),
                role,
                collegeId
        );
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                loginNo
        );
        return new CreatedAccount(id, loginNo, role, collegeId);
    }

    private void validateAccountInput(String loginNo, String rawPassword) {
        if (loginNo == null || loginNo.isBlank() || loginNo.strip().length() > 64) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_FAILED",
                    "登录编号不能为空且不能超过 64 个字符"
            );
        }
        if (rawPassword == null || rawPassword.isBlank() || rawPassword.length() > 128) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_FAILED",
                    "密码不能为空且不能超过 128 个字符"
            );
        }
    }

    public record CreatedAccount(Long id, String loginNo, String role, Long collegeId) {
    }
}
