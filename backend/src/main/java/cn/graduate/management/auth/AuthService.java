package cn.graduate.management.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuthService {

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public AuthService(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    public AuthenticatedUser authenticate(String loginNo, String password) {
        if (password == null) {
            throw new BadCredentialsException("账号或密码错误");
        }

        AuthenticatedUser user = findEnabledByLoginNo(loginNo);
        if (!passwordEncoder.matches(password, user.passwordHash())) {
            throw new BadCredentialsException("账号或密码错误");
        }

        return user;
    }

    public AuthenticatedUser findEnabledByLoginNo(String loginNo) {
        if (loginNo == null || loginNo.isBlank()) {
            throw new BadCredentialsException("账号或密码错误");
        }

        List<AuthenticatedUser> users = jdbcTemplate.query(
                """
                SELECT id, login_no, password_hash, role, college_id, enabled
                FROM SYS_USER
                WHERE login_no = ?
                """,
                (resultSet, rowNumber) -> new AuthenticatedUser(
                        resultSet.getLong("id"),
                        resultSet.getString("login_no"),
                        resultSet.getString("password_hash"),
                        resultSet.getString("role"),
                        resultSet.getObject("college_id", Long.class),
                        resultSet.getBoolean("enabled")
                ),
                loginNo
        );

        if (users.isEmpty()) {
            throw new BadCredentialsException("账号或密码错误");
        }

        AuthenticatedUser user = users.get(0);

        if (!user.enabled()) {
            throw new BadCredentialsException("账号或密码错误");
        }

        return user;
    }

    public record AuthenticatedUser(
            Long id,
            String loginNo,
            String passwordHash,
            String role,
            Long collegeId,
            boolean enabled
    ) {
    }
}
