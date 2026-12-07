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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 学生首次提交的接口测试（对应验收项 C-08）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class DestinationSubmissionEndpointTest {

    private static final String PASSWORD = "Password123!";
    private static final String ADMIN_LOGIN = "handoff-sub-admin";
    private static final String S1_LOGIN = "handoff-sub-s1";
    private static final String S2_LOGIN = "handoff-sub-s2";
    private static final String NOT_GRADUATED_LOGIN = "handoff-sub-s3";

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
        insertStudent(S1_LOGIN, "9960000000001", LocalDate.now().minusDays(1));
        insertStudent(S2_LOGIN, "9960000000002", LocalDate.now().minusDays(1));
        insertStudent(NOT_GRADUATED_LOGIN, "9960000000003", LocalDate.now().plusDays(1));
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void firstSubmissionCreatesPendingRecordWithCleanedFields() throws Exception {
        mockMvc.perform(submitRequest(S1_LOGIN, """
                        {
                          "destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市",
                          "employerOrSchool": "  示例科技公司  ",
                          "studyMajor": "软件工程",
                          "employmentDate": "2026-07-01",
                          "enrollmentDate": "2026-09-01"
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("去向申请已提交，等待审核"))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.employerOrSchool").value("示例科技公司"))
                .andExpect(jsonPath("$.data.studyMajor").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.enrollmentDate").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.employmentDate").value("2026-07-01"));

        assertEquals(1, count("SELECT COUNT(*) FROM DESTINATION_SUBMISSION"));
        assertEquals("PENDING", jdbcTemplate.queryForObject(
                "SELECT status FROM DESTINATION_SUBMISSION WHERE student_profile_id = "
                        + "(SELECT id FROM STUDENT_PROFILE WHERE student_no = '9960000000001')",
                String.class
        ));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT study_major FROM DESTINATION_SUBMISSION",
                String.class
        ));
        assertEquals("2026-07-01", jdbcTemplate.queryForObject(
                "SELECT DATE_FORMAT(employment_date, '%Y-%m-%d') FROM DESTINATION_SUBMISSION",
                String.class
        ));
    }

    @Test
    void unemployedSubmissionStoresNullCategoryFields() throws Exception {
        mockMvc.perform(submitRequest(S1_LOGIN, """
                        {
                          "destinationType": "UNEMPLOYED",
                          "employerOrSchool": "不应保存",
                          "studyMajor": "不应保存",
                          "employmentDate": "2026-07-01",
                          "enrollmentDate": "2026-09-01"
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.destinationType").value("UNEMPLOYED"));

        var row = jdbcTemplate.queryForMap("SELECT * FROM DESTINATION_SUBMISSION");
        assertEquals("UNEMPLOYED", row.get("destination_type"));
        assertNull(row.get("employer_or_school"));
        assertNull(row.get("study_major"));
        assertNull(row.get("employment_date"));
        assertNull(row.get("enrollment_date"));
    }

    @Test
    void missingEmployerIsRejectedAndNothingIsWritten() throws Exception {
        mockMvc.perform(submitRequest(S1_LOGIN, """
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "   "}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("就业单位")));

        assertEquals(0, count("SELECT COUNT(*) FROM DESTINATION_SUBMISSION"));
    }

    @Test
    void employerWithNonChineseCharactersIsRejected() throws Exception {
        mockMvc.perform(submitRequest(S1_LOGIN, """
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市",
                         "employerOrSchool": "ABC科技公司"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("汉字")));

        assertEquals(0, countSubmissions("9960000000001"));
    }

    @Test
    void studyMajorWithNonChineseCharactersIsRejected() throws Exception {
        mockMvc.perform(submitRequest(S1_LOGIN, """
                        {"destinationType": "FURTHER_STUDY", "locationProvince": "江西省", "locationCity": "南昌市",
                         "employerOrSchool": "示例大学", "studyMajor": "计算机3班"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("汉字")));

        assertEquals(0, countSubmissions("9960000000001"));
    }

    @Test
    void beforeGraduationIsRejectedAndNothingIsWritten() throws Exception {
        mockMvc.perform(submitRequest(NOT_GRADUATED_LOGIN, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("毕业日期")));

        assertEquals(0, count("SELECT COUNT(*) FROM DESTINATION_SUBMISSION"));
    }

    @Test
    void adminCannotSubmitDestination() throws Exception {
        mockMvc.perform(submitRequest(ADMIN_LOGIN, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void anonymousCannotSubmitDestination() throws Exception {
        mockMvc.perform(post("/api/me/destination-submissions")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"destinationType": "UNEMPLOYED"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentOnlySeesOwnSubmissions() throws Exception {
        mockMvc.perform(submitRequest(S1_LOGIN, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isCreated());
        mockMvc.perform(submitRequest(S2_LOGIN, """
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "示例科技公司"}
                        """))
                .andExpect(status().isCreated());

        Long s1ProfileId = profileId("9960000000001");
        Long s2ProfileId = profileId("9960000000002");

        mockMvc.perform(get("/api/me/destination-submissions").session(login(S1_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].studentProfileId").value(s1ProfileId.intValue()))
                .andExpect(jsonPath("$.data[0].status").value("PENDING"));

        mockMvc.perform(get("/api/me/destination-submissions").session(login(S2_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].studentProfileId").value(s2ProfileId.intValue()));
    }

    @Test
    void validateEndpointDoesNotWriteSubmission() throws Exception {
        mockMvc.perform(post("/api/me/destination-submissions/validate")
                        .session(login(S1_LOGIN))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"destinationType": "UNEMPLOYED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"));

        assertEquals(0, count("SELECT COUNT(*) FROM DESTINATION_SUBMISSION"));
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

    private Long profileId(String studentNo) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                Long.class,
                studentNo
        );
    }

    private int count(String sql) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    /** 只统计指定学号的申请，避免被本机已有的数据干扰。 */
    private int countSubmissions(String studentNo) {
        return count("SELECT COUNT(*) FROM DESTINATION_SUBMISSION WHERE student_profile_id = "
                + "(SELECT id FROM STUDENT_PROFILE WHERE student_no = '" + studentNo + "')");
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
                ) VALUES (?, '提交测试生', '男', '汉族', '江西省鹰潭市', '共青团员', ?, ?, 2022, ?, ?)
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
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_SUBMISSION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '996%')
                """
        );
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '996%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-sub-%' OR login_no LIKE '996%'"
        );
    }
}
