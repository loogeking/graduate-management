package cn.graduate.management.destination;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 供 D 模块读取当前有效去向的只读接口测试。
 */
@SpringBootTest
@ActiveProfiles("local")
class CurrentDestinationReadTest {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CurrentDestinationReader reader;

    private Long profileActive;
    private Long profileDeleted;
    private Long profileMissing;

    @BeforeEach
    void prepareFixtures() {
        removeFixtures();
        Long collegeId = jdbcTemplate.queryForObject(
                "SELECT id FROM COLLEGE WHERE college_code = 'ISE'",
                Long.class
        );
        Long majorId = jdbcTemplate.queryForObject(
                "SELECT id FROM MAJOR WHERE major_code = 'CS'",
                Long.class
        );

        profileActive = insertStudent("9750000000001", collegeId, majorId);
        profileDeleted = insertStudent("9750000000002", collegeId, majorId);
        profileMissing = insertStudent("9750000000003", collegeId, majorId);

        jdbcTemplate.update(
                """
                INSERT INTO CURRENT_DESTINATION (
                    student_profile_id, destination_type, employer_or_school, source_submission_id
                ) VALUES (?, 'EMPLOYED', '示例科技公司', NULL)
                """,
                profileActive
        );
        jdbcTemplate.update(
                """
                INSERT INTO CURRENT_DESTINATION (
                    student_profile_id, destination_type, deleted_at
                ) VALUES (?, 'UNEMPLOYED', NOW())
                """,
                profileDeleted
        );
    }

    @AfterEach
    void cleanUp() {
        removeFixtures();
    }

    @Test
    void singleReadReturnsOnlyActiveDestination() {
        CurrentDestinationService.CurrentDestinationData active =
                reader.findActiveByStudentProfileId(profileActive);
        assertNotNull(active);
        assertEquals("EMPLOYED", active.destinationType());
        assertEquals("示例科技公司", active.employerOrSchool());
        assertEquals(profileActive, active.studentProfileId());

        assertNull(reader.findActiveByStudentProfileId(profileDeleted));
        assertNull(reader.findActiveByStudentProfileId(profileMissing));
        assertNull(reader.findActiveByStudentProfileId(null));
    }

    @Test
    void bulkReadReturnsOnlyActiveDestinations() {
        List<CurrentDestinationService.CurrentDestinationData> results =
                reader.findActiveByStudentProfileIds(
                        List.of(profileActive, profileDeleted, profileMissing, profileActive)
                );

        assertEquals(1, results.size());
        assertEquals(profileActive, results.get(0).studentProfileId());
        assertEquals("示例科技公司", results.get(0).employerOrSchool());
    }

    @Test
    void bulkReadHandlesEmptyAndNullInput() {
        assertTrue(reader.findActiveByStudentProfileIds(List.of()).isEmpty());
        assertTrue(reader.findActiveByStudentProfileIds(null).isEmpty());
    }

    private Long insertStudent(String studentNo, Long collegeId, Long majorId) {
        jdbcTemplate.update(
                """
                INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled)
                VALUES (?, ?, 'STUDENT', NULL, TRUE)
                """,
                studentNo,
                passwordEncoder.encode(PASSWORD)
        );
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM SYS_USER WHERE login_no = ?",
                Long.class,
                studentNo
        );
        jdbcTemplate.update(
                """
                INSERT INTO STUDENT_PROFILE (
                    student_no, student_name, gender, ethnicity, native_place,
                    political_status, college_id, major_id, admission_year,
                    graduation_date, user_id
                ) VALUES (?, '只读接口测试生', '男', '汉族', '江西省鹰潭市', '共青团员', ?, ?, 2022, ?, ?)
                """,
                studentNo,
                collegeId,
                majorId,
                LocalDate.now().minusDays(1),
                userId
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM STUDENT_PROFILE WHERE student_no = ?",
                Long.class,
                studentNo
        );
    }

    private void removeFixtures() {
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_AUDIT
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '975%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM CURRENT_DESTINATION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '975%')
                """
        );
        jdbcTemplate.update(
                """
                DELETE FROM DESTINATION_SUBMISSION
                WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '975%')
                """
        );
        jdbcTemplate.update("DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '975%'");
        jdbcTemplate.update(
                "DELETE FROM SYS_USER WHERE login_no LIKE '975%'"
        );
    }
}
