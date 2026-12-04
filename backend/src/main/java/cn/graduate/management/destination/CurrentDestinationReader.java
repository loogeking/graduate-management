package cn.graduate.management.destination;

import java.util.Collection;
import java.util.List;

/**
 * 供 D 模块（校友圈、综合查询、统计）读取当前有效去向的只读接口。
 *
 * 只返回未逻辑删除的当前去向；学生档案是否有效由 D 模块从有效毕业生档案出发保证。
 * 该接口不写库、不写审计，可在只读查询中直接使用。
 */
public interface CurrentDestinationReader {

    /**
     * 读取单名学生的当前有效去向；没有或已逻辑删除时返回 null。
     */
    CurrentDestinationService.CurrentDestinationData findActiveByStudentProfileId(Long studentProfileId);

    /**
     * 按学生档案批量读取当前有效去向，返回结果只包含有有效记录的学生。
     * 用于校友圈分页和统计，避免逐条查询。
     */
    List<CurrentDestinationService.CurrentDestinationData> findActiveByStudentProfileIds(
            Collection<Long> studentProfileIds
    );
}
