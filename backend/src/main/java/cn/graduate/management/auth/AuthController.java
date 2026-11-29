package cn.graduate.management.auth;

import cn.graduate.management.common.ApiResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final CsrfTokenRepository csrfTokenRepository;
    private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();
    private final SecurityContextRepository securityContextRepository =
            new HttpSessionSecurityContextRepository();

    public AuthController(AuthService authService, CsrfTokenRepository csrfTokenRepository) {
        this.authService = authService;
        this.csrfTokenRepository = csrfTokenRepository;
    }

    @PostMapping("/login")
    public ApiResponse<LoginData> login(
            @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthService.AuthenticatedUser user =
                authService.authenticate(request.loginNo(), request.password());

        HttpSession existingSession = httpRequest.getSession(false);
        if (existingSession != null) {
            httpRequest.changeSessionId();
        }

        CurrentUserPrincipal currentUser = new CurrentUserPrincipal(
                user.id(),
                user.loginNo(),
                user.role(),
                user.collegeId()
        );
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                currentUser,
                null,
                currentUser.getAuthorities()
        );

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);
        csrfTokenRepository.saveToken(null, httpRequest, httpResponse);

        return new ApiResponse<>(
                "OK",
                "登录成功",
                new LoginData(user.id(), user.loginNo(), user.role(), user.collegeId())
        );
    }

    @GetMapping("/me")
    public ApiResponse<LoginData> currentUser(Authentication authentication) {
        CurrentUserPrincipal user = (CurrentUserPrincipal) authentication.getPrincipal();
        return new ApiResponse<>(
                "OK",
                "查询成功",
                new LoginData(user.id(), user.loginNo(), user.role(), user.collegeId())
        );
    }

    @GetMapping("/csrf")
    public ApiResponse<String> csrf(CsrfToken csrfToken) {
        return new ApiResponse<>("OK", "请求令牌已准备", csrfToken.getToken());
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication
    ) {
        logoutHandler.logout(request, response, authentication);
        csrfTokenRepository.saveToken(null, request, response);
        return new ApiResponse<>("OK", "退出成功", null);
    }

    public record LoginRequest(
            String loginNo,
            String password
    ) {
    }

    public record LoginData(
            Long id,
            String loginNo,
            String role,
            Long collegeId
    ) {
    }
}
