package cn.graduate.management.graduaterecord;

/**
 * 全校综合查询的筛选条件。所有字段都可以为空，表示不限制。
 *
 * {@code destinationType} 除三个真实类别外，还接受 {@code UNCONFIRMED}，
 * 表示「没有当前有效去向」的学生。
 */
public record GraduateRecordQuery(
        Long collegeId,
        Long majorId,
        Integer graduationYear,
        String destinationType,
        String keyword
) {

    public static final String UNCONFIRMED = "UNCONFIRMED";
}
