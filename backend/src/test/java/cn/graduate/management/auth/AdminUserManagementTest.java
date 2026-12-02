package cn.graduate.management.auth;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AdminUserManagementTest {

    private static final String SUPER_LOGIN = "handoff-adm-super";
    private static final String ADMIN_A = "handoff-adm-a";
    private static final String ADMIN_B = "handoff-adm-b";
    private static final String PASSWORD = "Password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long collegeAId;
    private Long collegeBId;
    private Long adminAId;
    private Long adminBId;

    @BeforeEach
    void prepare() {
        removeFixtures();
        collegeAId = jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = 'ISE'", Long.class);
        collegeBId = jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = 'SEM'", Long.class);

        insertUser(SUPER_LOGIN, "SUPER_ADMIN", null);
        insertUser(ADMIN_A, "ADMIN", collegeAId);
        insertUser(ADMIN_B, "ADMIN", collegeBId);
        adminAId = userId(ADMIN_A);
        adminBId = userId(ADMIN_B);
    }

    @AfterEach
    void cleanup() {
        removeFixtures();
    }

    @Test
    void listReturnsOnlyCollegeAdmins() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(get("/api/admin/users").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.loginNo == '" + ADMIN_A + "')]").exists())
                .andExpect(jsonPath("$.data[?(@.loginNo == '" + ADMIN_B + "')]").exists())
                .andExpect(jsonPath("$.data[?(@.loginNo == '" + SUPER_LOGIN + "')]").doesNotExist())
                .andExpect(jsonPath("$.data[0].collegeName").isNotEmpty());
    }

    @Test
    void detailReturnsSingleAdmin() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(get("/api/admin/users/" + adminAId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.loginNo").value(ADMIN_A))
                .andExpect(jsonPath("$.data.collegeId").value(collegeAId));
    }

    @Test
    void detailOfSuperAdminIsNotFound() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);
        Long superId = userId(SUPER_LOGIN);

        mockMvc.perform(get("/api/admin/users/" + superId).session(session))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/admin/users/" + superId).session(session).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateCollegeEnabledAndPassword() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        // 先改学院并重置密码（账号保持启用）
        mockMvc.perform(patch("/api/admin/users/" + adminAId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collegeId\":" + collegeBId + ",\"password\":\"NewPass123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.collegeId").value(collegeBId));

        login(ADMIN_A, PASSWORD, 401);
        login(ADMIN_A, "NewPass123!", 200);

        // 再停用账号
        mockMvc.perform(patch("/api/admin/users/" + adminAId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        assertFalse(jdbcTemplate.queryForObject(
                "SELECT enabled FROM SYS_USER WHERE id = ?", Boolean.class, adminAId),
                "停用后数据库应为 false");
        login(ADMIN_A, "NewPass123!", 401);
    }

    @Test
    void updateRejectsEmptyBody() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(patch("/api/admin/users/" + adminAId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminCanBeDeletedWhenNoImportBatch() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(delete("/api/admin/users/" + adminBId).session(session).with(csrf()))
                .andExpect(status().isOk());

        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SYS_USER WHERE id = ?", Integer.class, adminBId));
    }

    @Test
    void adminWithImportBatchCannotBeDeleted() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);
        jdbcTemplate.update(
                "INSERT INTO IMPORT_BATCH (admission_year, status, file_name, total_rows, created_by)"
                        + " VALUES (2050, 'SUCCEEDED', 'test.xlsx', 1, ?)",
                adminAId);

        mockMvc.perform(delete("/api/admin/users/" + adminAId).session(session).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("导入批次")));

        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SYS_USER WHERE id = ?", Integer.class, adminAId));
    }

    @Test
    void collegeAdminCannotManageAccounts() throws Exception {
        MockHttpSession session = login(ADMIN_A);

        mockMvc.perform(get("/api/admin/users").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/users/" + adminBId).session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/users/" + adminBId).session(session).with(csrf()))
                .andExpect(status().isForbidden());
    }

    private void insertUser(String loginNo, String role, Long collegeId) {
        jdbcTemplate.update(
                "INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)"
                        + " VALUES (?, ?, ?, ?, TRUE)",
                loginNo, passwordEncoder.encode(PASSWORD), role, collegeId);
    }

    private Long userId(String loginNo) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?", Long.class, loginNo);
    }

    private MockHttpSession login(String loginNo) throws Exception {
        return login(loginNo, PASSWORD, 200);
    }

    private MockHttpSession login(String loginNo, String password, int expectedStatus) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginNo\":\"" + loginNo + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().is(expectedStatus))
                .andReturn();
        return result.getResponse().getStatus() == 200
                ? (MockHttpSession) result.getRequest().getSession(false) : null;
    }

    private void removeFixtures() {
        jdbcTemplate.update("DELETE FROM IMPORT_BATCH WHERE admission_year = 2050");
        jdbcTemplate.update("DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-adm-%'");
    }
}