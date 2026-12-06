package cn.graduate.management.statistics;

/**
 * 分类统计的筛选条件，字段都可以为空，表示不限制。
 *
 * <p>{@code graduationYear} 匹配的是 {@code graduation_date} 的年份。</p>
 */
public record DestinationStatisticsQuery(
        Long collegeId,
        Long majorId,
        Integer graduationYear
) {
}
