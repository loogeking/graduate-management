package cn.graduate.management.statistics;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.auth.CurrentUserService;
import cn.graduate.management.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 分类统计：管理员按学院、专业和毕业年份查看四类去向人数。
 */
@RestController
@RequestMapping("/api/admin/statistics")
public class DestinationStatisticsController {

    private final DestinationStatisticsService destinationStatisticsService;
    private final CurrentUserService currentUserService;

    public DestinationStatisticsController(
            DestinationStatisticsService destinationStatisticsService,
            CurrentUserService currentUserService
    ) {
        this.destinationStatisticsService = destinationStatisticsService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/destinations")
    public ApiResponse<DestinationStatistics> destinations(
            @RequestParam(required = false) Long collegeId,
            @RequestParam(required = false) Long majorId,
            @RequestParam(required = false) Integer graduationYear
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        DestinationStatisticsQuery query = new DestinationStatisticsQuery(
                collegeId,
                majorId,
                graduationYear
        );
        return new ApiResponse<>(
                "OK",
                "查询成功",
                destinationStatisticsService.get(currentUser, query)
        );
    }
}
