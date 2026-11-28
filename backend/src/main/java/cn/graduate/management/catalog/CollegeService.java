package cn.graduate.management.catalog;

import cn.graduate.management.common.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CollegeService {

    private final JdbcTemplate jdbcTemplate;

    public CollegeService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<CollegeData> list(boolean includeDisabled) {
        String sql = """
                SELECT id, college_code, college_name, enabled
                FROM COLLEGE
                """ + (includeDisabled ? "" : "WHERE enabled = TRUE\n") +
                "ORDER BY college_code";
        return jdbcTemplate.query(
                sql,
                (resultSet, rowNumber) -> new CollegeData(
                        resultSet.getLong("id"),
                        resultSet.getString("college_code"),
                        resultSet.getString("college_name"),
                        resultSet.getBoolean("enabled")
                )
        );
    }

    @Transactional
    public CollegeData create(String collegeCode, String collegeName) {
        jdbcTemplate.update(
                "INSERT INTO COLLEGE (college_code, college_name, enabled) VALUES (?, ?, TRUE)",
                collegeCode.strip(),
                collegeName.strip()
        );
        return findByCode(collegeCode.strip());
    }

    @Transactional
    public CollegeData update(Long id, CollegeController.PatchCollegeRequest request) {
        if (request.collegeCode() == null &&
                request.collegeName() == null &&
                request.enabled() == null) {
            throw validationError("至少提供一个需要修改的字段");
        }

        CollegeData current = findById(id);
        String collegeCode = request.collegeCode() == null
                ? current.collegeCode()
                : request.collegeCode().strip();
        String collegeName = request.collegeName() == null
                ? current.collegeName()
                : request.collegeName().strip();
        boolean enabled = request.enabled() == null
                ? current.enabled()
                : request.enabled();

        jdbcTemplate.update(
                "UPDATE COLLEGE SET college_code = ?, college_name = ?, enabled = ? WHERE id = ?",
                collegeCode,
                collegeName,
                enabled,
                id
        );
        return findById(id);
    }

    private CollegeData findByCode(String collegeCode) {
        return jdbcTemplate.queryForObject(
                """
                SELECT id, college_code, college_name, enabled
                FROM COLLEGE
                WHERE college_code = ?
                """,
                (resultSet, rowNumber) -> new CollegeData(
                        resultSet.getLong("id"),
                        resultSet.getString("college_code"),
                        resultSet.getString("college_name"),
                        resultSet.getBoolean("enabled")
                ),
                collegeCode
        );
    }

    private CollegeData findById(Long id) {
        List<CollegeData> colleges = jdbcTemplate.query(
                """
                SELECT id, college_code, college_name, enabled
                FROM COLLEGE
                WHERE id = ?
                """,
                (resultSet, rowNumber) -> new CollegeData(
                        resultSet.getLong("id"),
                        resultSet.getString("college_code"),
                        resultSet.getString("college_name"),
                        resultSet.getBoolean("enabled")
                ),
                id
        );
        if (colleges.isEmpty()) {
            throw new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "RESOURCE_NOT_FOUND",
                    "学院不存在"
            );
        }
        return colleges.get(0);
    }

    private BusinessException validationError(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }

    public record CollegeData(Long id, String collegeCode, String collegeName, boolean enabled) {
    }
}
