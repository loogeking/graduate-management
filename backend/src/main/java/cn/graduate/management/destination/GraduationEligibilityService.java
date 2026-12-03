package cn.graduate.management.destination;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.common.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 学生毕业日期资格校验。
 *
 * 规则来自《开发协作与验收文档》第 4.3 节：学生只有在当前日期大于或等于
 * graduation_date 时才可以填报毕业去向。本服务同时提供给页面展示和后续的提交接口复用，
 * 前端隐藏表单不能替代后端校验。
 */
@Service
public class GraduationEligibilityService {

    private final JdbcTemplate jdbcTemplate;

    public GraduationEligibilityService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 查询登录学生本人的毕业日期资格。只按登录身份定位，不接受任何学生标识参数。
     */
    public EligibilityData check(CurrentUserPrincipal currentUser) {
        if (currentUser == null || !"STUDENT".equals(currentUser.role())) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "只有学生可以查询毕业日期资格"
            );
        }

        ProfileRow profile = findProfileByUserId(currentUser.id());
        if (profile == null || profile.deletedAt() != null) {
            throw new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "RESOURCE_NOT_FOUND",
                    "学生档案不存在或已删除"
            );
        }

        return evaluate(profile, LocalDate.now());
    }

    /**
     * 供后续「提交毕业去向」等写操作复用：未达到毕业日期时抛出 400。
     * 前端已经隐藏或禁用表单时，后端仍必须调用本方法重新校验。
     */
    public void requireEligible(LocalDate graduationDate, LocalDate today) {
        if (!isEligible(graduationDate, today)) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_FAILED",
                    "尚未达到毕业日期（" + graduationDate + "），暂时不能填报毕业去向"
            );
        }
    }

    /**
     * 纯日期判断：当前日期大于或等于毕业日期即视为具备资格。
     * 当天和毕业日期之后都返回 true，只有毕业日期之前返回 false。
     */
    public static boolean isEligible(LocalDate graduationDate, LocalDate today) {
        return graduationDate != null && today != null && !today.isBefore(graduationDate);
    }

    private EligibilityData evaluate(ProfileRow profile, LocalDate today) {
        boolean eligible = isEligible(profile.graduationDate(), today);
        long daysUntilGraduation = eligible || profile.graduationDate() == null
                ? 0
                : ChronoUnit.DAYS.between(today, profile.graduationDate());
        String message = eligible
                ? "已达到毕业日期，可以填报毕业去向"
                : "尚未达到毕业日期，还需等待 " + daysUntilGraduation + " 天";
        return new EligibilityData(
                profile.id(),
                profile.studentNo(),
                profile.studentName(),
                profile.graduationDate(),
                today,
                eligible,
                daysUntilGraduation,
                message
        );
    }

    private ProfileRow findProfileByUserId(Long userId) {
        List<ProfileRow> profiles = jdbcTemplate.query(
                """
                SELECT id, student_no, student_name, graduation_date, deleted_at
                FROM STUDENT_PROFILE
                WHERE user_id = ?
                """,
                (resultSet, rowNumber) -> new ProfileRow(
                        resultSet.getLong("id"),
                        resultSet.getString("student_no"),
                        resultSet.getString("student_name"),
                        resultSet.getObject("graduation_date", LocalDate.class),
                        resultSet.getObject("deleted_at", LocalDateTime.class)
                ),
                userId
        );
        return profiles.isEmpty() ? null : profiles.get(0);
    }

    private record ProfileRow(
            Long id,
            String studentNo,
            String studentName,
            LocalDate graduationDate,
            LocalDateTime deletedAt
    ) {
    }

    public record EligibilityData(
            Long studentProfileId,
            String studentNo,
            String studentName,
            LocalDate graduationDate,
            LocalDate today,
            boolean eligible,
            long daysUntilGraduation,
            String message
    ) {
    }
}
