package cn.graduate.management.alumni;

/**
 * 校友圈的一行：固定 9 个字段，包含姓名，但不包含学号、联系方式和其他任何日期。
 *
 * <p>2026-12-07 需求变更：应产品要求返回毕业生姓名 {@code studentName}；
 * 学号、联系方式与日期仍然不返回。</p>
 *
 * <p>就业单位或升学院校、升学专业按需求不做人数阈值隐藏：
 * 无论同一组合有多少人，都正常返回。</p>
 */
public record AlumniCircleItem(
        String studentName,
        Integer graduationYear,
        String collegeName,
        String majorName,
        String destinationType,
        String employerOrSchool,
        String studyMajor,
        String locationProvince,
        String locationCity
) {
}
