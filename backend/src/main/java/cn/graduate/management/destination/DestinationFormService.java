package cn.graduate.management.destination;

import cn.graduate.management.auth.CurrentUserPrincipal;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * 去向表单的服务端校验。对应阶段 3 的「去向表单和就业、升学、待业字段校验」。
 *
 * 校验与字段清理只在这里实现一次：预校验接口直接返回结果，提交接口用 {@link #prepare}
 * 拿到学生档案与清理后的字段后写库。前端限制不能替代这里的校验。
 */
@Service
public class DestinationFormService {

    private final GraduationEligibilityService graduationEligibilityService;

    public DestinationFormService(GraduationEligibilityService graduationEligibilityService) {
        this.graduationEligibilityService = graduationEligibilityService;
    }

    public ValidatedDestination validate(
            CurrentUserPrincipal currentUser,
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate
    ) {
        return prepare(
                currentUser,
                destinationType,
                employerOrSchool,
                studyMajor,
                locationProvince,
                locationCity,
                employmentDate,
                enrollmentDate
        ).destination();
    }

    /**
     * 校验并返回写入申请所需的学生档案标识与清理后的字段。
     */
    public PreparedDestination prepare(
            CurrentUserPrincipal currentUser,
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate
    ) {
        // 先确认角色、本人档案有效，再按毕业日期判断填报资格。
        GraduationEligibilityService.EligibilityData eligibility =
                graduationEligibilityService.check(currentUser);
        graduationEligibilityService.requireEligible(
                eligibility.graduationDate(),
                eligibility.today()
        );

        DestinationFieldRules.Values values = DestinationFieldRules.normalize(
                destinationType,
                employerOrSchool,
                studyMajor,
                locationProvince,
                locationCity,
                employmentDate,
                enrollmentDate
        );
        return new PreparedDestination(
                eligibility.studentProfileId(),
                new ValidatedDestination(
                        values.destinationType(),
                        values.employerOrSchool(),
                        values.studyMajor(),
                        values.locationProvince(),
                        values.locationCity(),
                        values.employmentDate(),
                        values.enrollmentDate()
                )
        );
    }

    public record ValidatedDestination(
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate
    ) {
    }

    public record PreparedDestination(
            Long studentProfileId,
            ValidatedDestination destination
    ) {
    }
}
