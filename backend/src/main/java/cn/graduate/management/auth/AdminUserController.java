package cn.graduate.management.auth;

import cn.graduate.management.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final AccountService accountService;

    public AdminUserController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AccountService.CreatedAccount>> createAdmin(
            @Valid @RequestBody CreateAdminRequest request
    ) {
        if (request.role() != null && !"ADMIN".equals(request.role())) {
            throw new cn.graduate.management.common.BusinessException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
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

    public record CreateAdminRequest(
            @NotBlank @Size(max = 64) String loginNo,
            @NotBlank @Size(min = 8, max = 128) String password,
            @NotNull Long collegeId,
            String role
    ) {
    }
}
