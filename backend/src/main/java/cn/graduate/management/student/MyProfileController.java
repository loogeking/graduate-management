package cn.graduate.management.student;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.auth.CurrentUserService;
import cn.graduate.management.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
public class MyProfileController {

    private final StudentProfileService studentProfileService;
    private final CurrentUserService currentUserService;

    public MyProfileController(
            StudentProfileService studentProfileService,
            CurrentUserService currentUserService
    ) {
        this.studentProfileService = studentProfileService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/profile")
    public ApiResponse<StudentProfileService.OwnProfileData> ownProfile() {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return new ApiResponse<>(
                "OK",
                "查询成功",
                studentProfileService.findOwnProfile(currentUser)
        );
    }
}