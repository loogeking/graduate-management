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

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class CatalogManagementTest {

    private static final String SUPER_LOGIN = "handoff-cat-super";
    private static final String ADMIN_LOGIN = "handoff-cat-admin";
    private static final String PASSWORD = "Password123!";
    private static final String COLLEGE_A = "HANDOFF-CAT-A";
    private static final String COLLEGE_B = "HANDOFF-CAT-B";
    private static final String COLLEGE_C = "HANDOFF-CAT-C";
    private static final String COLLEGE_D = "HANDOFF-CAT-D";
    private static final String COLLEGE_E = "HANDOFF-CAT-E";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long collegeAId;
    private Long collegeBId;
    private Long collegeCId;
    private Long collegeDId;
    private Long collegeEId;
    private Long majorAId;
    private Long majorBId;

    @BeforeEach
    void prepare() {
        removeFixtures();
        insertCollege(COLLEGE_A, "删除测试学院A");
        insertCollege(COLLEGE_B, "删除测试学院B");
        insertCollege(COLLEGE_C, "删除测试学院C");
        insertCollege(COLLEGE_D, "删除测试学院D");
        insertCollege(COLLEGE_E, "删除测试学院E");
        collegeAId = collegeId(COLLEGE_A);
        collegeBId = collegeId(COLLEGE_B);
        collegeCId = collegeId(COLLEGE_C);
        collegeDId = collegeId(COLLEGE_D);
        collegeEId = collegeId(COLLEGE_E);

        jdbcTemplate.update(
                "INSERT INTO MAJOR (major_code, major_name, college_id, enabled) VALUES ('MA', '甲专业', ?, TRUE)",
                collegeAId);
        jdbcTemplate.update(
                "INSERT INTO MAJOR (major_code, major_name, college_id, enabled) VALUES ('MB', '乙专业', ?, TRUE)",
                collegeBId);
        majorAId = majorId("MA");
        majorBId = majorId("MB");

        insertUser(SUPER_LOGIN, "SUPER_ADMIN", null);
        insertUser(ADMIN_LOGIN, "ADMIN", collegeAId);
        insertUser("handoff-cat-admin2", "ADMIN", collegeEId);

        // 给 B 学院的专业挂一份学生档案，用于验证「有学生时不能删」
        jdbcTemplate.update(
                "INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)"
                        + " VALUES ('7700000000001', 'x', 'STUDENT', NULL, TRUE)");
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = '7700000000001'", Long.class);
        jdbcTemplate.update(
                """
                INSERT INTO STUDENT_PROFILE (
                    student_no, student_name, gender, ethnicity, native_place, political_status,
                    college_id, major_id, admission_year, graduation_date, user_id
                ) VALUES ('7700000000001', '测试生', '男', '汉族', '江西省鹰潭市', '群众', ?, ?, 2022, '2026-06-30', ?)
                """,
                collegeBId, majorBId, userId);

        // D 学院没有专业，但有一份档案（专业借用 B 的），用于验证「有学生时不能删学院」
        jdbcTemplate.update(
                "INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)"
                        + " VALUES ('7700000000002', 'x', 'STUDENT', NULL, TRUE)");
        Long secondUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = '7700000000002'", Long.class);
        jdbcTemplate.update(
                """
                INSERT INTO STUDENT_PROFILE (
                    student_no, student_name, gender, ethnicity, native_place, political_status,
                    college_id, major_id, admission_year, graduation_date, user_id
                ) VALUES ('7700000000002', '测试生二', '女', '汉族', '江西省鹰潭市', '群众', ?, ?, 2022, '2026-06-30', ?)
                """,
                collegeDId, majorBId, secondUserId);
    }

    @AfterEach
    void cleanup() {
        removeFixtures();
    }

    @Test
    void majorNameMustBeUniqueAcrossColleges() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(post("/api/majors").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"majorCode\":\"MX\",\"majorName\":\"甲专业\",\"collegeId\":"
                                + collegeBId + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("专业名称")));

        assertEquals(0, count("SELECT COUNT(*) FROM MAJOR WHERE major_code = 'MX'"));
    }

    @Test
    void majorCodeMustBeUniqueAcrossColleges() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        // MA 已属于学院 A，在学院 B 下再用同一编号应被拒绝
        mockMvc.perform(post("/api/majors").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"majorCode\":\"MA\",\"majorName\":\"跨院同编号\",\"collegeId\":"
                                + collegeBId + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("专业编号")));

        assertEquals(0, count("SELECT COUNT(*) FROM MAJOR WHERE college_id = ? AND major_code = 'MA'",
                collegeBId));
    }

    @Test
    void duplicateCollegeCodeOrNameReportsWhichField() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(post("/api/colleges").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collegeCode\":\"" + COLLEGE_A + "\",\"collegeName\":\"另一个名称\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"))
                .andExpect(jsonPath("$.message").value(containsString("学院编号")));

        mockMvc.perform(post("/api/colleges").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collegeCode\":\"HANDOFF-CAT-X\",\"collegeName\":\"删除测试学院A\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("学院名称")));
    }

    @Test
    void duplicateMajorCodeOrNameReportsWhichField() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(post("/api/majors").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"majorCode\":\"MA\",\"majorName\":\"另一个专业\",\"collegeId\":" + collegeAId + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("专业编号")));

        mockMvc.perform(post("/api/majors").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"majorCode\":\"MX\",\"majorName\":\"甲专业\",\"collegeId\":" + collegeAId + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("专业名称")));
    }

    @Test
    void collegeWithBoundAdminCannotBeDeleted() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(delete("/api/colleges/" + collegeEId).session(session).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("管理员账号")));

        assertEquals(1, count("SELECT COUNT(*) FROM COLLEGE WHERE id = ?", collegeEId));
    }

    @Test
    void detailEndpointsReturnCatalogData() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(get("/api/colleges/" + collegeAId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.collegeCode").value(COLLEGE_A));

        mockMvc.perform(get("/api/majors/" + majorAId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.majorCode").value("MA"))
                .andExpect(jsonPath("$.data.collegeId").value(collegeAId));
    }

    @Test
    void unusedCollegeCanBeDeleted() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(delete("/api/colleges/" + collegeCId).session(session).with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/colleges/" + collegeCId).session(session))
                .andExpect(status().isNotFound());
    }

    @Test
    void collegeWithMajorsCannotBeDeleted() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(delete("/api/colleges/" + collegeAId).session(session).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        assertEquals(1, count("SELECT COUNT(*) FROM COLLEGE WHERE id = ?", collegeAId));
    }

    @Test
    void collegeWithStudentsCannotBeDeleted() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(delete("/api/colleges/" + collegeDId).session(session).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void majorWithStudentsCannotBeDeleted() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(delete("/api/majors/" + majorBId).session(session).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));
    }

    @Test
    void unusedMajorCanBeDeleted() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(delete("/api/majors/" + majorAId).session(session).with(csrf()))
                .andExpect(status().isOk());

        assertEquals(0, count("SELECT COUNT(*) FROM MAJOR WHERE id = ?", majorAId));
    }

    @Test
    void collegeAdminCannotDeleteCatalog() throws Exception {
        MockHttpSession session = login(ADMIN_LOGIN);

        mockMvc.perform(delete("/api/colleges/" + collegeCId).session(session).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/majors/" + majorAId).session(session).with(csrf()))
                .andExpect(status().isForbidden());

        assertEquals(1, count("SELECT COUNT(*) FROM COLLEGE WHERE id = ?", collegeCId));
    }

    @Test
    void deletingMissingRecordReturnsNotFound() throws Exception {
        MockHttpSession session = login(SUPER_LOGIN);

        mockMvc.perform(delete("/api/colleges/99999999").session(session).with(csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/majors/99999999").session(session).with(csrf()))
                .andExpect(status().isNotFound());
    }

    private void insertCollege(String code, String name) {
        jdbcTemplate.update(
                "INSERT INTO COLLEGE (college_code, college_name, enabled) VALUES (?, ?, TRUE)",
                code, name);
    }

    private void insertUser(String loginNo, String role, Long collegeId) {
        jdbcTemplate.update(
                "INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)"
                        + " VALUES (?, ?, ?, ?, TRUE)",
                loginNo, passwordEncoder.encode(PASSWORD), role, collegeId);
    }

    private MockHttpSession login(String loginNo) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginNo\":\"" + loginNo + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private Long collegeId(String code) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = ?", Long.class, code);
    }

    private Long majorId(String code) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM MAJOR WHERE major_code = ?", Long.class, code);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private void removeFixtures() {
        jdbcTemplate.update(
                "DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '7700%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE '7700%' OR login_no LIKE 'handoff-cat-%'");
        jdbcTemplate.update(
                "DELETE FROM MAJOR WHERE college_id IN "
                        + "(SELECT id FROM COLLEGE WHERE college_code LIKE 'HANDOFF-CAT-%')");
        jdbcTemplate.update("DELETE FROM COLLEGE WHERE college_code LIKE 'HANDOFF-CAT-%'");
    }
}