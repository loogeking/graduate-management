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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 学院管理员与超级管理员审核（对应验收项 C-11，审核通过状态流转）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class DestinationReviewEndpointTest {

    private static final String PASSWORD = "Password123!";
    private static final String ADMIN_ISE_LOGIN = "handoff-review-admin-ise";
    private static final String ADMIN_SEM_LOGIN = "handoff-review-admin-sem";
    private static final String SUPER_LOGIN = "handoff-review-super";
    private static final String STUDENT_ISE_LOGIN = "handoff-review-s1";
    private static final String STUDENT_SEM_LOGIN = "handoff-review-s2";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long collegeIseId;
    private Long collegeSemId;
    private Long majorCsId;
    private Long majorAccId;
    private Long adminIseId;
    private Long iseSubmissionId;
    private Long semSubmissionId;

    @BeforeEach
    void prepareFixtures() {
        removeFixtures();
        collegeIseId = collegeId("ISE");
        collegeSemId = collegeId("SEM");
        majorCsId = majorId("CS");
        majorAccId = majorId("ACC");

        adminIseId = insertUser(ADMIN_ISE_LOGIN, "ADMIN", collegeIseId);
        insertUser(ADMIN_SEM_LOGIN, "ADMIN", collegeSemId);
        insertUser(SUPER_LOGIN, "SUPER_ADMIN", null);

        insertStudent(STUDENT_ISE_LOGIN, "9900000000001", collegeIseId, majorCsId);
        insertStudent(STUDENT_SEM_LOGIN, "9900000000002", collegeSemId, majorAccId);

        iseSubmissionId = insertSubmission("9900000000001", "EMPLOYED", "示例科技公司");
        semSubmissionId = insertSubmission("9900000000002", "UNEMPLOYED", null);
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void adminQueueIsLimitedToOwnCollege() throws Exception {
        mockMvc.perform(get("/api/admin/destination-submissions").session(login(ADMIN_ISE_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].studentNo").value("9900000000001"))
                .andExpect(jsonPath("$.data.items[0].collegeId").value(collegeIseId.intValue()));

        mockMvc.perform(get("/api/admin/destination-submissions").session(login(ADMIN_SEM_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].studentNo").value("9900000000002"));

        mockMvc.perform(get("/api/admin/destination-submissions").session(login(SUPER_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    void adminApprovesOwnCollegeSubmission() throws Exception {
        mockMvc.perform(reviewRequest(ADMIN_ISE_LOGIN, iseSubmissionId, "APPROVED", "材料齐全"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.reviewComment").value("材料齐全"))
                .andExpect(jsonPath("$.data.reviewerId").value(adminIseId.intValue()))
                .andExpect(jsonPath("$.data.reviewerLoginNo").value(ADMIN_ISE_LOGIN));

        assertEquals("APPROVED", jdbcTemplate.queryForObject(
                "SELECT status FROM DESTINATION_SUBMISSION WHERE id = ?",
                String.class,
                iseSubmissionId
        ));
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT reviewed_at FROM DESTINATION_SUBMISSION WHERE id = ?",
                Object.class,
                iseSubmissionId
        ));
    }

    @Test
    void adminCannotApproveOtherCollegeSubmission() throws Exception {
        mockMvc.perform(reviewRequest(ADMIN_ISE_LOGIN, semSubmissionId, "APPROVED", "越权"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        assertEquals("PENDING", jdbcTemplate.queryForObject(
                "SELECT status FROM DESTINATION_SUBMISSION WHERE id = ?",
                String.class,
                semSubmissionId
        ));
    }

    @Test
    void superAdminCanApproveAnyCollege() throws Exception {
        mockMvc.perform(reviewRequest(SUPER_LOGIN, semSubmissionId, "APPROVED", "超管同意"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    @Test
    void repeatedApprovalIsRejected() throws Exception {
        mockMvc.perform(reviewRequest(ADMIN_ISE_LOGIN, iseSubmissionId, "APPROVED", "同意"))
                .andExpect(status().isOk());

        mockMvc.perform(reviewRequest(ADMIN_ISE_LOGIN, iseSubmissionId, "APPROVED", "再次通过"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void studentCannotAccessReviewQueue() throws Exception {
        mockMvc.perform(get("/api/admin/destination-submissions").session(login(STUDENT_ISE_LOGIN)))
                .andExpect(status().isForbidden());

        mockMvc.perform(reviewRequest(STUDENT_ISE_LOGIN, iseSubmissionId, "APPROVED", null))
                .andExpect(status().isForbidden());
    }

    @Test
    void deletedProfileCannotBeApproved() throws Exception {
        jdbcTemplate.update(
                "UPDATE STUDENT_PROFILE SET deleted_at = NOW() WHERE student_no = '9900000000001'"
        );

        mockMvc.perform(reviewRequest(ADMIN_ISE_LOGIN, iseSubmissionId, "APPROVED", "同意"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void returnRequiresComment() throws Exception {
        mockMvc.perform(reviewRequest(ADMIN_ISE_LOGIN, iseSubmissionId, "RETURNED", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("退回意见")));

        assertEquals("PENDING", jdbcTemplate.queryForObject(
                "SELECT status FROM DESTINATION_SUBMISSION WHERE id = ?",
                String.class,
                iseSubmissionId
        ));
    }

    @Test
    void returnSavesCommentAndReviewer() throws Exception {
        mockMvc.perform(reviewRequest(ADMIN_ISE_LOGIN, iseSubmissionId, "RETURNED", "请补充单位地址"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RETURNED"))
                .andExpect(jsonPath("$.data.reviewComment").value("请补充单位地址"))
                .andExpect(jsonPath("$.data.reviewerId").value(adminIseId.intValue()))
                .andExpect(jsonPath("$.data.reviewerLoginNo").value(ADMIN_ISE_LOGIN));

        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT reviewed_at FROM DESTINATION_SUBMISSION WHERE id = ?",
                Object.class,
                iseSubmissionId
        ));
    }

    @Test
    void adminCannotReturnOtherCollegeSubmission() throws Exception {
        mockMvc.perform(reviewRequest(ADMIN_ISE_LOGIN, semSubmissionId, "RETURNED", "越权退回"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        assertEquals("PENDING", jdbcTemplate.queryForObject(
                "SELECT status FROM DESTINATION_SUBMISSION WHERE id = ?",
                String.class,
                semSubmissionId
        ));
    }

    @Test
    void approveAfterReturnIsRejected() throws Exception {
        mockMvc.perform(reviewRequest(ADMIN_ISE_LOGIN, iseSubmissionId, "RETURNED", "请补充单位地址"))
                .andExpect(status().isOk());

        mockMvc.perform(reviewRequest(ADMIN_ISE_LOGIN, iseSubmissionId, "APPROVED", "通过"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void studentResubmitsAfterReturnWithModifiedFields() throws Exception {
        mockMvc.perform(reviewRequest(ADMIN_ISE_LOGIN, iseSubmissionId, "RETURNED", "请补充单位地址"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/me/destination-submissions")
                        .session(login(STUDENT_ISE_LOGIN))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市",
                                  "employerOrSchool": "修改后的单位"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM DESTINATION_SUBMISSION WHERE student_profile_id = "
                        + "(SELECT id FROM STUDENT_PROFILE WHERE student_no = '9900000000001')",
                Integer.class
        ));

        var oldRow = jdbcTemplate.queryForMap(
                "SELECT status, review_comment FROM DESTINATION_SUBMISSION WHERE id = ?",
                iseSubmissionId
        );
        assertEquals("RETURNED", oldRow.get("status"));
        assertEquals("请补充单位地址", oldRow.get("review_comment"));

        assertEquals("修改后的单位", jdbcTemplate.queryForObject(
                """
                SELECT employer_or_school FROM DESTINATION_SUBMISSION
                WHERE student_profile_id = (SELECT id FROM STUDENT_PROFILE WHERE student_no = '9900000000001')
                  AND status = 'PENDING'
                """,
                String.class
        ));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder reviewRequest(
            String loginNo,
            Long submissionId,
            String decision,
            String comment
    ) throws Exception {
        String body = comment == null
                ? """
                  {"decision": "%s"}
                  """.formatted(decision)
                : """
                  {"decision": "%s", "comment": "%s"}
                  """.formatted(decision, comment);
        return post("/api/admin/destination-submissions/" + submissionId + "/review")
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

    private Long collegeId(String code) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = ?",
                Long.class,
                code
        );
    }

    private Long majorId(String code) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM MAJOR WHERE major_code = ?",
                Long.class,
                code
        );
    }

    private Long insertUser(String loginNo, String role, Long collegeId) {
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
        return jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                loginNo
        );
    }

    private void insertStudent(String loginNo, String studentNo, Long collegeId, Long majorId) {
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
                ) VALUES (?, '审核测试生', '男', '汉族', '江西省鹰潭市', '共青团员', ?, ?, 2022, ?, ?)
                """,
                studentNo,
                collegeId,
                majorId,
                LocalDate.now().minusDays(1),
                userId
        );
    }

    private Long insertSubmission(String studentNo, String destinationType, String employerOrSchool) {
        Long profileId = jdbcTemplate.queryForObject(
                "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                Long.class,
                studentNo
        );
        jdbcTemplate.update(
                """
                INSERT INTO DESTINATION_SUBMISSION (
                    student_profile_id, destination_type, employer_or_school, status
                ) VALUES (?, ?, ?, 'PENDING')
                """,
                profileId,
                destinationType,
                employerOrSchool
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM DESTINATION_SUBMISSION WHERE student_profile_id = ? AND status = 'PENDING'",
                Long.class,
                profileId
        );
    }

    private void removeFixtures() {
        jdbcTemplate.update(
                """
                DELETE FROM CURRENT_DESTINATION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '990%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_SUBMISSION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '990%')
                """
        );
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '990%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-review-%' OR login_no LIKE '990%'"
        );
    }
}
