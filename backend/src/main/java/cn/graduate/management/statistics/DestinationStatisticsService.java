package cn.graduate.management.statistics;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.common.BusinessException;
import cn.graduate.management.graduaterecord.GraduateRecord;
import cn.graduate.management.graduaterecord.GraduateRecordQuery;
import cn.graduate.management.graduaterecord.GraduateRecordQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 分类统计：有效毕业生按学院、专业、毕业年份汇总四类去向人数。
 *
 * <p>口径（D-10～D-15）：</p>
 * <ul>
 *   <li>统计对象是「有效档案 + 已到毕业日期」，未毕业和已删除档案都不计入；</li>
 *   <li>年份取 {@code graduation_date} 的年份，不使用 {@code admission_year}；</li>
 *   <li>没有当前有效去向（含当前去向被逻辑删除）的学生计入「待确认」；</li>
 *   <li>四类之和必须等于有效毕业生总数。</li>
 * </ul>
 *
 * <p>数据来源与综合查询、校友圈共用 {@link GraduateRecordQueryService}，
 * 当前去向由 {@code CurrentDestinationReader} 读取；本服务只读。</p>
 */
@Service
public class DestinationStatisticsService {

    private static final String EMPLOYED = "EMPLOYED";
    private static final String FURTHER_STUDY = "FURTHER_STUDY";
    private static final String UNEMPLOYED = "UNEMPLOYED";

    private final GraduateRecordQueryService graduateRecordQueryService;
    private final Clock clock;

    public DestinationStatisticsService(
            GraduateRecordQueryService graduateRecordQueryService,
            Clock clock
    ) {
        this.graduateRecordQueryService = graduateRecordQueryService;
        this.clock = clock;
    }

    public DestinationStatistics get(
            CurrentUserPrincipal currentUser,
            DestinationStatisticsQuery query
    ) {
        requireAdminRole(currentUser);
        LocalDate today = LocalDate.now(clock);

        List<GraduateRecord> graduates = graduateRecordQueryService
                .loadAll(new GraduateRecordQuery(
                        query.collegeId(),
                        query.majorId(),
                        query.graduationYear(),
                        null,
                        null
                ))
                .stream()
                .filter(record -> GraduateRecordQueryService.hasGraduated(record.graduationDate(), today))
                .toList();

        CategoryCounter summary = new CategoryCounter();
        Map<GroupKey, CategoryCounter> byGroup = new LinkedHashMap<>();
        for (GraduateRecord record : graduates) {
            summary.add(record);
            byGroup.computeIfAbsent(GroupKey.of(record), key -> new CategoryCounter()).add(record);
        }

        List<DestinationStatisticsGroup> groups = byGroup.entrySet().stream()
                .map(entry -> new DestinationStatisticsGroup(
                        entry.getKey().collegeId(),
                        entry.getKey().collegeName(),
                        entry.getKey().majorId(),
                        entry.getKey().majorName(),
                        entry.getKey().graduationYear(),
                        entry.getValue().toCounts()
                ))
                .sorted(Comparator
                        .comparing(DestinationStatisticsGroup::collegeName)
                        .thenComparing(DestinationStatisticsGroup::majorName)
                        .thenComparing(
                                DestinationStatisticsGroup::graduationYear,
                                Comparator.reverseOrder()
                        ))
                .toList();

        return new DestinationStatistics(graduates.size(), summary.toCounts(), groups);
    }

    private void requireAdminRole(CurrentUserPrincipal currentUser) {
        if (currentUser == null
                || (!"ADMIN".equals(currentUser.role()) && !"SUPER_ADMIN".equals(currentUser.role()))) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "分类统计只对管理员开放"
            );
        }
    }

    /**
     * 分组键：学院、专业和毕业年份（D-12）。名称一并保留，输出分组时不用再查库。
     */
    private record GroupKey(
            Long collegeId,
            String collegeName,
            Long majorId,
            String majorName,
            Integer graduationYear
    ) {
        static GroupKey of(GraduateRecord record) {
            return new GroupKey(
                    record.collegeId(),
                    record.collegeName(),
                    record.majorId(),
                    record.majorName(),
                    record.graduationYear()
            );
        }
    }

    /**
     * 逐条累加的分类计数器。没有当前有效去向的一律计入「待确认」。
     */
    private static final class CategoryCounter {

        private int employed;
        private int furtherStudy;
        private int unemployed;
        private int unconfirmed;

        void add(GraduateRecord record) {
            if (!record.hasCurrentDestination()) {
                unconfirmed++;
                return;
            }
            switch (record.destinationType()) {
                case EMPLOYED -> employed++;
                case FURTHER_STUDY -> furtherStudy++;
                case UNEMPLOYED -> unemployed++;
                default -> unconfirmed++;
            }
        }

        DestinationCategoryCounts toCounts() {
            return DestinationCategoryCounts.of(employed, furtherStudy, unemployed, unconfirmed);
        }
    }
}
