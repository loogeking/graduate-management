// 与后端 StudentFieldRules 保持一致的字段取值范围。
export const STUDENT_NO_PATTERN = /^\d{13}$/

// 姓名只允许汉字，可用「·」分隔少数民族姓名，总长 2 至 20 个字符
export const STUDENT_NAME_PATTERN = /^[\u4e00-\u9fa5]+(·[\u4e00-\u9fa5]+)*$/

export function studentNameIssue(name) {
  const text = (name ?? '').trim()
  if (text.length < 2 || text.length > 20) {
    return '姓名只能是 2 至 20 个汉字'
  }
  if (!STUDENT_NAME_PATTERN.test(text)) {
    return '姓名只能包含汉字，可用「·」分隔，例如：阿依古丽·买买提'
  }
  return null
}

export const GENDERS = ['男', '女']

export const POLITICAL_STATUSES = [
  '群众',
  '共青团员',
  '中共预备党员',
  '中共党员',
  '民主党派',
  '无党派人士',
]

export const ETHNICITIES = [
  '汉族', '蒙古族', '回族', '藏族', '维吾尔族', '苗族', '彝族', '壮族',
  '布依族', '朝鲜族', '满族', '侗族', '瑶族', '白族', '土家族', '哈尼族',
  '哈萨克族', '傣族', '黎族', '傈僳族', '佤族', '畲族', '高山族', '拉祜族',
  '水族', '东乡族', '纳西族', '景颇族', '柯尔克孜族', '土族', '达斡尔族', '仫佬族',
  '羌族', '布朗族', '撒拉族', '毛南族', '仡佬族', '锡伯族', '阿昌族', '普米族',
  '塔吉克族', '怒族', '乌孜别克族', '俄罗斯族', '鄂温克族', '德昂族', '保安族', '裕固族',
  '京族', '塔塔尔族', '独龙族', '鄂伦春族', '赫哲族', '门巴族', '珞巴族', '基诺族',
]

/**
 * 初始密码规则：8–20 位，且大写、小写、数字、符号四类中至少含三类。
 * 返回 null 表示通过，否则返回提示文案。
 */
export function passwordIssue(rawPassword) {
  if (!rawPassword || rawPassword.length < 8 || rawPassword.length > 20) {
    return '初始密码长度必须为 8 至 20 个字符'
  }
  let categories = 0
  if (/[a-z]/.test(rawPassword)) categories += 1
  if (/[A-Z]/.test(rawPassword)) categories += 1
  if (/\d/.test(rawPassword)) categories += 1
  if (/[^A-Za-z0-9]/.test(rawPassword)) categories += 1
  return categories >= 3 ? null : '初始密码需包含大写字母、小写字母、数字、符号中的至少三类'
}