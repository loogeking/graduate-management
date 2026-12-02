package cn.graduate.management.student;

import cn.graduate.management.common.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * 学生初始密码规则：8 至 20 个字符，且大写字母、小写字母、数字、符号四类中至少包含三类。
 */
final class PasswordPolicy {

    private static final int MIN_LENGTH = 8;
    private static final int MAX_LENGTH = 20;
    private static final int MIN_CATEGORIES = 3;

    private PasswordPolicy() {
    }

    static void validate(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < MIN_LENGTH || rawPassword.length() > MAX_LENGTH) {
            throw invalid("密码长度必须为 8 至 20 个字符");
        }
        if (countCategories(rawPassword) < MIN_CATEGORIES) {
            throw invalid("密码需包含大写字母、小写字母、数字、符号中的至少三类");
        }
    }

    static boolean isValid(String rawPassword) {
        return rawPassword != null
                && rawPassword.length() >= MIN_LENGTH
                && rawPassword.length() <= MAX_LENGTH
                && countCategories(rawPassword) >= MIN_CATEGORIES;
    }

    private static int countCategories(String rawPassword) {
        int categories = 0;
        if (rawPassword.chars().anyMatch(Character::isLowerCase)) {
            categories++;
        }
        if (rawPassword.chars().anyMatch(Character::isUpperCase)) {
            categories++;
        }
        if (rawPassword.chars().anyMatch(Character::isDigit)) {
            categories++;
        }
        if (rawPassword.chars().anyMatch(character -> !Character.isLetterOrDigit(character))) {
            categories++;
        }
        return categories;
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }
}