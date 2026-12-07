package cn.graduate.management.alumni;

import java.util.List;

/**
 * 校友圈筛选下拉的选项，只包含校友圈数据里实际出现过的学院、专业和毕业年份。
 *
 * <p>学生角色没有访问 {@code /api/colleges}、{@code /api/majors} 的权限，
 * 因此由 D 模块单独提供这份选项，避免放开其他成员的接口权限。</p>
 */
public record AlumniCircleFilters(
        List<CollegeOption> colleges,
        List<MajorOption> majors,
        List<Integer> graduationYears
) {

    public record CollegeOption(Long collegeId, String collegeName) {
    }

    /**
     * 带上 {@code collegeId}，前端选定学院后可以只显示该学院的专业。
     */
    public record MajorOption(Long majorId, String majorName, Long collegeId) {
    }
}
