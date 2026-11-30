package cn.graduate.management.student;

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

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
class StudentProfileEndpointTest {

    private static final String SUPER_LOGIN = "handoff-prof-super";
    private static final String ADMIN_A_LOGIN = "handoff-prof-a";
    private static final String ADMIN_B_LOGIN = "handoff-prof-b";
    private static final String STUDENT_NO = "9900000000001";
    private static final String STUDENT_PASSWORD = "Init1234!";
    private static final String COLLEGE_A = "HANDOFF-PROF-A";
    private static final String COLLEGE_B = "HANDOFF-PROF-B";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long collegeAId;
    private Long collegeBId;
    private Long majorAId;
    private Long majorBId;

    @BeforeEach
    void prepareCatalogAndAccounts() {
        removeFixtures();

        jdbcTemplate.update(
                "INSERT INTO COLLEGE (college_code, college_name, enabled) VALUES (?, ?, TRUE)",
                COLLEGE_A, "交接测试档案学院A"
        );
        jdbcTemplate.update(
                "INSERT INTO COLLEGE (college_code, college_name, enabled) VALUES (?, ?, TRUE)",
                COLLEGE_B, "交接测试档案学院B"
        );
        collegeAId = findCollegeId(COLLEGE_A);
        collegeBId = findCollegeId(COLLEGE_B);

        jdbcTemplate.update(
                "INSERT INTO MAJOR (major_code, major_name, college_id, enabled) VALUES (?, ?, ?, TRUE)",
                "CSP-A", "交接测试专业A", collegeAId
        );
        jdbcTemplate.update(
                "INSERT INTO MAJOR (major_code, major_name, college_id, enabled) VALUES (?, ?, ?, TRUE)",
                "CSP-B", "交接测试专业B", collegeBId
        );
        majorAId = findMajorId("CSP-A");
        majorBId = findMajorId("CSP-B");

        insertUser(SUPER_LOGIN, "SUPER_ADMIN", null);
        insertUser(ADMIN_A_LOGIN, "ADMIN", collegeAId);
        insertUser(ADMIN_B_LOGIN, "ADMIN", collegeBId);
    }

    @AfterEach
    void removeTestData() {
        removeFixtures();
    }

    @Test
    void adminCreatesProfileAndStudentCanSeeOwnProfile() throws Exception {
        MockHttpSession adminSession = login(ADMIN_A_LOGIN, "Password123!");

        mockMvc.perform(post("/api/admin/student-profiles")
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload(STUDENT_NO, collegeAId, majorAId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.studentNo").value(STUDENT_NO));

        assertEquals(1, countProfiles(STUDENT_NO));
        String passwordHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM SYS_USER WHERE login_no = ?",
                String.class,
                STUDENT_NO
        );
        assertNotEquals(STUDENT_PASSWORD, passwordHash);
        assertTrue(passwordEncoder.matches(STUDENT_PASSWORD, passwordHash),
                "学生应能使用名册原密码登录");
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM STUDENT_PROFILE WHERE student_no = ? AND import_batch_id IS NOT NULL",
                Integer.class,
                STUDENT_NO
        ), "单条补录的 import_batch_id 必须为空");

