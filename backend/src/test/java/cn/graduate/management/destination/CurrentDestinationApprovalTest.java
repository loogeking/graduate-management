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
 * 审核通过后更新当前有效去向（对应验收项 C-15、C-16、C-26 的去向部分）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class CurrentDestinationApprovalTest {

    private static final String PASSWORD = "Password123!";
    private static final String ADMIN_LOGIN = "handoff-current-admin";
    private static final String STUDENT_LOGIN = "handoff-current-s1";
    private static final String STUDENT_NO = "9870000000001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long collegeId;
    private Long majorId;
    private Long adminId;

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
        adminId = insertUser(ADMIN_LOGIN, "ADMIN", collegeId);
        insertStudent();
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void approvalCreatesCurrentDestination() throws Exception {
        Long submissionId = insertSubmission("EMPLOYED", "示例科技公司", null, null);

        approve(submissionId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(get("/api/me/current-destination").session(login(STUDENT_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.destinationType").value("EMPLOYED"))
                .andExpect(jsonPath("$.data.employerOrSchool").value("示例科技公司"))
                .andExpect(jsonPath("$.data.sourceSubmissionId").value(submissionId.intValue()));

        assertEquals(1, currentCount());
        assertNull(jdbcTemplate.queryForObject(
                "SELECT deleted_at FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Object.class,
                profileId()
        ));
    }

    @Test
    void approvalUpdatesExistingCurrentDestinationRow() throws Exception {
        Long first = insertSubmission("EMPLOYED", "示例科技公司", null, null);
        approve(first).andExpect(status().isOk());
        Long currentId = currentId();

        Long second = insertSubmission("FURTHER_STUDY", "示例大学", "软件工程", null);
        approve(second).andExpect(status().isOk());

        assertEquals(currentId, currentId(), "必须复用原当前去向行");
        assertEquals(1, currentCount());
        assertEquals("FURTHER_STUDY", jdbcTemplate.queryForObject(
                "SELECT destination_type FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                String.class,
                profileId()
        ));
        assertEquals("示例大学", jdbcTemplate.queryForObject(
                "SELECT employer_or_school FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                String.class,
                profileId()
        ));
        assertEquals(second, jdbcTemplate.queryForObject(
                "SELECT source_submission_id FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Long.class,
                profileId()
        ));
    }

    @Test
    void oldDestinationRemainsUntilApproval() throws Exception {
        Long first = insertSubmission("EMPLOYED", "示例科技公司", null, null);
        approve(first).andExpect(status().isOk());

        Long second = insertSubmission("FURTHER_STUDY", "示例大学", "软件工程", null);
        mockMvc.perform(get("/api/me/current-destination").session(login(STUDENT_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.destinationType").value("EMPLOYED"))
                .andExpect(jsonPath("$.data.employerOrSchool").value("示例科技公司"));

        approve(second).andExpect(status().isOk());
        mockMvc.perform(get("/api/me/current-destination").session(login(STUDENT_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.destinationType").value("FURTHER_STUDY"))
                .andExpect(jsonPath("$.data.employerOrSchool").value("示例大学"));
    }

    @Test
    void deletedCurrentDestinationIsRevivedOnApproval() throws Exception {
        Long first = insertSubmission("EMPLOYED", "示例科技公司", null, null);
        approve(first).andExpect(status().isOk());
        Long currentId = currentId();

        jdbcTemplate.update(
                "UPDATE CURRENT_DESTINATION SET deleted_at = NOW() WHERE student_profile_id = ?",
                profileId()
        );
        mockMvc.perform(get("/api/me/current-destination").session(login(STUDENT_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));

        Long second = insertSubmission("UNEMPLOYED", null, null, null);
        approve(second).andExpect(status().isOk());

        assertEquals(currentId, currentId(), "逻辑删除后再次通过必须复用原行");
        assertNull(jdbcTemplate.queryForObject(
                "SELECT deleted_at FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Object.class,
                profileId()
        ));
        assertEquals("UNEMPLOYED", jdbcTemplate.queryForObject(
                "SELECT destination_type FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                String.class,
                profileId()
        ));
    }

    @Test
    void reviewQueueShowsOldCurrentDestinationWhileNewSubmissionPending() throws Exception {
        Long first = insertSubmission("EMPLOYED", "示例科技公司", null, null);
        approve(first).andExpect(status().isOk());
        insertSubmission("FURTHER_STUDY", "示例大学", "软件工程", null);

        mockMvc.perform(get("/api/admin/destination-submissions?status=PENDING").session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].currentDestinationType").value("EMPLOYED"))
                .andExpect(jsonPath("$.data.items[0].currentEmployerOrSchool").value("示例科技公司"));
    }

    @Test
    void returnedSubmissionKeepsOldCurrentDestination() throws Exception {
        Long first = insertSubmission("EMPLOYED", "示例科技公司", null, null);
        approve(first).andExpect(status().isOk());
        Long second = insertSubmission("FURTHER_STUDY", "示例大学", "软件工程", null);

        mockMvc.perform(post("/api/admin/destination-submissions/" + second + "/review")
                        .session(login(ADMIN_LOGIN))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision": "RETURNED", "comment": "请补充材料"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RETURNED"));

        mockMvc.perform(get("/api/me/current-destination").session(login(STUDENT_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.destinationType").value("EMPLOYED"))
                .andExpect(jsonPath("$.data.employerOrSchool").value("示例科技公司"));
    }

    @Test
    void reviewQueueShowsNewCurrentDestinationAfterApproval() throws Exception {
        Long first = insertSubmission("EMPLOYED", "示例科技公司", null, null);
        approve(first).andExpect(status().isOk());
        Long second = insertSubmission("FURTHER_STUDY", "示例大学", "软件工程", null);
        approve(second).andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/destination-submissions?status=APPROVED").session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].currentDestinationType").value("FURTHER_STUDY"))
                .andExpect(jsonPath("$.data.items[0].currentEmployerOrSchool").value("示例大学"));
    }

    @Test
    void studentCanSubmitChangeAfterApproval() throws Exception {
        mockMvc.perform(submitStudent("""
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "示例科技公司"}
                        """))
                .andExpect(status().isCreated());
        Long first = pendingId();
        approve(first).andExpect(status().isOk());

        mockMvc.perform(submitStudent("""
                        {
                          "destinationType": "FURTHER_STUDY", "locationProvince": "江西省", "locationCity": "南昌市",
                          "employerOrSchool": "示例大学",
                          "studyMajor": "软件工程"
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        Long second = pendingId();

        mockMvc.perform(get("/api/me/current-destination").session(login(STUDENT_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.destinationType").value("EMPLOYED"))
                .andExpect(jsonPath("$.data.employerOrSchool").value("示例科技公司"));

        approve(second).andExpect(status().isOk());
        mockMvc.perform(get("/api/me/current-destination").session(login(STUDENT_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.destinationType").value("FURTHER_STUDY"))
                .andExpect(jsonPath("$.data.employerOrSchool").value("示例大学"));
    }

    @Test
    void studentWithoutCurrentDestinationGetsNull() throws Exception {
        mockMvc.perform(get("/api/me/current-destination").session(login(STUDENT_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void adminCannotReadStudentCurrentDestination() throws Exception {
        mockMvc.perform(get("/api/me/current-destination").session(login(ADMIN_LOGIN)))
                .andExpect(status().isForbidden());
    }

    @Test
    void approvalRollsBackWhenCurrentDestinationWriteFails() throws Exception {
        Long submissionId = insertSubmission("EMPLOYED", "示例科技公司", null, null);

        jdbcTemplate.execute("""
                CREATE TRIGGER trg_handoff_current_fail
                BEFORE INSERT ON CURRENT_DESTINATION
                FOR EACH ROW
                SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'simulated current destination failure'
                """);
        try {
            approve(submissionId).andExpect(status().is5xxServerError());

            assertEquals("PENDING", jdbcTemplate.queryForObject(
                    "SELECT status FROM DESTINATION_SUBMISSION WHERE id = ?",
                    String.class,
                    submissionId
            ), "当前去向写入失败时申请状态必须回滚");
            assertEquals(0, currentCount());
        } finally {
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS trg_handoff_current_fail");
        }
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder submitStudent(
            String body
    ) throws Exception {
        return post("/api/me/destination-submissions")
                .session(login(STUDENT_LOGIN))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private Long pendingId() {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM DESTINATION_SUBMISSION WHERE student_profile_id = ? AND status = 'PENDING'",
                Long.class,
                profileId()
        );
    }

    private org.springframework.test.web.servlet.ResultActions approve(Long submissionId) throws Exception {        return mockMvc.perform(post("/api/admin/destination-submissions/" + submissionId + "/review")
                .session(login(ADMIN_LOGIN))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"decision": "APPROVED", "comment": "同意"}
                        """));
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

    private Long insertUser(String loginNo, String role, Long userCollegeId) {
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
        return jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                loginNo
        );
    }

    private void insertStudent() {
        Long userId = insertUser(STUDENT_LOGIN, "STUDENT", null);
        jdbcTemplate.update(
                """
                INSERT INTO STUDENT_PROFILE (
                    student_no, student_name, gender, ethnicity, native_place,
                    political_status, college_id, major_id, admission_year,
                    graduation_date, user_id
                ) VALUES (?, '当前去向测试生', '男', '汉族', '江西省鹰潭市', '共青团员', ?, ?, 2022, ?, ?)
                """,
                STUDENT_NO,
                collegeId,
                majorId,
                LocalDate.now().minusDays(1),
                userId
        );
    }

    private Long insertSubmission(
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            LocalDate employmentDate
    ) {
        jdbcTemplate.update(
                """
                INSERT INTO DESTINATION_SUBMISSION (
                    student_profile_id, destination_type, employer_or_school, study_major,
                    employment_date, status
                ) VALUES (?, ?, ?, ?, ?, 'PENDING')
                """,
                profileId(),
                destinationType,
                employerOrSchool,
                studyMajor,
                employmentDate
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM DESTINATION_SUBMISSION WHERE student_profile_id = ? AND status = 'PENDING'",
                Long.class,
                profileId()
        );
    }

    private Long profileId() {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                Long.class,
                STUDENT_NO
        );
    }

    private Long currentId() {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Long.class,
                profileId()
        );
    }

    private int currentCount() {
        Integer value = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Integer.class,
                profileId()
        );
        return value == null ? 0 : value;
    }

    private void removeFixtures() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS trg_handoff_current_fail");
        jdbcTemplate.update(
                """
                DELETE FROM CURRENT_DESTINATION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '987%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_SUBMISSION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '987%')
                """
        );
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '987%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-current-%' OR login_no LIKE '987%'"
        );
    }
}
