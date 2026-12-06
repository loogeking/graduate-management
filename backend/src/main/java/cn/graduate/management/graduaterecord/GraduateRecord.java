package cn.graduate.management.graduaterecord;

import java.time.LocalDate;

/**
 * 全校综合查询的一行：有效学生档案 + 当前有效去向。
 *
 * 没有当前有效去向（从未审核通过、或当前去向已被逻辑删除）时，
 * {@code hasCurrentDestination} 为 {@code false}，去向相关字段全部为 {@code null}。
 * 这类学生在统计口径中计入「待确认」。
 */
public record GraduateRecord(
        Long studentProfileId,
        String studentNo,
        String studentName,
        Long collegeId,
        String collegeName,
        Long majorId,
        String majorName,
        Integer admissionYear,
        LocalDate graduationDate,
        Integer graduationYear,
        boolean hasCurrentDestination,
        String destinationType,
        String employerOrSchool,
        String studyMajor,
        String locationProvince,
        String locationCity,
        LocalDate employmentDate,
        LocalDate enrollmentDate
) {
}
