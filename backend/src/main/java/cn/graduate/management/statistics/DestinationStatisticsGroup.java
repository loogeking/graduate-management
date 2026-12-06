package cn.graduate.management.statistics;

/**
 * 统计分组：学院 × 专业 × 毕业年份（D-12）。
 *
 * <p>毕业年份取 {@code graduation_date} 的年份，不是 {@code admission_year}（D-13）。</p>
 */
public record DestinationStatisticsGroup(
        Long collegeId,
        String collegeName,
        Long majorId,
        String majorName,
        Integer graduationYear,
        DestinationCategoryCounts counts
) {
}
