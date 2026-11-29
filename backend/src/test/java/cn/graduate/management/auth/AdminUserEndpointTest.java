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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AdminUserEndpointTest {

    private static final String SUPER_LOGIN = "handoff-test-super";
    private static final String ADMIN_LOGIN = "handoff-test-admin";
    private static final String CREATED_LOGIN = "handoff-test-created";
    private static final String COLLEGE_CODE = "HANDOFF-TEST";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long collegeId;

    @BeforeEach
    void prepareAccountsAndCollege() {
        removeFixtures();
        jdbcTemplate.update(
                "INSERT INTO COLLEGE (college_code, college_name) VALUES (?, ?)",
                COLLEGE_CODE,
                "交接测试学院"
        );
        collegeId = jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = ?",
                Long.class,
                COLLEGE_CODE
        );
        insertUser(SUPER_LOGIN, "SUPER_ADMIN", null);
        insertUser(ADMIN_LOGIN, "ADMIN", collegeId);
    }

    @AfterEach
    void removeTestData() {
        removeFixtures();
    }

    @Test
    void superAdminCreatesAnAdminBoundToACollege() throws Exception {
        mockMvc.perform(post("/api/admin/users")
                        .session(login(SUPER_LOGIN))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "loginNo": "handoff-test-created",
                                  "password": "AdminPassword123!",
                                  "collegeId": %d
                                }
                                """.formatted(collegeId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.loginNo").value(CREATED_LOGIN))
                .andExpect(jsonPath("$.data.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.collegeId").value(collegeId));

        String passwordHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM SYS_USER WHERE login_no = ?",
                String.class,
                CREATED_LOGIN
        );
        org.junit.jupiter.api.Assertions.assertTrue(
                passwordEncoder.matches("AdminPassword123!", passwordHash)
        );
    }

    @Test
    void requestCannotPromoteCreatedAdminToSuperAdmin() throws Exception {
        mockMvc.perform(post("/api/admin/users")
                        .session(login(SUPER_LOGIN))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "loginNo": "handoff-test-created",
                                  "password": "AdminPassword123!",
                                  "collegeId": %d,
                                  "role": "SUPER_ADMIN"
                                }
                                """.formatted(collegeId)))
                .andExpect(status().isBadRequest());

        org.junit.jupiter.api.Assertions.assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM SYS_USER WHERE login_no = ?",
                        Integer.class,
                        CREATED_LOGIN
                )
        );
    }

    @Test
    void collegeAdminCannotCreateAnotherAccount() throws Exception {
        mockMvc.perform(post("/api/admin/users")
                        .session(login(ADMIN_LOGIN))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "loginNo": "handoff-test-created",
                                  "password": "AdminPassword123!",
                                  "collegeId": %d
                                }
                                """.formatted(collegeId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminAccountRequiresACollege() throws Exception {
        mockMvc.perform(post("/api/admin/users")
                        .session(login(SUPER_LOGIN))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "loginNo": "handoff-test-created",
                                  "password": "AdminPassword123!"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    private MockHttpSession login(String loginNo) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "loginNo": "%s",
                                  "password": "Password123!"
                                }
                                """.formatted(loginNo)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private void insertUser(String loginNo, String role, Long userCollegeId) {
        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, ?, ?, TRUE)
                """,
                loginNo,
                passwordEncoder.encode("Password123!"),
                role,
                userCollegeId
        );
    }

    private void removeFixtures() {
        jdbcTemplate.update("DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-test-%'");
        jdbcTemplate.update(
                "DELETE FROM MAJOR WHERE college_id IN " +
                        "(SELECT id FROM COLLEGE WHERE college_code = ?)",
                COLLEGE_CODE
        );
        jdbcTemplate.update("DELETE FROM COLLEGE WHERE college_code = ?", COLLEGE_CODE);
    }
}
