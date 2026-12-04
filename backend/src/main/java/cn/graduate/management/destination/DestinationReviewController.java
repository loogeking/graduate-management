package cn.graduate.management.destination;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.auth.CurrentUserService;
import cn.graduate.management.common.ApiResponse;
import cn.graduate.management.common.PageData;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学院管理员与超级管理员查看审核队列并审核通过学生去向申请。
 * 退回、学生修改重交与当前去向更新在后续任务接入。
 */
@RestController
@RequestMapping("/api/admin/destination-submissions")
public class DestinationReviewController {

    private final DestinationReviewService destinationReviewService;
    private final CurrentUserService currentUserService;

    public DestinationReviewController(
            DestinationReviewService destinationReviewService,
            CurrentUserService currentUserService
    ) {
        this.destinationReviewService = destinationReviewService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public ApiResponse<PageData<DestinationReviewService.ReviewSubmission>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long collegeId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return new ApiResponse<>(
                "OK",
                "查询成功",
                destinationReviewService.list(
                        currentUser,
                        status,
                        collegeId,
                        keyword,
                        page,
                        pageSize
                )
        );
    }

    @PostMapping("/{id}/review")
    public ApiResponse<DestinationReviewService.ReviewSubmission> review(
            @PathVariable Long id,
            @Valid @RequestBody ReviewRequest request
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        DestinationReviewService.ReviewSubmission submission = destinationReviewService.review(
                currentUser,
                id,
                request.decision(),
                request.comment()
        );
        String message = "APPROVED".equals(request.decision())
                ? "审核通过"
                : "申请已退回，学生可修改后重新提交";
        return new ApiResponse<>("OK", message, submission);
    }

    public record ReviewRequest(
            @NotBlank(message = "请选择审核结果")
            @Pattern(
                    regexp = "APPROVED|RETURNED",
                    message = "审核结果只能是 APPROVED 或 RETURNED"
            )
            String decision,
            @Size(max = 500, message = "审核意见最多 500 个字符")
            String comment
    ) {
    }
}
