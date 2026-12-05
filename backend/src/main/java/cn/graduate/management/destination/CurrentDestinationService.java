package cn.graduate.management.destination;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.common.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 当前有效去向：审核通过时写入或替换，每名学生至多一条。
 *
 * 审核通过前旧记录保持不变；当前去向被逻辑删除后再次审核通过时复用原行并清空 deleted_at。
 */
@Service
public class CurrentDestinationService implements CurrentDestinationReader {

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
                   source_submission_id,
                   deleted_at,
                   created_at,
                   updated_at
            FROM CURRENT_DESTINATION
            """;

    private static final RowMapper<CurrentDestinationData> ROW_MAPPER =
            (resultSet, rowNumber) -> new CurrentDestinationData(
                    resultSet.getLong("id"),
                    resultSet.getLong("student_profile_id"),
                    resultSet.getString("destination_type"),
                    resultSet.getString("employer_or_school"),
                    resultSet.getString("study_major"),
                    resultSet.getString("location_province"),
                    resultSet.getString("location_city"),
                    resultSet.getObject("employment_date", LocalDate.class),
                    resultSet.getObject("enrollment_date", LocalDate.class),
                    resultSet.getObject("source_submission_id", Long.class),
                    resultSet.getObject("deleted_at", LocalDateTime.class),
                    resultSet.getObject("created_at", LocalDateTime.class),
                    resultSet.getObject("updated_at", LocalDateTime.class)
            );

    private final JdbcTemplate jdbcTemplate;
    private final DestinationAuditWriter auditWriter;

    public CurrentDestinationService(
            JdbcTemplate jdbcTemplate,
            DestinationAuditWriter auditWriter
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.auditWriter = auditWriter;
    }

    /**
     * 审核通过时替换当前有效去向。与审核状态更新处在同一个事务中。
     */
    @Transactional
    public CurrentDestinationData applyApproval(
            Long studentProfileId,
            Long submissionId,
            Long operatorId,
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate
    ) {
        CurrentDestinationData existing = findForUpdate(studentProfileId);
        DestinationSnapshot before = existing == null ? null : snapshot(existing);

        jdbcTemplate.update(
                """
                INSERT INTO CURRENT_DESTINATION (
                    student_profile_id, destination_type, employer_or_school, study_major,
                    location_province, location_city, employment_date, enrollment_date, source_submission_id
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    destination_type = VALUES(destination_type),
                    employer_or_school = VALUES(employer_or_school),
                    study_major = VALUES(study_major),
                    location_province = VALUES(location_province),
                    location_city = VALUES(location_city),
                    employment_date = VALUES(employment_date),
                    enrollment_date = VALUES(enrollment_date),
                    source_submission_id = VALUES(source_submission_id),
                    deleted_at = NULL
                """,
                studentProfileId,
                destinationType,
                employerOrSchool,
                studyMajor,
                locationProvince,
                locationCity,
                employmentDate,
                enrollmentDate,
                submissionId
        );
        CurrentDestinationData current = findActiveByStudentProfileId(studentProfileId);
        if (current == null) {
            throw new IllegalStateException("当前去向写入后无法读取，profileId=" + studentProfileId);
        }
        auditWriter.write(
                studentProfileId,
                current.id(),
                submissionId,
                operatorId,
                DestinationFieldRules.STUDENT_APPROVED,
                before,
                snapshot(current)
        );
        return current;
    }

    /**
     * 供 D 模块（校友圈、统计）使用的只读入口。
     */
    @Override
    public CurrentDestinationData findActiveByStudentProfileId(Long studentProfileId) {
        if (studentProfileId == null) {
            return null;
        }
        List<CurrentDestinationData> rows = jdbcTemplate.query(
                SELECT + " WHERE student_profile_id = ? AND deleted_at IS NULL",
                ROW_MAPPER,
                studentProfileId
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * 批量只读入口：一次查询返回一组学生中所有有效的当前去向。
     * 结果只包含有有效记录的学生，调用方按 studentProfileId 自行关联。
     */
    @Override
    public List<CurrentDestinationData> findActiveByStudentProfileIds(
            java.util.Collection<Long> studentProfileIds
    ) {
        if (studentProfileIds == null || studentProfileIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = studentProfileIds.stream()
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(", ", ids.stream().map(id -> "?").toList());
        return jdbcTemplate.query(
                SELECT + " WHERE deleted_at IS NULL AND student_profile_id IN (" + placeholders + ")",
                ROW_MAPPER,
                ids.toArray()
        );
    }

    /**
     * 学生查看本人当前有效去向；没有时返回 null。
     */
    public CurrentDestinationData findActiveForStudent(CurrentUserPrincipal currentUser) {
        if (currentUser == null || !"STUDENT".equals(currentUser.role())) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "只有学生可以查看本人当前去向"
            );
        }
        List<Long> profileIds = jdbcTemplate.query(
                "SELECT id FROM STUDENT_PROFILE WHERE user_id = ? AND deleted_at IS NULL",
                (resultSet, rowNumber) -> resultSet.getLong("id"),
                currentUser.id()
        );
        if (profileIds.isEmpty()) {
            throw new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "RESOURCE_NOT_FOUND",
                    "学生档案不存在或已删除"
            );
        }
        return findActiveByStudentProfileId(profileIds.get(0));
    }

    /**
     * 管理员读取某名学生的当前有效去向与待审状态。
     */
    public AdminCurrentDestinationState findForAdmin(CurrentUserPrincipal currentUser, Long studentId) {
        requireAdmin(currentUser);
        StudentRow profile = requireProfile(studentId);
        Long pendingSubmissionId = findPendingSubmissionId(profile.id());
        return new AdminCurrentDestinationState(
                findActiveByStudentProfileId(profile.id()),
                pendingSubmissionId != null,
                pendingSubmissionId
        );
    }

    /**
     * 管理员直接新增当前去向；已有有效记录时拒绝，逻辑删除过的记录复用原行。
     */
    @Transactional
    public CurrentDestinationData create(
            CurrentUserPrincipal currentUser,
            Long studentId,
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate
    ) {
        requireAdmin(currentUser);
        StudentRow profile = lockProfile(studentId);
        requireWriteAccess(currentUser, profile.collegeId());
        requireNoPending(profile.id());

        DestinationFieldRules.Values values = DestinationFieldRules.normalize(
                destinationType,
                employerOrSchool,
                studyMajor,
                locationProvince,
                locationCity,
                employmentDate,
                enrollmentDate
        );

        CurrentDestinationData existing = findForUpdate(profile.id());
        if (existing != null && existing.deletedAt() == null) {
            throw conflict("该学生已有当前去向，请使用修改操作");
        }
        DestinationSnapshot before = existing == null ? null : snapshot(existing);
        if (existing != null) {
            updateRow(existing.id(), values, null);
        } else {
            insertRow(profile.id(), values, null);
        }
        CurrentDestinationData after = requireActive(profile.id());
        auditWriter.write(
                profile.id(),
                after.id(),
                null,
                currentUser.id(),
                DestinationFieldRules.ADMIN_CREATE,
                before,
                snapshot(after)
        );
        return after;
    }

    /**
     * 管理员直接修改当前去向；没有有效记录时要求先新增。
     */
    @Transactional
    public CurrentDestinationData update(
            CurrentUserPrincipal currentUser,
            Long studentId,
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate
    ) {
        requireAdmin(currentUser);
        StudentRow profile = lockProfile(studentId);
        requireWriteAccess(currentUser, profile.collegeId());
        requireNoPending(profile.id());

        DestinationFieldRules.Values values = DestinationFieldRules.normalize(
                destinationType,
                employerOrSchool,
                studyMajor,
                locationProvince,
                locationCity,
                employmentDate,
                enrollmentDate
        );

        CurrentDestinationData current = findForUpdate(profile.id());
        if (current == null || current.deletedAt() != null) {
            throw notFound("该学生没有有效当前去向，请先新增");
        }
        DestinationSnapshot before = snapshot(current);
        updateRow(current.id(), values, null);
        CurrentDestinationData after = requireActive(profile.id());
        auditWriter.write(
                profile.id(),
                after.id(),
                null,
                currentUser.id(),
                DestinationFieldRules.ADMIN_UPDATE,
                before,
                snapshot(after)
        );
        return after;
    }

    /**
     * 管理员删除当前去向，写入 deleted_at 并保留记录用于审计追溯。
     */
    @Transactional
    public void delete(CurrentUserPrincipal currentUser, Long studentId) {
        requireAdmin(currentUser);
        StudentRow profile = lockProfile(studentId);
        requireWriteAccess(currentUser, profile.collegeId());
        requireNoPending(profile.id());

        CurrentDestinationData current = findForUpdate(profile.id());
        if (current == null || current.deletedAt() != null) {
            throw notFound("该学生没有有效当前去向");
        }
        DestinationSnapshot before = snapshot(current);
        jdbcTemplate.update(
                "UPDATE CURRENT_DESTINATION SET deleted_at = NOW() WHERE id = ?",
                current.id()
        );
        CurrentDestinationData after = findById(current.id());
        auditWriter.write(
                profile.id(),
                after.id(),
                current.sourceSubmissionId(),
                currentUser.id(),
                DestinationFieldRules.ADMIN_DELETE,
                before,
                snapshot(after)
        );
    }

    private CurrentDestinationData requireActive(Long studentProfileId) {
        CurrentDestinationData current = findActiveByStudentProfileId(studentProfileId);
        if (current == null) {
            throw new IllegalStateException("当前去向写入后无法读取，profileId=" + studentProfileId);
        }
        return current;
    }

    private CurrentDestinationData findById(Long id) {
        List<CurrentDestinationData> rows = jdbcTemplate.query(
                SELECT + " WHERE id = ?",
                ROW_MAPPER,
                id
        );
        if (rows.isEmpty()) {
            throw new IllegalStateException("当前去向无法读取，id=" + id);
        }
        return rows.get(0);
    }

    private DestinationSnapshot snapshot(CurrentDestinationData destination) {
        return new DestinationSnapshot(
                destination.id(),
                destination.studentProfileId(),
                destination.destinationType(),
                destination.employerOrSchool(),
                destination.studyMajor(),
                destination.locationProvince(),
                destination.locationCity(),
                destination.employmentDate(),
                destination.enrollmentDate(),
                destination.sourceSubmissionId(),
                destination.deletedAt()
        );
    }

    private StudentRow requireProfile(Long studentId) {
        return findProfile(studentId, false);
    }

    /**
     * 维护当前去向时先锁定学生档案行，与学生提交/审核使用同一把锁，避免并发下绕过待审互斥。
     */
    private StudentRow lockProfile(Long studentId) {
        return findProfile(studentId, true);
    }

    private StudentRow findProfile(Long studentId, boolean lock) {
        List<StudentRow> profiles = jdbcTemplate.query(
                "SELECT id, college_id, deleted_at FROM STUDENT_PROFILE WHERE id = ?"
                        + (lock ? " FOR UPDATE" : ""),
                (resultSet, rowNumber) -> new StudentRow(
                        resultSet.getLong("id"),
                        resultSet.getLong("college_id"),
                        resultSet.getObject("deleted_at", LocalDateTime.class)
                ),
                studentId
        );
        if (profiles.isEmpty()) {
            throw notFound("学生档案不存在");
        }
        StudentRow profile = profiles.get(0);
        if (profile.deletedAt() != null) {
            throw conflict("学生档案已删除，不能维护当前去向");
        }
        return profile;
    }

    private Long findPendingSubmissionId(Long studentProfileId) {
        List<Long> ids = jdbcTemplate.query(
                """
                SELECT id FROM DESTINATION_SUBMISSION
                WHERE student_profile_id = ? AND status = 'PENDING'
                ORDER BY id DESC
                LIMIT 1
                """,
                (resultSet, rowNumber) -> resultSet.getLong("id"),
                studentProfileId
        );
        return ids.isEmpty() ? null : ids.get(0);
    }

    private void requireNoPending(Long studentProfileId) {
        Long pendingSubmissionId = findPendingSubmissionId(studentProfileId);
        if (pendingSubmissionId != null) {
            throw conflict("该学生存在待审核的去向申请，暂不能直接维护当前去向");
        }
    }

    private CurrentDestinationData findForUpdate(Long studentProfileId) {
        List<CurrentDestinationData> rows = jdbcTemplate.query(
                SELECT + " WHERE student_profile_id = ? FOR UPDATE",
                ROW_MAPPER,
                studentProfileId
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void insertRow(
            Long studentProfileId,
            DestinationFieldRules.Values values,
            Long sourceSubmissionId
    ) {
        jdbcTemplate.update(
                """
                INSERT INTO CURRENT_DESTINATION (
                    student_profile_id, destination_type, employer_or_school, study_major,
                    location_province, location_city, employment_date, enrollment_date, source_submission_id
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                studentProfileId,
                values.destinationType(),
                values.employerOrSchool(),
                values.studyMajor(),
                values.locationProvince(),
                values.locationCity(),
                values.employmentDate(),
                values.enrollmentDate(),
                sourceSubmissionId
        );
    }

