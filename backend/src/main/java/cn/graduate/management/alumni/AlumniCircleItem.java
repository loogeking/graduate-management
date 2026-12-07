package cn.graduate.management.alumni;

/**
 * 校友圈的一行：固定 8 个字段，不包含姓名、学号、联系方式和任何日期。
 *
 * <p>就业单位或升学院校、升学专业按需求不做人数阈值隐藏：
 * 无论同一组合有多少人，都正常返回。</p>
 */
public record AlumniCircleItem(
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
