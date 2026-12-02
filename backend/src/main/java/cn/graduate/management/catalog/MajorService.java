package cn.graduate.management.catalog;

import cn.graduate.management.common.BusinessException;
import org.springframework.dao.DataIntegrityViolationException;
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
        String code = majorCode.strip();
        String name = majorName.strip();
        requireUniqueMajorCode(collegeId, code, null);
        requireUniqueMajorName(name, null);

        try {
            jdbcTemplate.update(
                    """
                    INSERT INTO MAJOR (major_code, major_name, college_id, enabled)
                    VALUES (?, ?, ?, TRUE)
                    """,
                    code,
                    name,
                    collegeId
            );
        } catch (DataIntegrityViolationException exception) {
            throw conflict("专业编号或名称与现有记录重复，请换一个");
        }
        return findByCollegeAndCode(collegeId, code);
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

        if (!majorCode.equals(current.majorCode())) {
            requireUniqueMajorCode(current.collegeId(), majorCode, id);
        }
        if (!majorName.equals(current.majorName())) {
            requireUniqueMajorName(majorName, id);
        }

        try {
            jdbcTemplate.update(
                    "UPDATE MAJOR SET major_code = ?, major_name = ?, enabled = ? WHERE id = ?",
                    majorCode,
                    majorName,
                    enabled,
                    id
            );
        } catch (DataIntegrityViolationException exception) {
            throw conflict("专业编号或名称与现有记录重复，请换一个");
        }
        return findById(id);
    }

    private void requireUniqueMajorCode(Long collegeId, String majorCode, Long excludeId) {
        Long excluded = excludeId == null ? -1L : excludeId;
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM MAJOR WHERE major_code = ? AND id <> ?)",
                Boolean.class,
                majorCode,
                excluded
        );
        if (Boolean.TRUE.equals(exists)) {
            throw conflict("专业编号「" + majorCode + "」已被使用（其他学院也不能重复），请换一个编号");
        }
    }

    private void requireUniqueMajorName(String majorName, Long excludeId) {
        Long excluded = excludeId == null ? -1L : excludeId;
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM MAJOR WHERE major_name = ? AND id <> ?)",
                Boolean.class,
                majorName,
                excluded
        );
        if (Boolean.TRUE.equals(exists)) {
            throw conflict("专业名称「" + majorName + "」已被使用（其他学院也不能重复），请换一个名称");
        }
    }

    private BusinessException conflict(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "STATE_CONFLICT", message);
    }

    /**
     * 管理员查看单个专业，供编辑页回填。
     */
    public MajorData findOne(Long id) {
        return findById(id);
    }

    /**
     * 删除专业。仍有学生档案引用时拒绝删除，提示改为停用。
     */
    @Transactional
    public void delete(Long id) {
        findById(id);

        Integer studentCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM STUDENT_PROFILE WHERE major_id = ?",
                Integer.class,
                id
        );
        if (studentCount != null && studentCount > 0) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "STATE_CONFLICT",
                    "该专业下还有 " + studentCount + " 份学生档案，不能删除，请改为停用专业"
            );
        }

        try {
            jdbcTemplate.update("DELETE FROM MAJOR WHERE id = ?", id);
        } catch (DataIntegrityViolationException exception) {
            throw conflict("该专业仍被其他数据引用，无法删除，请改为停用专业");
        }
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
