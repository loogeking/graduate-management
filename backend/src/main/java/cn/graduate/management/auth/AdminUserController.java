package cn.graduate.management.auth;

import cn.graduate.management.common.ApiResponse;
import cn.graduate.management.common.BusinessException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AccountService accountService;
    private final AdminUserService adminUserService;

    public AdminUserController(AccountService accountService, AdminUserService adminUserService) {
        this.accountService = accountService;
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public ApiResponse<List<AdminUserService.AdminData>> list(
            @RequestParam(required = false) Long collegeId,
            @RequestParam(defaultValue = "false") boolean includeDisabled,
            Authentication authentication
    ) {
        requireSuperAdmin(authentication);
        return new ApiResponse<>(
                "OK",
                "查询成功",
                adminUserService.list(collegeId, includeDisabled)
        );
    }

    @GetMapping("/{id}")
    public ApiResponse<AdminUserService.AdminData> detail(
            @PathVariable Long id,
            Authentication authentication
    ) {
        requireSuperAdmin(authentication);
        return new ApiResponse<>("OK", "查询成功", adminUserService.findOne(id));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AccountService.CreatedAccount>> createAdmin(
            @Valid @RequestBody CreateAdminRequest request
    ) {
        if (request.role() != null && !"ADMIN".equals(request.role())) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "VALIDATION_FAILED",
                    "该接口只能创建学院管理员"
            );
        }

        AccountService.CreatedAccount account = accountService.createAdminAccount(
                request.loginNo(),
                request.password(),
                request.collegeId()
        );
        return ResponseEntity.created(URI.create("/api/admin/users/" + account.id()))
                .body(new ApiResponse<>("OK", "管理员创建成功", account));
    }

    @PatchMapping("/{id}")
    public ApiResponse<AdminUserService.AdminData> update(
            @PathVariable Long id,
            @Valid @RequestBody PatchAdminRequest request,
            Authentication authentication
    ) {
        requireSuperAdmin(authentication);
        return new ApiResponse<>("OK", "管理员更新成功", adminUserService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id, Authentication authentication) {
        requireSuperAdmin(authentication);
        adminUserService.delete(id);
        return new ApiResponse<>("OK", "管理员账号已删除", null);
    }

    private void requireSuperAdmin(Authentication authentication) {
        if (authentication == null
                || !(authentication.getPrincipal() instanceof CurrentUserPrincipal currentUser)
                || !"SUPER_ADMIN".equals(currentUser.role())) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "只有超级管理员可以维护管理员账号"
            );
        }
    }

    public record CreateAdminRequest(
            @NotBlank(message = "管理员编号不能为空")
            @Size(max = 64, message = "管理员编号不能超过 64 个字符")
            String loginNo,
            @NotBlank(message = "初始密码不能为空")
            @Size(min = 8, max = 128, message = "密码长度必须为 8 至 128 个字符")
            String password,
            @NotNull(message = "请选择负责学院")
            Long collegeId,
            String role
    ) {
    }

    public record PatchAdminRequest(
            Long collegeId,
            Boolean enabled,
            @Size(min = 8, max = 128, message = "重置密码长度必须为 8 至 128 个字符")
            String password
    ) {
    }
}