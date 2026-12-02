package cn.graduate.management.common;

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

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 错误提示是否足够精确。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ErrorMessageTest {

    private static final String LOGIN = "handoff-err-super";
    private static final String PASSWORD = "Password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession superSession() throws Exception {
        jdbcTemplate.update("DELETE FROM SYS_USER WHERE login_no = ?", LOGIN);
        jdbcTemplate.update(
                "INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)"
                        + " VALUES (?, ?, 'SUPER_ADMIN', NULL, TRUE)",
                LOGIN, passwordEncoder.encode(PASSWORD));
        MvcResult result = mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginNo\":\"" + LOGIN + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void wrongPasswordTellsTheUserCredentialsAreWrong() throws Exception {
        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginNo\":\"" + LOGIN + "\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(containsString("账号或密码错误")));
    }

    @Test
    void fieldValidationNamesTheFieldAndReason() throws Exception {
        MockHttpSession session = superSession();

        mockMvc.perform(post("/api/colleges").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collegeCode\":\"\",\"collegeName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(containsString("学院编号")))
                .andExpect(jsonPath("$.message").value(containsString("不能为空")))
                .andExpect(jsonPath("$.data.errors[0].field").exists());
    }

    @Test
    void unknownEndpointReturnsNotFoundInsteadOfServerError() throws Exception {
        MockHttpSession session = superSession();

        mockMvc.perform(get("/api/not-exists").session(session))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value(containsString("接口不存在")));
    }

    @Test
    void wrongMethodReturnsMethodNotAllowed() throws Exception {
        MockHttpSession session = superSession();

        mockMvc.perform(delete("/api/health").session(session).with(csrf()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").value(containsString("DELETE")));
    }

    @Test
    void badPathParameterReportsWhichParameter() throws Exception {
        MockHttpSession session = superSession();

        mockMvc.perform(get("/api/colleges/abc").session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("id")));
    }
}