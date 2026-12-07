package cn.graduate.management.alumni;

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

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 脱敏校友圈（D-ALUMNI）：字段白名单（含姓名）、毕业日期口径、分页计数、权限。
 *
 * <p>本机数据库里可能已有其他成员导入的名册，因此自建专属学院和专业，
 * 学号统一使用 992 开头的虚构值，所有断言都限定在自己造的学院内。</p>
 *
 * <p>造数刻意排出固定顺序：毕业日期相同的两组按学号升序，</p>
 * <ul>
 *   <li>专业一：4 人就业（人数不再影响返回内容，单位照常展示）</li>
 *   <li>专业二：5 人升学（院校与专业照常展示）</li>
 *   <li>专业三：学院乙 2 人就业（用于验证学院筛选）</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AlumniCircleEndpointTest {

    private static final String PASSWORD = "Password123!";
    private static final String COLLEGE_A_CODE = "DALA";
    private static final String COLLEGE_A_NAME = "校友测试学院甲";
    private static final String COLLEGE_B_CODE = "DALB";
    private static final String COLLEGE_B_NAME = "校友测试学院乙";
    private static final String MAJOR_A1_CODE = "DALMA1";
    private static final String MAJOR_A1_NAME = "校友测试专业一";
    private static final String MAJOR_A2_CODE = "DALMA2";
    private static final String MAJOR_A2_NAME = "校友测试专业二";
    private static final String MAJOR_B1_CODE = "DALMB1";
    private static final String MAJOR_B1_NAME = "校友测试专业三";
    private static final String MAJOR_FUTURE_CODE = "DALMF";
    private static final String MAJOR_EXCLUDED_CODE = "DALMX";
    private static final String MAJOR_APPLICANT_CODE = "DALMY";
    private static final String ADMIN_LOGIN = "handoff-alumni-admin";
    private static final String SUPER_LOGIN = "handoff-alumni-super";

    private static final LocalDate GRADUATED_2025 = LocalDate.of(2025, 6, 30);
    private static final LocalDate GRADUATED_2024 = LocalDate.of(2024, 6, 30);
    private static final LocalDate NOT_YET_GRADUATED = LocalDate.now().plusYears(1);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long collegeAId;
    private Long collegeBId;
    private Long majorA1Id;
    private Long majorA2Id;

    @BeforeEach
    void prepareFixtures() {
        removeFixtures();
        collegeAId = insertCollege(COLLEGE_A_CODE, COLLEGE_A_NAME);
        collegeBId = insertCollege(COLLEGE_B_CODE, COLLEGE_B_NAME);
        majorA1Id = insertMajor(MAJOR_A1_CODE, MAJOR_A1_NAME, collegeAId);
        majorA2Id = insertMajor(MAJOR_A2_CODE, MAJOR_A2_NAME, collegeAId);
        Long majorB1Id = insertMajor(MAJOR_B1_CODE, MAJOR_B1_NAME, collegeBId);
        Long majorFutureId = insertMajor(MAJOR_FUTURE_CODE, "校友测试专业四", collegeAId);
        Long majorExcludedId = insertMajor(MAJOR_EXCLUDED_CODE, "校友测试专业五", collegeAId);
        Long majorApplicantId = insertMajor(MAJOR_APPLICANT_CODE, "校友测试专业六", collegeAId);

        insertUser(ADMIN_LOGIN, "ADMIN", collegeAId);
        insertUser(SUPER_LOGIN, "SUPER_ADMIN", null);

        // 不足 5 人的就业组：单位同样展示（人数阈值已取消）。
        for (int index = 1; index <= 4; index++) {
            insertStudent(
                    "handoff-alumni-s10" + index,
                    studentNo("01", index),
                    "校友测试甲" + index,
                    collegeAId,
                    majorA1Id,
                    GRADUATED_2025,
                    false
            );
            insertCurrentDestination(studentNo("01", index), "EMPLOYED", "四人小组公司", null);
        }

        // 刚好 5 人的升学组：院校与专业照常展示。
        for (int index = 1; index <= 5; index++) {
            insertStudent(
                    "handoff-alumni-s20" + index,
                    studentNo("02", index),
                    "校友测试乙" + index,
                    collegeAId,
                    majorA2Id,
                    GRADUATED_2025,
                    false
            );
            insertCurrentDestination(studentNo("02", index), "FURTHER_STUDY", "示例大学", "计算机技术");
        }

        // 另一个学院的就业组，用于验证学院筛选。
        for (int index = 1; index <= 2; index++) {
            insertStudent(
                    "handoff-alumni-s30" + index,
                    studentNo("03", index),
                    "校友测试丙" + index,
                    collegeBId,
                    majorB1Id,
                    GRADUATED_2024,
                    false
            );
            insertCurrentDestination(studentNo("03", index), "EMPLOYED", "两人公司", null);
        }

        // 毕业日期在未来：即使有当前去向也不能出现在校友圈（D-01 的毕业日期口径）。
        insertStudent(
                "handoff-alumni-s401",
                studentNo("04", 1),
                "校友测试丁",
                collegeAId,
                majorFutureId,
                NOT_YET_GRADUATED,
                false
        );
        insertCurrentDestination(studentNo("04", 1), "EMPLOYED", "未来公司", null);

        // 已毕业但没有当前有效去向：属于「待确认」，不进校友圈。
        insertStudent(
                "handoff-alumni-s501",
                studentNo("05", 1),
                "校友测试戊",
                collegeAId,
                majorExcludedId,
                GRADUATED_2025,
                false
        );

        // 已删除档案：即使仍保留当前去向也必须排除。
        insertStudent(
                "handoff-alumni-s502",
                studentNo("05", 2),
                "校友测试己",
                collegeAId,
                majorExcludedId,
                GRADUATED_2025,
                true
        );
        insertCurrentDestination(studentNo("05", 2), "EMPLOYED", "已删除公司", null);

        // 当前去向是就业，同时有一条待审核的升学申请：校友圈必须只显示旧的当前去向。
        insertStudent(
                "handoff-alumni-s601",
                studentNo("06", 1),
                "校友测试庚",
                collegeAId,
                majorApplicantId,
                GRADUATED_2025,
                false
        );
        insertCurrentDestination(studentNo("06", 1), "EMPLOYED", "原单位", null);
        insertPendingSubmission(studentNo("06", 1), "FURTHER_STUDY", "新申请大学", "新专业");
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void returnsFixedFieldsWithNameForEveryGroup() throws Exception {
        mockMvc.perform(get("/api/alumni-circle")
                        .param("collegeId", collegeAId.toString())
                        .param("pageSize", "100")
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                // 学院甲：4 人就业组 + 5 人升学组 + 1 名待审学生，共 10 人。
                .andExpect(jsonPath("$.data.total").value(10))
                .andExpect(jsonPath("$.data.items.length()").value(10))
                // 4 人组也照常展示单位（人数阈值已取消）。
                .andExpect(jsonPath("$.data.items[0].graduationYear").value(2025))
                .andExpect(jsonPath("$.data.items[0].collegeName").value(COLLEGE_A_NAME))
                .andExpect(jsonPath("$.data.items[0].majorName").value(MAJOR_A1_NAME))
                .andExpect(jsonPath("$.data.items[0].destinationType").value("EMPLOYED"))
                .andExpect(jsonPath("$.data.items[0].employerOrSchool").value("四人小组公司"))
                // 就业类的升学专业本来就没有值。
                .andExpect(jsonPath("$.data.items[0].studyMajor").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].locationProvince").value("江西省"))
                .andExpect(jsonPath("$.data.items[0].locationCity").value("南昌市"))
                // 5 人组：院校和专业照常展示。
                .andExpect(jsonPath("$.data.items[4].destinationType").value("FURTHER_STUDY"))
                .andExpect(jsonPath("$.data.items[4].employerOrSchool").value("示例大学"))
                .andExpect(jsonPath("$.data.items[4].studyMajor").value("计算机技术"))
                .andExpect(jsonPath("$.data.items[8].employerOrSchool").value("示例大学"))
                // 2026-12-07 需求变更：返回姓名；学号、内部标识和日期仍然不能出现。
                .andExpect(jsonPath("$.data.items[0].studentName").value("校友测试甲1"))
                .andExpect(jsonPath("$.data.items[0].studentNo").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].studentProfileId").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].admissionYear").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].graduationDate").doesNotExist());
    }

    @Test
    void paginationKeepsStableOrderAndShowsEmployer() throws Exception {
        // 每页 2 条：翻页顺序稳定，单位在所有页都照常展示。
        mockMvc.perform(get("/api/alumni-circle")
                        .param("collegeId", collegeAId.toString())
                        .param("page", "1")
                        .param("pageSize", "2")
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(10))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].employerOrSchool").value("四人小组公司"))
                .andExpect(jsonPath("$.data.items[1].employerOrSchool").value("四人小组公司"));

        mockMvc.perform(get("/api/alumni-circle")
                        .param("collegeId", collegeAId.toString())
                        .param("page", "2")
                        .param("pageSize", "2")
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(10))
                .andExpect(jsonPath("$.data.items[0].employerOrSchool").value("四人小组公司"))
                .andExpect(jsonPath("$.data.items[1].employerOrSchool").value("四人小组公司"));

        // 第 3 页进入 5 人升学组。
        mockMvc.perform(get("/api/alumni-circle")
                        .param("collegeId", collegeAId.toString())
                        .param("page", "3")
                        .param("pageSize", "2")
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].destinationType").value("FURTHER_STUDY"))
                .andExpect(jsonPath("$.data.items[0].employerOrSchool").value("示例大学"))
                .andExpect(jsonPath("$.data.items[1].employerOrSchool").value("示例大学"));

        // 最后一页：5 人组的最后一人 + 待审学生，两者都照常展示。
        mockMvc.perform(get("/api/alumni-circle")
                        .param("collegeId", collegeAId.toString())
                        .param("page", "5")
                        .param("pageSize", "2")
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].employerOrSchool").value("示例大学"))
                .andExpect(jsonPath("$.data.items[1].employerOrSchool").value("原单位"));

        mockMvc.perform(get("/api/alumni-circle")
                        .param("collegeId", collegeAId.toString())
                        .param("page", "6")
                        .param("pageSize", "2")
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(10))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void deletingOneCurrentDestinationRemovesItFromTheList() throws Exception {
        mockMvc.perform(get("/api/alumni-circle")
                        .param("majorId", majorA2Id.toString())
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.items[0].employerOrSchool").value("示例大学"))
                .andExpect(jsonPath("$.data.items[0].studyMajor").value("计算机技术"));

        // 模拟管理员逻辑删除其中一条当前去向：该学生退出校友圈，人数降为 4。
        jdbcTemplate.update(
                """
                UPDATE CURRENT_DESTINATION SET deleted_at = NOW()
                WHERE student_profile_id = (SELECT id FROM STUDENT_PROFILE WHERE student_no = ?)
                """,
                studentNo("02", 5)
        );

        mockMvc.perform(get("/api/alumni-circle")
                        .param("majorId", majorA2Id.toString())
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.items.length()").value(4))
                .andExpect(jsonPath("$.data.items[0].destinationType").value("FURTHER_STUDY"))
                // 人数变化不影响单位与专业的展示。
                .andExpect(jsonPath("$.data.items[0].employerOrSchool").value("示例大学"))
                .andExpect(jsonPath("$.data.items[0].studyMajor").value("计算机技术"));
    }

    @Test
    void notYetGraduatedStudentCanBrowseButIsExcludedFromTheList() throws Exception {
        MockHttpSession futureStudentSession = login("handoff-alumni-s401");

        // 未毕业学生本人不会出现在校友圈。
        mockMvc.perform(get("/api/alumni-circle")
                        .param("majorId", insertMajorLookupId(MAJOR_FUTURE_CODE).toString())
                        .session(futureStudentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));

        // 但访问权限不受毕业日期限制，仍然能看到已毕业校友（15.10 第 10 步）。
        mockMvc.perform(get("/api/alumni-circle")
                        .param("collegeId", collegeAId.toString())
                        .param("pageSize", "100")
                        .session(futureStudentSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(10));
    }

    @Test
    void excludesUnconfirmedStudentsAndDeletedProfiles() throws Exception {
        // 专业五里只有「已毕业但无当前去向」和「档案已删除」两人，都不属于校友圈。
        mockMvc.perform(get("/api/alumni-circle")
                        .param("majorId", insertMajorLookupId(MAJOR_EXCLUDED_CODE).toString())
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void pendingSubmissionDoesNotLeakIntoTheAlumniCircle() throws Exception {
        // 该学生的当前去向是就业，同时有一条待审核的升学申请；
        // 校友圈只能显示旧当前去向，不能因为申请待审就变成升学。
        mockMvc.perform(get("/api/alumni-circle")
                        .param("majorId", insertMajorLookupId(MAJOR_APPLICANT_CODE).toString())
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].destinationType").value("EMPLOYED"));
    }

    @Test
    void filtersOnlyContainValuesVisibleInTheAlumniCircle() throws Exception {
        // 本机库里可能有其他成员导入的真实名册，所以只断言「我造的值在里面、排除的值不在」，
        // 不断言全库只有测试数据。
        mockMvc.perform(get("/api/alumni-circle/filters")
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                // 学院乙在 2024 年有 2 名已毕业校友，学院甲有 2025 年的两个组和 1 名待审学生。
                .andExpect(jsonPath("$.data.colleges[*].collegeName",
                        hasItems(COLLEGE_A_NAME, COLLEGE_B_NAME)))
                .andExpect(jsonPath("$.data.majors[*].majorName", hasItems(
                        MAJOR_A1_NAME, MAJOR_A2_NAME, MAJOR_B1_NAME, "校友测试专业六")))
                // 专业四（未来毕业）和专业五（待确认 / 已删档案）不应出现在选项里。
                .andExpect(jsonPath("$.data.majors[*].majorName", not(hasItem("校友测试专业四"))))
                .andExpect(jsonPath("$.data.majors[*].majorName", not(hasItem("校友测试专业五"))))
                .andExpect(jsonPath("$.data.graduationYears", hasItems(2025, 2024)))
                // 未毕业学生的毕业年份不能进入年份选项。
                .andExpect(jsonPath("$.data.graduationYears",
                        not(hasItem(NOT_YET_GRADUATED.getYear()))));
    }

    @Test
    void filtersByDestinationTypeAndGraduationYear() throws Exception {
        mockMvc.perform(get("/api/alumni-circle")
                        .param("collegeId", collegeAId.toString())
                        .param("destinationType", "FURTHER_STUDY")
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5));

        mockMvc.perform(get("/api/alumni-circle")
                        .param("collegeId", collegeBId.toString())
                        .param("graduationYear", "2024")
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].graduationYear").value(2024))
                .andExpect(jsonPath("$.data.items[0].collegeName").value(COLLEGE_B_NAME));
    }

    @Test
    void rejectsUnconfirmedAsDestinationType() throws Exception {
        // 「待确认」只是统计类别，校友圈不接受它作为筛选值。
        mockMvc.perform(get("/api/alumni-circle")
                        .param("destinationType", "UNCONFIRMED")
                        .session(login("handoff-alumni-s101")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void administratorsCannotReadTheAlumniCircle() throws Exception {
        mockMvc.perform(get("/api/alumni-circle").session(login(ADMIN_LOGIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/alumni-circle").session(login(SUPER_LOGIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/alumni-circle/filters").session(login(ADMIN_LOGIN)))
                .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/alumni-circle"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    private String studentNo(String group, int index) {
        return "992000000%s%03d".formatted(group, index);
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

    private Long insertMajorLookupId(String code) {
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
            String studentName,
            Long collegeId,
            Long majorId,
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
                ) VALUES (?, ?, '女', '汉族', '江西省九江市', '共青团员', ?, ?, ?, ?, ?, ?)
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
            String studyMajor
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
                ) VALUES (?, ?, ?, ?, '江西省', '南昌市')
                """,
                profileId,
                destinationType,
                employerOrSchool,
                studyMajor
        );
    }

    private void insertPendingSubmission(
            String studentNo,
            String destinationType,
            String employerOrSchool,
            String studyMajor
    ) {
        Long profileId = jdbcTemplate.queryForObject(
                "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                Long.class,
                studentNo
        );
        jdbcTemplate.update(
                """
                INSERT INTO DESTINATION_SUBMISSION (
                    student_profile_id, destination_type, employer_or_school,
                    study_major, status
                ) VALUES (?, ?, ?, ?, 'PENDING')
                """,
                profileId,
                destinationType,
                employerOrSchool,
                studyMajor
        );
    }

    private void removeFixtures() {
        jdbcTemplate.update(
                """
                DELETE FROM CURRENT_DESTINATION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '992%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_SUBMISSION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '992%')
                """
        );
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '992%'");
        jdbcTemplate.update("DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-alumni-%'");
        jdbcTemplate.update("DELETE FROM MAJOR WHERE major_code LIKE 'DALM%'");
        jdbcTemplate.update("DELETE FROM COLLEGE WHERE college_code LIKE 'DAL%'");
    }
}
