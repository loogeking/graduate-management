package cn.graduate.management.catalog;

import cn.graduate.management.auth.CurrentUserPrincipal;
import cn.graduate.management.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
@RequestMapping("/api/majors")
public class MajorController {

    private final MajorService majorService;

    public MajorController(MajorService majorService) {
        this.majorService = majorService;
    }

    @GetMapping
    public ApiResponse<List<MajorService.MajorData>> list(
            @RequestParam(required = false) Long collegeId,
            @RequestParam(defaultValue = "false") boolean includeDisabled,
            Authentication authentication
    ) {
        CurrentUserPrincipal currentUser =
                (CurrentUserPrincipal) authentication.getPrincipal();
        if (includeDisabled && !"SUPER_ADMIN".equals(currentUser.role())) {
            throw new cn.graduate.management.common.BusinessException(
                    org.springframework.http.HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "只有超级管理员可以查询停用专业"
            );
        }
        return new ApiResponse<>(
                "OK",
                "查询成功",
                majorService.list(collegeId, includeDisabled)
        );
    }

    @GetMapping("/{id}")
    public ApiResponse<MajorService.MajorData> detail(@PathVariable Long id) {
        return new ApiResponse<>("OK", "查询成功", majorService.findOne(id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id, Authentication authentication) {
        CurrentUserPrincipal currentUser =
                (CurrentUserPrincipal) authentication.getPrincipal();
        if (!"SUPER_ADMIN".equals(currentUser.role())) {
            throw new cn.graduate.management.common.BusinessException(
                    org.springframework.http.HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "只有超级管理员可以删除专业"
            );
        }
        majorService.delete(id);
        return new ApiResponse<>("OK", "专业已删除", null);
    }

    @PostMapping
    public ResponseEntity<ApiResponse<MajorService.MajorData>> create(
            @Valid @RequestBody CreateMajorRequest request
    ) {
        MajorService.MajorData major = majorService.create(
                request.majorCode(),
                request.majorName(),
                request.collegeId()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>("OK", "专业创建成功", major));
    }

    @PatchMapping("/{id}")
    public ApiResponse<MajorService.MajorData> update(
            @PathVariable Long id,
            @Valid @RequestBody PatchMajorRequest request
    ) {
        return new ApiResponse<>("OK", "专业更新成功", majorService.update(id, request));
    }

    public record CreateMajorRequest(
            @NotBlank(message = "专业编号不能为空")
            @Size(max = 32, message = "专业编号不能超过 32 个字符")
            @Pattern(
                    regexp = "^[A-Za-z0-9][A-Za-z0-9_-]*$",
                    message = "专业编号只能以字母或数字开头，由字母、数字、下划线、连字符组成"
            )
            String majorCode,
            @NotBlank(message = "专业名称不能为空")
            @Size(max = 100, message = "专业名称不能超过 100 个字符")
            String majorName,
            @NotNull(message = "请选择所属学院")
            Long collegeId
    ) {
    }

    public record PatchMajorRequest(
            @Size(max = 32, message = "专业编号不能超过 32 个字符")
            @Pattern(
                    regexp = "^[A-Za-z0-9][A-Za-z0-9_-]*$",
                    message = "专业编号只能以字母或数字开头，由字母、数字、下划线、连字符组成"
            )
            String majorCode,
            @Size(max = 100, message = "专业名称不能超过 100 个字符")
            @Pattern(regexp = ".*\\S.*", message = "专业名称不能只有空格")
            String majorName,
            Boolean enabled
    ) {
    }
}
