package cn.graduate.management.destination;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.auth.CurrentUserService;
import cn.graduate.management.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生本人毕业日期资格查询。学生页面据此显示或隐藏去向填报表单。
 */
@RestController
@RequestMapping("/api/me")
public class DestinationEligibilityController {

    private final GraduationEligibilityService graduationEligibilityService;
    private final CurrentUserService currentUserService;

    public DestinationEligibilityController(
            GraduationEligibilityService graduationEligibilityService,
            CurrentUserService currentUserService
    ) {
        this.graduationEligibilityService = graduationEligibilityService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/destination-eligibility")
    public ApiResponse<GraduationEligibilityService.EligibilityData> eligibility() {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return new ApiResponse<>(
                "OK",
                "查询成功",
                graduationEligibilityService.check(currentUser)
        );
    }
}
