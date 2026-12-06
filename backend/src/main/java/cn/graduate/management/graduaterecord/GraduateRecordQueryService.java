package cn.graduate.management.graduaterecord;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.common.BusinessException;
import cn.graduate.management.common.PageData;
import cn.graduate.management.destination.CurrentDestinationReader;
import cn.graduate.management.destination.CurrentDestinationService.CurrentDestinationData;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * D 模块的公共只读层：把「有效毕业生档案」和「当前有效去向」拼成一行。
 *
 * <p>校友圈与统计都从这里取数，避免各自重复实现 {@code deleted_at IS NULL} 的过滤，
 * 也避免直接查询 {@code CURRENT_DESTINATION} 表——当前去向只能经
 * {@link CurrentDestinationReader} 读取（见 docs/destination-read-interface.md）。</p>
 *
 * <p>本服务只读，不写库、不写审计。</p>
 */
@Service
public class GraduateRecordQueryService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private static final Set<String> DESTINATION_TYPES =
            Set.of("EMPLOYED", "FURTHER_STUDY", "UNEMPLOYED");

    private static final String PROFILE_SELECT = """
            SELECT p.id,
                   p.student_no,
                   p.student_name,
                   p.college_id,
                   c.college_name,
                   p.major_id,
                   m.major_name,
                   p.admission_year,
                   p.graduation_date,
                   YEAR(p.graduation_date) AS graduation_year
            FROM STUDENT_PROFILE p
            JOIN COLLEGE c ON c.id = p.college_id
            JOIN MAJOR m ON m.id = p.major_id
            """;

    private static final String ORDER_BY = " ORDER BY p.graduation_date DESC, p.student_no, p.id";

    private static final RowMapper<ProfileRow> ROW_MAPPER = (resultSet, rowNumber) ->
            new ProfileRow(
                    resultSet.getLong("id"),
                    resultSet.getString("student_no"),
                    resultSet.getString("student_name"),
                    resultSet.getLong("college_id"),
                    resultSet.getString("college_name"),
                    resultSet.getLong("major_id"),
                    resultSet.getString("major_name"),
                    resultSet.getInt("admission_year"),
                    resultSet.getObject("graduation_date", LocalDate.class),
                    resultSet.getInt("graduation_year")
            );

    private final JdbcTemplate jdbcTemplate;
    private final CurrentDestinationReader currentDestinationReader;

    public GraduateRecordQueryService(
            JdbcTemplate jdbcTemplate,
            CurrentDestinationReader currentDestinationReader
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.currentDestinationReader = currentDestinationReader;
    }

    /**
     * 全校综合查询：分页返回「档案 + 当前有效去向」，学院管理员与超级管理员都可读取全校。
     */
    public PageData<GraduateRecord> list(
            CurrentUserPrincipal currentUser,
            int page,
            int pageSize,
            GraduateRecordQuery query
    ) {
        requireAdminRole(currentUser);
        String destinationType = normalizeDestinationType(query.destinationType());

        int normalizedPage = Math.max(page, 1);
        int normalizedPageSize = pageSize < 1
                ? DEFAULT_PAGE_SIZE
                : Math.min(pageSize, MAX_PAGE_SIZE);

        // 去向类别不是 STUDENT_PROFILE 的列，且当前去向只能经 CurrentDestinationReader 读取，
        // 所以先在库里筛出候选档案 id，再按去向类别过滤，最后只取当前页的完整行。
        List<Long> candidateIds = findMatchingProfileIds(query);
        Map<Long, CurrentDestinationData> currentByStudent = loadCurrentDestinations(candidateIds);
        List<Long> matchedIds = candidateIds.stream()
                .filter(id -> matchesDestinationType(currentByStudent.get(id), destinationType))
                .toList();

        long total = matchedIds.size();
        long offset = (long) (normalizedPage - 1) * normalizedPageSize;
        int fromIndex = (int) Math.min(offset, total);
        int toIndex = (int) Math.min(offset + normalizedPageSize, total);
        List<Long> pageIds = matchedIds.subList(fromIndex, toIndex);

        if (pageIds.isEmpty()) {
            return new PageData<>(normalizedPage, normalizedPageSize, total, List.of());
        }

        Map<Long, ProfileRow> profileById = new LinkedHashMap<>();
        for (ProfileRow row : findProfilesByIds(pageIds)) {
            profileById.put(row.id(), row);
        }

        List<GraduateRecord> items = new ArrayList<>(pageIds.size());
        for (Long id : pageIds) {
            ProfileRow row = profileById.get(id);
            if (row != null) {
                items.add(toRecord(row, currentByStudent.get(id)));
            }
        }

        return new PageData<>(normalizedPage, normalizedPageSize, total, items);
    }

    /**
     * 不分页取出所有符合条件的「档案 + 当前有效去向」。
     *
     * <p>供校友圈（先分组计数、再分页）和统计（按学院、专业、毕业年份分组）复用。</p>
     */
    public List<GraduateRecord> loadAll(GraduateRecordQuery query) {
        String destinationType = normalizeDestinationType(query.destinationType());
        List<ProfileRow> rows = findProfiles(query);
        List<Long> ids = rows.stream().map(ProfileRow::id).toList();
        Map<Long, CurrentDestinationData> currentByStudent = loadCurrentDestinations(ids);

        return rows.stream()
                .filter(row -> matchesDestinationType(currentByStudent.get(row.id()), destinationType))
                .map(row -> toRecord(row, currentByStudent.get(row.id())))
                .toList();
    }

    /**
     * 判断学生是否已到毕业日期，统计口径使用。前端和后端都不能只依赖一次判断，
     * 调用方应传入本次请求统一的「今天」。
     */
    public static boolean hasGraduated(LocalDate graduationDate, LocalDate today) {
        return graduationDate != null && today != null && !graduationDate.isAfter(today);
    }

    private List<Long> findMatchingProfileIds(GraduateRecordQuery query) {
        Condition condition = buildCondition(query);
        return jdbcTemplate.query(
                "SELECT p.id FROM STUDENT_PROFILE p" + condition.sql() + ORDER_BY,
                (resultSet, rowNumber) -> resultSet.getLong("id"),
                condition.parameters().toArray()
        );
    }

    private List<ProfileRow> findProfiles(GraduateRecordQuery query) {
        Condition condition = buildCondition(query);
        return jdbcTemplate.query(
                PROFILE_SELECT + condition.sql() + ORDER_BY,
                ROW_MAPPER,
                condition.parameters().toArray()
        );
    }

    private List<ProfileRow> findProfilesByIds(List<Long> ids) {
        String placeholders = String.join(", ", ids.stream().map(id -> "?").toList());
        return jdbcTemplate.query(
                PROFILE_SELECT + " WHERE p.id IN (" + placeholders + ")",
                ROW_MAPPER,
                ids.toArray()
        );
    }

    private Map<Long, CurrentDestinationData> loadCurrentDestinations(List<Long> studentProfileIds) {
        if (studentProfileIds == null || studentProfileIds.isEmpty()) {
            return Map.of();
        }
        List<CurrentDestinationData> destinations =
                currentDestinationReader.findActiveByStudentProfileIds(studentProfileIds);
        Map<Long, CurrentDestinationData> byStudent = new LinkedHashMap<>();
        for (CurrentDestinationData destination : destinations) {
            byStudent.put(destination.studentProfileId(), destination);
        }
        return byStudent;
    }

    private Condition buildCondition(GraduateRecordQuery query) {
        StringBuilder sql = new StringBuilder(" WHERE p.deleted_at IS NULL");
        List<Object> parameters = new ArrayList<>();

        if (query.collegeId() != null) {
            sql.append(" AND p.college_id = ?");
            parameters.add(query.collegeId());
        }
        if (query.majorId() != null) {
            sql.append(" AND p.major_id = ?");
            parameters.add(query.majorId());
        }
        if (query.graduationYear() != null) {
            sql.append(" AND YEAR(p.graduation_date) = ?");
            parameters.add(query.graduationYear());
        }
        if (query.keyword() != null && !query.keyword().isBlank()) {
            sql.append(" AND (p.student_no LIKE ? OR p.student_name LIKE ?)");
            String likePattern = "%" + query.keyword().strip() + "%";
            parameters.add(likePattern);
            parameters.add(likePattern);
        }

        return new Condition(sql.toString(), parameters);
    }

    private boolean matchesDestinationType(CurrentDestinationData current, String destinationType) {
        if (destinationType == null) {
            return true;
        }
        if (GraduateRecordQuery.UNCONFIRMED.equals(destinationType)) {
            return current == null;
        }
        return current != null && destinationType.equals(current.destinationType());
    }

    private String normalizeDestinationType(String destinationType) {
        if (destinationType == null || destinationType.isBlank()) {
            return null;
        }
        String normalized = destinationType.strip().toUpperCase(Locale.ROOT);
        if (DESTINATION_TYPES.contains(normalized) || GraduateRecordQuery.UNCONFIRMED.equals(normalized)) {
            return normalized;
        }
        throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED",
                "去向类别只能是 EMPLOYED、FURTHER_STUDY、UNEMPLOYED 或 UNCONFIRMED"
        );
    }

    private GraduateRecord toRecord(ProfileRow row, CurrentDestinationData current) {
        return new GraduateRecord(
                row.id(),
                row.studentNo(),
                row.studentName(),
                row.collegeId(),
                row.collegeName(),
                row.majorId(),
                row.majorName(),
                row.admissionYear(),
                row.graduationDate(),
                row.graduationYear(),
                current != null,
                current == null ? null : current.destinationType(),
                current == null ? null : current.employerOrSchool(),
                current == null ? null : current.studyMajor(),
                current == null ? null : current.locationProvince(),
                current == null ? null : current.locationCity(),
                current == null ? null : current.employmentDate(),
                current == null ? null : current.enrollmentDate()
        );
    }

    private void requireAdminRole(CurrentUserPrincipal currentUser) {
        if (!"ADMIN".equals(currentUser.role()) && !"SUPER_ADMIN".equals(currentUser.role())) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "当前角色无权访问全校综合查询接口"
            );
        }
    }

    private record Condition(String sql, List<Object> parameters) {
    }

    private record ProfileRow(
            Long id,
            String studentNo,
            String studentName,
            Long collegeId,
            String collegeName,
            Long majorId,
            String majorName,
            Integer admissionYear,
            LocalDate graduationDate,
            Integer graduationYear
    ) {
    }
}
