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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 去向表单字段校验的接口测试（对应验收项 C-04 至 C-07）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class DestinationFormEndpointTest {

    private static final String PASSWORD = "Password123!";
    private static final String ADMIN_LOGIN = "handoff-form-admin";
    private static final String STUDENT_LOGIN = "handoff-form-s1";
    private static final String NOT_GRADUATED_LOGIN = "handoff-form-s2";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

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
        insertUser(ADMIN_LOGIN, "ADMIN", collegeId);
        insertStudent(STUDENT_LOGIN, "9950000000001", LocalDate.now().minusDays(1));
        insertStudent(NOT_GRADUATED_LOGIN, "9950000000002", LocalDate.now().plusDays(1));
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void employedRequiresEmployerAndClearsOtherCategoryFields() throws Exception {
        mockMvc.perform(validateRequest(STUDENT_LOGIN, """
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "   "}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("就业单位")));

        mockMvc.perform(validateRequest(STUDENT_LOGIN, """
                        {
                          "destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市",
                          "employerOrSchool": "  示例科技公司  ",
                          "studyMajor": "软件工程",
                          "employmentDate": "2026-07-01",
                          "enrollmentDate": "2026-09-01"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.destinationType").value("EMPLOYED"))
                .andExpect(jsonPath("$.data.employerOrSchool").value("示例科技公司"))
                .andExpect(jsonPath("$.data.studyMajor").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.employmentDate").value("2026-07-01"))
                .andExpect(jsonPath("$.data.enrollmentDate").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void furtherStudyRequiresSchoolAndMajor() throws Exception {
        mockMvc.perform(validateRequest(STUDENT_LOGIN, """
                        {"destinationType": "FURTHER_STUDY", "locationProvince": "江西省", "locationCity": "南昌市", "studyMajor": "软件工程"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("升学院校")));

        mockMvc.perform(validateRequest(STUDENT_LOGIN, """
                        {"destinationType": "FURTHER_STUDY", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "示例大学"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("升学专业")));

        mockMvc.perform(validateRequest(STUDENT_LOGIN, """
                        {
                          "destinationType": "FURTHER_STUDY", "locationProvince": "江西省", "locationCity": "南昌市",
                          "employerOrSchool": "示例大学",
                          "studyMajor": "软件工程",
                          "employmentDate": "2026-07-01",
                          "enrollmentDate": "2026-09-01"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employerOrSchool").value("示例大学"))
                .andExpect(jsonPath("$.data.studyMajor").value("软件工程"))
                .andExpect(jsonPath("$.data.employmentDate").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.enrollmentDate").value("2026-09-01"));
    }

    @Test
    void unemployedClearsAllCategoryFields() throws Exception {
        mockMvc.perform(validateRequest(STUDENT_LOGIN, """
                        {
                          "destinationType": "UNEMPLOYED",
                          "employerOrSchool": "不应保存的单位",
                          "studyMajor": "不应保存的专业",
                          "employmentDate": "2026-07-01",
                          "enrollmentDate": "2026-09-01"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.destinationType").value("UNEMPLOYED"))
                .andExpect(jsonPath("$.data.employerOrSchool").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.studyMajor").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.employmentDate").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.enrollmentDate").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void graduationEligibilityIsRecheckedWhenValidating() throws Exception {
        mockMvc.perform(validateRequest(NOT_GRADUATED_LOGIN, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("毕业日期")));
    }

    @Test
    void adminCannotValidateStudentForm() throws Exception {
        mockMvc.perform(validateRequest(ADMIN_LOGIN, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void anonymousCannotValidateStudentForm() throws Exception {
        mockMvc.perform(post("/api/me/destination-submissions/validate")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"destinationType": "UNEMPLOYED"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unknownCategoryIsRejected() throws Exception {
        mockMvc.perform(validateRequest(STUDENT_LOGIN, """
                        {"destinationType": "OTHER"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void tooLongEmployerIsRejected() throws Exception {
        String employer = "甲".repeat(201);
        mockMvc.perform(validateRequest(STUDENT_LOGIN, """
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "%s"}
                        """.formatted(employer)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("200")));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder validateRequest(
            String loginNo,
            String body
    ) throws Exception {
        return post("/api/me/destination-submissions/validate")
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

    private void insertStudent(String loginNo, String studentNo, LocalDate graduationDate) {
        insertUser(loginNo, "STUDENT", null);
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                loginNo
        );
        jdbcTemplate.update(
                """
                INSERT INTO STUDENT_PROFILE (
                    student_no, student_name, gender, ethnicity, native_place,
                    political_status, college_id, major_id, admission_year,
                    graduation_date, user_id
                ) VALUES (?, '表单测试生', '男', '汉族', '江西省鹰潭市', '共青团员', ?, ?, 2022, ?, ?)
                """,
                studentNo,
                collegeId,
                majorId,
                graduationDate,
                userId
        );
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

    private void removeFixtures() {
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '995%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-form-%' OR login_no LIKE '995%'"
        );
    }
}
