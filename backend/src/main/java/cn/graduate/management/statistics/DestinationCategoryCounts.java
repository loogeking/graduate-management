package cn.graduate.management.statistics;

/**
 * 四类统计人数与合计。
 *
 * <p>四类定义来自《开发协作与验收文档》D-11～D-12：
 * 就业、升学、未就业，以及「待确认」——档案有效且已到毕业日期，
 * 但没有当前有效去向（从未提交、申请未通过，或当前去向已被逻辑删除）。</p>
 *
 * <p>{@code total} 是四类之和。D-15 要求它必须等于有效毕业生人数，
 * 因此这里由构造方法统一计算，避免手工填写对不上。</p>
 */
public record DestinationCategoryCounts(
        int employed,
        int furtherStudy,
        int unemployed,
        int unconfirmed,
        int total
) {

    public static DestinationCategoryCounts of(
            int employed,
            int furtherStudy,
            int unemployed,
            int unconfirmed
    ) {
        return new DestinationCategoryCounts(
                employed,
                furtherStudy,
                unemployed,
                unconfirmed,
                employed + furtherStudy + unemployed + unconfirmed
        );
    }
}
