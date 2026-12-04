package cn.graduate.management.student;

import cn.graduate.management.auth.AccountService;
import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.auth.CurrentUserService;
import cn.graduate.management.common.BusinessException;
import cn.graduate.management.common.PageData;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class StudentProfileService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private static final String LIST_SELECT = """
            SELECT p.id,
                   p.student_no,
                   p.student_name,
                   p.gender,
                   p.ethnicity,
                   p.native_place,
                   p.political_status,
                   p.college_id,
                   c.college_name,
                   p.major_id,
                   m.major_name,
                   p.admission_year,
                   p.graduation_date,
                   p.import_batch_id,
                   p.deleted_at,
                   u.enabled
            FROM STUDENT_PROFILE p
            JOIN COLLEGE c ON c.id = p.college_id
            JOIN MAJOR m ON m.id = p.major_id
            JOIN SYS_USER u ON u.id = p.user_id
            """;

    private static final String OWN_PROFILE_SELECT = """
            SELECT p.id,
                   p.student_no,
                   p.student_name,
                   p.gender,
                   p.ethnicity,
                   p.native_place,
                   p.political_status,
                   c.college_name,
                   m.major_name,
                   p.admission_year,
                   p.graduation_date
            FROM STUDENT_PROFILE p
            JOIN COLLEGE c ON c.id = p.college_id
            JOIN MAJOR m ON m.id = p.major_id
            """;

    private static final RowMapper<StudentProfileData> LIST_ROW_MAPPER = (resultSet, rowNumber) ->
            new StudentProfileData(
                    resultSet.getLong("id"),
                    resultSet.getString("student_no"),
                    resultSet.getString("student_name"),
                    resultSet.getString("gender"),
                    resultSet.getString("ethnicity"),
                    resultSet.getString("native_place"),
                    resultSet.getString("political_status"),
                    resultSet.getLong("college_id"),
                    resultSet.getString("college_name"),
                    resultSet.getLong("major_id"),
                    resultSet.getString("major_name"),
                    resultSet.getInt("admission_year"),
                    resultSet.getObject("graduation_date", LocalDate.class),
                    resultSet.getObject("import_batch_id", Long.class),
                    resultSet.getObject("deleted_at", LocalDateTime.class),
                    resultSet.getBoolean("enabled")
            );

    private static final RowMapper<OwnProfileData> OWN_PROFILE_ROW_MAPPER = (resultSet, rowNumber) ->
            new OwnProfileData(
                    resultSet.getLong("id"),
                    resultSet.getString("student_no"),
                    resultSet.getString("student_name"),
                    resultSet.getString("gender"),
                    resultSet.getString("ethnicity"),
                    resultSet.getString("native_place"),
                    resultSet.getString("political_status"),
                    resultSet.getString("college_name"),
                    resultSet.getString("major_name"),
                    resultSet.getInt("admission_year"),
                    resultSet.getObject("graduation_date", LocalDate.class)
            );

    private final JdbcTemplate jdbcTemplate;
    private final CurrentUserService currentUserService;
    private final AccountService accountService;
    private final PasswordEncoder passwordEncoder;

    public StudentProfileService(
            JdbcTemplate jdbcTemplate,
            CurrentUserService currentUserService,
            AccountService accountService,
            PasswordEncoder passwordEncoder
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.currentUserService = currentUserService;
        this.accountService = accountService;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 档案列表。学院管理员与超级管理员都可以读取全校数据（权限矩阵「读取范围：全校资料」），
     * 写操作的学院范围由写接口各自校验。
     */
    public PageData<StudentProfileData> list(
            CurrentUserPrincipal currentUser,
            int page,
            int pageSize,
            Long collegeId,
            Long majorId,
            Integer admissionYear,
            String keyword,
            boolean includeDeleted
    ) {
        requireAdminRole(currentUser);
        if (includeDeleted && !"SUPER_ADMIN".equals(currentUser.role())) {
            throw forbidden("只有超级管理员可以查询已删除档案");
        }

        StringBuilder condition = new StringBuilder(" WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();

        if (!includeDeleted) {
            condition.append(" AND p.deleted_at IS NULL");
        }
        if (collegeId != null) {
            condition.append(" AND p.college_id = ?");
            parameters.add(collegeId);
        }
        if (majorId != null) {
            condition.append(" AND p.major_id = ?");
            parameters.add(majorId);
        }
        if (admissionYear != null) {
            condition.append(" AND p.admission_year = ?");
            parameters.add(admissionYear);
        }
        if (keyword != null && !keyword.isBlank()) {
            condition.append(" AND (p.student_no LIKE ? OR p.student_name LIKE ?)");
            String likePattern = "%" + keyword.strip() + "%";
            parameters.add(likePattern);
            parameters.add(likePattern);
        }

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM STUDENT_PROFILE p" + condition,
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

        List<StudentProfileData> items = jdbcTemplate.query(
                LIST_SELECT + condition + " ORDER BY p.student_no LIMIT ? OFFSET ?",
                LIST_ROW_MAPPER,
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
     * 学生本人档案。只按登录身份定位，不接受任何请求参数指定学生。
     */
    public OwnProfileData findOwnProfile(CurrentUserPrincipal currentUser) {
        if (!"STUDENT".equals(currentUser.role())) {
            throw forbidden("只有学生可以查看本人档案");
        }

        List<OwnProfileData> profiles = jdbcTemplate.query(
                OWN_PROFILE_SELECT + " WHERE p.user_id = ? AND p.deleted_at IS NULL",
                OWN_PROFILE_ROW_MAPPER,
                currentUser.id()
        );

        if (profiles.isEmpty()) {
            throw notFound("学生档案不存在");
        }
        return profiles.get(0);
    }

    /**
     * 管理员查看单条档案，供编辑页使用。已逻辑删除的档案按不存在处理。
     */
    public StudentProfileData findOne(CurrentUserPrincipal currentUser, Long id) {
        requireAdminRole(currentUser);
        StudentProfileData profile = findById(id);
        if (profile.deletedAt() != null) {
            throw notFound("学生档案不存在或已删除");
        }
        return profile;
    }

    /**
     * 单条补录：学生账号与档案在同一个事务中写入，import_batch_id 保持为空。
     */
    @Transactional
    public CreatedProfile create(
            CurrentUserPrincipal currentUser,
            StudentProfileController.CreateStudentProfileRequest request
    ) {
        requireAdminRole(currentUser);
        String studentNo = normalizeStudentNo(request.studentNo());
        normalizeStudentName(request.studentName());
        String gender = normalizeGender(request.gender());
        String ethnicity = normalizeEthnicity(request.ethnicity());
        String politicalStatus = normalizePoliticalStatus(request.politicalStatus());
        String nativePlace = normalizeNativePlace(request.nativePlace());
        PasswordPolicy.validate(request.initialPassword());
        requireEnabledCollege(request.collegeId());
        requireEnabledMajor(request.majorId(), request.collegeId());
        currentUserService.requireCollegeWriteAccess(request.collegeId());

        // 学号已存在时：档案仍是有效状态则拒绝；档案已逻辑删除则复活原记录，避免撞唯一约束
        ExistingStudent existing = findExistingStudent(studentNo);
        if (existing != null && existing.deletedAt() == null) {
            throw conflict("学号已存在，不能重复建档");
        }
        if (existing == null && loginNoExists(studentNo)) {
            throw conflict("学号已存在，不能重复建档");
        }

        if (existing != null) {
            revive(
                    existing,
                    request,
                    gender,
                    ethnicity,
                    nativePlace,
                    politicalStatus
            );
            return new CreatedProfile(existing.profileId(), studentNo, existing.userId());
        }

        try {
            AccountService.CreatedAccount account =
                    accountService.createStudentAccount(studentNo, request.initialPassword());
            jdbcTemplate.update(
                    """
                    INSERT INTO STUDENT_PROFILE (
                        student_no, student_name, gender, ethnicity, native_place,
                        political_status, college_id, major_id, admission_year,
                        graduation_date, user_id, import_batch_id
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL)
                    """,
                    studentNo,
                    request.studentName().strip(),
                    gender,
                    ethnicity,
                    nativePlace,
                    politicalStatus,
                    request.collegeId(),
                    request.majorId(),
                    request.admissionYear(),
                    request.graduationDate(),
                    account.id()
            );
            Long profileId = jdbcTemplate.queryForObject(
                    "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                    Long.class,
                    studentNo
            );
            return new CreatedProfile(profileId, studentNo, account.id());
        } catch (DuplicateKeyException exception) {
            throw conflict("学号已存在，不能重复建档");
        }
    }

    /**
     * 复活已逻辑删除的档案：清 deleted_at、恢复账号、重置密码并覆盖本次提交的字段。
     */
    private void revive(
            ExistingStudent existing,
            StudentProfileController.CreateStudentProfileRequest request,
            String gender,
            String ethnicity,
            String nativePlace,
            String politicalStatus
    ) {
        jdbcTemplate.update(
                "UPDATE SYS_USER SET password_hash = ?, enabled = TRUE WHERE id = ?",
                passwordEncoder.encode(request.initialPassword()),
                existing.userId()
        );
        jdbcTemplate.update(
                """
                UPDATE STUDENT_PROFILE
                SET student_name = ?, gender = ?, ethnicity = ?, native_place = ?,
                    political_status = ?, college_id = ?, major_id = ?, admission_year = ?,
                    graduation_date = ?, import_batch_id = NULL, deleted_at = NULL
                WHERE id = ?
                """,
                request.studentName().strip(),
                gender,
                ethnicity,
                nativePlace,
                politicalStatus,
                request.collegeId(),
                request.majorId(),
                request.admissionYear(),
                request.graduationDate(),
                existing.profileId()
        );
    }

    private ExistingStudent findExistingStudent(String studentNo) {
        List<ExistingStudent> rows = jdbcTemplate.query(
                """
                SELECT p.id, p.user_id, p.deleted_at
                FROM STUDENT_PROFILE p
                WHERE p.student_no = ?
                """,
                (resultSet, rowNumber) -> new ExistingStudent(
                        resultSet.getLong("id"),
                        resultSet.getLong("user_id"),
                        resultSet.getObject("deleted_at", LocalDateTime.class)
                ),
                studentNo
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * 部分更新。学号不可修改；改学院时同时校验新学院范围，并保证专业属于最终学院。
     */
    @Transactional
    public StudentProfileData update(
            CurrentUserPrincipal currentUser,
            Long id,
            StudentProfileController.PatchStudentProfileRequest request
    ) {
        requireAdminRole(currentUser);
        if (request.isEmpty()) {
            throw validationError("至少提供一个需要修改的字段");
        }

        ProfileRow current = requireProfileForWrite(id);
        if (current.deletedAt() != null) {
            throw notFound("学生档案不存在");
        }

        Long targetCollegeId = request.collegeId() == null
                ? current.collegeId()
                : request.collegeId();
        Long targetMajorId = request.majorId() == null
                ? current.majorId()
                : request.majorId();

        currentUserService.requireCollegeWriteAccess(current.collegeId());
        if (!targetCollegeId.equals(current.collegeId())) {
            currentUserService.requireCollegeWriteAccess(targetCollegeId);
        }

        if (request.collegeId() != null || request.majorId() != null) {
            requireEnabledCollege(targetCollegeId);
            requireEnabledMajor(targetMajorId, targetCollegeId);
        }

        List<String> assignments = new ArrayList<>();
        List<Object> parameters = new ArrayList<>();

        if (request.studentName() != null) {
            assignments.add("student_name = ?");
            parameters.add(normalizeStudentName(request.studentName()));
        }
        if (request.gender() != null) {
            assignments.add("gender = ?");
            parameters.add(normalizeGender(request.gender()));
        }
        if (request.ethnicity() != null) {
            assignments.add("ethnicity = ?");
            parameters.add(normalizeEthnicity(request.ethnicity()));
        }
        if (request.nativePlace() != null) {
            assignments.add("native_place = ?");
            parameters.add(normalizeNativePlace(request.nativePlace()));
        }
        if (request.politicalStatus() != null) {
            assignments.add("political_status = ?");
            parameters.add(normalizePoliticalStatus(request.politicalStatus()));
        }
        if (request.collegeId() != null) {
            assignments.add("college_id = ?");
            parameters.add(request.collegeId());
        }
        if (request.majorId() != null) {
            assignments.add("major_id = ?");
            parameters.add(request.majorId());
        }
        if (request.admissionYear() != null) {
            assignments.add("admission_year = ?");
            parameters.add(request.admissionYear());
        }
        if (request.graduationDate() != null) {
            assignments.add("graduation_date = ?");
            parameters.add(request.graduationDate());
        }

        parameters.add(id);
        jdbcTemplate.update(
                "UPDATE STUDENT_PROFILE SET " + String.join(", ", assignments) + " WHERE id = ?",
                parameters.toArray()
        );

        return findById(id);
    }

    /**
     * 逻辑删除：写 deleted_at 并停用对应学生账号，两步在同一个事务内。
     */
    @Transactional
    public void delete(CurrentUserPrincipal currentUser, Long id) {
        requireAdminRole(currentUser);
        // 与 C 模块的提交、审核、直接维护使用同一条档案行锁，保证删除与去向操作的先后顺序一致。
        ProfileRow current = lockProfileForWrite(id);
        if (current.deletedAt() != null) {
            throw conflict("该学生档案已删除");
        }
        currentUserService.requireCollegeWriteAccess(current.collegeId());

        jdbcTemplate.update(
                "UPDATE STUDENT_PROFILE SET deleted_at = NOW() WHERE id = ? AND deleted_at IS NULL",
                id
        );
        jdbcTemplate.update(
                "UPDATE SYS_USER SET enabled = FALSE WHERE id = ?",
                current.userId()
        );
    }

    private StudentProfileData findById(Long id) {
        List<StudentProfileData> profiles = jdbcTemplate.query(
                LIST_SELECT + " WHERE p.id = ?",
                LIST_ROW_MAPPER,
                id
        );
        if (profiles.isEmpty()) {
            throw notFound("学生档案不存在");
        }
        return profiles.get(0);
    }

    private ProfileRow requireProfileForWrite(Long id) {
        return profileRowForWrite(id, false);
    }

    /**
     * 删除档案时锁定学生档案行，与 C 模块的提交/审核/直接维护共用同一把锁。
     */
    private ProfileRow lockProfileForWrite(Long id) {
        return profileRowForWrite(id, true);
    }

    private ProfileRow profileRowForWrite(Long id, boolean lock) {
        List<ProfileRow> profiles = jdbcTemplate.query(
                """
                SELECT id, student_no, college_id, major_id, user_id, deleted_at
                FROM STUDENT_PROFILE
                WHERE id = ?
                """ + (lock ? " FOR UPDATE" : ""),
                (resultSet, rowNumber) -> new ProfileRow(
                        resultSet.getLong("id"),
                        resultSet.getString("student_no"),
                        resultSet.getLong("college_id"),
                        resultSet.getLong("major_id"),
                        resultSet.getLong("user_id"),
                        resultSet.getObject("deleted_at", LocalDateTime.class)
                ),
                id
        );
        if (profiles.isEmpty()) {
            throw notFound("学生档案不存在");
        }
        return profiles.get(0);
    }

    private void requireEnabledCollege(Long collegeId) {
        if (collegeId == null) {
            throw validationError("请选择学院");
        }
        Boolean available = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM COLLEGE WHERE id = ? AND enabled = TRUE)",
                Boolean.class,
                collegeId
        );
        if (!Boolean.TRUE.equals(available)) {
            throw validationError("请选择有效且启用的学院");
        }
    }

    private void requireEnabledMajor(Long majorId, Long collegeId) {
        if (majorId == null) {
            throw validationError("请选择专业");
        }
        Boolean available = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM MAJOR WHERE id = ? AND enabled = TRUE AND college_id = ?)",
                Boolean.class,
                majorId,
                collegeId
        );
        if (!Boolean.TRUE.equals(available)) {
            throw validationError("请选择该学院下有效且启用的专业");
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

    private String normalizeStudentNo(String studentNo) {
        if (studentNo == null || studentNo.isBlank()) {
            throw validationError("学号不能为空");
        }
        String normalized = studentNo.strip();
        if (!StudentFieldRules.isValidStudentNo(normalized)) {
            throw validationError("学号必须是 13 位数字");
        }
        return normalized;
    }

    private String normalizeStudentName(String studentName) {
        String normalized = studentName == null ? null : studentName.strip();
        if (!StudentFieldRules.isValidStudentName(normalized)) {
            throw validationError("姓名只能是 2 至 20 个汉字，可用「·」分隔少数民族姓名");
        }
        return normalized;
    }

    private String normalizeGender(String gender) {
        String normalized = gender == null ? null : gender.strip();
        if (!StudentFieldRules.isValidGender(normalized)) {
            throw validationError("性别只能是 男 或 女");
        }
        return normalized;
    }

    private String normalizePoliticalStatus(String politicalStatus) {
        String normalized = politicalStatus == null ? null : politicalStatus.strip();
        if (!StudentFieldRules.isValidPoliticalStatus(normalized)) {
            throw validationError(
                    "政治面貌必须是：" + String.join("、", StudentFieldRules.POLITICAL_STATUSES)
            );
        }
        return normalized;
    }

    private String normalizeEthnicity(String ethnicity) {
        String normalized = ethnicity == null ? null : ethnicity.strip();
        if (!StudentFieldRules.isValidEthnicity(normalized)) {
            throw validationError("民族必须是国家标准的 56 个民族之一");
        }
        return normalized;
    }

    private String normalizeNativePlace(String nativePlace) {
        String normalized = nativePlace == null ? null : nativePlace.strip();
        if (!StudentFieldRules.isValidNativePlace(normalized)) {
            throw validationError("籍贯必须以省份开头，长度不超过 100，例如：江西省鹰潭市");
        }
        return normalized;
    }

    private void requireAdminRole(CurrentUserPrincipal currentUser) {
        if (!"ADMIN".equals(currentUser.role()) &&
                !"SUPER_ADMIN".equals(currentUser.role())) {
            throw forbidden("当前角色无权访问学生档案管理接口");
        }
    }

    private BusinessException validationError(String message) {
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

    private record ProfileRow(
            Long id,
            String studentNo,
            Long collegeId,
            Long majorId,
            Long userId,
            LocalDateTime deletedAt
    ) {
    }

    private record ExistingStudent(Long profileId, Long userId, LocalDateTime deletedAt) {
    }

    public record StudentProfileData(
            Long id,
            String studentNo,
            String studentName,
            String gender,
            String ethnicity,
            String nativePlace,
            String politicalStatus,
            Long collegeId,
            String collegeName,
            Long majorId,
            String majorName,
            int admissionYear,
            LocalDate graduationDate,
            Long importBatchId,
            LocalDateTime deletedAt,
            boolean accountEnabled
    ) {
    }

    public record OwnProfileData(
            Long id,
            String studentNo,
            String studentName,
            String gender,
            String ethnicity,
            String nativePlace,
            String politicalStatus,
            String collegeName,
            String majorName,
            int admissionYear,
            LocalDate graduationDate
    ) {
    }

    public record CreatedProfile(Long id, String studentNo, Long userId) {
    }
}