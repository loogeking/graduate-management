package cn.graduate.management.destination;

import cn.graduate.management.auth.CurrentUserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 待审核状态与待审期间禁止重复提交（对应验收项 C-08、C-09、C-10）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class PendingSubmissionLockTest {

    private static final String PASSWORD = "Password123!";
    private static final String S1_LOGIN = "handoff-lock-s1";
    private static final String S2_LOGIN = "handoff-lock-s2";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private DestinationSubmissionService submissionService;

    private Long collegeId;
    private Long majorId;

    @BeforeEach
    void prepareFixtures() {
        removeFixtures();
        collegeId = jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = 'ISE'",
                Long.class
        );
        majorId = jdbcTemplate.queryForObject(
                "SELECT id FROM MAJOR WHERE major_code = 'CS'",
                Long.class
        );
        insertStudent(S1_LOGIN, "9980000000001");
        insertStudent(S2_LOGIN, "9980000000002");
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void duplicatePendingSubmissionIsRejected() throws Exception {
        mockMvc.perform(submitRequest(S1_LOGIN, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(submitRequest(S1_LOGIN, """
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "示例科技公司"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("待审核")));

        assertEquals(1, pendingCount("9980000000001"));
        assertEquals(1, count("SELECT COUNT(*) FROM DESTINATION_SUBMISSION"));
    }

    @Test
    void otherStudentCanSubmitWhileOneStudentIsPending() throws Exception {
        mockMvc.perform(submitRequest(S1_LOGIN, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isCreated());

        mockMvc.perform(submitRequest(S2_LOGIN, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isCreated());

        assertEquals(2, count("SELECT COUNT(*) FROM DESTINATION_SUBMISSION"));
    }

    @Test
    void newSubmissionIsAllowedAfterPendingIsResolved() throws Exception {
        MvcResult first = mockMvc.perform(submitRequest(S1_LOGIN, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isCreated())
                .andReturn();
        Number firstId = com.jayway.jsonpath.JsonPath.read(
                first.getResponse().getContentAsString(), "$.data.id");

        // 模拟审核退回：PENDING 解除后可以重新提交。
        jdbcTemplate.update(
                "UPDATE DESTINATION_SUBMISSION SET status = 'RETURNED' WHERE id = ?",
                firstId.longValue()
        );

        mockMvc.perform(submitRequest(S1_LOGIN, """
                        {"destinationType": "FURTHER_STUDY", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "示例大学", "studyMajor": "软件工程"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        assertEquals(2, count("SELECT COUNT(*) FROM DESTINATION_SUBMISSION"));
        assertEquals(1, pendingCount("9980000000001"));
    }

    @Test
    void concurrentSubmissionsKeepAtMostOnePending() throws Exception {
        CurrentUserPrincipal principal = new CurrentUserPrincipal(
                userId(S1_LOGIN),
                S1_LOGIN,
                "STUDENT",
                null
        );

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        try {
            Future<?> first = executor.submit(() -> runSubmit(principal, start, successes));
            Future<?> second = executor.submit(() -> runSubmit(principal, start, successes));
            start.countDown();
            first.get(60, TimeUnit.SECONDS);
            second.get(60, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, successes.get(), "同一学生并发提交最多只能成功一次");
        assertEquals(1, count("SELECT COUNT(*) FROM DESTINATION_SUBMISSION"));
        assertEquals(1, pendingCount("9980000000001"));
    }

    @Test
    void databaseRejectsSecondPendingRowForTheSameStudent() {
        Long profileId = profileId("9980000000001");
        jdbcTemplate.update(
                """
                INSERT INTO DESTINATION_SUBMISSION (student_profile_id, destination_type, status)
                VALUES (?, 'UNEMPLOYED', 'PENDING')
                """,
                profileId
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        INSERT INTO DESTINATION_SUBMISSION (student_profile_id, destination_type, status)
                        VALUES (?, 'UNEMPLOYED', 'PENDING')
                        """,
                        profileId
                ),
                "数据库唯一约束必须阻止同一学生的第二条 PENDING 申请"
        );
    }

    private void runSubmit(
            CurrentUserPrincipal principal,
            CountDownLatch start,
            AtomicInteger successes
    ) {
        try {
            start.await(10, TimeUnit.SECONDS);
            submissionService.submit(principal, "UNEMPLOYED", null, null, null, null, null, null);
            successes.incrementAndGet();
        } catch (Exception ignored) {
            // 冲突或死锁都视为本次没有成功，由断言统一核对
        }
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder submitRequest(
            String loginNo,
            String body
    ) throws Exception {
        return post("/api/me/destination-submissions")
                .session(login(loginNo))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private MockHttpSession login(String loginNo) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "loginNo": "%s",
                                  "password": "%s"
                                }
                                """.formatted(loginNo, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private Long userId(String loginNo) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                loginNo
        );
    }

    private Long profileId(String studentNo) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                Long.class,
                studentNo
        );
    }

    private int pendingCount(String studentNo) {
        Integer value = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM DESTINATION_SUBMISSION
                WHERE student_profile_id = (SELECT id FROM STUDENT_PROFILE WHERE student_no = ?)
                  AND status = 'PENDING'
                """,
                Integer.class,
                studentNo
        );
        return value == null ? 0 : value;
    }

    private int count(String sql) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private void insertStudent(String loginNo, String studentNo) {
        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, 'STUDENT', NULL, TRUE)
                """,
                loginNo,
                passwordEncoder.encode(PASSWORD)
        );
        Long userId = userId(loginNo);
        jdbcTemplate.update(
                """
                INSERT INTO STUDENT_PROFILE (
                    student_no, student_name, gender, ethnicity, native_place,
                    political_status, college_id, major_id, admission_year,
                    graduation_date, user_id
                ) VALUES (?, '互斥测试生', '男', '汉族', '江西省鹰潭市', '共青团员', ?, ?, 2022, ?, ?)
                """,
                studentNo,
                collegeId,
                majorId,
                LocalDate.now().minusDays(1),
                userId
        );
    }

    private void removeFixtures() {
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_SUBMISSION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '998%')
                """
        );
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '998%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-lock-%' OR login_no LIKE '998%'"
        );
    }
}
