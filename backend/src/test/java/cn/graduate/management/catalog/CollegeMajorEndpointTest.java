package cn.graduate.management.catalog;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class CollegeMajorEndpointTest {

    private static final String SUPER_LOGIN = "handoff-catalog-super";
    private static final String ADMIN_LOGIN = "handoff-catalog-admin";
    private static final String ENABLED_COLLEGE = "HANDOFF-CATALOG-A";
    private static final String DISABLED_COLLEGE = "HANDOFF-CATALOG-B";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long enabledCollegeId;
    private Long disabledCollegeId;

    @BeforeEach
    void prepareCatalogAndAccounts() {
        removeFixtures();
        jdbcTemplate.update(
                "INSERT INTO COLLEGE (college_code, college_name, enabled) VALUES (?, ?, TRUE)",
                ENABLED_COLLEGE,
                "交接测试学院A"
        );
        jdbcTemplate.update(
                "INSERT INTO COLLEGE (college_code, college_name, enabled) VALUES (?, ?, FALSE)",
                DISABLED_COLLEGE,
                "交接测试学院B"
        );
        enabledCollegeId = findCollegeId(ENABLED_COLLEGE);
        disabledCollegeId = findCollegeId(DISABLED_COLLEGE);
        insertUser(SUPER_LOGIN, "SUPER_ADMIN", null);
        insertUser(ADMIN_LOGIN, "ADMIN", enabledCollegeId);
    }

    @AfterEach
    void removeTestData() {
        removeFixtures();
    }

    @Test
    void superAdminCreatesCollegeAndItsMajor() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);
        mockMvc.perform(post("/api/colleges")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "collegeCode": "HANDOFF-CATALOG-C",
                                  "collegeName": "交接测试学院C"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.collegeCode").value("HANDOFF-CATALOG-C"));

        Long createdCollegeId = findCollegeId("HANDOFF-CATALOG-C");
        mockMvc.perform(post("/api/majors")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "majorCode": "HANDOFF-CS",
                                  "majorName": "交接测试软件工程",
                                  "collegeId": %d
                                }
                                """.formatted(createdCollegeId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.collegeId").value(createdCollegeId))
                .andExpect(jsonPath("$.data.majorCode").value("HANDOFF-CS"));
    }

    @Test
    void collegeAdminCanReadTheWholeCollegeList() throws Exception {
        mockMvc.perform(get("/api/colleges").session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.collegeCode == 'HANDOFF-CATALOG-A')]").exists())
                .andExpect(jsonPath("$.data[?(@.collegeCode == 'HANDOFF-CATALOG-B')]").doesNotExist());
    }

    @Test
    void collegeAdminCannotIncludeDisabledCollegesOrWriteCatalogData() throws Exception {
        MockHttpSession session = login(ADMIN_LOGIN);
        mockMvc.perform(get("/api/colleges?includeDisabled=true").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(post("/api/colleges")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "collegeCode": "HANDOFF-CATALOG-C",
                                  "collegeName": "交接测试学院C"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void majorCannotBeCreatedUnderADisabledCollege() throws Exception {
        mockMvc.perform(post("/api/majors")
                        .session(login(SUPER_LOGIN))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "majorCode": "CS",
                                  "majorName": "软件工程",
                                  "collegeId": %d
                                }
                                """.formatted(disabledCollegeId)))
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

    private Long findCollegeId(String collegeCode) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = ?",
                Long.class,
                collegeCode
        );
    }

    private void insertUser(String loginNo, String role, Long collegeId) {
        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, ?, ?, TRUE)
                """,
                loginNo,
                passwordEncoder.encode("Password123!"),
                role,
                collegeId
        );
    }

    private void removeFixtures() {
        jdbcTemplate.update("DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-catalog-%'");
        jdbcTemplate.update(
                "DELETE FROM MAJOR WHERE college_id IN " +
                        "(SELECT id FROM COLLEGE WHERE college_code LIKE 'HANDOFF-CATALOG-%')"
        );
        jdbcTemplate.update("DELETE FROM COLLEGE WHERE college_code LIKE 'HANDOFF-CATALOG-%'");
    }
}
