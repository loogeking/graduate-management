package cn.graduate.management.alumni;

/**
 * 校友圈的一行：固定 8 个字段，不包含姓名、学号、联系方式和任何日期。
 *
 * <p>同组（学院 + 专业 + 毕业年份 + 去向类别）人数少于
 * {@link AlumniCircleService#ALUMNI_MASK_THRESHOLD} 时，
 * {@code employerOrSchool} 和 {@code studyMajor} 均为 {@code null}；
 * 省市属于城市级信息，不参与脱敏。</p>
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
