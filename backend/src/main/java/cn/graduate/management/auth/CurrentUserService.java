package cn.graduate.management.auth;

import cn.graduate.management.common.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {

    public CurrentUserPrincipal requireCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null ||
                !(authentication.getPrincipal() instanceof CurrentUserPrincipal currentUser)) {
            throw new BadCredentialsException("认证失败或登录状态已失效");
        }
        return currentUser;
    }

    public void requireRole(String role) {
        if (!requireCurrentUser().role().equals(role)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", "当前角色无权执行该操作");
        }
    }

    public void requireCollegeWriteAccess(Long targetCollegeId) {
        CurrentUserPrincipal currentUser = requireCurrentUser();
        if ("SUPER_ADMIN".equals(currentUser.role())) {
            return;
        }
        if ("ADMIN".equals(currentUser.role()) &&
                currentUser.collegeId().equals(targetCollegeId)) {
            return;
        }
        throw new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", "无权维护其他学院的数据");
    }
}
