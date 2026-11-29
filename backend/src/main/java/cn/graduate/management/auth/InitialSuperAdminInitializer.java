package cn.graduate.management.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class InitialSuperAdminInitializer implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(InitialSuperAdminInitializer.class);

    private final AccountService accountService;
    private final String loginNo;
    private final String password;

    public InitialSuperAdminInitializer(
            AccountService accountService,
            @Value("${app.bootstrap.super-admin.login-no:}") String loginNo,
            @Value("${app.bootstrap.super-admin.password:}") String password
    ) {
        this.accountService = accountService;
        this.loginNo = loginNo;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (loginNo.isBlank() && password.isBlank()) {
            return;
        }
        if (loginNo.isBlank() || password.isBlank()) {
            throw new IllegalStateException(
                    "初始超级管理员登录编号和密码必须同时配置"
            );
        }
        if (accountService.createInitialSuperAdmin(loginNo, password)) {
            logger.info("Created the configured initial super-admin account");
        }
    }
}
