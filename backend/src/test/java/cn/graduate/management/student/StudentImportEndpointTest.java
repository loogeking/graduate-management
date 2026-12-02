package cn.graduate.management.student;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import cn.graduate.management.auth.CurrentUserPrincipal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class StudentImportEndpointTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String[] HEADERS = {
            "学号", "密码", "姓名", "性别", "民族", "籍贯", "政治面貌",
            "学院", "学院编号", "专业", "专业编号", "入学届", "毕业日期"
    };
    private static final String SUPER_LOGIN = "handoff-imp-super";
    private static final String ADMIN_LOGIN = "handoff-imp-admin";
    private static final String PASSWORD = "Password123!";
    private static final String ROW_PASSWORD = "Campus@2031001";
    private static final int YEAR = 2031;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private StudentImportService studentImportService;

    private Long superUserId;

    @BeforeEach
    void prepareAccounts() {
        removeFixtures();
        Long collegeId = jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = 'ISE'",
                Long.class
        );
        insertUser(SUPER_LOGIN, "SUPER_ADMIN", null);
        insertUser(ADMIN_LOGIN, "ADMIN", collegeId);
        superUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                SUPER_LOGIN
        );
    }

    @AfterEach
    void removeTestData() {
        removeFixtures();
    }

    @Test
    void previewReportsRowErrorsAndWritesNothing() throws Exception {
        byte[] workbook = roster(
                validRow("9910000000001", "2031"),
                new Object[]{"9910000000002", ROW_PASSWORD, "李四", "男", "汉族", "江苏省南京市", "群众",
                        "信息与软件工程", "ISE", "计算机科学与技术", "CS", 2031, "不是日期"}
        );

        mockMvc.perform(multipart("/api/import-batches/preview")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(login(SUPER_LOGIN))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.data.totalRows").value(2))
                .andExpect(jsonPath("$.data.validRows").value(1))
                .andExpect(jsonPath("$.data.errors[0].row").value(3))
                .andExpect(jsonPath("$.data.errors[0].field").value("毕业日期"));

        assertEquals(0, countUsers("991%"));
        assertEquals(0, countProfiles("991%"));
        assertEquals(0, countBatches());
    }

    @Test
    void admissionYearMismatchIsReportedOnTheRow() throws Exception {
        byte[] workbook = roster(validRow("9910000000001", "2031"));

        mockMvc.perform(multipart("/api/import-batches/preview")
                        .file(file(workbook))
                        .param("admissionYear", "2032")
                        .session(login(SUPER_LOGIN))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.errors[0].field").value("入学届"));
    }

    @Test
    void majorMustBelongToTheCollegeInTheRoster() throws Exception {
        byte[] workbook = roster(new Object[]{
                "9910000000001", ROW_PASSWORD, "张三", "男", "汉族", "浙江省杭州市", "共青团员",
                "信息与软件工程", "ISE", "交通运输", "TR", 2031, LocalDate.of(2026, 6, 30)
        });

        mockMvc.perform(multipart("/api/import-batches/preview")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(login(SUPER_LOGIN))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.errors[0].field").value("专业编号"));
    }

    @Test
    void duplicateStudentNoInsideTheFileIsRejected() throws Exception {
        byte[] workbook = roster(
                validRow("9910000000001", "2031"),
                validRow("9910000000001", "2031")
        );

        mockMvc.perform(multipart("/api/import-batches/preview")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(login(SUPER_LOGIN))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.errors[0].field").value("学号"));
    }

    @Test
    void confirmWritesAccountsProfilesAndOneBatch() throws Exception {
        byte[] workbook = roster(
                validRow("9910000000001", "2031"),
                validRow("9910000000002", "2031")
        );

        mockMvc.perform(multipart("/api/import-batches/confirm")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(login(SUPER_LOGIN))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.importedCount").value(2))
                .andExpect(jsonPath("$.data.admissionYear").value(YEAR));

        assertEquals(2, countUsers("991%"));
        assertEquals(2, countProfiles("991%"));
        assertEquals(1, countBatches());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM STUDENT_PROFILE WHERE student_no LIKE '991%' AND import_batch_id IS NULL",
                Integer.class
        ), "整批导入的档案必须带批次标识");

        MockHttpSession studentSession = login("9910000000001", ROW_PASSWORD);
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/me/profile").session(studentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentNo").value("9910000000001"));
    }

    @Test
    void confirmRejectsTheWholeBatchWhenOneRowIsInvalid() throws Exception {
        byte[] workbook = roster(
                validRow("9910000000001", "2031"),
                new Object[]{"9910000000002", "weakpass", "李四", "男", "汉族", "江苏省南京市", "群众",
                        "信息与软件工程", "ISE", "计算机科学与技术", "CS", 2031, LocalDate.of(2026, 6, 30)}
        );

        mockMvc.perform(multipart("/api/import-batches/confirm")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(login(SUPER_LOGIN))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.errors[0].field").value("密码"));

        assertEquals(0, countUsers("991%"));
        assertEquals(0, countProfiles("991%"));
        assertEquals(0, countBatches());
    }

    @Test
    void secondImportForTheSameYearIsRejected() throws Exception {
        byte[] workbook = roster(validRow("9910000000001", "2031"));
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(multipart("/api/import-batches/confirm")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(session)
                        .with(csrf()))
                .andExpect(status().isCreated());

        mockMvc.perform(multipart("/api/import-batches/confirm")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(session)
                        .with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        assertEquals(1, countUsers("991%"));
        assertEquals(1, countBatches());

        Long batchId = jdbcTemplate.queryForObject(
                "SELECT id FROM IMPORT_BATCH WHERE admission_year = ?",
                Long.class,
                YEAR
        );
        assertNotNull(batchId);
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT total_rows FROM IMPORT_BATCH WHERE id = ?",
                Integer.class,
                batchId
        ) == 1);
    }

    @Test
    void collegeAdminCannotImport() throws Exception {
        byte[] workbook = roster(validRow("9910000000001", "2031"));

        mockMvc.perform(multipart("/api/import-batches/preview")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(login(ADMIN_LOGIN))
                        .with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void midBatchDatabaseFailureRollsBackAccountsProfilesAndBatch() throws Exception {
        byte[] workbook = roster(
                validRow("9910000000001", "2031"),
                validRow("9910000000002", "2031"),
                validRow("9910000000003", "2031")
        );

        jdbcTemplate.execute("""
                CREATE TRIGGER trg_handoff_import_fail BEFORE INSERT ON STUDENT_PROFILE
                FOR EACH ROW
                BEGIN
                    IF NEW.student_no = '9910000000003' THEN
                        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'simulated write failure';
                    END IF;
                END
                """);
        try {
            mockMvc.perform(multipart("/api/import-batches/confirm")
                            .file(file(workbook))
                            .param("admissionYear", String.valueOf(YEAR))
                            .session(login(SUPER_LOGIN))
                            .with(csrf()))
                    .andExpect(status().is5xxServerError());

            assertEquals(0, countUsers("991%"), "已写入的前两行账号必须一起回滚");
            assertEquals(0, countProfiles("991%"), "档案不能有部分写入");
            assertEquals(0, countBatches(), "成功批次不能残留");
        } finally {
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS trg_handoff_import_fail");
        }
    }

    @Test
    void confirmRechecksStudentNoTakenAfterPreview() throws Exception {
        byte[] workbook = roster(validRow("9910000000005", "2031"));
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(multipart("/api/import-batches/preview")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(session)
                        .with(csrf()))
                .andExpect(status().isOk());

        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, 'x', 'STUDENT', NULL, TRUE)
                """,
                "9910000000005"
        );

        mockMvc.perform(multipart("/api/import-batches/confirm")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(session)
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.errors[0].field").value("学号"));

        assertEquals(0, countProfiles("991%"));
        assertEquals(0, countBatches());
    }

    @Test
    void concurrentConfirmForTheSameYearOnlySucceedsOnce() throws Exception {
        byte[] workbook = roster(validRow("9910000000011", "2031"));
        CurrentUserPrincipal principal =
                new CurrentUserPrincipal(superUserId, SUPER_LOGIN, "SUPER_ADMIN", null);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();

        try {
            Future<?> first = executor.submit(() -> runConfirm(principal, workbook, start, successes));
            Future<?> second = executor.submit(() -> runConfirm(principal, workbook, start, successes));
            start.countDown();
            first.get(60, TimeUnit.SECONDS);
            second.get(60, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, successes.get(), "两个同届确认请求最多只能有一个成功");
        assertEquals(1, countBatches());
        assertEquals(1, countUsers("991%"));
        assertEquals(1, countProfiles("991%"));
    }

    private void runConfirm(
            CurrentUserPrincipal principal,
            byte[] workbook,
            CountDownLatch start,
            AtomicInteger successes
    ) {
        try {
            start.await(10, TimeUnit.SECONDS);
            StudentImportService.ImportOutcome outcome =
                    studentImportService.confirm(principal, file(workbook), YEAR);
            if (outcome.result() != null) {
                successes.incrementAndGet();
            }
        } catch (Exception ignored) {
            // 唯一键冲突或锁等待失败都记为“本次没有成功”，由断言统一核对
        }
    }

    @Test
    void deletedStudentNoIsRevivedInsteadOfRejected() throws Exception {
        Long collegeId = jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = 'ISE'", Long.class);
        Long majorId = jdbcTemplate.queryForObject(
                "SELECT id FROM MAJOR WHERE major_code = 'CS' AND college_id = ?",
                Long.class,
                collegeId);

        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, 'x', 'STUDENT', NULL, FALSE)
                """,
                "9910000000009"
        );
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = '9910000000009'", Long.class);
        jdbcTemplate.update(
                """
                INSERT INTO STUDENT_PROFILE (
                    student_no, student_name, gender, ethnicity, native_place,
                    political_status, college_id, major_id, admission_year,
                    graduation_date, user_id, deleted_at
                ) VALUES (?, '旧生', '男', '汉族', '江西省鹰潭市', '群众', ?, ?, 2031, '2026-06-30', ?, NOW())
                """,
                "9910000000009",
                collegeId,
                majorId,
                userId
        );

        byte[] workbook = roster(validRow("9910000000009", "2031"));

        mockMvc.perform(multipart("/api/import-batches/preview")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(login(SUPER_LOGIN))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.validRows").value(1));

        mockMvc.perform(multipart("/api/import-batches/confirm")
                        .file(file(workbook))
                        .param("admissionYear", String.valueOf(YEAR))
                        .session(login(SUPER_LOGIN))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.importedCount").value(1));

        assertEquals(1, countProfiles("9910000000009"), "复活应复用原档案");
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT deleted_at IS NULL FROM STUDENT_PROFILE WHERE student_no = '9910000000009'",
                Boolean.class
        ));
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT enabled FROM SYS_USER WHERE login_no = '9910000000009'",
                Boolean.class
        ));
        assertEquals(userId, jdbcTemplate.queryForObject(
                "SELECT user_id FROM STUDENT_PROFILE WHERE student_no = '9910000000009'",
                Long.class
        ));

        login("9910000000009", ROW_PASSWORD);
    }

    private Object[] validRow(String studentNo, String admissionYear) {
        return new Object[]{
                studentNo, ROW_PASSWORD, "张三", "男", "汉族", "浙江省杭州市", "共青团员",
                "信息与软件工程", "ISE", "计算机科学与技术", "CS",
                Integer.valueOf(admissionYear), LocalDate.of(2026, 6, 30)
        };
    }

    private byte[] roster(Object[]... rows) throws Exception {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("学生名册");
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd"));

            Row header = sheet.createRow(0);
            for (int column = 0; column < HEADERS.length; column++) {
                header.createCell(column).setCellValue(HEADERS[column]);
            }

            for (int index = 0; index < rows.length; index++) {
                Row data = sheet.createRow(index + 1);
                Object[] values = rows[index];
                for (int column = 0; column < values.length; column++) {
                    Object value = values[column];
                    if (value instanceof LocalDate date) {
                        data.createCell(column).setCellValue(date);
                        data.getCell(column).setCellStyle(dateStyle);
                    } else if (value instanceof Integer number) {
                        data.createCell(column).setCellValue(number);
                    } else {
                        data.createCell(column).setCellValue(value == null ? "" : String.valueOf(value));
                    }
                }
            }

            workbook.write(output);
            return output.toByteArray();
        }
    }

    private MockMultipartFile file(byte[] workbook) {
        return new MockMultipartFile("file", "roster.xlsx", XLSX, workbook);
    }

    private MockHttpSession login(String loginNo) throws Exception {
        return login(loginNo, PASSWORD);
    }

    private MockHttpSession login(String loginNo, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "loginNo": "%s",
                                  "password": "%s"
                                }
                                """.formatted(loginNo, password)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private int countUsers(String pattern) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SYS_USER WHERE login_no LIKE ?",
                Integer.class,
                pattern
        );
        return count == null ? 0 : count;
    }

    private int countProfiles(String pattern) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM STUDENT_PROFILE WHERE student_no LIKE ?",
                Integer.class,
                pattern
        );
        return count == null ? 0 : count;
    }

    private int countBatches() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM IMPORT_BATCH WHERE admission_year IN (2031, 2032)",
                Integer.class
        );
        return count == null ? 0 : count;
    }

    private void insertUser(String loginNo, String role, Long collegeId) {
        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, ?, ?, TRUE)
                """,
                loginNo,
                passwordEncoder.encode(PASSWORD),
                role,
                collegeId
        );
    }

    private void removeFixtures() {
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '991%'");
        jdbcTemplate.update("DELETE FROM IMPORT_BATCH WHERE admission_year IN (2031, 2032)");
        jdbcTemplate.update("DELETE FROM SYS_USER WHERE login_no LIKE '991%' OR login_no LIKE 'handoff-imp-%'");
    }
}