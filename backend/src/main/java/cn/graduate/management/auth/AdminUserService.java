package cn.graduate.management.auth;

import cn.graduate.management.common.BusinessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 学院管理员的查询与维护。只处理 role = ADMIN 的账号，超级管理员与学生不在范围内。
 */
@Service
public class AdminUserService {

    private static final String BASE_SELECT = """
            SELECT u.id, u.login_no, u.role, u.college_id, c.college_name, u.enabled, u.created_at
            FROM SYS_USER u
            LEFT JOIN COLLEGE c ON c.id = u.college_id
            """;

    private static final RowMapper<AdminData> ROW_MAPPER = (resultSet, rowNumber) -> new AdminData(
            resultSet.getLong("id"),
            resultSet.getString("login_no"),
            resultSet.getString("role"),
            resultSet.getObject("college_id", Long.class),
            resultSet.getString("college_name"),
            resultSet.getBoolean("enabled"),
            resultSet.getObject("created_at", LocalDateTime.class)
    );

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public AdminUserService(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    public List<AdminData> list(Long collegeId, boolean includeDisabled) {
        StringBuilder sql = new StringBuilder(BASE_SELECT + " WHERE u.role = 'ADMIN'");
        List<Object> parameters = new ArrayList<>();
        if (collegeId != null) {
            sql.append(" AND u.college_id = ?");
            parameters.add(collegeId);
        }
        if (!includeDisabled) {
            sql.append(" AND u.enabled = TRUE");
        }
        sql.append(" ORDER BY u.login_no");
        return jdbcTemplate.query(sql.toString(), ROW_MAPPER, parameters.toArray());
    }

    public AdminData findOne(Long id) {
        List<AdminData> admins = jdbcTemplate.query(
                BASE_SELECT + " WHERE u.id = ? AND u.role = 'ADMIN'",
                ROW_MAPPER,
                id
        );
        if (admins.isEmpty()) {
            throw notFound("管理员账号不存在");
        }
        return admins.get(0);
    }

    @Transactional
    public AdminData update(Long id, AdminUserController.PatchAdminRequest request) {
        if (request.collegeId() == null && request.enabled() == null && request.password() == null) {
            throw validationError("至少提供一个需要修改的字段");
        }
        AdminData current = findOne(id);

        Long collegeId = current.collegeId();
        if (request.collegeId() != null) {
            requireEnabledCollege(request.collegeId());
            collegeId = request.collegeId();
        }
        boolean enabled = request.enabled() == null ? current.enabled() : request.enabled();

        try {
            jdbcTemplate.update(
                    "UPDATE SYS_USER SET college_id = ?, enabled = ? WHERE id = ?",
                    collegeId,
                    enabled,
                    id
            );
            if (request.password() != null) {
                jdbcTemplate.update(
                        "UPDATE SYS_USER SET password_hash = ? WHERE id = ?",
                        passwordEncoder.encode(request.password()),
                        id
                );
            }
        } catch (DuplicateKeyException exception) {
            throw conflict("账号信息与现有记录冲突，请检查后重试");
        }
        return findOne(id);
    }

    @Transactional
    public void delete(Long id) {
        AdminData current = findOne(id);

        Integer batchCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM IMPORT_BATCH WHERE created_by = ?",
                Integer.class,
                id
        );
        if (batchCount != null && batchCount > 0) {
            throw conflict(
                    "该管理员创建过 " + batchCount + " 个导入批次，不能删除，请改为停用账号"
            );
        }

        jdbcTemplate.update("DELETE FROM SYS_USER WHERE id = ?", id);
        if (current.id() == null) {
            throw notFound("管理员账号不存在");
        }
    }

    private void requireEnabledCollege(Long collegeId) {
        Boolean available = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM COLLEGE WHERE id = ? AND enabled = TRUE)",
                Boolean.class,
                collegeId
        );
        if (!Boolean.TRUE.equals(available)) {
            throw validationError("请选择有效且启用的学院");
        }
    }

    private BusinessException validationError(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }

    private BusinessException notFound(String message) {
        return new BusinessException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", message);
    }

    private BusinessException conflict(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "STATE_CONFLICT", message);
    }

    public record AdminData(
            Long id,
            String loginNo,
            String role,
            Long collegeId,
            String collegeName,
            boolean enabled,
            LocalDateTime createdAt
    ) {
    }
}