package cn.graduate.management.student;

import cn.graduate.management.auth.AccountService;
import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.common.BusinessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class StudentImportService {

    private static final int FILE_NAME_MAX_LENGTH = 255;

    private static final String INSERT_PROFILE = """
            INSERT INTO STUDENT_PROFILE (
                student_no, student_name, gender, ethnicity, native_place,
                political_status, college_id, major_id, admission_year,
                graduation_date, user_id, import_batch_id
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final JdbcTemplate jdbcTemplate;
    private final RosterParser rosterParser;
    private final AccountService accountService;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;

    public StudentImportService(
            JdbcTemplate jdbcTemplate,
            RosterParser rosterParser,
            AccountService accountService,
            PasswordEncoder passwordEncoder,
            PlatformTransactionManager transactionManager
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.rosterParser = rosterParser;
        this.accountService = accountService;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * 预览：完整校验并返回错误清单，绝不写库。
     */
    public ImportPreviewResult preview(
            CurrentUserPrincipal currentUser,
            MultipartFile file,
            int admissionYear
    ) {
        requireSuperAdmin(currentUser);
        List<RosterParser.ParsedRow> rows = parseFile(file);
        ensureYearNotImported(admissionYear);
        return validate(rows, admissionYear);
    }

    /**
     * 确认导入：重新完整校验后，在同一个事务内写入成功批次、学生账号和档案。
     */
    public ImportOutcome confirm(
            CurrentUserPrincipal currentUser,
            MultipartFile file,
            int admissionYear
    ) {
        requireSuperAdmin(currentUser);
        List<RosterParser.ParsedRow> rows = parseFile(file);
        ensureYearNotImported(admissionYear);

        ImportPreviewResult previewResult = validate(rows, admissionYear);
        if (!previewResult.errors().isEmpty()) {
            return new ImportOutcome(previewResult, null);
        }

        String fileName = file.getOriginalFilename();
        ImportResult imported = transactionTemplate.execute(status ->
                executeImport(rows, admissionYear, fileName, currentUser)
        );
        return new ImportOutcome(null, imported);
    }

    private ImportResult executeImport(
            List<RosterParser.ParsedRow> rows,
            int admissionYear,
            String fileName,
            CurrentUserPrincipal currentUser
    ) {
        try {
            jdbcTemplate.update(
                    """
                    INSERT INTO IMPORT_BATCH (admission_year, status, file_name, total_rows, created_by)
                    VALUES (?, 'SUCCEEDED', ?, ?, ?)
                    """,
                    admissionYear,
                    truncateFileName(fileName),
                    rows.size(),
                    currentUser.id()
            );
        } catch (DuplicateKeyException exception) {
            throw conflict("该入学届已成功导入，不能再次整批导入");
        }

        Long batchId = jdbcTemplate.queryForObject(
                "SELECT id FROM IMPORT_BATCH WHERE admission_year = ?",
                Long.class,
                admissionYear
        );

        Map<String, CollegeRow> colleges = loadColleges();
        Map<String, MajorRow> majors = loadMajors();
        Map<String, Boolean> accountStates = loadAccountStates();

        try {
            for (RosterParser.ParsedRow row : rows) {
                CollegeRow college = colleges.get(row.collegeCode().strip());
                MajorRow major = findMajor(majors, college.id(), row.majorCode().strip());
                if (Boolean.TRUE.equals(accountStates.get(row.studentNo()))) {
                    reviveFromImport(row, college, major, batchId);
                    continue;
                }
                AccountService.CreatedAccount account =
                        accountService.createStudentAccount(row.studentNo(), row.initialPassword());
                jdbcTemplate.update(
                        INSERT_PROFILE,
                        row.studentNo(),
                        row.studentName().strip(),
                        row.gender().strip(),
                        row.ethnicity().strip(),
                        row.nativePlace().strip(),
                        row.politicalStatus().strip(),
                        college.id(),
                        major.id(),
                        row.admissionYear(),
                        row.graduationDate(),
                        account.id(),
                        batchId
                );
            }
        } catch (DuplicateKeyException exception) {
            throw conflict("导入过程中学号发生冲突，本批数据已全部回滚");
        }

        return new ImportResult(batchId, admissionYear, rows.size());
    }

    /**
     * 名册中命中已逻辑删除的学号时，复活原档案：恢复账号、重置密码并覆盖字段。
     */
    private void reviveFromImport(
            RosterParser.ParsedRow row,
            CollegeRow college,
            MajorRow major,
            Long batchId
    ) {
        jdbcTemplate.update(
                "UPDATE SYS_USER SET password_hash = ?, enabled = TRUE WHERE login_no = ?",
                passwordEncoder.encode(row.initialPassword()),
                row.studentNo()
        );
        jdbcTemplate.update(
                """
                UPDATE STUDENT_PROFILE
                SET student_name = ?, gender = ?, ethnicity = ?, native_place = ?,
                    political_status = ?, college_id = ?, major_id = ?, admission_year = ?,
                    graduation_date = ?, import_batch_id = ?, deleted_at = NULL
                WHERE student_no = ?
                """,
                row.studentName().strip(),
                row.gender().strip(),
                row.ethnicity().strip(),
                row.nativePlace().strip(),
                row.politicalStatus().strip(),
                college.id(),
                major.id(),
                row.admissionYear(),
                row.graduationDate(),
                batchId,
                row.studentNo()
        );
    }

    private ImportPreviewResult validate(List<RosterParser.ParsedRow> rows, int admissionYear) {
        Map<String, CollegeRow> colleges = loadColleges();
        Map<String, MajorRow> majors = loadMajors();
        Map<String, Boolean> accountStates = loadAccountStates();
        Set<String> seenStudentNos = new HashSet<>();

        List<ImportError> errors = new ArrayList<>();
        int validRows = 0;
        for (RosterParser.ParsedRow row : rows) {
            int errorCountBefore = errors.size();
            validateRow(row, admissionYear, colleges, majors, accountStates, seenStudentNos, errors);
            if (errors.size() == errorCountBefore) {
                validRows++;
            }
        }
        return new ImportPreviewResult(rows.size(), validRows, errors);
    }

    private void validateRow(
            RosterParser.ParsedRow row,
            int admissionYear,
            Map<String, CollegeRow> colleges,
            Map<String, MajorRow> majors,
            Map<String, Boolean> accountStates,
            Set<String> seenStudentNos,
            List<ImportError> errors
    ) {
        String studentNo = row.studentNo();
        if (isBlank(studentNo)) {
            errors.add(new ImportError(row.rowNumber(), "学号", "学号不能为空"));
        } else if (!StudentFieldRules.isValidStudentNo(studentNo.strip())) {
            errors.add(new ImportError(row.rowNumber(), "学号", "学号必须是 13 位数字"));
        } else {
            String normalized = studentNo.strip();
            if (!seenStudentNos.add(normalized)) {
                errors.add(new ImportError(row.rowNumber(), "学号", "文件内学号重复"));
            }
            Boolean reusable = accountStates.get(normalized);
            if (reusable != null && !reusable) {
                errors.add(new ImportError(row.rowNumber(), "学号", "学号已存在"));
            }
        }

        if (isBlank(row.initialPassword())) {
            errors.add(new ImportError(row.rowNumber(), "密码", "密码不能为空"));
        } else if (!PasswordPolicy.isValid(row.initialPassword())) {
            errors.add(new ImportError(
                    row.rowNumber(),
                    "密码",
                    "密码需为 8 至 20 个字符，且包含大写、小写、数字、符号中的至少三类"
            ));
        }

        if (isBlank(row.studentName())) {
            errors.add(new ImportError(row.rowNumber(), "姓名", "姓名不能为空"));
        } else if (!StudentFieldRules.isValidStudentName(row.studentName().strip())) {
            errors.add(new ImportError(row.rowNumber(), "姓名", "姓名只能是 2 至 20 个汉字，可用「·」分隔"));
        }

        if (isBlank(row.nativePlace())) {
            errors.add(new ImportError(row.rowNumber(), "籍贯", "籍贯不能为空"));
        } else if (!StudentFieldRules.isValidNativePlace(row.nativePlace().strip())) {
            errors.add(new ImportError(
                    row.rowNumber(),
                    "籍贯",
                    "籍贯必须以省份开头，例如：江西省鹰潭市"
            ));
        }

        if (isBlank(row.gender())) {
            errors.add(new ImportError(row.rowNumber(), "性别", "性别不能为空"));
        } else if (!StudentFieldRules.isValidGender(row.gender().strip())) {
            errors.add(new ImportError(row.rowNumber(), "性别", "性别只能是 男 或 女"));
        }

        if (isBlank(row.ethnicity())) {
            errors.add(new ImportError(row.rowNumber(), "民族", "民族不能为空"));
        } else if (!StudentFieldRules.isValidEthnicity(row.ethnicity().strip())) {
            errors.add(new ImportError(row.rowNumber(), "民族", "民族必须是国家标准的 56 个民族之一"));
        }

        if (isBlank(row.politicalStatus())) {
            errors.add(new ImportError(row.rowNumber(), "政治面貌", "政治面貌不能为空"));
        } else if (!StudentFieldRules.isValidPoliticalStatus(row.politicalStatus().strip())) {
            errors.add(new ImportError(
                    row.rowNumber(),
                    "政治面貌",
                    "政治面貌取值不在允许范围内"
            ));
        }

        if (row.admissionYear() == null) {
            errors.add(new ImportError(row.rowNumber(), "入学届", "入学届必须是整数"));
        } else if (row.admissionYear() != admissionYear) {
            errors.add(new ImportError(
                    row.rowNumber(),
                    "入学届",
                    "入学届与本次导入的届别不一致，应为 " + admissionYear
            ));
        }

        if (row.graduationDate() == null) {
            errors.add(new ImportError(row.rowNumber(), "毕业日期", "毕业日期格式应为 yyyy-MM-dd"));
        }

        CollegeRow college = null;
        if (isBlank(row.collegeCode())) {
            errors.add(new ImportError(row.rowNumber(), "学院编号", "学院编号不能为空"));
        } else {
            college = colleges.get(row.collegeCode().strip());
            if (college == null) {
                errors.add(new ImportError(row.rowNumber(), "学院编号", "学院编号不存在"));
            } else if (!college.enabled()) {
                errors.add(new ImportError(row.rowNumber(), "学院编号", "学院已停用"));
            } else if (!isBlank(row.collegeName()) && !college.name().equals(row.collegeName().strip())) {
                errors.add(new ImportError(row.rowNumber(), "学院", "学院名称与学院编号不一致"));
            }
        }

        if (isBlank(row.majorCode())) {
            errors.add(new ImportError(row.rowNumber(), "专业编号", "专业编号不能为空"));
        } else if (college != null) {
            MajorRow major = findMajor(majors, college.id(), row.majorCode().strip());
            if (major == null) {
                errors.add(new ImportError(row.rowNumber(), "专业编号", "专业编号不存在"));
            } else if (!major.enabled()) {
                errors.add(new ImportError(row.rowNumber(), "专业编号", "专业已停用"));
            } else {
                if (college != null && !major.collegeId().equals(college.id())) {
                    errors.add(new ImportError(row.rowNumber(), "专业编号", "专业不属于该学院"));
                }
                if (!isBlank(row.majorName()) && !major.name().equals(row.majorName().strip())) {
                    errors.add(new ImportError(row.rowNumber(), "专业", "专业名称与专业编号不一致"));
                }
            }
        }
    }

    private List<RosterParser.ParsedRow> parseFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw invalid("请先选择名册文件");
        }
        String fileName = file.getOriginalFilename();
        if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw invalid("只支持 .xlsx 格式的名册文件");
        }
        try (InputStream inputStream = file.getInputStream()) {
            return rosterParser.parse(inputStream);
        } catch (IOException exception) {
            throw invalid("读取上传文件失败，请重试");
        }
    }

    private void ensureYearNotImported(int admissionYear) {
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM IMPORT_BATCH WHERE admission_year = ?)",
                Boolean.class,
                admissionYear
        );
        if (Boolean.TRUE.equals(exists)) {
            throw conflict("该入学届已成功导入，不能再次整批导入");
        }
    }

    private Map<String, CollegeRow> loadColleges() {
        Map<String, CollegeRow> colleges = new HashMap<>();
        jdbcTemplate.query(
                "SELECT id, college_code, college_name, enabled FROM COLLEGE",
                resultSet -> {
                    colleges.put(
                            resultSet.getString("college_code"),
                            new CollegeRow(
                                    resultSet.getLong("id"),
                                    resultSet.getString("college_name"),
                                    resultSet.getBoolean("enabled")
                            )
                    );
                }
        );
        return colleges;
    }

    private Map<String, MajorRow> loadMajors() {
        Map<String, MajorRow> majors = new HashMap<>();
        jdbcTemplate.query(
                "SELECT id, major_code, major_name, college_id, enabled FROM MAJOR",
                resultSet -> {
                    Long collegeId = resultSet.getLong("college_id");
                    String majorCode = resultSet.getString("major_code");
                    // 专业编号只在学院内唯一，必须用「学院 + 编号」作为键
                    majors.put(
                            collegeId + "|" + majorCode,
                            new MajorRow(
                                    resultSet.getLong("id"),
                                    resultSet.getString("major_name"),
                                    collegeId,
                                    resultSet.getBoolean("enabled")
                            )
                    );
                }
        );
        return majors;
    }

    private MajorRow findMajor(Map<String, MajorRow> majors, Long collegeId, String majorCode) {
        return majors.get(collegeId + "|" + majorCode);
    }

    /**
     * 已存在的登录编号 -> 是否可复用（档案已逻辑删除时返回 true，可复活）。
     */
    private Map<String, Boolean> loadAccountStates() {
        Map<String, Boolean> states = new HashMap<>();
        jdbcTemplate.query(
                """
                SELECT u.login_no, p.deleted_at
                FROM SYS_USER u
                LEFT JOIN STUDENT_PROFILE p ON p.user_id = u.id
                """,
                resultSet -> {
                    states.put(
                            resultSet.getString("login_no"),
                            resultSet.getObject("deleted_at") != null
                    );
                }
        );
        return states;
    }

    private void requireSuperAdmin(CurrentUserPrincipal currentUser) {
        if (!"SUPER_ADMIN".equals(currentUser.role())) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "只有超级管理员可以导入名册"
            );
        }
    }

    private String truncateFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "roster.xlsx";
        }
        return fileName.length() <= FILE_NAME_MAX_LENGTH
                ? fileName
                : fileName.substring(0, FILE_NAME_MAX_LENGTH);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }

    private BusinessException conflict(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "STATE_CONFLICT", message);
    }

    private record CollegeRow(Long id, String name, boolean enabled) {
    }

    private record MajorRow(Long id, String name, Long collegeId, boolean enabled) {
    }

    public record ImportError(int row, String field, String message) {
    }

    public record ImportPreviewResult(int totalRows, int validRows, List<ImportError> errors) {
    }

    public record ImportResult(Long batchId, int admissionYear, int importedCount) {
    }

    public record ImportOutcome(ImportPreviewResult rejection, ImportResult result) {
    }
}