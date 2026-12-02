package cn.graduate.management.catalog;

import cn.graduate.management.common.BusinessException;
import org.springframework.dao.DataIntegrityViolationException;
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
        String code = collegeCode.strip();
        String name = collegeName.strip();
        requireUniqueCollegeCode(code, null);
        requireUniqueCollegeName(name, null);

        try {
            jdbcTemplate.update(
                    "INSERT INTO COLLEGE (college_code, college_name, enabled) VALUES (?, ?, TRUE)",
                    code,
                    name
            );
        } catch (DataIntegrityViolationException exception) {
            throw conflict("学院编号或名称与现有记录重复，请换一个");
        }
        return findByCode(code);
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

        if (!collegeCode.equals(current.collegeCode())) {
            requireUniqueCollegeCode(collegeCode, id);
        }
        if (!collegeName.equals(current.collegeName())) {
            requireUniqueCollegeName(collegeName, id);
        }

        try {
            jdbcTemplate.update(
                    "UPDATE COLLEGE SET college_code = ?, college_name = ?, enabled = ? WHERE id = ?",
                    collegeCode,
                    collegeName,
                    enabled,
                    id
            );
        } catch (DataIntegrityViolationException exception) {
            throw conflict("学院编号或名称与现有记录重复，请换一个");
        }
        return findById(id);
    }

    private void requireUniqueCollegeCode(String collegeCode, Long excludeId) {
        Long excluded = excludeId == null ? -1L : excludeId;
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM COLLEGE WHERE college_code = ? AND id <> ?)",
                Boolean.class,
                collegeCode,
                excluded
        );
        if (Boolean.TRUE.equals(exists)) {
            throw conflict("学院编号「" + collegeCode + "」已被使用，请换一个编号");
        }
    }

    private void requireUniqueCollegeName(String collegeName, Long excludeId) {
        Long excluded = excludeId == null ? -1L : excludeId;
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM COLLEGE WHERE college_name = ? AND id <> ?)",
                Boolean.class,
                collegeName,
                excluded
        );
        if (Boolean.TRUE.equals(exists)) {
            throw conflict("学院名称「" + collegeName + "」已被使用，请换一个名称");
        }
    }

    private BusinessException conflict(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "STATE_CONFLICT", message);
    }

    /**
     * 管理员查看单个学院，供编辑页回填。
     */
    public CollegeData findOne(Long id) {
        return findById(id);
    }

    /**
     * 删除学院。仍有专业或学生档案引用时拒绝删除，提示改为停用。
     */
    @Transactional
    public void delete(Long id) {
        findById(id);

        Integer majorCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM MAJOR WHERE college_id = ?",
                Integer.class,
                id
        );
        if (majorCount != null && majorCount > 0) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "STATE_CONFLICT",
                    "该学院下还有 " + majorCount + " 个专业，请先删除这些专业，或改为停用学院"
            );
        }

        Integer studentCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM STUDENT_PROFILE WHERE college_id = ?",
                Integer.class,
                id
        );
        if (studentCount != null && studentCount > 0) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "STATE_CONFLICT",
                    "该学院下还有 " + studentCount + " 份学生档案，不能删除，请改为停用学院"
            );
        }

        List<String> adminLogins = jdbcTemplate.queryForList(
                "SELECT login_no FROM SYS_USER WHERE college_id = ? ORDER BY login_no",
                String.class,
                id
        );
        if (!adminLogins.isEmpty()) {
            String names = String.join("、", adminLogins.subList(0, Math.min(3, adminLogins.size())));
            String more = adminLogins.size() > 3 ? " 等 " + adminLogins.size() + " 个账号" : "";
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "STATE_CONFLICT",
                    "该学院还绑定了管理员账号（" + names + more + "），停用不会解除绑定，"
                            + "请先把这些账号改到其他学院，或删除这些账号"
            );
        }

        try {
            jdbcTemplate.update("DELETE FROM COLLEGE WHERE id = ?", id);
        } catch (DataIntegrityViolationException exception) {
            throw conflict("该学院仍被其他数据引用，无法删除，请改为停用学院");
        }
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
