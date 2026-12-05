package cn.graduate.management.destination;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.common.BusinessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 学生首次提交毕业去向。
 *
 * 提交时复用 {@link DestinationFormService#prepare} 完成资格与字段校验，
 * 通过后写入一条 PENDING 申请。审核、退回与当前去向在后续任务接入。
 */
@Service
public class DestinationSubmissionService {

    private static final String SELECT = """
            SELECT id,
                   student_profile_id,
                   destination_type,
                   employer_or_school,
                   study_major,
                   location_province,
                   location_city,
                   employment_date,
                   enrollment_date,
                   status,
                   review_comment,
                   reviewer_id,
                   reviewed_at,
                   created_at,
                   updated_at
            FROM DESTINATION_SUBMISSION
            """;

    private static final RowMapper<SubmissionData> ROW_MAPPER = (resultSet, rowNumber) -> new SubmissionData(
            resultSet.getLong("id"),
            resultSet.getLong("student_profile_id"),
            resultSet.getString("destination_type"),
            resultSet.getString("employer_or_school"),
            resultSet.getString("study_major"),
            resultSet.getString("location_province"),
            resultSet.getString("location_city"),
            resultSet.getObject("employment_date", LocalDate.class),
            resultSet.getObject("enrollment_date", LocalDate.class),
            resultSet.getString("status"),
            resultSet.getString("review_comment"),
            resultSet.getObject("reviewer_id", Long.class),
            resultSet.getObject("reviewed_at", LocalDateTime.class),
            resultSet.getObject("created_at", LocalDateTime.class),
            resultSet.getObject("updated_at", LocalDateTime.class)
    );

    private final JdbcTemplate jdbcTemplate;
    private final DestinationFormService destinationFormService;
    private final GraduationEligibilityService graduationEligibilityService;

    public DestinationSubmissionService(
            JdbcTemplate jdbcTemplate,
            DestinationFormService destinationFormService,
            GraduationEligibilityService graduationEligibilityService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.destinationFormService = destinationFormService;
        this.graduationEligibilityService = graduationEligibilityService;
    }

    /**
     * 学生首次提交：资格与类别字段校验通过后写入一条 PENDING 申请。
     */
    @Transactional
    public SubmissionData submit(
            CurrentUserPrincipal currentUser,
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate
    ) {
        DestinationFormService.PreparedDestination prepared = destinationFormService.prepare(
                currentUser,
                destinationType,
                employerOrSchool,
                studyMajor,
                locationProvince,
                locationCity,
                employmentDate,
                enrollmentDate
        );
        DestinationFormService.ValidatedDestination destination = prepared.destination();

        // 与学生档案删除、管理员直接维护使用同一把学生档案行锁。
        lockActiveProfile(prepared.studentProfileId());

        // 先按业务规则拒绝重复提交；并发时由唯一约束 uq_destination_submission_pending 兜底。
        requireNoPending(prepared.studentProfileId());

        KeyHolder keyHolder = new GeneratedKeyHolder();
        try {
            jdbcTemplate.update(connection -> {
                PreparedStatement statement = connection.prepareStatement(
                        """
                        INSERT INTO DESTINATION_SUBMISSION (
                            student_profile_id, destination_type, employer_or_school, study_major,
                            location_province, location_city, employment_date, enrollment_date, status
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING')
                        """,
                        Statement.RETURN_GENERATED_KEYS
                );
                statement.setLong(1, prepared.studentProfileId());
                statement.setString(2, destination.destinationType());
                statement.setString(3, destination.employerOrSchool());
                statement.setString(4, destination.studyMajor());
                statement.setString(5, destination.locationProvince());
                statement.setString(6, destination.locationCity());
                statement.setObject(7, destination.employmentDate());
                statement.setObject(8, destination.enrollmentDate());
                return statement;
            }, keyHolder);
        } catch (DuplicateKeyException exception) {
            // 两个请求同时通过前置检查时，唯一约束只允许一条 PENDING 写入。
            throw conflict("已有待审核的去向申请，请等待审核结果");
        }

        Number generatedId = keyHolder.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("去向申请写入后没有返回主键");
        }
        return findById(generatedId.longValue());
    }

    /**
     * 学生本人申请记录，按提交时间倒序返回。
     */
    public List<SubmissionData> listMine(CurrentUserPrincipal currentUser) {
        GraduationEligibilityService.EligibilityData eligibility =
                graduationEligibilityService.check(currentUser);
        return jdbcTemplate.query(
                SELECT + " WHERE student_profile_id = ? ORDER BY created_at DESC, id DESC",
                ROW_MAPPER,
                eligibility.studentProfileId()
        );
    }

    private SubmissionData findById(Long id) {
        List<SubmissionData> submissions = jdbcTemplate.query(
                SELECT + " WHERE id = ?",
                ROW_MAPPER,
                id
        );
        if (submissions.isEmpty()) {
            throw new IllegalStateException("去向申请写入后无法读取，id=" + id);
        }
        return submissions.get(0);
    }

    /**
     * 待审核期间禁止重复提交：同一学生已有 PENDING 申请时返回 409。
     */
    private void requireNoPending(Long studentProfileId) {
        Boolean pending = jdbcTemplate.queryForObject(
                """
                SELECT EXISTS(
                    SELECT 1 FROM DESTINATION_SUBMISSION
                    WHERE student_profile_id = ? AND status = 'PENDING'
                )
                """,
                Boolean.class,
                studentProfileId
        );
        if (Boolean.TRUE.equals(pending)) {
            throw conflict("已有待审核的去向申请，请等待审核结果");
        }
    }

    private void lockActiveProfile(Long studentProfileId) {
        List<Boolean> active = jdbcTemplate.query(
                "SELECT deleted_at IS NULL AS active FROM STUDENT_PROFILE WHERE id = ? FOR UPDATE",
                (resultSet, rowNumber) -> resultSet.getBoolean("active"),
                studentProfileId
        );
        if (active.isEmpty() || !Boolean.TRUE.equals(active.get(0))) {
            throw new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "RESOURCE_NOT_FOUND",
                    "学生档案不存在或已删除"
            );
        }
    }

    private BusinessException conflict(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "STATE_CONFLICT", message);
    }

    public record SubmissionData(
            Long id,
            Long studentProfileId,
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate,
            String status,
            String reviewComment,
            Long reviewerId,
            LocalDateTime reviewedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }
}