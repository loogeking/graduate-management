package cn.graduate.management.destination;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.common.BusinessException;
import cn.graduate.management.common.PageData;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 学院管理员与超级管理员审核学生去向申请。
 *
 * 本任务实现审核队列和“审核通过”状态流转：
 * - 学院管理员只能看到并审核本学院申请；
 * - 超级管理员可以查看和审核全校；
 * - 重复审核、档案已删除时返回 409。
 *
 * 审核通过后写入当前有效去向、STUDENT_APPROVED 审计，以及退回流程在后续任务接入。
 */
@Service
public class DestinationReviewService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private static final String SELECT = """
            SELECT s.id,
                   s.student_profile_id,
                   p.student_no,
                   p.student_name,
                   p.college_id,
                   c.college_name,
                   p.major_id,
                   m.major_name,
                   p.graduation_date,
                   s.destination_type,
                   s.employer_or_school,
                   s.study_major,
                   s.location_province,
                   s.location_city,
                   s.employment_date,
                   s.enrollment_date,
                   s.status,
                   s.review_comment,
                   s.reviewer_id,
                   r.login_no AS reviewer_login_no,
                   s.reviewed_at,
                   s.created_at,
                   s.updated_at,
                   cd.destination_type AS current_destination_type,
                   cd.employer_or_school AS current_employer_or_school,
                   cd.study_major AS current_study_major,
                   cd.location_province AS current_location_province,
                   cd.location_city AS current_location_city,
                   cd.employment_date AS current_employment_date,
                   cd.enrollment_date AS current_enrollment_date
            FROM DESTINATION_SUBMISSION s
            JOIN STUDENT_PROFILE p ON p.id = s.student_profile_id
            JOIN COLLEGE c ON c.id = p.college_id
            JOIN MAJOR m ON m.id = p.major_id
            LEFT JOIN SYS_USER r ON r.id = s.reviewer_id
            LEFT JOIN CURRENT_DESTINATION cd
                ON cd.student_profile_id = s.student_profile_id
               AND cd.deleted_at IS NULL
            """;

    private static final RowMapper<ReviewSubmission> ROW_MAPPER =
            (resultSet, rowNumber) -> new ReviewSubmission(
                    resultSet.getLong("id"),
                    resultSet.getLong("student_profile_id"),
                    resultSet.getString("student_no"),
                    resultSet.getString("student_name"),
                    resultSet.getLong("college_id"),
                    resultSet.getString("college_name"),
                    resultSet.getLong("major_id"),
                    resultSet.getString("major_name"),
                    resultSet.getObject("graduation_date", LocalDate.class),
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
                    resultSet.getString("reviewer_login_no"),
                    resultSet.getObject("reviewed_at", LocalDateTime.class),
                    resultSet.getObject("created_at", LocalDateTime.class),
                    resultSet.getObject("updated_at", LocalDateTime.class),
                    resultSet.getString("current_destination_type"),
                    resultSet.getString("current_employer_or_school"),
                    resultSet.getString("current_study_major"),
                    resultSet.getString("current_location_province"),
                    resultSet.getString("current_location_city"),
                    resultSet.getObject("current_employment_date", LocalDate.class),
                    resultSet.getObject("current_enrollment_date", LocalDate.class)
            );

    private final JdbcTemplate jdbcTemplate;
    private final CurrentDestinationService currentDestinationService;

    public DestinationReviewService(
            JdbcTemplate jdbcTemplate,
            CurrentDestinationService currentDestinationService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.currentDestinationService = currentDestinationService;
    }

    /**
     * 审核队列。学院管理员固定只看本学院，超级管理员可以按学院筛选全校。
     */
    public PageData<ReviewSubmission> list(
            CurrentUserPrincipal currentUser,
            String status,
            Long collegeId,
            String keyword,
            int page,
            int pageSize
    ) {
        requireAdmin(currentUser);
        String normalizedStatus = normalizeStatus(status);
        Long effectiveCollegeId = "ADMIN".equals(currentUser.role())
                ? currentUser.collegeId()
                : collegeId;

        StringBuilder condition = new StringBuilder(" WHERE p.deleted_at IS NULL");
        List<Object> parameters = new ArrayList<>();
        if (normalizedStatus != null) {
            condition.append(" AND s.status = ?");
            parameters.add(normalizedStatus);
        }
        if (effectiveCollegeId != null) {
            condition.append(" AND p.college_id = ?");
            parameters.add(effectiveCollegeId);
        }
        if (keyword != null && !keyword.isBlank()) {
            condition.append(" AND (p.student_no LIKE ? OR p.student_name LIKE ?)");
            String likePattern = "%" + keyword.strip() + "%";
            parameters.add(likePattern);
            parameters.add(likePattern);
        }

        Long total = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM DESTINATION_SUBMISSION s
                JOIN STUDENT_PROFILE p ON p.id = s.student_profile_id
                """ + condition,
                Long.class,
                parameters.toArray()
        );

        int normalizedPage = Math.max(page, 1);
        int normalizedPageSize = pageSize < 1
                ? DEFAULT_PAGE_SIZE
                : Math.min(pageSize, MAX_PAGE_SIZE);
        long offset = (long) (normalizedPage - 1) * normalizedPageSize;

        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(normalizedPageSize);
        pageParameters.add(offset);

        List<ReviewSubmission> items = jdbcTemplate.query(
                SELECT + condition + " ORDER BY s.created_at DESC, s.id DESC LIMIT ? OFFSET ?",
                ROW_MAPPER,
                pageParameters.toArray()
        );

        return new PageData<>(
                normalizedPage,
                normalizedPageSize,
                total == null ? 0 : total,
                items
        );
    }

    /**
     * 审核通过或退回。只有 PENDING 申请可以处理，重复审核返回 409；
     * 退回时必须填写退回意见，意见与旧的当前去向都保留。
     */
    @Transactional
    public ReviewSubmission review(
            CurrentUserPrincipal currentUser,
            Long submissionId,
            String decision,
            String comment
    ) {
        requireAdmin(currentUser);

        String normalizedDecision = decision == null ? null : decision.strip().toUpperCase();
        if (!List.of("APPROVED", "RETURNED").contains(normalizedDecision)) {
            throw validation("审核结果只能是 APPROVED 或 RETURNED");
        }
        String normalizedComment = trimToNull(comment);
        if ("RETURNED".equals(normalizedDecision) && normalizedComment == null) {
            throw validation("退回申请时必须填写退回意见");
        }

        ReviewRow row = findRow(submissionId);
        if (row == null) {
            throw notFound("去向申请不存在");
        }
        // 锁定学生档案行并复查有效状态，与档案删除、学生提交、管理员维护互斥。
        ProfileLock profile = lockProfileRow(row.studentProfileId());
        if (profile == null) {
            throw notFound("学生档案不存在");
        }
        if (profile.deletedAt() != null) {
            throw conflict("学生档案已删除，不能审核该申请");
        }
        requireCollegeAccess(currentUser, profile.collegeId());

        int updated = jdbcTemplate.update(
                """
                UPDATE DESTINATION_SUBMISSION
                SET status = ?,
                    review_comment = ?,
                    reviewer_id = ?,
                    reviewed_at = NOW()
                WHERE id = ? AND status = 'PENDING'
                """,
                normalizedDecision,
                normalizedComment,
                currentUser.id(),
                submissionId
        );
        if (updated == 0) {
            throw conflict("该申请已处理，不能重复审核");
        }

        if ("APPROVED".equals(normalizedDecision)) {
            ReviewSubmission approved = findById(submissionId);
            // 申请状态与当前有效去向在同一事务中提交，任一步失败一起回滚。
            currentDestinationService.applyApproval(
                    approved.studentProfileId(),
                    submissionId,
                    currentUser.id(),
                    approved.destinationType(),
                    approved.employerOrSchool(),
                    approved.studyMajor(),
                    approved.locationProvince(),
                    approved.locationCity(),
                    approved.employmentDate(),
                    approved.enrollmentDate()
            );
            return approved;
        }
        return findById(submissionId);
    }

    private ReviewSubmission findById(Long submissionId) {
        List<ReviewSubmission> submissions = jdbcTemplate.query(
                SELECT + " WHERE s.id = ?",
                ROW_MAPPER,
                submissionId
        );
        if (submissions.isEmpty()) {
            throw notFound("去向申请不存在");
        }
        return submissions.get(0);
    }

    private ReviewRow findRow(Long submissionId) {
        List<ReviewRow> rows = jdbcTemplate.query(
                """
                SELECT s.id, s.student_profile_id, p.college_id, p.deleted_at, s.status
                FROM DESTINATION_SUBMISSION s
                JOIN STUDENT_PROFILE p ON p.id = s.student_profile_id
                WHERE s.id = ?
                """,
                (resultSet, rowNumber) -> new ReviewRow(
                        resultSet.getLong("id"),
                        resultSet.getLong("student_profile_id"),
                        resultSet.getLong("college_id"),
                        resultSet.getObject("deleted_at", LocalDateTime.class),
                        resultSet.getString("status")
                ),
                submissionId
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    private ProfileLock lockProfileRow(Long studentProfileId) {
        List<ProfileLock> rows = jdbcTemplate.query(
                """
                SELECT id, college_id, deleted_at
                FROM STUDENT_PROFILE
                WHERE id = ?
                FOR UPDATE
                """,
                (resultSet, rowNumber) -> new ProfileLock(
                        resultSet.getLong("id"),
                        resultSet.getLong("college_id"),
                        resultSet.getObject("deleted_at", LocalDateTime.class)
                ),
                studentProfileId
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void requireAdmin(CurrentUserPrincipal currentUser) {
        if (currentUser == null
                || (!"ADMIN".equals(currentUser.role()) && !"SUPER_ADMIN".equals(currentUser.role()))) {
            throw forbidden("当前角色无权审核学生去向");
        }
    }

    private void requireCollegeAccess(CurrentUserPrincipal currentUser, Long collegeId) {
        if ("SUPER_ADMIN".equals(currentUser.role())) {
            return;
        }
        if (currentUser.collegeId() != null && currentUser.collegeId().equals(collegeId)) {
            return;
        }
        throw forbidden("只能审核本学院学生的去向申请");
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.strip().toUpperCase();
        if (!List.of("PENDING", "RETURNED", "APPROVED").contains(normalized)) {
            throw validation("申请状态只能是 PENDING、RETURNED 或 APPROVED");
        }
        return normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private BusinessException validation(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }

    private BusinessException forbidden(String message) {
        return new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    private BusinessException notFound(String message) {
        return new BusinessException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", message);
    }

    private BusinessException conflict(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "STATE_CONFLICT", message);
    }

    private record ReviewRow(
            Long id,
            Long studentProfileId,
            Long collegeId,
            LocalDateTime deletedAt,
            String status
    ) {
    }

    private record ProfileLock(
            Long id,
            Long collegeId,
            LocalDateTime deletedAt
    ) {
    }

    public record ReviewSubmission(
            Long id,
            Long studentProfileId,
            String studentNo,
            String studentName,
            Long collegeId,
            String collegeName,
            Long majorId,
            String majorName,
            LocalDate graduationDate,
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
            String reviewerLoginNo,
            LocalDateTime reviewedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            String currentDestinationType,
            String currentEmployerOrSchool,
            String currentStudyMajor,
            String currentLocationProvince,
            String currentLocationCity,
            LocalDate currentEmploymentDate,
            LocalDate currentEnrollmentDate
    ) {
    }
}
