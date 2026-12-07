package cn.graduate.management.alumni;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.common.BusinessException;
import cn.graduate.management.common.PageData;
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
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 脱敏校友圈：只给学生看「同届同学去哪儿了」，返回姓名，但不暴露学号、联系方式等身份字段。
 *
 * <p>数据来源与综合查询共用 {@link GraduateRecordQueryService}，当前去向仍由
 * {@code CurrentDestinationReader} 读取；本服务只读，不写库。</p>
 *
 * <p>脱敏只做「字段收敛」：返回姓名，但不返回学号、联系方式和任何日期（2026-12-07 需求变更）。
 * 就业单位/升学院校与升学专业按需求不做人数阈值隐藏，任何分组的返回内容都一致。</p>
 */
@Service
public class AlumniCircleService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private static final Set<String> DESTINATION_TYPES =
            Set.of("EMPLOYED", "FURTHER_STUDY", "UNEMPLOYED");

    private final GraduateRecordQueryService graduateRecordQueryService;
    private final Clock clock;

    public AlumniCircleService(GraduateRecordQueryService graduateRecordQueryService, Clock clock) {
        this.graduateRecordQueryService = graduateRecordQueryService;
        this.clock = clock;
    }

    /**
     * 分页查询校友圈。只有学生可以调用；管理员走综合查询和统计。
     */
    public PageData<AlumniCircleItem> list(
            CurrentUserPrincipal currentUser,
            int page,
            int pageSize,
            AlumniCircleQuery query
    ) {
        requireStudentRole(currentUser);
        String destinationType = normalizeDestinationType(query.destinationType());

        int normalizedPage = Math.max(page, 1);
        int normalizedPageSize = pageSize < 1
                ? DEFAULT_PAGE_SIZE
                : Math.min(pageSize, MAX_PAGE_SIZE);

        List<GraduateRecord> alumni = loadAlumni(query, destinationType);

        long total = alumni.size();
        long offset = (long) (normalizedPage - 1) * normalizedPageSize;
        int fromIndex = (int) Math.min(offset, total);
        int toIndex = (int) Math.min(offset + normalizedPageSize, total);

        List<AlumniCircleItem> items = alumni.subList(fromIndex, toIndex).stream()
                .map(this::toItem)
                .toList();

        return new PageData<>(normalizedPage, normalizedPageSize, total, items);
    }

    /**
     * 筛选下拉的选项：只返回校友圈数据里实际出现过的值。
     */
    public AlumniCircleFilters filters(CurrentUserPrincipal currentUser) {
        requireStudentRole(currentUser);
        List<GraduateRecord> alumni = loadAlumni(new AlumniCircleQuery(null, null, null, null), null);

        Map<Long, String> collegeNames = new LinkedHashMap<>();
        Map<Long, String> majorNames = new LinkedHashMap<>();
        Map<Long, Long> majorColleges = new LinkedHashMap<>();
        Set<Integer> graduationYears = new TreeSet<>(Comparator.reverseOrder());

        for (GraduateRecord record : alumni) {
            collegeNames.putIfAbsent(record.collegeId(), record.collegeName());
            majorNames.putIfAbsent(record.majorId(), record.majorName());
            majorColleges.putIfAbsent(record.majorId(), record.collegeId());
            if (record.graduationYear() != null) {
                graduationYears.add(record.graduationYear());
            }
        }

        List<AlumniCircleFilters.CollegeOption> colleges = collegeNames.entrySet().stream()
                .map(entry -> new AlumniCircleFilters.CollegeOption(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparing(AlumniCircleFilters.CollegeOption::collegeName))
                .toList();

        List<AlumniCircleFilters.MajorOption> majors = majorNames.entrySet().stream()
                .map(entry -> new AlumniCircleFilters.MajorOption(
                        entry.getKey(),
                        entry.getValue(),
                        majorColleges.get(entry.getKey())
                ))
                .sorted(Comparator.comparing(AlumniCircleFilters.MajorOption::majorName))
                .toList();

        return new AlumniCircleFilters(colleges, majors, List.copyOf(graduationYears));
    }

    /**
     * 校友圈的数据范围：有效档案 + 有效当前去向 + 已到毕业日期。
     *
     * <p>「有效当前去向」是内连接口径：没有当前去向的毕业生（待确认）不属于校友圈，
     * 只出现在管理员的统计报表里。</p>
     */
    private List<GraduateRecord> loadAlumni(AlumniCircleQuery query, String destinationType) {
        GraduateRecordQuery recordQuery = new GraduateRecordQuery(
                query.collegeId(),
                query.majorId(),
                query.graduationYear(),
                destinationType,
                null
        );
        LocalDate today = LocalDate.now(clock);

        return graduateRecordQueryService.loadAll(recordQuery).stream()
                .filter(GraduateRecord::hasCurrentDestination)
                .filter(record -> GraduateRecordQueryService.hasGraduated(record.graduationDate(), today))
                .toList();
    }

    private AlumniCircleItem toItem(GraduateRecord record) {
        return new AlumniCircleItem(
                record.studentName(),
                record.graduationYear(),
                record.collegeName(),
                record.majorName(),
                record.destinationType(),
                record.employerOrSchool(),
                record.studyMajor(),
                record.locationProvince(),
                record.locationCity()
        );
    }

    private String normalizeDestinationType(String destinationType) {
        if (destinationType == null || destinationType.isBlank()) {
            return null;
        }
        String normalized = destinationType.strip().toUpperCase(Locale.ROOT);
        if (!DESTINATION_TYPES.contains(normalized)) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_FAILED",
                    "校友圈的去向类别只能是 EMPLOYED、FURTHER_STUDY 或 UNEMPLOYED"
            );
        }
        return normalized;
    }

    private void requireStudentRole(CurrentUserPrincipal currentUser) {
        if (currentUser == null || !"STUDENT".equals(currentUser.role())) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "校友圈只对学生开放"
            );
        }
    }
}
