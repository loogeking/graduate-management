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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 管理员直接新增、修改和逻辑删除当前去向（对应验收项 C-17、C-19 的直接维护部分）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AdminCurrentDestinationTest {

    private static final String PASSWORD = "Password123!";
    private static final String ADMIN_ISE_LOGIN = "handoff-admin-dest-ise";
    private static final String ADMIN_SEM_LOGIN = "handoff-admin-dest-sem";
    private static final String SUPER_LOGIN = "handoff-admin-dest-super";
    private static final String STUDENT_ISE_NO = "9830000000001";
    private static final String STUDENT_SEM_NO = "9830000000002";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long collegeIseId;
    private Long collegeSemId;
    private Long iseProfileId;
    private Long semProfileId;

    @BeforeEach
    void prepareFixtures() {
        removeFixtures();
        collegeIseId = collegeId("ISE");
        collegeSemId = collegeId("SEM");
        Long majorIse = majorId("CS");
        Long majorSem = majorId("ACC");

        insertUser(ADMIN_ISE_LOGIN, "ADMIN", collegeIseId);
        insertUser(ADMIN_SEM_LOGIN, "ADMIN", collegeSemId);
        insertUser(SUPER_LOGIN, "SUPER_ADMIN", null);

        iseProfileId = insertStudent(STUDENT_ISE_NO, collegeIseId, majorIse);
        semProfileId = insertStudent(STUDENT_SEM_NO, collegeSemId, majorSem);
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void adminCreatesCurrentDestinationForOwnCollege() throws Exception {
        mockMvc.perform(createRequest(ADMIN_ISE_LOGIN, iseProfileId, """
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "示例科技公司"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.destinationType").value("EMPLOYED"))
                .andExpect(jsonPath("$.data.employerOrSchool").value("示例科技公司"))
                .andExpect(jsonPath("$.data.sourceSubmissionId").value(org.hamcrest.Matchers.nullValue()));

        assertEquals(1, currentCount(iseProfileId));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT deleted_at FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Object.class,
                iseProfileId
        ));

        mockMvc.perform(get("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(ADMIN_ISE_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentDestination.employerOrSchool").value("示例科技公司"));
    }

    @Test
    void creatingAgainWhileActiveIsRejected() throws Exception {
        mockMvc.perform(createRequest(ADMIN_ISE_LOGIN, iseProfileId, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isCreated());

        mockMvc.perform(createRequest(ADMIN_ISE_LOGIN, iseProfileId, """
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "示例科技公司"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        assertEquals(1, currentCount(iseProfileId));
    }

    @Test
    void adminUpdatesCurrentDestination() throws Exception {
        Long currentId = createCurrent(iseProfileId, "EMPLOYED", "示例科技公司");

        mockMvc.perform(patchRequest(ADMIN_ISE_LOGIN, iseProfileId, """
                        {
                          "destinationType": "FURTHER_STUDY", "locationProvince": "江西省", "locationCity": "南昌市",
                          "employerOrSchool": "示例大学",
                          "studyMajor": "软件工程"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.destinationType").value("FURTHER_STUDY"))
                .andExpect(jsonPath("$.data.employerOrSchool").value("示例大学"))
                .andExpect(jsonPath("$.data.studyMajor").value("软件工程"));

        assertEquals(currentId, currentId(iseProfileId));
        assertEquals("FURTHER_STUDY", jdbcTemplate.queryForObject(
                "SELECT destination_type FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                String.class,
                iseProfileId
        ));
    }

    @Test
    void adminLogicallyDeletesCurrentDestination() throws Exception {
        createCurrent(iseProfileId, "EMPLOYED", "示例科技公司");

        mockMvc.perform(delete("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(ADMIN_ISE_LOGIN))
                        .with(csrf()))
                .andExpect(status().isOk());

        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT deleted_at FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Object.class,
                iseProfileId
        ));

        mockMvc.perform(get("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(ADMIN_ISE_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentDestination").value(org.hamcrest.Matchers.nullValue()));

        mockMvc.perform(delete("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(ADMIN_ISE_LOGIN))
                        .with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void createAfterDeleteRevivesSameRow() throws Exception {
        Long currentId = createCurrent(iseProfileId, "EMPLOYED", "示例科技公司");
        mockMvc.perform(delete("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(ADMIN_ISE_LOGIN))
                        .with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(createRequest(ADMIN_ISE_LOGIN, iseProfileId, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.destinationType").value("UNEMPLOYED"));

        assertEquals(currentId, currentId(iseProfileId));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT deleted_at FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Object.class,
                iseProfileId
        ));
    }

    @Test
    void otherCollegeAdminCanReadButNotWrite() throws Exception {
        createCurrent(iseProfileId, "EMPLOYED", "示例科技公司");

        mockMvc.perform(get("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(ADMIN_SEM_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentDestination.employerOrSchool").value("示例科技公司"));

        mockMvc.perform(post("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(ADMIN_SEM_LOGIN))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"destinationType": "UNEMPLOYED"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(ADMIN_SEM_LOGIN))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"destinationType": "UNEMPLOYED"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(ADMIN_SEM_LOGIN))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void superAdminCanMaintainAnyCollege() throws Exception {
        mockMvc.perform(createRequest(SUPER_LOGIN, semProfileId, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isCreated());

        mockMvc.perform(patchRequest(SUPER_LOGIN, semProfileId, """
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "超管单位"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employerOrSchool").value("超管单位"));
    }

    @Test
    void invalidFieldsAreRejected() throws Exception {
        mockMvc.perform(createRequest(ADMIN_ISE_LOGIN, iseProfileId, """
                        {"destinationType": "EMPLOYED", "locationProvince": "江西省", "locationCity": "南昌市", "employerOrSchool": "   "}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("就业单位")));

        assertEquals(0, currentCount(iseProfileId));
    }

    @Test
    void deletedProfileCannotBeMaintained() throws Exception {
        jdbcTemplate.update(
                "UPDATE STUDENT_PROFILE SET deleted_at = NOW() WHERE student_no = ?",
                STUDENT_ISE_NO
        );

        mockMvc.perform(createRequest(ADMIN_ISE_LOGIN, iseProfileId, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void pendingSubmissionBlocksCreate() throws Exception {
        insertPending(iseProfileId);

        mockMvc.perform(createRequest(ADMIN_ISE_LOGIN, iseProfileId, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        assertEquals(0, currentCount(iseProfileId));
    }

    @Test
    void pendingSubmissionBlocksUpdateAndDelete() throws Exception {
        createCurrent(iseProfileId, "EMPLOYED", "示例科技公司");
        insertPending(iseProfileId);

        mockMvc.perform(patchRequest(ADMIN_ISE_LOGIN, iseProfileId, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        mockMvc.perform(delete("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(ADMIN_ISE_LOGIN))
                        .with(csrf()))
                .andExpect(status().isConflict());

        assertEquals("示例科技公司", jdbcTemplate.queryForObject(
                "SELECT employer_or_school FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                String.class,
                iseProfileId
        ));
        assertNull(jdbcTemplate.queryForObject(
                "SELECT deleted_at FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Object.class,
                iseProfileId
        ));
    }

    @Test
    void maintenanceIsAllowedAfterPendingResolved() throws Exception {
        createCurrent(iseProfileId, "EMPLOYED", "示例科技公司");
        Long pendingId = insertPending(iseProfileId);
        jdbcTemplate.update(
                "UPDATE DESTINATION_SUBMISSION SET status = 'RETURNED' WHERE id = ?",
                pendingId
        );

        mockMvc.perform(patchRequest(ADMIN_ISE_LOGIN, iseProfileId, """
                        {"destinationType": "UNEMPLOYED"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.destinationType").value("UNEMPLOYED"));
    }

    @Test
    void adminStateReportsPendingSubmission() throws Exception {
        Long pendingId = insertPending(iseProfileId);

        mockMvc.perform(get("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(ADMIN_ISE_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasPendingSubmission").value(true))
                .andExpect(jsonPath("$.data.pendingSubmissionId").value(pendingId.intValue()))
                .andExpect(jsonPath("$.data.currentDestination").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void studentCannotAccessAdminCurrentDestinationEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(STUDENT_ISE_NO)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/current-destinations/" + iseProfileId)
                        .session(login(STUDENT_ISE_NO))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"destinationType": "UNEMPLOYED"}
                                """))
                .andExpect(status().isForbidden());
    }

    private Long createCurrent(Long profileId, String type, String employer) throws Exception {
        mockMvc.perform(post("/api/admin/current-destinations/" + profileId)
                        .session(login(ADMIN_ISE_LOGIN))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"destinationType": "%s", "employerOrSchool": "%s"}
                                """.formatted(type, employer)))
                .andExpect(status().isCreated());
        return currentId(profileId);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder createRequest(
            String loginNo,
            Long profileId,
            String body
    ) throws Exception {
        return post("/api/admin/current-destinations/" + profileId)
                .session(login(loginNo))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder patchRequest(
            String loginNo,
            Long profileId,
            String body
    ) throws Exception {
        return patch("/api/admin/current-destinations/" + profileId)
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

    private Long insertStudent(String studentNo, Long collegeId, Long majorId) {
        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, 'STUDENT', NULL, TRUE)
                """,
                studentNo,
                passwordEncoder.encode(PASSWORD)
        );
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
                ) VALUES (?, '直接维护测试生', '男', '汉族', '江西省鹰潭市', '共青团员', ?, ?, 2022, ?, ?)
                """,
                studentNo,
                collegeId,
                majorId,
                LocalDate.now().minusDays(1),
                userId
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                Long.class,
                studentNo
        );
    }

    private Long insertPending(Long profileId) {
        jdbcTemplate.update(
                """
                INSERT INTO DESTINATION_SUBMISSION (student_profile_id, destination_type, status)
                VALUES (?, 'UNEMPLOYED', 'PENDING')
                """,
                profileId
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM DESTINATION_SUBMISSION WHERE student_profile_id = ? AND status = 'PENDING'",
                Long.class,
                profileId
        );
    }

    private Long currentId(Long profileId) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Long.class,
                profileId
        );
    }

    private int currentCount(Long profileId) {
        Integer value = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM CURRENT_DESTINATION WHERE student_profile_id = ?",
                Integer.class,
                profileId
        );
        return value == null ? 0 : value;
    }

    private void removeFixtures() {
        jdbcTemplate.update(
                """
                DELETE FROM CURRENT_DESTINATION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '983%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_SUBMISSION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '983%')
                """
        );
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '983%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-admin-dest-%' OR login_no LIKE '983%'"
        );
    }
}
