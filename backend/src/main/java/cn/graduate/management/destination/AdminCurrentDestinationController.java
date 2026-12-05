package cn.graduate.management.destination;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.auth.CurrentUserService;
import cn.graduate.management.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 管理员直接新增、修改和删除某名学生的当前有效去向。
 * 学院管理员只能维护本学院学生，超级管理员可维护全校；读取允许跨学院。
 */
@RestController
@RequestMapping("/api/admin/current-destinations")
public class AdminCurrentDestinationController {

    private final CurrentDestinationService currentDestinationService;
    private final CurrentUserService currentUserService;

    public AdminCurrentDestinationController(
            CurrentDestinationService currentDestinationService,
            CurrentUserService currentUserService
    ) {
        this.currentDestinationService = currentDestinationService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/{studentId}")
    public ApiResponse<CurrentDestinationService.AdminCurrentDestinationState> detail(
            @PathVariable Long studentId
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return new ApiResponse<>(
                "OK",
                "查询成功",
                currentDestinationService.findForAdmin(currentUser, studentId)
        );
    }

    @PostMapping("/{studentId}")
    public ResponseEntity<ApiResponse<CurrentDestinationService.CurrentDestinationData>> create(
            @PathVariable Long studentId,
            @Valid @RequestBody DestinationRequest request
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        CurrentDestinationService.CurrentDestinationData created =
                currentDestinationService.create(
                        currentUser,
                        studentId,
                        request.destinationType(),
                        request.employerOrSchool(),
                        request.studyMajor(),
                        request.locationProvince(),
                        request.locationCity(),
                        request.employmentDate(),
                        request.enrollmentDate()
                );
        return ResponseEntity.status(HttpStatus.CREATED).body(
                new ApiResponse<>("OK", "当前去向已新增", created)
        );
    }

    @PatchMapping("/{studentId}")
    public ApiResponse<CurrentDestinationService.CurrentDestinationData> update(
            @PathVariable Long studentId,
            @Valid @RequestBody DestinationRequest request
    ) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        return new ApiResponse<>(
                "OK",
                "当前去向已更新",
                currentDestinationService.update(
                        currentUser,
                        studentId,
                        request.destinationType(),
                        request.employerOrSchool(),
                        request.studyMajor(),
                        request.locationProvince(),
                        request.locationCity(),
                        request.employmentDate(),
                        request.enrollmentDate()
                )
        );
    }

    @DeleteMapping("/{studentId}")
    public ApiResponse<Void> delete(@PathVariable Long studentId) {
        CurrentUserPrincipal currentUser = currentUserService.requireCurrentUser();
        currentDestinationService.delete(currentUser, studentId);
        return new ApiResponse<>("OK", "当前去向已删除", null);
    }

    public record DestinationRequest(
            @NotBlank(message = "请选择去向类别")
            @Pattern(
                    regexp = "EMPLOYED|FURTHER_STUDY|UNEMPLOYED",
                    message = "去向类别只能是 EMPLOYED、FURTHER_STUDY 或 UNEMPLOYED"
            )
            String destinationType,
            @Size(max = 200, message = "就业单位或升学院校最多 200 个字符")
            String employerOrSchool,
            @Size(max = 100, message = "升学专业最多 100 个字符")
            String studyMajor,
            @Size(max = 50, message = "省份名称最多 50 个字符")
            String locationProvince,
            @Size(max = 50, message = "城市名称最多 50 个字符")
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate
    ) {
    }
}
