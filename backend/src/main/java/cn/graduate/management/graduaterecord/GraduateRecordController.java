package cn.graduate.management.graduaterecord;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.auth.CurrentUserService;
import cn.graduate.management.common.ApiResponse;
import cn.graduate.management.common.PageData;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 全校综合查询：把有效学生档案和当前有效去向放在同一张表里。
 *
 * <p>与 {@code /api/admin/student-profiles} 的分工：那个接口服务于档案维护，不返回去向；
 * 本接口服务于「看全校毕业生去哪儿了」，因此同时返回档案归属和当前去向。</p>
 */
@RestController
@RequestMapping("/api/admin/graduate-records")
public class GraduateRecordController {

    private final GraduateRecordQueryService graduateRecordQueryService;
    private final CurrentUserService currentUserService;

    public GraduateRecordController(
            GraduateRecordQueryService graduateRecordQueryService,
            CurrentUserService currentUserService
    ) {
        this.graduateRecordQueryService = graduateRecordQueryService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public ApiResponse<PageData<GraduateRecord>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) Long collegeId,
            @RequestParam(required = false) Long majorId,
            @RequestParam(required = false) Integer graduationYear,
            @RequestParam(required = false) String destinationType,
            @RequestParam(required = false) String keyword
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        GraduateRecordQuery query = new GraduateRecordQuery(
                collegeId,
                majorId,
                graduationYear,
                destinationType,
                keyword
        );
        return new ApiResponse<>(
                "OK",
                "查询成功",
                graduateRecordQueryService.list(currentUser, page, pageSize, query)
        );
    }
}
