package cn.graduate.management.auth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("local")
class AccountServiceTest {

    private static final String STUDENT_LOGIN = "handoff-test-student";
    private static final String FIRST_SUPER_LOGIN = "handoff-test-bootstrap-one";
    private static final String SECOND_SUPER_LOGIN = "handoff-test-bootstrap-two";
    private static final String PASSWORD = "StudentPassword123!";

    @Autowired
    private AccountService accountService;

    @Autowired
    private AuthService authService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @AfterEach
    void removeTestAccounts() {
        jdbcTemplate.update("DELETE FROM SYS_USER WHERE login_no LIKE 'handoff-test-%'");
    }

    @Test
    void studentAccountUsesAHashAndCanAuthenticateWithItsOriginalPassword() {
        AccountService.CreatedAccount created =
                accountService.createStudentAccount(STUDENT_LOGIN, PASSWORD);

        String passwordHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM SYS_USER WHERE login_no = ?",
                String.class,
                STUDENT_LOGIN
        );

        assertEquals("STUDENT", created.role());
        assertEquals(null, created.collegeId());
        assertNotEquals(PASSWORD, passwordHash);
        assertTrue(passwordEncoder.matches(PASSWORD, passwordHash));
        assertEquals(STUDENT_LOGIN, authService.authenticate(STUDENT_LOGIN, PASSWORD).loginNo());
    }

    @Test
    void studentAccountCreationJoinsAndRollsBackWithTheCallingTransaction() {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        assertThrows(IllegalStateException.class, () -> transactionTemplate.execute(status -> {
            accountService.createStudentAccount(STUDENT_LOGIN, PASSWORD);
            throw new IllegalStateException("force outer transaction rollback");
        }));

        Integer accountCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SYS_USER WHERE login_no = ?",
                Integer.class,
                STUDENT_LOGIN
        );
        assertEquals(0, accountCount);
    }

    @Test
    void bootstrapCreatesOnlyOneSuperAdmin() {
        assertTrue(accountService.createInitialSuperAdmin(FIRST_SUPER_LOGIN, PASSWORD));
        assertFalse(accountService.createInitialSuperAdmin(SECOND_SUPER_LOGIN, PASSWORD));

        Integer secondAccountCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SYS_USER WHERE login_no = ?",
                Integer.class,
                SECOND_SUPER_LOGIN
        );
        assertEquals(0, secondAccountCount);
    }
}
