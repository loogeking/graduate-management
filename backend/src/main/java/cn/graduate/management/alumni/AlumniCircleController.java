package cn.graduate.management.alumni;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.auth.CurrentUserService;
import cn.graduate.management.common.ApiResponse;
import cn.graduate.management.common.PageData;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 校友圈：学生查看同届同学的姓名与脱敏去向。
 *
 * <p>权限只到「已登录学生」。是否到达毕业日期不影响访问权限（未毕业学生也能浏览），
 * 但未毕业的学生不会出现在列表里。</p>
 */
@RestController
@RequestMapping("/api/alumni-circle")
public class AlumniCircleController {

    private final AlumniCircleService alumniCircleService;
    private final CurrentUserService currentUserService;

    public AlumniCircleController(
            AlumniCircleService alumniCircleService,
            CurrentUserService currentUserService
    ) {
        this.alumniCircleService = alumniCircleService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public ApiResponse<PageData<AlumniCircleItem>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) Long collegeId,
            @RequestParam(required = false) Long majorId,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String destinationType
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        AlumniCircleQuery query = new AlumniCircleQuery(
                collegeId,
                majorId,
                graduationYear,
                destinationType
        );
        return new ApiResponse<>(
                "OK",
                "查询成功",
                alumniCircleService.list(currentUser, page, pageSize, query)
        );
    }

    @GetMapping("/filters")
    public ApiResponse<AlumniCircleFilters> filters() {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return new ApiResponse<>(
                "OK",
                "查询成功",
                alumniCircleService.filters(currentUser)
        );
    }
}
