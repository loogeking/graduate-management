package cn.graduate.management.destination;

import cn.graduate.management.common.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 去向字段规则的纯单元测试，不依赖 Spring 与数据库。
 */
class DestinationFieldRulesTest {

    private static final LocalDate EMPLOYMENT_DATE = LocalDate.of(2026, 7, 1);
    private static final LocalDate ENROLLMENT_DATE = LocalDate.of(2026, 9, 1);

    @Test
    void employedKeepsEmployerAndEmploymentDateOnly() {
        DestinationFieldRules.Values values = DestinationFieldRules.normalize(
                "employed",
                "  示例科技公司  ",
                "软件工程",
                EMPLOYMENT_DATE,
                ENROLLMENT_DATE
        );

        assertEquals(DestinationFieldRules.EMPLOYED, values.destinationType());
        assertEquals("示例科技公司", values.employerOrSchool());
        assertNull(values.studyMajor());
        assertEquals(EMPLOYMENT_DATE, values.employmentDate());
        assertNull(values.enrollmentDate());
    }

    @Test
    void furtherStudyKeepsSchoolMajorAndEnrollmentDateOnly() {
        DestinationFieldRules.Values values = DestinationFieldRules.normalize(
                "FURTHER_STUDY",
                "示例大学",
                "软件工程",
                EMPLOYMENT_DATE,
                ENROLLMENT_DATE
        );

        assertEquals(DestinationFieldRules.FURTHER_STUDY, values.destinationType());
        assertEquals("示例大学", values.employerOrSchool());
        assertEquals("软件工程", values.studyMajor());
        assertNull(values.employmentDate());
        assertEquals(ENROLLMENT_DATE, values.enrollmentDate());
    }

    @Test
    void unemployedClearsEveryCategoryField() {
        DestinationFieldRules.Values values = DestinationFieldRules.normalize(
                "UNEMPLOYED",
                "不应保存",
                "不应保存",
                EMPLOYMENT_DATE,
                ENROLLMENT_DATE
        );

        assertEquals(DestinationFieldRules.UNEMPLOYED, values.destinationType());
        assertNull(values.employerOrSchool());
        assertNull(values.studyMajor());
        assertNull(values.employmentDate());
        assertNull(values.enrollmentDate());
    }

    @Test
    void requiredFieldsAreReportedWithReadableMessages() {
        BusinessException noEmployer = assertThrows(
                BusinessException.class,
                () -> DestinationFieldRules.normalize("EMPLOYED", "  ", null, null, null)
        );
        assertTrue(noEmployer.getMessage().contains("就业单位"));

        BusinessException noSchool = assertThrows(
                BusinessException.class,
                () -> DestinationFieldRules.normalize("FURTHER_STUDY", null, "软件工程", null, null)
        );
        assertTrue(noSchool.getMessage().contains("升学院校"));

        BusinessException noMajor = assertThrows(
                BusinessException.class,
                () -> DestinationFieldRules.normalize("FURTHER_STUDY", "示例大学", null, null, null)
        );
        assertTrue(noMajor.getMessage().contains("升学专业"));

        BusinessException badType = assertThrows(
                BusinessException.class,
                () -> DestinationFieldRules.normalize("OTHER", null, null, null, null)
        );
        assertTrue(badType.getMessage().contains("去向类别"));
    }
}
