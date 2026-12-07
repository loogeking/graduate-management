package cn.graduate.management.alumni;

/**
 * 校友圈的筛选条件，所有字段都可以为空，表示不限制。
 *
 * <p>{@code destinationType} 只接受 {@code EMPLOYED}、{@code FURTHER_STUDY}、
 * {@code UNEMPLOYED}。与管理员综合查询不同，校友圈不展示「待确认」学生，
 * 因此不接受 {@code UNCONFIRMED}。</p>
 */
public record AlumniCircleQuery(
        Long collegeId,
        Long majorId,
        Integer graduationYear,
        String destinationType
) {
}
