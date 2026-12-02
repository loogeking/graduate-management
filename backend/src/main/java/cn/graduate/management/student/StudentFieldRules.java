package cn.graduate.management.student;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 学生档案字段的统一规则。前端、单条补录、名册导入都必须使用同一套取值。
 */
final class StudentFieldRules {

    static final Pattern STUDENT_NO_PATTERN = Pattern.compile("^\\d{13}$");

    static final Pattern STUDENT_NAME_PATTERN =
            Pattern.compile("^[\\u4e00-\\u9fa5]+(·[\\u4e00-\\u9fa5]+)*$");

    static final List<String> GENDERS = List.of("男", "女");

    static final List<String> POLITICAL_STATUSES = List.of(
            "群众",
            "共青团员",
            "中共预备党员",
            "中共党员",
            "民主党派",
            "无党派人士"
    );

    static final List<String> ETHNICITIES = List.of(
            "汉族", "蒙古族", "回族", "藏族", "维吾尔族", "苗族", "彝族", "壮族",
            "布依族", "朝鲜族", "满族", "侗族", "瑶族", "白族", "土家族", "哈尼族",
            "哈萨克族", "傣族", "黎族", "傈僳族", "佤族", "畲族", "高山族", "拉祜族",
            "水族", "东乡族", "纳西族", "景颇族", "柯尔克孜族", "土族", "达斡尔族", "仫佬族",
            "羌族", "布朗族", "撒拉族", "毛南族", "仡佬族", "锡伯族", "阿昌族", "普米族",
            "塔吉克族", "怒族", "乌孜别克族", "俄罗斯族", "鄂温克族", "德昂族", "保安族", "裕固族",
            "京族", "塔塔尔族", "独龙族", "鄂伦春族", "赫哲族", "门巴族", "珞巴族", "基诺族"
    );

    static final List<String> PROVINCES = List.of(
            "北京市", "天津市", "上海市", "重庆市",
            "河北省", "山西省", "辽宁省", "吉林省", "黑龙江省",
            "江苏省", "浙江省", "安徽省", "福建省", "江西省", "山东省",
            "河南省", "湖北省", "湖南省", "广东省", "海南省",
            "四川省", "贵州省", "云南省", "陕西省", "甘肃省", "青海省",
            "内蒙古自治区", "广西壮族自治区", "西藏自治区", "宁夏回族自治区",
            "新疆维吾尔自治区", "香港特别行政区", "澳门特别行政区", "台湾省"
    );

    private StudentFieldRules() {
    }

    static boolean isValidStudentNo(String studentNo) {
        return studentNo != null && STUDENT_NO_PATTERN.matcher(studentNo).matches();
    }

    /**
     * 姓名只允许汉字，可用「·」分隔少数民族姓名；总长度 2 至 20 个字符。
     */
    static boolean isValidStudentName(String studentName) {
        if (studentName == null || studentName.length() < 2 || studentName.length() > 20) {
            return false;
        }
        return STUDENT_NAME_PATTERN.matcher(studentName).matches();
    }

    static boolean isValidGender(String gender) {
        return GENDERS.contains(gender);
    }

    static boolean isValidPoliticalStatus(String politicalStatus) {
        return POLITICAL_STATUSES.contains(politicalStatus);
    }

    static boolean isValidEthnicity(String ethnicity) {
        return ETHNICITIES.contains(ethnicity);
    }

    /**
     * 籍贯以省份开头，例如「江西省鹰潭市」；直辖市允许只写省名，如「上海市」。
     */
    static boolean isValidNativePlace(String nativePlace) {
        if (nativePlace == null || nativePlace.isBlank() || nativePlace.length() > 100) {
            return false;
        }
        String text = nativePlace.strip();
        return PROVINCES.stream().anyMatch(text::startsWith);
    }
}