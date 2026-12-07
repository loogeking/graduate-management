package cn.graduate.management.statistics;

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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 分类统计（D-STATS）：四类口径、分组、合计守恒、删除联动和权限。
 *
 * <p>本机库里可能有其他成员导入的真实名册，因此自建专属学院和专业，
 * 学号统一使用 993 开头的虚构值，所有断言都限定在自己的学院内。</p>
 *
 * <p>造数结构（学院甲）：</p>
 * <ul>
 *   <li>专业一 / 2025 年：就业 5、升学 1、未就业 1、待确认 1，共 8 人；
 *       另有「尚未毕业」1 人和「档案已删除」1 人，都不应计入</li>
 *   <li>专业二 / 2024 年：就业 1 人</li>
 * </ul>
 * <p>学院乙：就业 1 人、「从未提交去向」1 人、「去向被逻辑删除」1 人，共 3 人。</p>
 *
 * <p>入学届一律故意填成 2010，用来验证统计取的是毕业日期的年份（D-13）。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class DestinationStatisticsEndpointTest {

    private static final String PASSWORD = "Password123!";
    private static final String COLLEGE_A_CODE = "DSTA";
    private static final String COLLEGE_B_CODE = "DSTB";
    private static final String COLLEGE_A_NAME = "统计测试学院甲";
    private static final String COLLEGE_B_NAME = "统计测试学院乙";
    private static final String MAJOR_A1_CODE = "DSTM1";
    private static final String MAJOR_A1_NAME = "统计测试专业一";
    private static final String MAJOR_A2_CODE = "DSTM2";
    private static final String MAJOR_A2_NAME = "统计测试专业二";
    private static final String MAJOR_B1_CODE = "DSTM3";
    private static final String MAJOR_B1_NAME = "统计测试专业三";
    private static final String ADMIN_LOGIN = "handoff-stats-admin";
    private static final String SUPER_LOGIN = "handoff-stats-super";
    private static final String STUDENT_LOGIN = "handoff-stats-e1";

    private static final LocalDate GRADUATED_2025 = LocalDate.of(2025, 6, 30);
    private static final LocalDate GRADUATED_2024 = LocalDate.of(2024, 6, 30);
    private static final LocalDate NOT_YET_GRADUATED = LocalDate.now().plusYears(1);
    private static final int DELIBERATE_ADMISSION_YEAR = 2010;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long collegeAId;
    private Long collegeBId;
    private Long majorA1Id;

    @BeforeEach
    void prepareFixtures() {
        removeFixtures();
        collegeAId = insertCollege(COLLEGE_A_CODE, COLLEGE_A_NAME);
        collegeBId = insertCollege(COLLEGE_B_CODE, COLLEGE_B_NAME);
        majorA1Id = insertMajor(MAJOR_A1_CODE, MAJOR_A1_NAME, collegeAId);
        Long majorA2Id = insertMajor(MAJOR_A2_CODE, MAJOR_A2_NAME, collegeAId);
        Long majorB1Id = insertMajor(MAJOR_B1_CODE, MAJOR_B1_NAME, collegeBId);

        insertUser(ADMIN_LOGIN, "ADMIN", collegeAId);
        insertUser(SUPER_LOGIN, "SUPER_ADMIN", null);

        // 专业一 / 2025：就业 5、升学 1、未就业 1、待确认 1。
        for (int index = 1; index <= 5; index++) {
            String studentNo = studentNo(index);
            insertStudent("handoff-stats-e" + index, studentNo, collegeAId, majorA1Id,
                    DELIBERATE_ADMISSION_YEAR, GRADUATED_2025, false);
            insertCurrentDestination(studentNo, "EMPLOYED", "统计测试公司甲", false);
        }
        insertStudent("handoff-stats-f1", studentNo(6), collegeAId, majorA1Id,
                DELIBERATE_ADMISSION_YEAR, GRADUATED_2025, false);
        insertCurrentDestination(studentNo(6), "FURTHER_STUDY", "统计测试大学", false);

        insertStudent("handoff-stats-u1", studentNo(7), collegeAId, majorA1Id,
                DELIBERATE_ADMISSION_YEAR, GRADUATED_2025, false);
        insertCurrentDestination(studentNo(7), "UNEMPLOYED", null, false);

        // 已毕业但没有当前去向：待确认。
        insertStudent("handoff-stats-n1", studentNo(8), collegeAId, majorA1Id,
                DELIBERATE_ADMISSION_YEAR, GRADUATED_2025, false);

        // 毕业日期在未来：即使有当前去向也不计入（D-10）。
        insertStudent("handoff-stats-x1", studentNo(10), collegeAId, majorA1Id,
                DELIBERATE_ADMISSION_YEAR, NOT_YET_GRADUATED, false);
        insertCurrentDestination(studentNo(10), "EMPLOYED", "未来公司", false);

        // 档案已逻辑删除：即使仍保留当前去向也不计入（D-14）。
        insertStudent("handoff-stats-d1", studentNo(11), collegeAId, majorA1Id,
                DELIBERATE_ADMISSION_YEAR, GRADUATED_2025, true);
        insertCurrentDestination(studentNo(11), "EMPLOYED", "已删除公司", false);

        // 专业二 / 2024：就业 1。
        insertStudent("handoff-stats-e21", studentNo(21), collegeAId, majorA2Id,
                DELIBERATE_ADMISSION_YEAR, GRADUATED_2024, false);
        insertCurrentDestination(studentNo(21), "EMPLOYED", "统计测试公司乙", false);

        // 学院乙：就业 1、从未提交 1、去向被逻辑删除 1。
        insertStudent("handoff-stats-b1", studentNo(31), collegeBId, majorB1Id,
                DELIBERATE_ADMISSION_YEAR, GRADUATED_2025, false);
        insertCurrentDestination(studentNo(31), "EMPLOYED", "统计测试公司丙", false);
        insertStudent("handoff-stats-b2", studentNo(32), collegeBId, majorB1Id,
                DELIBERATE_ADMISSION_YEAR, GRADUATED_2025, false);
        insertStudent("handoff-stats-b3", studentNo(33), collegeBId, majorB1Id,
                DELIBERATE_ADMISSION_YEAR, GRADUATED_2025, false);
        insertCurrentDestination(studentNo(33), "FURTHER_STUDY", "已删除去向大学", true);
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void summarizesFourCategoriesAndKeepsTotalConsistent() throws Exception {
        mockMvc.perform(get("/api/admin/statistics/destinations")
                        .param("collegeId", collegeAId.toString())
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                // 学院甲：专业一 8 人 + 专业二 1 人；未毕业和已删档案各 1 人不计入。
                .andExpect(jsonPath("$.data.totalStudents").value(9))
                .andExpect(jsonPath("$.data.summary.employed").value(6))
                .andExpect(jsonPath("$.data.summary.furtherStudy").value(1))
                .andExpect(jsonPath("$.data.summary.unemployed").value(1))
                .andExpect(jsonPath("$.data.summary.unconfirmed").value(1))
                .andExpect(jsonPath("$.data.summary.total").value(9))
                .andExpect(jsonPath("$.data.groups.length()").value(2))
                // 分组按学院、专业名称升序：专业一在前，专业二在后。
                .andExpect(jsonPath("$.data.groups[0].collegeName").value(COLLEGE_A_NAME))
                .andExpect(jsonPath("$.data.groups[0].majorName").value(MAJOR_A1_NAME))
                .andExpect(jsonPath("$.data.groups[0].graduationYear").value(2025))
                .andExpect(jsonPath("$.data.groups[0].counts.employed").value(5))
                .andExpect(jsonPath("$.data.groups[0].counts.furtherStudy").value(1))
                .andExpect(jsonPath("$.data.groups[0].counts.unemployed").value(1))
                .andExpect(jsonPath("$.data.groups[0].counts.unconfirmed").value(1))
                .andExpect(jsonPath("$.data.groups[0].counts.total").value(8))
                .andExpect(jsonPath("$.data.groups[1].majorName").value(MAJOR_A2_NAME))
                .andExpect(jsonPath("$.data.groups[1].graduationYear").value(2024))
                .andExpect(jsonPath("$.data.groups[1].counts.employed").value(1))
                .andExpect(jsonPath("$.data.groups[1].counts.total").value(1))
                // D-13：年份来自毕业日期，响应里不出现入学届；D-02 式的字段收敛也不返回学生个体。
                .andExpect(jsonPath("$.data.groups[0].admissionYear").doesNotExist())
                .andExpect(jsonPath("$.data.groups[0].studentNo").doesNotExist())
                .andExpect(jsonPath("$.data.groups[0].studentName").doesNotExist());
    }

    @Test
    void countsLogicallyDeletedDestinationAsUnconfirmed() throws Exception {
        // 学院乙：就业 1，另外两人（从未提交 / 去向已被逻辑删除）都计入待确认。
        mockMvc.perform(get("/api/admin/statistics/destinations")
                        .param("collegeId", collegeBId.toString())
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStudents").value(3))
                .andExpect(jsonPath("$.data.summary.employed").value(1))
                .andExpect(jsonPath("$.data.summary.furtherStudy").value(0))
                .andExpect(jsonPath("$.data.summary.unconfirmed").value(2))
                .andExpect(jsonPath("$.data.summary.total").value(3))
                .andExpect(jsonPath("$.data.groups.length()").value(1))
                .andExpect(jsonPath("$.data.groups[0].counts.unconfirmed").value(2))
                .andExpect(jsonPath("$.data.groups[0].counts.total").value(3));
    }

    @Test
    void filtersByMajorAndGraduationYear() throws Exception {
        mockMvc.perform(get("/api/admin/statistics/destinations")
                        .param("majorId", majorA1Id.toString())
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStudents").value(8))
                .andExpect(jsonPath("$.data.groups.length()").value(1));

        mockMvc.perform(get("/api/admin/statistics/destinations")
                        .param("collegeId", collegeAId.toString())
                        .param("graduationYear", "2024")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStudents").value(1))
                .andExpect(jsonPath("$.data.groups[0].graduationYear").value(2024));

        mockMvc.perform(get("/api/admin/statistics/destinations")
                        .param("collegeId", collegeAId.toString())
                        .param("graduationYear", "2025")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStudents").value(8))
                .andExpect(jsonPath("$.data.groups.length()").value(1));
    }

    @Test
    void deletingDestinationMovesStudentToUnconfirmedAndDeletingProfileRemovesThem() throws Exception {
        mockMvc.perform(get("/api/admin/statistics/destinations")
                        .param("majorId", majorA1Id.toString())
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStudents").value(8))
                .andExpect(jsonPath("$.data.summary.employed").value(5))
                .andExpect(jsonPath("$.data.summary.unconfirmed").value(1));

        // 逻辑删除一条当前去向：总人数不变，就业 -1、待确认 +1（D-11）。
        jdbcTemplate.update(
                """
                UPDATE CURRENT_DESTINATION SET deleted_at = NOW()
                WHERE student_profile_id = (SELECT id FROM STUDENT_PROFILE WHERE student_no = ?)
                """,
                studentNo(1)
        );

        mockMvc.perform(get("/api/admin/statistics/destinations")
                        .param("majorId", majorA1Id.toString())
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStudents").value(8))
                .andExpect(jsonPath("$.data.summary.employed").value(4))
                .andExpect(jsonPath("$.data.summary.unconfirmed").value(2))
                .andExpect(jsonPath("$.data.summary.total").value(8));

        // 再逻辑删除一名档案：总人数 -1，就业再 -1，待确认不变（D-14）。
        jdbcTemplate.update(
                "UPDATE STUDENT_PROFILE SET deleted_at = NOW() WHERE student_no = ?",
                studentNo(2)
        );

        mockMvc.perform(get("/api/admin/statistics/destinations")
                        .param("majorId", majorA1Id.toString())
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStudents").value(7))
                .andExpect(jsonPath("$.data.summary.employed").value(3))
                .andExpect(jsonPath("$.data.summary.unconfirmed").value(2))
                .andExpect(jsonPath("$.data.summary.total").value(7));
    }

    @Test
    void superAdminSeesTheSameStatistics() throws Exception {
        mockMvc.perform(get("/api/admin/statistics/destinations")
                        .param("collegeId", collegeAId.toString())
                        .session(login(SUPER_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStudents").value(9));
    }

    @Test
    void studentCannotReadStatistics() throws Exception {
        mockMvc.perform(get("/api/admin/statistics/destinations").session(login(STUDENT_LOGIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/admin/statistics/destinations"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    private String studentNo(int index) {
        return "993000000%04d".formatted(index);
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

    private Long insertCollege(String code, String name) {
        jdbcTemplate.update(
                "INSERT INTO COLLEGE (college_code, college_name, enabled) VALUES (?, ?, TRUE)",
                code,
                name
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = ?",
                Long.class,
                code
        );
    }

    private Long insertMajor(String code, String name, Long collegeId) {
        jdbcTemplate.update(
                "INSERT INTO MAJOR (major_code, major_name, college_id, enabled) VALUES (?, ?, ?, TRUE)",
                code,
                name,
                collegeId
        );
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

    private void insertStudent(
            String loginNo,
            String studentNo,
            Long collegeId,
            Long majorId,
            int admissionYear,
            LocalDate graduationDate,
            boolean deleted
    ) {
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
                    graduation_date, user_id, deleted_at
                ) VALUES (?, ?, '男', '汉族', '江西省宜春市', '共青团员', ?, ?, ?, ?, ?, ?)
                """,
                studentNo,
                "统计测试学生" + studentNo.substring(9),
                collegeId,
                majorId,
                admissionYear,
                graduationDate,
                userId,
                deleted ? LocalDate.now().atStartOfDay() : null
        );
    }

    private void insertCurrentDestination(
            String studentNo,
            String destinationType,
            String employerOrSchool,
            boolean deleted
    ) {
        Long profileId = jdbcTemplate.queryForObject(
                "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                Long.class,
                studentNo
        );
        jdbcTemplate.update(
                """
                INSERT INTO CURRENT_DESTINATION (
                    student_profile_id, destination_type, employer_or_school,
                    study_major, location_province, location_city, deleted_at
                ) VALUES (?, ?, ?, ?, '江西省', '南昌市', ?)
                """,
                profileId,
                destinationType,
                employerOrSchool,
                "FURTHER_STUDY".equals(destinationType) ? "统计测试专业" : null,
                deleted ? LocalDate.now().atStartOfDay() : null
        );
    }

    private void removeFixtures() {
        jdbcTemplate.update(
                """
                DELETE FROM CURRENT_DESTINATION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '993%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_SUBMISSION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '993%')
                """
        );
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '993%'");
        jdbcTemplate.update("DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-stats-%'");
        jdbcTemplate.update("DELETE FROM MAJOR WHERE major_code LIKE 'DSTM%'");
        jdbcTemplate.update("DELETE FROM COLLEGE WHERE college_code LIKE 'DST%'");
    }
}
