package cn.graduate.management.catalog;

import cn.graduate.management.common.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class MajorService {

    private final JdbcTemplate jdbcTemplate;

    public MajorService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<MajorData> list(Long collegeId, boolean includeDisabled) {
        StringBuilder sql = new StringBuilder("""
                SELECT m.id, m.major_code, m.major_name, m.college_id,
                       c.college_name, m.enabled
                FROM MAJOR m
                JOIN COLLEGE c ON c.id = m.college_id
                WHERE 1 = 1
                """);
        List<Object> parameters = new ArrayList<>();
        if (collegeId != null) {
            sql.append(" AND m.college_id = ?");
            parameters.add(collegeId);
        }
        if (!includeDisabled) {
            sql.append(" AND m.enabled = TRUE AND c.enabled = TRUE");
        }
        sql.append(" ORDER BY c.college_code, m.major_code");
        return jdbcTemplate.query(
                sql.toString(),
                (resultSet, rowNumber) -> new MajorData(
                        resultSet.getLong("id"),
                        resultSet.getString("major_code"),
                        resultSet.getString("major_name"),
                        resultSet.getLong("college_id"),
                        resultSet.getString("college_name"),
                        resultSet.getBoolean("enabled")
                ),
                parameters.toArray()
        );
    }

    @Transactional
    public MajorData create(String majorCode, String majorName, Long collegeId) {
        if (!isEnabledCollege(collegeId)) {
            throw validationError("专业必须关联有效且启用的学院");
        }
        jdbcTemplate.update(
                """
                INSERT INTO MAJOR (major_code, major_name, college_id, enabled)
                VALUES (?, ?, ?, TRUE)
                """,
                majorCode.strip(),
                majorName.strip(),
                collegeId
        );
        return findByCollegeAndCode(collegeId, majorCode.strip());
    }

    @Transactional
    public MajorData update(Long id, MajorController.PatchMajorRequest request) {
        if (request.majorCode() == null &&
                request.majorName() == null &&
                request.enabled() == null) {
            throw validationError("至少提供一个需要修改的字段");
        }
        MajorData current = findById(id);
        String majorCode = request.majorCode() == null
                ? current.majorCode()
                : request.majorCode().strip();
        String majorName = request.majorName() == null
                ? current.majorName()
                : request.majorName().strip();
        boolean enabled = request.enabled() == null
                ? current.enabled()
                : request.enabled();

        jdbcTemplate.update(
                "UPDATE MAJOR SET major_code = ?, major_name = ?, enabled = ? WHERE id = ?",
                majorCode,
                majorName,
                enabled,
                id
        );
        return findById(id);
    }

    private boolean isEnabledCollege(Long collegeId) {
        Boolean available = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM COLLEGE WHERE id = ? AND enabled = TRUE)",
                Boolean.class,
                collegeId
        );
        return Boolean.TRUE.equals(available);
    }

    private MajorData findByCollegeAndCode(Long collegeId, String majorCode) {
        return jdbcTemplate.queryForObject(
                """
                SELECT m.id, m.major_code, m.major_name, m.college_id,
                       c.college_name, m.enabled
                FROM MAJOR m
                JOIN COLLEGE c ON c.id = m.college_id
                WHERE m.college_id = ? AND m.major_code = ?
                """,
                (resultSet, rowNumber) -> mapMajor(resultSet),
                collegeId,
                majorCode
        );
    }

    private MajorData findById(Long id) {
        List<MajorData> majors = jdbcTemplate.query(
                """
                SELECT m.id, m.major_code, m.major_name, m.college_id,
                       c.college_name, m.enabled
                FROM MAJOR m
                JOIN COLLEGE c ON c.id = m.college_id
                WHERE m.id = ?
                """,
                (resultSet, rowNumber) -> mapMajor(resultSet),
                id
        );
        if (majors.isEmpty()) {
            throw new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "RESOURCE_NOT_FOUND",
                    "专业不存在"
            );
        }
        return majors.get(0);
    }

    private MajorData mapMajor(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new MajorData(
                resultSet.getLong("id"),
                resultSet.getString("major_code"),
                resultSet.getString("major_name"),
                resultSet.getLong("college_id"),
                resultSet.getString("college_name"),
                resultSet.getBoolean("enabled")
        );
    }

    private BusinessException validationError(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }

    public record MajorData(
            Long id,
            String majorCode,
            String majorName,
            Long collegeId,
            String collegeName,
            boolean enabled
    ) {
    }
}
