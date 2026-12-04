package cn.graduate.management.destination;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C-25：档案删除、审核、学生提交共用同一条学生档案行锁。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ProfileLockConcurrencyTest {

    private static final String PASSWORD = "Password123!";
    private static final String ADMIN_LOGIN = "handoff-lock-e2e-admin";
    private static final String STUDENT_NO = "9770000000001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transactionTemplate;
    private Long profileId;
    private Long studentUserId;
    private Long submissionId;

    @BeforeEach
    void prepareFixtures() {
        removeFixtures();
        transactionTemplate = new TransactionTemplate(transactionManager);
        Long collegeId = jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = 'ISE'",
                Long.class
        );
        Long majorId = jdbcTemplate.queryForObject(
                "SELECT id FROM MAJOR WHERE major_code = 'CS'",
                Long.class
        );

        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, 'ADMIN', ?, TRUE)
                """,
                ADMIN_LOGIN,
                passwordEncoder.encode(PASSWORD),
                collegeId
        );
        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, 'STUDENT', NULL, TRUE)
                """,
                STUDENT_NO,
                passwordEncoder.encode(PASSWORD)
        );
        studentUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                STUDENT_NO
        );
        jdbcTemplate.update(
                """
                INSERT INTO STUDENT_PROFILE (
                    student_no, student_name, gender, ethnicity, native_place,
                    political_status, college_id, major_id, admission_year,
                    graduation_date, user_id
                ) VALUES (?, '并发锁测试生', '男', '汉族', '江西省鹰潭市', '共青团员', ?, ?, 2022, ?, ?)
                """,
                STUDENT_NO,
                collegeId,
                majorId,
                LocalDate.now().minusDays(1),
                studentUserId
        );
        profileId = jdbcTemplate.queryForObject(
                "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                Long.class,
                STUDENT_NO
        );
        jdbcTemplate.update(
                """
                INSERT INTO DESTINATION_SUBMISSION (student_profile_id, destination_type, status)
                VALUES (?, 'UNEMPLOYED', 'PENDING')
                """,
                profileId
        );
        submissionId = jdbcTemplate.queryForObject(
                "SELECT id FROM DESTINATION_SUBMISSION WHERE student_profile_id = ? AND status = 'PENDING'",
                Long.class,
                profileId
        );
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void reviewWaitsForProfileDeletionAndRejects() throws Exception {
        MockHttpSession adminSession = login(ADMIN_LOGIN);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        CountDownLatch locked = new CountDownLatch(1);
        try {
            Future<?> deleter = executor.submit(() -> transactionTemplate.execute(status -> {
                jdbcTemplate.queryForObject(
                        "SELECT id FROM STUDENT_PROFILE WHERE id = ? FOR UPDATE",
                        Long.class,
                        profileId
                );
                jdbcTemplate.update(
                        "UPDATE STUDENT_PROFILE SET deleted_at = NOW() WHERE id = ?",
                        profileId
                );
                jdbcTemplate.update(
                        "UPDATE SYS_USER SET enabled = FALSE WHERE id = ?",
                        studentUserId
                );
                locked.countDown();
                sleep(900);
                return null;
            }));

            locked.await(10, TimeUnit.SECONDS);

            mockMvc.perform(post("/api/admin/destination-submissions/" + submissionId + "/review")
                            .session(adminSession)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"decision": "APPROVED", "comment": "并发审核"}
                                    """))
                    .andExpect(status().isConflict());

            deleter.get(30, TimeUnit.SECONDS);

            assertNotNull(jdbcTemplate.queryForObject(
                    "SELECT deleted_at FROM STUDENT_PROFILE WHERE id = ?",
                    Object.class,
                    profileId
            ));
            assertEquals(Boolean.FALSE, jdbcTemplate.queryForObject(
                    "SELECT enabled FROM SYS_USER WHERE id = ?",
                    Boolean.class,
                    studentUserId
            ));
            assertEquals("PENDING", jdbcTemplate.queryForObject(
                    "SELECT status FROM DESTINATION_SUBMISSION WHERE id = ?",
                    String.class,
                    submissionId
            ));
            assertEquals(0, count("SELECT COUNT(*) FROM CURRENT_DESTINATION WHERE student_profile_id = ?"));
            assertEquals(0, count("SELECT COUNT(*) FROM DESTINATION_AUDIT WHERE student_profile_id = ?"));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void deleteWaitsForProfileRowLock() throws Exception {
        MockHttpSession adminSession = login(ADMIN_LOGIN);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch locked = new CountDownLatch(1);
        try {
            Future<?> holder = executor.submit(() -> transactionTemplate.execute(status -> {
                jdbcTemplate.queryForObject(
                        "SELECT id FROM STUDENT_PROFILE WHERE id = ? FOR UPDATE",
                        Long.class,
                        profileId
                );
                locked.countDown();
                sleep(900);
                return null;
            }));

            locked.await(10, TimeUnit.SECONDS);

            Future<MvcResult> deleteFuture = executor.submit(() ->
                    mockMvc.perform(delete("/api/admin/student-profiles/" + profileId)
                                    .session(adminSession)
                                    .with(csrf()))
                            .andReturn()
            );

            Thread.sleep(250);
            assertFalse(deleteFuture.isDone(), "档案删除应等待学生档案行锁");

            holder.get(30, TimeUnit.SECONDS);
            MvcResult result = deleteFuture.get(30, TimeUnit.SECONDS);
            assertEquals(200, result.getResponse().getStatus());

            assertNotNull(jdbcTemplate.queryForObject(
                    "SELECT deleted_at FROM STUDENT_PROFILE WHERE id = ?",
                    Object.class,
                    profileId
            ));
            assertEquals(Boolean.FALSE, jdbcTemplate.queryForObject(
                    "SELECT enabled FROM SYS_USER WHERE id = ?",
                    Boolean.class,
                    studentUserId
            ));
        } finally {
            executor.shutdownNow();
        }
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

    private int count(String sql) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, profileId);
        return value == null ? 0 : value;
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private void removeFixtures() {
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_AUDIT
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '977%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM CURRENT_DESTINATION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '977%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_SUBMISSION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '977%')
                """
        );
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '977%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-lock-%' OR login_no LIKE '977%'"
        );
    }
}
