package cn.graduate.management.graduaterecord;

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
 * 全校综合查询（D-QUERY）：档案与当前有效去向并联、全校读取、筛选与权限。
 *
 * <p>2026-12-07 口径变更：台账只列已到毕业日期的学生，尚未毕业的不出现。</p>
 *
 * <p>本机数据库里可能已经存在其他成员导入的真实名册，因此本测试自建专属学院和专业，
 * 所有断言都限定在这两个学院内，不依赖全库总量。学号统一使用 991 开头的虚构值。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class GraduateRecordEndpointTest {

    private static final String PASSWORD = "Password123!";
    private static final String COLLEGE_A_CODE = "DQA";
    private static final String COLLEGE_B_CODE = "DQB";
    private static final String COLLEGE_A_NAME = "综合测试学院甲";
    private static final String COLLEGE_B_NAME = "综合测试学院乙";
    private static final String MAJOR_A_CODE = "DQMA";
    private static final String MAJOR_B_CODE = "DQMB";
    private static final String ADMIN_LOGIN = "handoff-record-admin";
    private static final String SUPER_LOGIN = "handoff-record-super";
    private static final String EMPLOYED_LOGIN = "handoff-record-s1";
    private static final String EMPLOYED_NO = "9910000000001";
    private static final String NO_DESTINATION_LOGIN = "handoff-record-s2";
    private static final String NO_DESTINATION_NO = "9910000000002";
    private static final String OTHER_COLLEGE_LOGIN = "handoff-record-s3";
    private static final String OTHER_COLLEGE_NO = "9910000000003";
    private static final String FUTURE_LOGIN = "handoff-record-s4";
    private static final String FUTURE_NO = "9910000000004";
    private static final String DELETED_LOGIN = "handoff-record-s5";
    private static final String DELETED_NO = "9910000000005";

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
    void prepareFixtures() {
        removeFixtures();
        collegeAId = insertCollege(COLLEGE_A_CODE, COLLEGE_A_NAME);
        collegeBId = insertCollege(COLLEGE_B_CODE, COLLEGE_B_NAME);
        majorAId = insertMajor(MAJOR_A_CODE, "综合测试专业甲", collegeAId);
        majorBId = insertMajor(MAJOR_B_CODE, "综合测试专业乙", collegeBId);

        insertUser(ADMIN_LOGIN, "ADMIN", collegeAId);
        insertUser(SUPER_LOGIN, "SUPER_ADMIN", null);

        // 毕业日期各不相同，用来验证 graduation_date DESC 的稳定排序与年份筛选。
        insertStudent(EMPLOYED_LOGIN, EMPLOYED_NO, "综合查询生甲", collegeAId, majorAId,
                LocalDate.of(2026, 6, 30), false);
        insertStudent(NO_DESTINATION_LOGIN, NO_DESTINATION_NO, "综合查询生乙", collegeAId, majorAId,
                LocalDate.of(2026, 5, 31), false);
        insertStudent(OTHER_COLLEGE_LOGIN, OTHER_COLLEGE_NO, "会计综合生", collegeBId, majorBId,
                LocalDate.of(2024, 6, 30), false);
        insertStudent(FUTURE_LOGIN, FUTURE_NO, "综合查询生丁", collegeAId, majorAId,
                LocalDate.now().plusYears(1), false);
        insertStudent(DELETED_LOGIN, DELETED_NO, "综合查询生戊", collegeAId, majorAId,
                LocalDate.of(2026, 6, 30), true);

        insertCurrentDestination(EMPLOYED_NO, "EMPLOYED", "示例科技公司", null, "江西省", "南昌市");
        insertCurrentDestination(OTHER_COLLEGE_NO, "FURTHER_STUDY", "示例大学", "软件工程", "江西省", "南昌市");
        // 已删除档案仍保留当前去向：D 必须从有效档案出发，不能把这一行读出来。
        insertCurrentDestination(DELETED_NO, "EMPLOYED", "已删除公司", null, "江西省", "南昌市");
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void adminSeesOwnCollegeRecordsWithCurrentDestination() throws Exception {
        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeAId.toString())
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(20))
                // 已删除档案被排除，尚未毕业的 FUTURE 也被排除，剩下毕业日期为 2026-06-30、2026-05-31 的两名已毕业学生。
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].studentNo").value(EMPLOYED_NO))
                .andExpect(jsonPath("$.data.items[0].hasCurrentDestination").value(true))
                .andExpect(jsonPath("$.data.items[0].destinationType").value("EMPLOYED"))
                .andExpect(jsonPath("$.data.items[0].employerOrSchool").value("示例科技公司"))
                .andExpect(jsonPath("$.data.items[0].locationProvince").value("江西省"))
                .andExpect(jsonPath("$.data.items[0].graduationYear").value(2026))
                .andExpect(jsonPath("$.data.items[0].collegeName").value(COLLEGE_A_NAME))
                .andExpect(jsonPath("$.data.items[0].majorName").value("综合测试专业甲"))
                .andExpect(jsonPath("$.data.items[1].studentNo").value(NO_DESTINATION_NO))
                .andExpect(jsonPath("$.data.items[1].hasCurrentDestination").value(false))
                .andExpect(jsonPath("$.data.items[1].destinationType").doesNotExist());
    }

    @Test
    void adminCanReadAnotherCollegeRecords() throws Exception {
        // 学院管理员读取范围是全校：同一个人可以查到其他学院的档案，写权限另有限制。
        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeBId.toString())
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].studentNo").value(OTHER_COLLEGE_NO))
                .andExpect(jsonPath("$.data.items[0].collegeName").value(COLLEGE_B_NAME))
                .andExpect(jsonPath("$.data.items[0].destinationType").value("FURTHER_STUDY"))
                .andExpect(jsonPath("$.data.items[0].studyMajor").value("软件工程"));
    }

    @Test
    void superAdminSeesTheSameRecords() throws Exception {
        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeAId.toString())
                        .session(login(SUPER_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    void filtersByGraduationYear() throws Exception {
        // 2026 年且档案有效：就业与无去向各一人，已删除的那位不算。
        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeAId.toString())
                        .param("graduationYear", "2026")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeBId.toString())
                        .param("graduationYear", "2024")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].graduationYear").value(2024));
    }

    @Test
    void filtersByKeyword() throws Exception {
        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeAId.toString())
                        .param("keyword", "乙")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].studentNo").value(NO_DESTINATION_NO));

        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeAId.toString())
                        .param("keyword", EMPLOYED_NO)
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].studentNo").value(EMPLOYED_NO));

        // 尚未毕业的学生不在台账里，按学号也搜不到。
        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeAId.toString())
                        .param("keyword", FUTURE_NO)
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void filtersByDestinationTypeIncludingUnconfirmed() throws Exception {
        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeAId.toString())
                        .param("destinationType", "EMPLOYED")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].studentNo").value(EMPLOYED_NO));

        // 待确认：已到毕业日期、但没有当前有效去向的学生（含尚未审核通过首次申请的）。
        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeAId.toString())
                        .param("destinationType", "UNCONFIRMED")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].studentNo").value(NO_DESTINATION_NO));
    }

    @Test
    void rejectsUnknownDestinationType() throws Exception {
        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("destinationType", "UNKNOWN")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void ordersByDestinationCategoryThenGraduationYearDesc() throws Exception {
        // 单独一个学院，验证默认排序：就业 → 升学 → 待业 → 待确认，同类别内毕业年份倒序。
        Long collegeCId = insertCollege("DQC", "综合测试学院丙");
        Long majorCId = insertMajor("DQMC", "综合测试专业丙", collegeCId);

        insertStudent("handoff-record-s6", "9910000000006", "排序生甲", collegeCId, majorCId,
                LocalDate.of(2024, 6, 30), false);
        insertCurrentDestination("9910000000006", "EMPLOYED", "甲公司", null, "江西省", "南昌市");
        insertStudent("handoff-record-s7", "9910000000007", "排序生乙", collegeCId, majorCId,
                LocalDate.of(2026, 6, 30), false);
        insertCurrentDestination("9910000000007", "EMPLOYED", "乙公司", null, "江西省", "南昌市");
        insertStudent("handoff-record-s8", "9910000000008", "排序生丙", collegeCId, majorCId,
                LocalDate.of(2025, 6, 30), false);
        insertCurrentDestination("9910000000008", "FURTHER_STUDY", "示例大学", "软件工程", "江西省", "南昌市");
        insertStudent("handoff-record-s9", "9910000000009", "排序生丁", collegeCId, majorCId,
                LocalDate.of(2026, 6, 30), false);
        insertCurrentDestination("9910000000009", "UNEMPLOYED", null, null, null, null);
        insertStudent("handoff-record-s10", "9910000000010", "排序生戊", collegeCId, majorCId,
                LocalDate.of(2023, 6, 30), false);
        insertCurrentDestination("9910000000010", "UNEMPLOYED", null, null, null, null);
        // 待确认：没有当前有效去向，毕业年份再晚也排最后。
        insertStudent("handoff-record-s11", "9910000000011", "排序生己", collegeCId, majorCId,
                LocalDate.of(2026, 6, 30), false);

        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeCId.toString())
                        .param("pageSize", "100")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(6))
                // 就业：2026 在 2024 前面。
                .andExpect(jsonPath("$.data.items[0].studentNo").value("9910000000007"))
                .andExpect(jsonPath("$.data.items[0].graduationYear").value(2026))
                .andExpect(jsonPath("$.data.items[1].studentNo").value("9910000000006"))
                .andExpect(jsonPath("$.data.items[1].graduationYear").value(2024))
                // 升学。
                .andExpect(jsonPath("$.data.items[2].studentNo").value("9910000000008"))
                .andExpect(jsonPath("$.data.items[2].destinationType").value("FURTHER_STUDY"))
                // 待业：2026 在 2023 前面。
                .andExpect(jsonPath("$.data.items[3].studentNo").value("9910000000009"))
                .andExpect(jsonPath("$.data.items[3].graduationYear").value(2026))
                .andExpect(jsonPath("$.data.items[4].studentNo").value("9910000000010"))
                .andExpect(jsonPath("$.data.items[4].destinationType").value("UNEMPLOYED"))
                // 待确认最后。
                .andExpect(jsonPath("$.data.items[5].studentNo").value("9910000000011"))
                .andExpect(jsonPath("$.data.items[5].hasCurrentDestination").value(false));
    }

    @Test
    void paginatesWithStableOrderAndKeepsTotal() throws Exception {
        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeAId.toString())
                        .param("page", "1")
                        .param("pageSize", "1")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].studentNo").value(EMPLOYED_NO));

        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeAId.toString())
                        .param("page", "2")
                        .param("pageSize", "1")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].studentNo").value(NO_DESTINATION_NO));

        mockMvc.perform(get("/api/admin/graduate-records")
                        .param("collegeId", collegeAId.toString())
                        .param("page", "3")
                        .param("pageSize", "1")
                        .session(login(ADMIN_LOGIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void studentCannotReadTheAdminEndpoint() throws Exception {
        mockMvc.perform(get("/api/admin/graduate-records").session(login(EMPLOYED_LOGIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/admin/graduate-records"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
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

    private Long insertUser(String loginNo, String role, Long collegeId) {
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
        return jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                loginNo
        );
    }

    private void insertStudent(
            String loginNo,
            String studentNo,
            String studentName,
            Long collegeId,
            Long majorId,
            LocalDate graduationDate,
            boolean deleted
    ) {
        Long userId = insertUser(loginNo, "STUDENT", null);
        jdbcTemplate.update(
                """
                INSERT INTO STUDENT_PROFILE (
                    student_no, student_name, gender, ethnicity, native_place,
                    political_status, college_id, major_id, admission_year,
                    graduation_date, user_id, deleted_at
                ) VALUES (?, ?, '男', '汉族', '江西省鹰潭市', '共青团员', ?, ?, ?, ?, ?, ?)
                """,
                studentNo,
                studentName,
                collegeId,
                majorId,
                graduationDate.getYear() - 4,
                graduationDate,
                userId,
                deleted ? LocalDate.now().atStartOfDay() : null
        );
    }

    private void insertCurrentDestination(
            String studentNo,
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity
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
                    study_major, location_province, location_city
                ) VALUES (?, ?, ?, ?, ?, ?)
                """,
                profileId,
                destinationType,
                employerOrSchool,
                studyMajor,
                locationProvince,
                locationCity
        );
    }

    private void removeFixtures() {
        jdbcTemplate.update(
                """
                DELETE FROM CURRENT_DESTINATION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '991%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_SUBMISSION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '991%')
                """
        );
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '991%'");
        jdbcTemplate.update("DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-record-%'");
        jdbcTemplate.update("DELETE FROM MAJOR WHERE major_code LIKE 'DQM%'");
        jdbcTemplate.update("DELETE FROM COLLEGE WHERE college_code LIKE 'DQ%'");
    }
}