    private void updateRow(
            Long id,
            DestinationFieldRules.Values values,
            Long sourceSubmissionId
    ) {
        jdbcTemplate.update(
                """
                UPDATE CURRENT_DESTINATION
                SET destination_type = ?,
                    employer_or_school = ?,
                    study_major = ?,
                    location_province = ?,
                    location_city = ?,
                    employment_date = ?,
                    enrollment_date = ?,
                    source_submission_id = ?,
                    deleted_at = NULL
                WHERE id = ?
                """,
                values.destinationType(),
                values.employerOrSchool(),
                values.studyMajor(),
                values.locationProvince(),
                values.locationCity(),
                values.employmentDate(),
                values.enrollmentDate(),
                sourceSubmissionId,
                id
        );
    }

    private void requireAdmin(CurrentUserPrincipal currentUser) {
        if (currentUser == null
                || (!"ADMIN".equals(currentUser.role()) && !"SUPER_ADMIN".equals(currentUser.role()))) {
            throw forbidden("当前角色无权维护当前去向");
        }
    }

    private void requireWriteAccess(CurrentUserPrincipal currentUser, Long collegeId) {
        if ("SUPER_ADMIN".equals(currentUser.role())) {
            return;
        }
        if (currentUser.collegeId() != null && currentUser.collegeId().equals(collegeId)) {
            return;
        }
        throw forbidden("只能维护本学院学生的当前去向");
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

    private record StudentRow(Long id, Long collegeId, LocalDateTime deletedAt) {
    }

    public record AdminCurrentDestinationState(
            CurrentDestinationData currentDestination,
            boolean hasPendingSubmission,
            Long pendingSubmissionId
    ) {
    }

    public record CurrentDestinationData(
            Long id,
            Long studentProfileId,
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate,
            Long sourceSubmissionId,
            LocalDateTime deletedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }
}
