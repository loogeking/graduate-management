# D 模块验收样本数据

本目录提供《毕业生信息管理系统_开发协作与验收文档》第 8 节和第 15.10 节所需的虚构样本，
用于验证 **校友圈脱敏阈值**（4 人隐藏、5 人展示）和 **四类统计**
（就业 / 升学 / 未就业 / 待确认）。

- 脚本：[create-statistics-samples.sql](create-statistics-samples.sql)
- 学号统一为 `2099` 开头的 13 位数字，便于识别和清理
- 所有样本账号的初始密码为 `Samples@2026`
- 毕业日期以**执行脚本当天**为 D，因此换一天执行会得到新的一组日期

## 样本清单

学院和专业使用迁移 `V3` 内置的虚构资料：`ISE`（信息与软件工程）/ `SE`（软件工程）、
`SEM`（经济管理学院）/ `ACC`（会计学）。

| 编号 | 学号 | 学院 / 专业 | 毕业日期 | 档案 | 当前去向或申请 | 统计类别 |
| --- | --- | --- | --- | --- | --- | --- |
| T-001 | 2099000000001 | 信息 / 软件工程 | D | 有效 | 就业「示例科技公司」 | 就业 |
| T-002 | 2099000000002 | 信息 / 软件工程 | D | 有效 | 就业 | 就业 |
| T-003 | 2099000000003 | 信息 / 软件工程 | D | 有效 | 就业 | 就业 |
| T-004 | 2099000000004 | 信息 / 软件工程 | D | 有效 | 就业 | 就业 |
| T-005 | 2099000000005 | 信息 / 软件工程 | D | 有效 | 就业 | 就业 |
| T-006 | 2099000000006 | 信息 / 软件工程 | D | 有效 | 升学「示例大学 / 软件工程」 | 升学 |
| T-007 | 2099000000007 | 信息 / 软件工程 | D | 有效 | 未就业 | 未就业 |
| T-008 | 2099000000008 | 信息 / 软件工程 | D | 有效 | 无 | 待确认 |
| T-009 | 2099000000009 | 经管 / 会计学 | D | 有效 | 就业「示例会计师事务所」 | 就业 |
| T-010 | 2099000000010 | 经管 / 会计学 | D | 有效 | 首次申请 `PENDING`，无当前去向 | 待确认 |
| T-011 | 2099000000011 | 经管 / 会计学 | D | 有效 | 首次申请 `RETURNED`，无当前去向 | 待确认 |
| T-012 | 2099000000012 | 信息 / 软件工程 | Y-1 年 12 月 31 日 | 有效 | 就业 | 就业（上一届） |
| T-013 | 2099000000013 | 信息 / 软件工程 | D+1 | 有效 | 无 | 不计入（尚未毕业） |
| T-014 | 2099000000014 | 信息 / 软件工程 | D | **已删除** | 保留历史就业去向 | 不计入（档案已删除） |

`Y` 是执行脚本当天的年份。入学届一律设为「毕业年份 − 4」，
用来检验统计是否误用了 `admission_year`。

## 执行方式

### 方式一：干净数据库（推荐，结果与文档完全一致）

本机已有的数据库里可能有从名册导入的学生，他们会叠加进全校统计数字。
想要得到文档第 15.10 节的预期结果，请单独建一个库：

```powershell
# 1. 建库（表由 Flyway 在后端启动时自动创建）
& 'D:\MySQL\MySQL Server 8.0\bin\mysql.exe' -uroot -p -e "CREATE DATABASE graduate_management_samples CHARACTER SET utf8mb4;"

# 2. 让后端指向这个库启动，Flyway 建表
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://127.0.0.1:3306/graduate_management_samples?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai'
mvn.cmd spring-boot:run

# 3. 另开一个终端执行样本脚本
Get-Content '.\test-data\statistics-samples\create-statistics-samples.sql' -Raw -Encoding UTF8 |
    & 'D:\MySQL\MySQL Server 8.0\bin\mysql.exe' -uroot -p --default-character-set=utf8mb4 graduate_management_samples
```

### 方式二：在当前开发库执行

也可以直接在你平时用的库上执行，脚本开头会先删掉自己上次生成的样本，可重复执行。
但此时**接口返回的全校统计会包含其它已导入的学生**，数字不等于文档预期值，
只能用来观察「删除前后相对变化」。

```powershell
Get-Content '.\test-data\statistics-samples\create-statistics-samples.sql' -Raw -Encoding UTF8 |
    & 'D:\MySQL\MySQL Server 8.0\bin\mysql.exe' -uroot -p --default-character-set=utf8mb4 graduate_management
```

脚本结尾自带两条自检查询，只统计 `2099%` 的样本，因此在两种方式下都会输出预期数字。

## 预期结果

### 四类统计（对应文档 15.10 的预期统计表）

| 筛选条件 | 有效毕业生总数 | 就业 | 升学 | 未就业 | 待确认 |
| --- | --- | --- | --- | --- | --- |
| 全校、全部年份 | 12 | 7 | 1 | 1 | 3 |
| 信息学院、软件工程、Y 年 | 8 | 5 | 1 | 1 | 1 |
| 经管学院、会计学、Y 年 | 3 | 1 | 0 | 0 | 2 |
| 信息学院、软件工程、Y-1 年 | 1 | 1 | 0 | 0 | 0 |

每一步都要检查：**四类之和等于有效毕业生总数**。

### 脱敏阈值验证步骤

1. 学生账号登录校友圈，筛选信息学院、软件工程、Y 年、就业。
2. 当前同组 5 人，核对 `employerOrSchool` **有值**（展现）。
3. 把 `pageSize` 设为 2 逐页翻，核对阈值仍按 5 人计算，不受分页影响。
4. 管理员逻辑删除 T-005（`2099000000005`）的当前去向。
5. 同组降为 4 人，刷新校友圈，核对这几条的 `employerOrSchool` 与 `studyMajor` **均为 null**。
6. 全校统计变为：总数 12、就业 6、升学 1、未就业 1、待确认 4。
7. 再逻辑删除 T-004（`2099000000004`）的学生档案。
8. 全校统计变为：总数 11、就业 5、升学 1、未就业 1、待确认 4。
9. 核对 T-004 账号已停用，该学生从常规查询和校友圈中消失。
10. 核对 T-014 的历史去向从未进入有效人数，T-013 可浏览校友圈但不进入毕业生统计。

## 清理

```sql
DELETE FROM DESTINATION_AUDIT
 WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '2099%');
DELETE FROM CURRENT_DESTINATION
 WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '2099%');
DELETE FROM DESTINATION_SUBMISSION
 WHERE student_profile_id IN (SELECT id FROM STUDENT_PROFILE WHERE student_no LIKE '2099%');
DELETE FROM STUDENT_PROFILE WHERE student_no LIKE '2099%';
DELETE FROM SYS_USER WHERE login_no LIKE '2099%';
```

## 注意

- 脚本会写入 `SYS_USER`、`STUDENT_PROFILE`、`CURRENT_DESTINATION`、`DESTINATION_SUBMISSION` 四张表，
  **不会**写入 `DESTINATION_AUDIT`，因此这些样本的去向没有审计记录，属于预期行为。
- 样本账号的密码摘要由 `BCryptPasswordEncoder` 生成，与系统一致，可以直接登录。
- T-014 的账号是停用状态，无法登录。
- 执行后当前日期发生变化（例如跨天）时，请重新执行一次脚本，让 `D` 对齐当天。
