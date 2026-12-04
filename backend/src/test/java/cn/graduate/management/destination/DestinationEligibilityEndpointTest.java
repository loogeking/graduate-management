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

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 学生毕业日期资格校验的接口测试（对应验收项 C-01、C-02、C-03）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class DestinationEligibilityEndpointTest {

    private static final String PASSWORD = "Password123!";
    private static final String ADMIN_LOGIN = "handoff-elig-admin";
    private static final String NO_PROFILE_LOGIN = "handoff-elig-noprofile";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long collegeId;
    private Long majorId;
    private String yesterdayLogin;
    private String todayLogin;
    private String tomorrowLogin;
    private String deletedLogin;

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

        insertUser(ADMIN_LOGIN, "ADMIN", collegeId);
        insertUser(NO_PROFILE_LOGIN, "STUDENT", null);

        LocalDate today = LocalDate.now();
        yesterdayLogin = insertStudent("9940000000001", today.minusDays(1));
        todayLogin = insertStudent("9940000000002", today);
        tomorrowLogin = insertStudent("9940000000003", today.plusDays(1));
        deletedLogin = insertStudent("9940000000004", today.minusDays(1));
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void eligibilityReflectsGraduationDateBoundary() throws Exception {
        LocalDate today = LocalDate.now();

        mockMvc.perform(get("/api/me/destination-eligibility").session(login(yesterdayLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(true))
                .andExpect(jsonPath("$.data.graduationDate").value(today.minusDays(1).toString()))
                .andExpect(jsonPath("$.data.today").value(today.toString()))
                .andExpect(jsonPath("$.data.daysUntilGraduation").value(0))
                .andExpect(jsonPath("$.data.message").value(org.hamcrest.Matchers.containsString("可以填报")));

        mockMvc.perform(get("/api/me/destination-eligibility").session(login(todayLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(true))
                .andExpect(jsonPath("$.data.daysUntilGraduation").value(0));

        mockMvc.perform(get("/api/me/destination-eligibility").session(login(tomorrowLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eligible").value(false))
                .andExpect(jsonPath("$.data.graduationDate").value(today.plusDays(1).toString()))
                .andExpect(jsonPath("$.data.daysUntilGraduation").value(1))
                .andExpect(jsonPath("$.data.message").value(org.hamcrest.Matchers.containsString("尚未达到")));
    }

    @Test
    void isEligibleOnlyWhenTodayReachesGraduationDate() {
        LocalDate graduationDate = LocalDate.of(2026, 6, 30);

        assertFalse(GraduationEligibilityService.isEligible(graduationDate, graduationDate.minusDays(1)));
        assertTrue(GraduationEligibilityService.isEligible(graduationDate, graduationDate));
        assertTrue(GraduationEligibilityService.isEligible(graduationDate, graduationDate.plusDays(1)));
        assertFalse(GraduationEligibilityService.isEligible(null, graduationDate));
    }

    @Test
    void adminCannotQueryStudentEligibility() throws Exception {
        mockMvc.perform(get("/api/me/destination-eligibility").session(login(ADMIN_LOGIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void studentWithoutProfileGetsNotFound() throws Exception {
        mockMvc.perform(get("/api/me/destination-eligibility").session(login(NO_PROFILE_LOGIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void deletedProfileGetsNotFound() throws Exception {
        jdbcTemplate.update(
                """
                UPDATE STUDENT_PROFILE SET deleted_at = NOW()
                WHERE student_no = '9940000000004'
                """
        );

        mockMvc.perform(get("/api/me/destination-eligibility").session(login(deletedLogin)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void anonymousRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/me/destination-eligibility"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    private String insertStudent(String studentNo, LocalDate graduationDate) {
        insertUser(studentNo, "STUDENT", null);
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                studentNo
        );
        jdbcTemplate.update(
                """
                INSERT INTO STUDENT_PROFILE (
                    student_no, student_name, gender, ethnicity, native_place,
                    political_status, college_id, major_id, admission_year,
                    graduation_date, user_id
                ) VALUES (?, '资格测试生', '男', '汉族', '江西省鹰潭市', '共青团员', ?, ?, 2022, ?, ?)
                """,
                studentNo,
                collegeId,
                majorId,
                graduationDate,
                userId
        );
        return studentNo;
    }

    private void insertUser(String loginNo, String role, Long userCollegeId) {
        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, ?, ?, TRUE)
                """,
                loginNo,
                passwordEncoder.encode(PASSWORD),
                role,
                userCollegeId
        );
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

    private void removeFixtures() {
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '994%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-elig-%' OR login_no LIKE '994%'"
        );
    }
}
