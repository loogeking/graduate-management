package cn.graduate.management.statistics;

import java.util.List;

/**
 * 分类统计结果：总体四类合计 + 学院 × 专业 × 毕业年份的分组明细。
 *
 * <p>{@code totalStudents} 是参与统计的有效毕业生总数；
 * {@code summary.total} 必须与它相等，各分组的 {@code total} 之和也必须与它相等（D-15）。</p>
 */
public record DestinationStatistics(
        int totalStudents,
        DestinationCategoryCounts summary,
        List<DestinationStatisticsGroup> groups
) {
}
