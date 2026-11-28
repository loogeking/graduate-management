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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AuthEndpointTest {

    private static final String LOGIN_NO = "test-super";
    private static final String PASSWORD = "Password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createTestUser() {
        jdbcTemplate.update("DELETE FROM SYS_USER WHERE login_no = ?", LOGIN_NO);
        jdbcTemplate.update("""
                INSERT INTO SYS_USER
                    (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, 'SUPER_ADMIN', NULL, TRUE)
                """,
                LOGIN_NO,
                new BCryptPasswordEncoder().encode(PASSWORD)
        );
    }

    @AfterEach
    void deleteTestUser() {
        jdbcTemplate.update("DELETE FROM SYS_USER WHERE login_no = ?", LOGIN_NO);
    }

    @Test
    void validCredentialsReturnSuperAdminIdentity() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "loginNo": "test-super",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.loginNo").value(LOGIN_NO))
                .andExpect(jsonPath("$.data.role").value("SUPER_ADMIN"));
    }

    @Test
    void loginWithoutCsrfTokenReturnsCsrfSpecificError() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "loginNo": "test-super",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value("请求校验失败，请刷新页面后重试"));
    }

    @Test
    void currentSessionReturnsTheAuthenticatedIdentity() throws Exception {
        MvcResult loginResult = login();
        MockHttpSession session =
                (MockHttpSession) loginResult.getRequest().getSession(false);

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.loginNo").value(LOGIN_NO))
                .andExpect(jsonPath("$.data.role").value("SUPER_ADMIN"));
    }

    @Test
    void logoutInvalidatesTheCurrentSession() throws Exception {
        MvcResult loginResult = login();
        MockHttpSession session =
                (MockHttpSession) loginResult.getRequest().getSession(false);

        mockMvc.perform(post("/api/auth/logout").with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"));

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }
    @Test
    void wrongPasswordIsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "loginNo": "test-super",
                              "password": "WrongPassword!"
                            }
                            """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }
    @Test
    void unknownLoginNoIsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "loginNo": "missing-user",
                              "password": "Password123!"
                            }
                            """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"))
                .andExpect(jsonPath("$.message").value("认证失败或登录状态已失效"));
    }
    @Test
    void disabledAccountCannotLogin() throws Exception {
        jdbcTemplate.update(
                "UPDATE SYS_USER SET enabled = FALSE WHERE login_no = ?",
                LOGIN_NO
        );

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "loginNo": "test-super",
                              "password": "Password123!"
                            }
                            """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }
    @Test
    void disabledAccountCannotUseExistingSession() throws Exception {
        MvcResult loginResult = login();

        MockHttpSession session =
                (MockHttpSession) loginResult.getRequest().getSession(false);

        jdbcTemplate.update(
                "UPDATE SYS_USER SET enabled = FALSE WHERE login_no = ?",
                LOGIN_NO
        );

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    private MvcResult login() throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "loginNo": "test-super",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
    }
}