        MockHttpSession studentSession = login(STUDENT_NO, STUDENT_PASSWORD);
        mockMvc.perform(get("/api/me/profile").session(studentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentNo").value(STUDENT_NO))
                .andExpect(jsonPath("$.data.collegeName").value("交接测试档案学院A"));
    }

    @Test
    void duplicateStudentNoIsRejected() throws Exception {
        MockHttpSession adminSession = login(ADMIN_A_LOGIN, "Password123!");
        createProfile(adminSession, STUDENT_NO, collegeAId, majorAId);

        mockMvc.perform(post("/api/admin/student-profiles")
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload(STUDENT_NO, collegeAId, majorAId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_CONFLICT"));

        assertEquals(1, countProfiles(STUDENT_NO));
    }

    @Test
    void weakPasswordIsRejected() throws Exception {
        MockHttpSession adminSession = login(ADMIN_A_LOGIN, "Password123!");
        String payload = """
                {
                  "studentNo": "%s",
                  "studentName": "测试学生",
                  "gender": "男",
                  "ethnicity": "汉族",
                  "nativePlace": "浙江省杭州市",
                  "politicalStatus": "共青团员",
                  "collegeId": %d,
                  "majorId": %d,
                  "admissionYear": 2022,
                  "graduationDate": "2026-06-30",
                  "initialPassword": "abcdefgh"
                }
                """.formatted(STUDENT_NO, collegeAId, majorAId);

        mockMvc.perform(post("/api/admin/student-profiles")
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        assertEquals(0, countProfiles(STUDENT_NO));
    }

    @Test
    void majorMustBelongToTheChosenCollege() throws Exception {
        MockHttpSession adminSession = login(ADMIN_A_LOGIN, "Password123!");

        mockMvc.perform(post("/api/admin/student-profiles")
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload(STUDENT_NO, collegeAId, majorBId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        assertEquals(0, countProfiles(STUDENT_NO));
    }

    @Test
    void adminCannotWriteAnotherCollege() throws Exception {
        MockHttpSession adminASession = login(ADMIN_A_LOGIN, "Password123!");

        mockMvc.perform(post("/api/admin/student-profiles")
                        .session(adminASession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload(STUDENT_NO, collegeBId, majorBId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        assertEquals(0, countProfiles(STUDENT_NO));

        MockHttpSession superSession = login(SUPER_LOGIN, "Password123!");
        createProfile(superSession, STUDENT_NO, collegeBId, majorBId);
        assertEquals(1, countProfiles(STUDENT_NO));

        Long profileId = profileId(STUDENT_NO);
        mockMvc.perform(patch("/api/admin/student-profiles/" + profileId)
                        .session(adminASession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentName\":\"越权改名\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void patchUpdatesEditableFieldsAndRejectsEmptyBody() throws Exception {
        MockHttpSession adminSession = login(ADMIN_A_LOGIN, "Password123!");
        createProfile(adminSession, STUDENT_NO, collegeAId, majorAId);
        Long profileId = profileId(STUDENT_NO);

        mockMvc.perform(patch("/api/admin/student-profiles/" + profileId)
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nativePlace": "江苏省南京市",
                                  "graduationDate": "2027-06-30"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nativePlace").value("江苏省南京市"))
                .andExpect(jsonPath("$.data.graduationDate").value("2027-06-30"));

        mockMvc.perform(patch("/api/admin/student-profiles/" + profileId)
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void deleteMarksProfileDeletedAndDisablesAccount() throws Exception {
        MockHttpSession adminSession = login(ADMIN_A_LOGIN, "Password123!");
        createProfile(adminSession, STUDENT_NO, collegeAId, majorAId);
        Long profileId = profileId(STUDENT_NO);
        MockHttpSession studentSession = login(STUDENT_NO, STUDENT_PASSWORD);

        mockMvc.perform(delete("/api/admin/student-profiles/" + profileId)
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk());

        assertTrue(jdbcTemplate.queryForObject(
                "SELECT deleted_at IS NOT NULL FROM STUDENT_PROFILE WHERE id = ?",
                Boolean.class,
                profileId
        ));
        assertFalse(jdbcTemplate.queryForObject(
                "SELECT enabled FROM SYS_USER WHERE login_no = ?",
                Boolean.class,
                STUDENT_NO
        ));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM STUDENT_PROFILE WHERE id = ? AND deleted_at IS NULL",
                Integer.class,
                profileId
        ), "常规查询应排除已删除档案");

        mockMvc.perform(get("/api/me/profile").session(studentSession))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/admin/student-profiles/" + profileId)
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void studentsCannotUseTheAdminProfileApi() throws Exception {
        MockHttpSession adminSession = login(ADMIN_A_LOGIN, "Password123!");
        createProfile(adminSession, STUDENT_NO, collegeAId, majorAId);
        MockHttpSession studentSession = login(STUDENT_NO, STUDENT_PASSWORD);

        mockMvc.perform(get("/api/admin/student-profiles").session(studentSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void deletedStudentNumberCanBeCreatedAgain() throws Exception {
        MockHttpSession adminSession = login(ADMIN_A_LOGIN, "Password123!");
        createProfile(adminSession, STUDENT_NO, collegeAId, majorAId);
        Long profileId = profileId(STUDENT_NO);

        mockMvc.perform(delete("/api/admin/student-profiles/" + profileId)
                        .session(adminSession)
                        .with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/student-profiles")
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload(STUDENT_NO, collegeAId, majorAId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.studentNo").value(STUDENT_NO));

        assertEquals(1, countProfiles(STUDENT_NO), "复活应复用原档案，而不是新增一条");
        assertEquals(profileId, profileId(STUDENT_NO));
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT deleted_at IS NULL FROM STUDENT_PROFILE WHERE id = ?",
                Boolean.class,
                profileId
        ), "复活后 deleted_at 必须清空");
        assertTrue(jdbcTemplate.queryForObject(
                "SELECT enabled FROM SYS_USER WHERE login_no = ?",
                Boolean.class,
                STUDENT_NO
        ), "复活后账号必须重新启用");

        login(STUDENT_NO, STUDENT_PASSWORD);
    }

    @Test
    void studentNameMustBeChineseCharacters() throws Exception {
        MockHttpSession adminSession = login(ADMIN_A_LOGIN, "Password123!");

        for (String invalidName : List.of("Tom", "张3", "张 三", "张", "·张三", "张三·", "张··三")) {
            String payload = """
                    {
                      "studentNo": "9900000000002",
                      "studentName": "%s",
                      "gender": "男",
                      "ethnicity": "汉族",
                      "nativePlace": "浙江省杭州市",
                      "politicalStatus": "共青团员",
                      "collegeId": %d,
                      "majorId": %d,
                      "admissionYear": 2022,
                      "graduationDate": "2026-06-30",
                      "initialPassword": "Init1234!"
                    }
                    """.formatted(invalidName, collegeAId, majorAId);

            mockMvc.perform(post("/api/admin/student-profiles")
                            .session(adminSession)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }

        assertEquals(0, countProfiles("9900000000002"));

        // 少数民族姓名允许用间隔号分隔
        mockMvc.perform(post("/api/admin/student-profiles")
                        .session(adminSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentNo": "9900000000003",
                                  "studentName": "阿依古丽·买买提",
                                  "gender": "女",
                                  "ethnicity": "维吾尔族",
                                  "nativePlace": "新疆维吾尔自治区乌鲁木齐市",
                                  "politicalStatus": "共青团员",
                                  "collegeId": %d,
                                  "majorId": %d,
                                  "admissionYear": 2022,
                                  "graduationDate": "2026-06-30",
                                  "initialPassword": "Init1234!"
                                }
                                """.formatted(collegeAId, majorAId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.studentNo").value("9900000000003"));

        assertEquals(1, countProfiles("9900000000003"));
    }

    private void createProfile(
            MockHttpSession session,
            String studentNo,
            Long collegeId,
            Long majorId
    ) throws Exception {
        mockMvc.perform(post("/api/admin/student-profiles")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload(studentNo, collegeId, majorId)))
                .andExpect(status().isCreated());
    }

    private String createPayload(String studentNo, Long collegeId, Long majorId) {
        return """
                {
                  "studentNo": "%s",
                  "studentName": "测试学生",
                  "gender": "男",
                  "ethnicity": "汉族",
                  "nativePlace": "浙江省杭州市",
                  "politicalStatus": "共青团员",
                  "collegeId": %d,
                  "majorId": %d,
                  "admissionYear": 2022,
                  "graduationDate": "2026-06-30",
                  "initialPassword": "%s"
                }
                """.formatted(studentNo, collegeId, majorId, STUDENT_PASSWORD);
    }

    private MockHttpSession login(String loginNo, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "loginNo": "%s",
                                  "password": "%s"
                                }
                                """.formatted(loginNo, password)))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private int countProfiles(String studentNo) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM STUDENT_PROFILE WHERE student_no = ?",
                Integer.class,
                studentNo
        );
        return count == null ? 0 : count;
    }

    private Long profileId(String studentNo) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                Long.class,
                studentNo
        );
    }

    private Long findCollegeId(String collegeCode) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = ?",
                Long.class,
                collegeCode
        );
    }

    private Long findMajorId(String majorCode) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM MAJOR WHERE major_code = ?",
                Long.class,
                majorCode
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
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '9900%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE '9900%' OR login_no LIKE 'handoff-prof-%'"
        );
        jdbcTemplate.update(
                "DELETE FROM MAJOR WHERE college_id IN " +
                        "(SELECT id FROM COLLEGE WHERE college_code LIKE 'HANDOFF-PROF-%')"
        );
        jdbcTemplate.update("DELETE FROM COLLEGE WHERE college_code LIKE 'HANDOFF-PROF-%'");
    }
}