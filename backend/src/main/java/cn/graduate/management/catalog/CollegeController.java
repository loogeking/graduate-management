package cn.graduate.management.catalog;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/colleges")
public class CollegeController {

    private final CollegeService collegeService;

    public CollegeController(CollegeService collegeService) {
        this.collegeService = collegeService;
    }

    @GetMapping
    public ApiResponse<List<CollegeService.CollegeData>> list(
            @RequestParam(defaultValue = "false") boolean includeDisabled,
            Authentication authentication
    ) {
        CurrentUserPrincipal currentUser =
                (CurrentUserPrincipal) authentication.getPrincipal();
        if (includeDisabled && !"SUPER_ADMIN".equals(currentUser.role())) {
            throw new cn.graduate.management.common.BusinessException(
                    org.springframework.http.HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "只有超级管理员可以查询停用学院"
            );
        }
        return new ApiResponse<>("OK", "查询成功", collegeService.list(includeDisabled));
    }

    @GetMapping("/{id}")
    public ApiResponse<CollegeService.CollegeData> detail(@PathVariable Long id) {
        return new ApiResponse<>("OK", "查询成功", collegeService.findOne(id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id, Authentication authentication) {
        CurrentUserPrincipal currentUser =
                (CurrentUserPrincipal) authentication.getPrincipal();
        if (!"SUPER_ADMIN".equals(currentUser.role())) {
            throw new cn.graduate.management.common.BusinessException(
                    org.springframework.http.HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "只有超级管理员可以删除学院"
            );
        }
        collegeService.delete(id);
        return new ApiResponse<>("OK", "学院已删除", null);
    }

    @PostMapping
    public ResponseEntity<ApiResponse<CollegeService.CollegeData>> create(
            @Valid @RequestBody CreateCollegeRequest request
    ) {
        CollegeService.CollegeData college = collegeService.create(
                request.collegeCode(),
                request.collegeName()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>("OK", "学院创建成功", college));
    }

    @PatchMapping("/{id}")
    public ApiResponse<CollegeService.CollegeData> update(
            @PathVariable Long id,
            @Valid @RequestBody PatchCollegeRequest request
    ) {
        return new ApiResponse<>("OK", "学院更新成功", collegeService.update(id, request));
    }

    public record CreateCollegeRequest(
            @NotBlank(message = "学院编号不能为空")
            @Size(max = 32, message = "学院编号不能超过 32 个字符")
            @Pattern(
                    regexp = "^[A-Za-z0-9][A-Za-z0-9_-]*$",
                    message = "学院编号只能以字母或数字开头，由字母、数字、下划线、连字符组成"
            )
            String collegeCode,
            @NotBlank(message = "学院名称不能为空")
            @Size(max = 100, message = "学院名称不能超过 100 个字符")
            String collegeName
    ) {
    }

    public record PatchCollegeRequest(
            @Size(max = 32, message = "学院编号不能超过 32 个字符")
            @Pattern(
                    regexp = "^[A-Za-z0-9][A-Za-z0-9_-]*$",
                    message = "学院编号只能以字母或数字开头，由字母、数字、下划线、连字符组成"
            )
            String collegeCode,
            @Size(max = 100, message = "学院名称不能超过 100 个字符")
            @Pattern(regexp = ".*\\S.*", message = "学院名称不能只有空格")
            String collegeName,
            Boolean enabled
    ) {
    }
}
