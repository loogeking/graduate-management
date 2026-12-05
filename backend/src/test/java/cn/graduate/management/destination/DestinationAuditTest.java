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
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 去向操作审计（对应验收项 C-19、C-15、C-23 的审计部分）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class DestinationAuditTest {

    private static final String PASSWORD = "Password123!";
    private static final String ADMIN_LOGIN = "handoff-audit-admin";
    private static final String STUDENT_LOGIN = "handoff-audit-s1";
    private static final String STUDENT_NO = "9800000000001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long collegeId;
    private Long majorId;
    private Long adminId;
    private Long studentProfileId;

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
        adminId = insertAdmin();
        studentProfileId = insertStudent();
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void approvalWritesStudentApprovedAudit() throws Exception {
        Long submissionId = insertPending("EMPLOYED", "示例科技公司", null);

        approve(submissionId).andExpect(status().isOk());

        assertEquals(1, auditCount());
        var audit = jdbcTemplate.queryForMap("SELECT * FROM DESTINATION_AUDIT");
        assertEquals("STUDENT_APPROVED", audit.get("action_type"));
        assertEquals(adminId.longValue(), ((Number) audit.get("operator_id")).longValue());
        assertEquals(submissionId.longValue(), ((Number) audit.get("source_submission_id")).longValue());
        assertNull(audit.get("before_snapshot"), "首次通过没有变更前快照");
        assertTrue(String.valueOf(audit.get("after_snapshot")).contains("示例科技公司"));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT JSON_VALID(after_snapshot) FROM DESTINATION_AUDIT",
                Integer.class
        ));
    }

    @Test
    void secondApprovalRecordsBeforeAndAfter() throws Exception {
        Long first = insertPending("EMPLOYED", "示例科技公司", null);
        approve(first).andExpect(status().isOk());
        Long second = insertPending("FURTHER_STUDY", "示例大学", "软件工程");
        approve(second).andExpect(status().isOk());

        assertEquals(2, auditCount());
        var latest = jdbcTemplate.queryForMap(
                "SELECT * FROM DESTINATION_AUDIT ORDER BY id DESC LIMIT 1"
        );
        assertEquals("STUDENT_APPROVED", latest.get("action_type"));
        assertTrue(String.valueOf(latest.get("before_snapshot")).contains("示例科技公司"));
        assertTrue(String.valueOf(latest.get("after_snapshot")).contains("示例大学"));
        assertEquals(second.longValue(), ((Number) latest.get("source_submission_id")).longValue());
    }

    @Test
    void adminCreateUpdateDeleteWriteAudits() throws Exception {
        mockMvc.perform(createRequest("""
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "示例科技公司"}
                        """))
                .andExpect(status().isCreated());
        mockMvc.perform(patchRequest("""
                        {"destinationType": "FURTHER_STUDY", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "示例大学", "studyMajor": "软件工程"}
                        """))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/admin/current-destinations/" + studentProfileId)
                        .session(login(ADMIN_LOGIN))
                        .with(csrf()))
                .andExpect(status().isOk());

        assertEquals(3, auditCount());
        var createAudit = jdbcTemplate.queryForMap("SELECT * FROM DESTINATION_AUDIT ORDER BY id ASC LIMIT 1");
        assertEquals("ADMIN_CREATE", createAudit.get("action_type"));
        assertEquals(adminId.longValue(), ((Number) createAudit.get("operator_id")).longValue());
        assertNull(createAudit.get("before_snapshot"));
        assertTrue(String.valueOf(createAudit.get("after_snapshot")).contains("示例科技公司"));

        var updateAudit = jdbcTemplate.queryForMap(
                "SELECT * FROM DESTINATION_AUDIT WHERE action_type = 'ADMIN_UPDATE'"
        );
        assertTrue(String.valueOf(updateAudit.get("before_snapshot")).contains("示例科技公司"));
        assertTrue(String.valueOf(updateAudit.get("after_snapshot")).contains("示例大学"));

        var deleteAudit = jdbcTemplate.queryForMap(
                "SELECT * FROM DESTINATION_AUDIT WHERE action_type = 'ADMIN_DELETE'"
        );
        assertTrue(String.valueOf(deleteAudit.get("before_snapshot")).contains("示例大学"));
        assertTrue(String.valueOf(deleteAudit.get("after_snapshot")).contains("deletedAt"));
        assertNotNull(deleteAudit.get("operated_at"));
    }

    @Test
    void reviveCreateKeepsDeletedSnapshot() throws Exception {
        mockMvc.perform(createRequest("""
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isCreated());
        mockMvc.perform(delete("/api/admin/current-destinations/" + studentProfileId)
                        .session(login(ADMIN_LOGIN))
                        .with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(createRequest("""
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "复活单位"}
                        """))
                .andExpect(status().isCreated());

        var latestCreate = jdbcTemplate.queryForMap(
                "SELECT * FROM DESTINATION_AUDIT WHERE action_type = 'ADMIN_CREATE' ORDER BY id DESC LIMIT 1"
        );
        assertNotNull(latestCreate.get("before_snapshot"), "复活时应保存被删除记录的变更前快照");
        assertTrue(String.valueOf(latestCreate.get("before_snapshot")).contains("deletedAt"));
        assertTrue(String.valueOf(latestCreate.get("after_snapshot")).contains("复活单位"));
    }

    @Test
    void auditFailureRollsBackApproval() throws Exception {
        Long submissionId = insertPending("EMPLOYED", "示例科技公司", null);
        createAuditFailureTrigger();
        try {
            approve(submissionId).andExpect(status().is5xxServerError());

            assertEquals("PENDING", jdbcTemplate.queryForObject(
                    "SELECT status FROM DESTINATION_SUBMISSION WHERE id = ?",
                    String.class,
                    submissionId
            ));
            assertEquals(0, currentCount());
            assertEquals(0, auditCount());
        } finally {
            dropAuditFailureTrigger();
        }
    }

    @Test
    void auditFailureRollsBackAdminUpdate() throws Exception {
        mockMvc.perform(createRequest("""
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "原单位"}
                        """))
                .andExpect(status().isCreated());

        createAuditFailureTrigger();
        try {
            mockMvc.perform(patchRequest("""
                            {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "不应生效"}
                            """))
                    .andExpect(status().is5xxServerError());

            assertEquals("原单位", jdbcTemplate.queryForObject(
                    "SELECT employer_or_school FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                    String.class,
                    studentProfileId
            ));
            assertEquals(1, auditCount());
        } finally {
            dropAuditFailureTrigger();
        }
    }

    @Test
    void auditFailureRollsBackAdminDelete() throws Exception {
        mockMvc.perform(createRequest("""
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isCreated());

        createAuditFailureTrigger();
        try {
            mockMvc.perform(delete("/api/admin/current-destinations/" + studentProfileId)
                            .session(login(ADMIN_LOGIN))
                            .with(csrf()))
                    .andExpect(status().is5xxServerError());

            assertNull(jdbcTemplate.queryForObject(
                    "SELECT deleted_at FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                    Object.class,
                    studentProfileId
            ));
            assertEquals(1, auditCount());
        } finally {
            dropAuditFailureTrigger();
        }
    }

    private ResultActions approve(Long submissionId) throws Exception {
        return mockMvc.perform(post("/api/admin/destination-submissions/" + submissionId + "/review")
                .session(login(ADMIN_LOGIN))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"decision": "APPROVED", "comment": "同意"}
                        """));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder createRequest(
            String body
    ) throws Exception {
        return post("/api/admin/current-destinations/" + studentProfileId)
                .session(login(ADMIN_LOGIN))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder patchRequest(
            String body
    ) throws Exception {
        return patch("/api/admin/current-destinations/" + studentProfileId)
                .session(login(ADMIN_LOGIN))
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

    private Long insertAdmin() {
        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, 'ADMIN', ?, TRUE)
                """,
                ADMIN_LOGIN,
                passwordEncoder.encode(PASSWORD),
                collegeId
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                ADMIN_LOGIN
        );
    }

    private Long insertStudent() {
        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, 'STUDENT', NULL, TRUE)
                """,
                STUDENT_LOGIN,
                passwordEncoder.encode(PASSWORD)
        );
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                STUDENT_LOGIN
        );
        jdbcTemplate.update(
                """
                INSERT INTO STUDENT_PROFILE (
                    student_no, student_name, gender, ethnicity, native_place,
                    political_status, college_id, major_id, admission_year,
                    graduation_date, user_id
                ) VALUES (?, '审计测试生', '男', '汉族', '江西省鹰潭市', '共青团员', ?, ?, 2022, ?, ?)
                """,
                STUDENT_NO,
                collegeId,
                majorId,
                LocalDate.now().minusDays(1),
                userId
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                Long.class,
                STUDENT_NO
        );
    }

    private Long insertPending(String type, String employer, String major) {
        jdbcTemplate.update(
                """
                INSERT INTO DESTINATION_SUBMISSION (
                    student_profile_id, destination_type, employer_or_school, study_major, status
                ) VALUES (?, ?, ?, ?, 'PENDING')
                """,
                studentProfileId,
                type,
                employer,
                major
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM DESTINATION_SUBMISSION WHERE student_profile_id = ? AND status = 'PENDING'",
                Long.class,
                studentProfileId
        );
    }

    private void createAuditFailureTrigger() {
        jdbcTemplate.execute("""
                CREATE TRIGGER trg_handoff_audit_fail
                BEFORE INSERT ON DESTINATION_AUDIT
                FOR EACH ROW
                SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'simulated audit failure'
                """);
    }

    private void dropAuditFailureTrigger() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS trg_handoff_audit_fail");
    }

    private int auditCount() {
        Integer value = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM DESTINATION_AUDIT", Integer.class);
        return value == null ? 0 : value;
    }

    private int currentCount() {
        Integer value = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Integer.class,
                studentProfileId
        );
        return value == null ? 0 : value;
    }

    private void removeFixtures() {
        dropAuditFailureTrigger();
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_AUDIT
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '980%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM CURRENT_DESTINATION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '980%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_SUBMISSION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '980%')
                """
        );
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '980%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-audit-%' OR login_no LIKE '980%'"
        );
    }
}
