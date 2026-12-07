package cn.graduate.management.destination;

import cn.graduate.management.common.BusinessException;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 毕业去向表单的字段规则：类别取值、必填字段、字段长度、汉字校验，以及按类别清理失效字段。
 *
 * 与《开发协作与验收文档》第 4.4 节保持一致：
 * - 就业必须填写就业单位，只保存就业日期；
 * - 升学必须填写升学院校和升学专业，只保存入学日期；
 * - 待业不保存单位、院校、专业和日期。
 *
 * 就业单位 / 升学院校、升学专业只接受汉字（2026-12-07 需求），不接受字母、数字和符号。
 */
final class DestinationFieldRules {

    static final String EMPLOYED = "EMPLOYED";
    static final String FURTHER_STUDY = "FURTHER_STUDY";
    static final String UNEMPLOYED = "UNEMPLOYED";

    static final String ADMIN_CREATE = "ADMIN_CREATE";
    static final String ADMIN_UPDATE = "ADMIN_UPDATE";
    static final String ADMIN_DELETE = "ADMIN_DELETE";
    static final String STUDENT_APPROVED = "STUDENT_APPROVED";

    static final List<String> TYPES = List.of(EMPLOYED, FURTHER_STUDY, UNEMPLOYED);

    private static final int EMPLOYER_MAX_LENGTH = 200;
    private static final int STUDY_MAJOR_MAX_LENGTH = 100;
    private static final int LOCATION_MAX_LENGTH = 50;

    /** 只接受汉字：CJK 扩展 A 与基本区，不含字母、数字、空格和标点。 */
    private static final Pattern HAN_ONLY = Pattern.compile("^[\\u3400-\\u4DBF\\u4E00-\\u9FFF]+$");

    private DestinationFieldRules() {
    }

    static Values normalize(
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate
    ) {
        String type = destinationType == null
                ? null
                : destinationType.strip().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(type)) {
            throw invalid("去向类别只能是就业、升学或待业");
        }

        String employer = trimToNull(employerOrSchool);
        String major = trimToNull(studyMajor);
        String province = trimToNull(locationProvince);
        String city = trimToNull(locationCity);
        if (employer != null && employer.length() > EMPLOYER_MAX_LENGTH) {
            throw invalid("就业单位或升学院校最多 " + EMPLOYER_MAX_LENGTH + " 个字符");
        }
        if (major != null && major.length() > STUDY_MAJOR_MAX_LENGTH) {
            throw invalid("升学专业最多 " + STUDY_MAJOR_MAX_LENGTH + " 个字符");
        }
        if ((province != null && province.length() > LOCATION_MAX_LENGTH)
                || (city != null && city.length() > LOCATION_MAX_LENGTH)) {
            throw invalid("省市名称最多 " + LOCATION_MAX_LENGTH + " 个字符");
        }

        return switch (type) {
            case EMPLOYED -> {
                if (employer == null) {
                    throw invalid("就业必须填写就业单位");
                }
                if (!isHanOnly(employer)) {
                    throw invalid("就业单位只能填写汉字");
                }
                if (province == null || city == null) {
                    throw invalid("就业必须选择就业地点");
                }
                // 切换为就业后，升学院校、升学专业和入学日期都不再保留。
                yield new Values(EMPLOYED, employer, null, province, city, employmentDate, null);
            }
            case FURTHER_STUDY -> {
                if (employer == null) {
                    throw invalid("升学必须填写升学院校");
                }
                if (!isHanOnly(employer)) {
                    throw invalid("升学院校只能填写汉字");
                }
                if (major == null) {
                    throw invalid("升学必须填写升学专业");
                }
                if (!isHanOnly(major)) {
                    throw invalid("升学专业只能填写汉字");
                }
                if (province == null || city == null) {
                    throw invalid("升学必须选择升学省市");
                }
                // 切换为升学后，就业日期不再保留。
                yield new Values(FURTHER_STUDY, employer, major, province, city, null, enrollmentDate);
            }
            default -> new Values(UNEMPLOYED, null, null, null, null, null, null);
        };
    }

    static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    static boolean isHanOnly(String value) {
        return value != null && HAN_ONLY.matcher(value).matches();
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }

    record Values(
            String destinationType,
            String employerOrSchool,
            String studyMajor,
            String locationProvince,
            String locationCity,
            LocalDate employmentDate,
            LocalDate enrollmentDate
    ) {
    }
}
