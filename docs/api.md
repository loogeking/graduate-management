# API 接口约定

开发环境由 Vite 将 `/api` 代理至 Spring Boot。请求和响应使用 UTF-8 JSON，成功响应使用 `{ "code": "OK", "message": "...", "data": ... }`。错误响应保持同一结构，并通过 HTTP 状态码区分失败类型。

浏览器使用服务器会话 Cookie 维持登录状态。首次发送 `POST`、`PATCH` 等写请求前，客户端先请求 `GET /api/auth/csrf`，再读取 `XSRF-TOKEN` Cookie 的值并放入 `X-XSRF-TOKEN` 请求头。成功登录后重新获取 token。Cookie 随同源请求自动发送。

## 认证

### 登录

`POST /api/auth/login`

```json
{
  "loginNo": "账号编号",
  "password": "账号密码"
}
```

成功返回当前账号信息并建立会话。

```json
{
  "code": "OK",
  "message": "登录成功",
  "data": {
    "id": 1,
    "loginNo": "账号编号",
    "role": "SUPER_ADMIN",
    "collegeId": null
  }
}
```

角色值为 `STUDENT`、`ADMIN` 或 `SUPER_ADMIN`。认证失败返回 HTTP 401 和 `AUTHENTICATION_REQUIRED`。

### 当前会话

`GET /api/auth/me` 需要登录。响应的 `data` 与登录成功时的账号对象相同。账号每次访问受保护接口时都会重新校验启用状态，停用账号的会话会被拒绝。

### CSRF token

`GET /api/auth/csrf` 无需登录，用于生成 `XSRF-TOKEN` Cookie。浏览器客户端读取该 Cookie 的值，并连同 Cookie 一起发给所有写接口。

### 退出

`POST /api/auth/logout` 需要登录和 CSRF token。成功后销毁当前会话。

## 管理员账号

`POST /api/admin/users` 仅 `SUPER_ADMIN` 可用。创建结果使用 HTTP 201，并在 `Location` 响应头返回新账号路径。

```json
{
  "loginNo": "admin-001",
  "password": "至少八个字符",
  "collegeId": 1
}
```

成功时响应 `data` 包含 `id`、`loginNo`、`role` 和 `collegeId`。此接口只创建 `ADMIN`，请求不能将新账号提升为超级管理员。登录编号最多 64 个字符，密码为 8 至 128 个字符，必须绑定启用中的学院。

### 列表

`GET /api/admin/users` 仅 `SUPER_ADMIN` 可用，只返回 `role = ADMIN` 的账号，不含超级管理员与学生。

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `collegeId` | long | 无 | 按负责学院筛选 |
| `includeDisabled` | bool | false | 是否包含已停用账号 |

每项 `data` 包含 `id`、`loginNo`、`role`、`collegeId`、`collegeName`、`enabled`、`createdAt`。

### 详情

`GET /api/admin/users/{id}` 仅 `SUPER_ADMIN` 可用。目标不是学院管理员时返回 404。

### 修改

`PATCH /api/admin/users/{id}` 仅 `SUPER_ADMIN` 可用，至少提供一个字段：

```json
{
  "collegeId": 2,
  "enabled": false,
  "password": "新密码至少八位"
}
```

- `collegeId` 必须是启用中的学院
- `enabled=false` 停用后该账号无法登录，已建立会话会在下次请求被拒绝
- `password` 用于重置密码，留空表示不修改，长度 8 至 128
- **登录编号不可修改**

### 删除

`DELETE /api/admin/users/{id}` 仅 `SUPER_ADMIN` 可用。

- 该管理员创建过导入批次时返回 409，提示改为停用
- 无引用时物理删除账号
- 超级管理员账号不在可删除范围内，请求会返回 404

> 日常停用请用 `PATCH` 把 `enabled` 改为 `false`。

## 学院

### 查询

`GET /api/colleges` 需要 `ADMIN` 或 `SUPER_ADMIN`，仅返回启用学院。

`GET /api/colleges?includeDisabled=true` 仅 `SUPER_ADMIN` 可用，会同时返回停用学院。

每项 `data` 的结构如下：

```json
{
  "id": 1,
  "collegeCode": "SCI",
  "collegeName": "理学院",
  "enabled": true
}
```

### 创建

`POST /api/colleges` 仅 `SUPER_ADMIN` 可用，成功返回 HTTP 201。

```json
{
  "collegeCode": "SCI",
  "collegeName": "理学院"
}
```

### 修改

`PATCH /api/colleges/{id}` 仅 `SUPER_ADMIN` 可用。可以提交 `collegeCode`、`collegeName` 或 `enabled` 中的一个或多个字段，至少需要一个字段。

```json
{
  "enabled": false
}
```

学院编号最多 32 个字符，只能以英文字母或数字开头，并由英文字母、数字、下划线和连字符组成。学院编号和名称均唯一。停用学院仍保留关联记录，但默认查询会隐藏该学院。

编号或名称与现有学院重复时返回 409 `STATE_CONFLICT`，`message` 会指明是编号还是名称重复，例如「学院编号「ISE」已被使用，请换一个编号」。

### 详情

`GET /api/colleges/{id}` 需要 `ADMIN` 或 `SUPER_ADMIN`，返回单个学院，供编辑页回填。不存在时返回 404。

### 删除

`DELETE /api/colleges/{id}` 仅 `SUPER_ADMIN` 可用。

- 学院下仍有专业时返回 409 `STATE_CONFLICT`，提示先删除专业或改为停用
- 学院下仍有学生档案时同样返回 409，提示改为停用
- 学院下仍绑定管理员账号时返回 409，提示先调整这些账号的学院
- 只有完全没被引用的学院才会被物理删除，成功返回 `{"code":"OK","message":"学院已删除"}`

> 日常隐藏一个学院请用 `PATCH` 把 `enabled` 改为 `false`，不要删除。

## 专业

### 查询

`GET /api/majors` 需要 `ADMIN` 或 `SUPER_ADMIN`。可选参数 `collegeId` 筛选学院。默认仅返回启用专业及启用学院下的专业。

`GET /api/majors?collegeId=1&includeDisabled=true` 仅 `SUPER_ADMIN` 可以包含停用专业和停用学院下的专业。

每项 `data` 包含 `id`、`majorCode`、`majorName`、`collegeId`、`collegeName` 和 `enabled`。

### 创建

`POST /api/majors` 仅 `SUPER_ADMIN` 可用，成功返回 HTTP 201。

```json
{
  "majorCode": "CS",
  "majorName": "计算机科学与技术",
  "collegeId": 1
}
```

专业必须属于启用学院。**专业编号与专业名称全局唯一**，不同学院也不能使用相同编号或名称。重复时返回 409，`message` 指明是编号还是名称重复。

### 修改

`PATCH /api/majors/{id}` 仅 `SUPER_ADMIN` 可用。可以提交 `majorCode`、`majorName` 或 `enabled` 中的一个或多个字段，至少需要一个字段。

专业的所属学院创建后不可修改。

### 详情

`GET /api/majors/{id}` 需要 `ADMIN` 或 `SUPER_ADMIN`，返回单个专业，供编辑页回填。不存在时返回 404。

### 删除

`DELETE /api/majors/{id}` 仅 `SUPER_ADMIN` 可用。

- 该专业下仍有学生档案时返回 409 `STATE_CONFLICT`，提示改为停用
- 无引用时物理删除，成功返回 `{"code":"OK","message":"专业已删除"}`

> 日常隐藏一个专业请用 `PATCH` 把 `enabled` 改为 `false`。

## 学生档案

档案与学生账号一对一。学院管理员可以**读取全校**档案，写操作仅限本人所属学院；超级管理员可读写全校。

### 列表

`GET /api/admin/student-profiles` 需要 `ADMIN` 或 `SUPER_ADMIN`。

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `page` | int | 1 | 页码，从 1 开始 |
| `pageSize` | int | 20 | 每页条数，超过 100 按 100 处理 |
| `collegeId` | long | 无 | 按学院筛选 |
| `majorId` | long | 无 | 按专业筛选 |
| `admissionYear` | int | 无 | 按入学届筛选 |
| `keyword` | string | 无 | 学号或姓名模糊匹配 |
| `includeDeleted` | bool | false | 仅 `SUPER_ADMIN` 可用 |

```json
{
  "code": "OK",
  "message": "查询成功",
  "data": {
    "page": 1,
    "pageSize": 20,
    "total": 150,
    "items": [
      {
        "id": 1,
        "studentNo": "2021001010101",
        "studentName": "孙婧",
        "gender": "女",
        "ethnicity": "汉族",
        "nativePlace": "江西省鹰潭市",
        "politicalStatus": "共青团员",
        "collegeId": 1,
        "collegeName": "信息与软件工程",
        "majorId": 1,
        "majorName": "计算机科学与技术",
        "admissionYear": 2021,
        "graduationDate": "2025-06-30",
        "importBatchId": 1,
        "deletedAt": null,
        "accountEnabled": true
      }
    ]
  }
}
```

### 单条详情

`GET /api/admin/student-profiles/{id}` 需要 `ADMIN` 或 `SUPER_ADMIN`，供编辑页回填使用。

`data` 结构与列表中的单条一致。档案不存在或已逻辑删除时返回 404 `RESOURCE_NOT_FOUND`。

### 新增（单条补录）

`POST /api/admin/student-profiles` 需要 `ADMIN` 或 `SUPER_ADMIN`，成功返回 HTTP 201。

```json
{
  "studentNo": "2021001010101",
  "studentName": "孙婧",
  "gender": "女",
  "ethnicity": "汉族",
  "nativePlace": "江西省鹰潭市",
  "politicalStatus": "共青团员",
  "collegeId": 1,
  "majorId": 1,
  "admissionYear": 2021,
  "graduationDate": "2025-06-30",
  "initialPassword": "Campus@2021001"
}
```

成功时 `data` 为 `{ "id": 1, "studentNo": "2021001010101", "userId": 10 }`。

规则：

- 学号为 **13 位数字**，按字符串存储以保留前导零
- 姓名只允许**汉字**，少数民族姓名可用「·」分隔（如 `阿依古丽·买买提`），长度 2 至 20 个字符
- `gender` 只能是 `男` 或 `女`
- `politicalStatus` 取值：`群众`、`共青团员`、`中共预备党员`、`中共党员`、`民主党派`、`无党派人士`
- `ethnicity` 必须是国家标准的 56 个民族名称之一（如 `汉族`、`回族`）
- `nativePlace` 必须以标准省份名开头，形如 `江西省鹰潭市`；直辖市可只写省名（`上海市`）。页面使用省 → 市两级级联选择
- 初始密码 8 至 20 个字符，且大写字母、小写字母、数字、符号四类中至少含三类
- 学院与专业必须存在且启用，专业必须属于所选学院
- 学生账号与档案在**同一事务**内创建，账号角色为 `STUDENT`，`college_id` 为空
- 补录档案的 `importBatchId` 为空，不占用入学届批次
- 学号对应的档案若已被**逻辑删除**，再次提交会**复活原记录**：清空 `deletedAt`、恢复账号、重置密码并覆盖本次字段，不会报冲突
- 学号仍在正常使用（未删除）时返回 409 `STATE_CONFLICT`

### 修改

`PATCH /api/admin/student-profiles/{id}` 需要 `ADMIN`（本学院）或 `SUPER_ADMIN`。

可提交字段：`studentName`、`gender`、`ethnicity`、`nativePlace`、`politicalStatus`、`collegeId`、`majorId`、`admissionYear`、`graduationDate`，至少一个，否则返回 400。

- **学号不可修改**，请求中传入也会被忽略
- 修改学院时同时校验新学院的写入权限，并保证专业属于最终学院
- 已删除的档案返回 404

### 逻辑删除

`DELETE /api/admin/student-profiles/{id}` 需要 `ADMIN`（本学院）或 `SUPER_ADMIN`。

- 写入 `deletedAt`，并把对应学生账号置为停用，两步在同一事务内
- 删除后常规列表、`/api/me/profile` 均不再返回该档案，该学生的会话会被 `ActiveAccountFilter` 拒绝
- 已删除的档案再次删除返回 409 `STATE_CONFLICT`

### 本人档案

`GET /api/me/profile` 需要 `STUDENT`，只按登录身份定位，不接受任何请求参数指定学生。

```json
{
  "code": "OK",
  "message": "查询成功",
  "data": {
    "id": 1,
    "studentNo": "2021001010101",
    "studentName": "孙婧",
    "gender": "女",
    "ethnicity": "汉族",
    "nativePlace": "江西省鹰潭市",
    "politicalStatus": "共青团员",
    "collegeName": "信息与软件工程",
    "majorName": "计算机科学与技术",
    "admissionYear": 2021,
    "graduationDate": "2025-06-30"
  }
}
```

本接口只提供数据。是否已到毕业日期、能否提交去向，由去向模块判断。档案不存在或已删除返回 404 `RESOURCE_NOT_FOUND`。

## 名册导入

仅 `SUPER_ADMIN` 可用，请求为 `multipart/form-data`，字段为 `file` 与 `admissionYear`。列定义与编号对照见 [名册模板说明](roster-template.md)。

### 预览

`POST /api/import-batches/preview`

**不写库**，只做完整校验。全部通过时返回 HTTP 200：

```json
{
  "code": "OK",
  "message": "预览成功",
  "data": { "totalRows": 150, "validRows": 150, "errors": [] }
}
```

存在错误时返回 HTTP 400，`data` 结构与上相同，`errors` 每项为 `{row, field, message}`：

```json
{
  "code": "VALIDATION_FAILED",
  "message": "名册校验失败，请修正错误后重新上传",
  "data": {
    "totalRows": 150,
    "validRows": 149,
    "errors": [
      { "row": 4, "field": "毕业日期", "message": "毕业日期格式应为 yyyy-MM-dd" }
    ]
  }
}
```

`row` 是 Excel 中可见的行号，表头为第 1 行。同一行可能有多个错误。该入学届已成功导入时返回 409 `STATE_CONFLICT`。

### 确认导入

`POST /api/import-batches/confirm`

- 会重新读取文件并**完整校验一次**，预览之后数据发生变化（例如学号被占用）同样会被拦截
- 校验通过后，在**同一个事务**内依次写入成功批次、学生账号与学生档案
- 任意一行写入失败时整批回滚，账号、档案与批次的新增数量均为 0
- 同一入学届并发确认时，最多一个请求成功，其余返回 409 `STATE_CONFLICT`

成功返回 HTTP 201：

```json
{
  "code": "OK",
  "message": "名册导入成功",
  "data": { "batchId": 1, "admissionYear": 2021, "importedCount": 150 }
}
```

## 毕业日期资格

对应《开发协作与验收文档》第 4.3 节与验收项 C-01、C-02、C-03：学生只有当前日期大于或等于 `graduation_date` 时才能填报毕业去向。

### 查询本人资格

`GET /api/me/destination-eligibility` 需要 `STUDENT`，只按登录身份定位，不接受任何学生标识参数。

```json
{
  "code": "OK",
  "message": "查询成功",
  "data": {
    "studentProfileId": 12,
    "studentNo": "2022001010101",
    "studentName": "示例学生",
    "graduationDate": "2026-06-30",
    "today": "2026-12-03",
    "eligible": true,
    "daysUntilGraduation": 0,
    "message": "已达到毕业日期，可以填报毕业去向"
  }
}
```

- `eligible` 为 `true` 表示当前日期大于或等于毕业日期；当天和毕业日期之后都可以填报
- 毕业日期之前 `eligible` 为 `false`，`daysUntilGraduation` 为还需等待的自然日数，`message` 说明尚未达到
- 学生档案不存在或已逻辑删除返回 404 `RESOURCE_NOT_FOUND`；非学生角色返回 403 `FORBIDDEN`；未登录返回 401
- 页面据此显示或隐藏去向填报表单；服务端写入操作复用 `GraduationEligibilityService.requireEligible(...)` 再次校验，不能只依赖前端

## 去向表单字段校验

对应验收项 C-04 至 C-07。学生填写「我的去向」表单后可先调用本接口预校验；本接口**不写数据库**，正式提交见下一节。

### 校验字段

`POST /api/me/destination-submissions/validate` 需要 `STUDENT`，只按登录身份定位本人档案。

```json
{
  "destinationType": "EMPLOYED",
  "employerOrSchool": "示例科技公司",
  "studyMajor": "软件工程",
  "employmentDate": "2026-07-01",
  "enrollmentDate": "2026-09-01"
}
```

校验通过返回 HTTP 200，`data` 为按类别清理后的字段：

```json
{
  "code": "OK",
  "message": "校验通过",
  "data": {
    "destinationType": "EMPLOYED",
    "employerOrSchool": "示例科技公司",
    "studyMajor": null,
    "employmentDate": "2026-07-01",
    "enrollmentDate": null
  }
}
```

规则：

- 去向类别只能是 `EMPLOYED`、`FURTHER_STUDY`、`UNEMPLOYED`
- 就业必须填写就业单位；只保留就业日期，升学专业和入学日期被清空
- 升学必须填写升学院校和升学专业；只保留入学日期，就业日期被清空
- 未就业不保存单位、院校、专业和日期；从其他类别切换后这些字段会被清空
- 单位/院校最多 200 个字符，升学专业最多 100 个字符；首尾空格会被去除
- 校验前会再次检查毕业日期资格，未达到返回 400 `VALIDATION_FAILED`
- 学生只能校验本人；管理员访问返回 403，未登录返回 401
- 本接口只做预校验，不产生申请记录；正式提交使用 `POST /api/me/destination-submissions`

## 提交去向申请

对应验收项 C-08。首次提交会生成一条 `PENDING` 申请。

`POST /api/me/destination-submissions` 需要 `STUDENT`，请求体与预校验接口相同。

- 提交前重新执行毕业日期资格与类别字段校验，规则与预校验接口一致
- 校验通过后在 `DESTINATION_SUBMISSION` 写入一条 `status = PENDING` 的记录
- 成功返回 HTTP 201，`data` 为新建申请的完整内容

```json
{
  "code": "OK",
  "message": "去向申请已提交，等待审核",
  "data": {
    "id": 3,
    "studentProfileId": 12,
    "destinationType": "EMPLOYED",
    "employerOrSchool": "示例科技公司",
    "studyMajor": null,
    "employmentDate": "2026-07-01",
    "enrollmentDate": null,
    "status": "PENDING",
    "reviewComment": null,
    "reviewerId": null,
    "reviewedAt": null,
    "createdAt": "2026-12-03T11:40:12",
    "updatedAt": "2026-12-03T11:40:12"
  }
}
```

- 字段校验失败、未达到毕业日期时返回 400，数据库不新增记录
- 同一学生已存在 `PENDING` 申请时返回 409 `STATE_CONFLICT`，提示“已有待审核的去向申请，请等待审核结果”
- 并发提交由数据库唯一约束（`pending_student_id` 生成列）兜底，同一学生最多一条待审核申请
- 管理员访问返回 403，未登录返回 401
- 审核通过、退回、当前去向维护与审计在后续任务接入

## 查看本人申请记录

`GET /api/me/destination-submissions` 需要 `STUDENT`，按提交时间倒序返回本人全部申请。

`data` 为数组，元素结构与提交成功时的 `data` 一致，用于页面展示 `待审核 / 已退回 / 已通过` 状态和审核意见。

## 后端模块接入约定

- 注入 `CurrentUserService`，使用 `requireCurrentUser()` 读取当前 `CurrentUserPrincipal`，其字段为 `id`、`loginNo`、`role` 和 `collegeId`。
- 使用 `requireRole(role)` 执行角色检查。业务 API 仍应在 Spring Security 路由规则及服务层中落实所需权限。
- 涉及学院归属的写操作调用 `requireCollegeWriteAccess(targetCollegeId)`，超级管理员可跨学院写入，学院管理员只能写入负责学院。
- 注入 `AccountService`，通过 `createStudentAccount(loginNo, rawPassword)` 创建学生账号。该方法使用 BCrypt 生成摘要，角色为 `STUDENT`，账号默认启用，学院为空。
- 学生账号创建方法带有默认 `REQUIRED` 事务传播，可加入 B 模块档案服务的外层 Spring 事务。学生账号和档案需在同一事务方法中写入。

## 状态码

| HTTP | 错误码 | 含义 |
| --- | --- | --- |
| 400 | `VALIDATION_FAILED` | 字段校验失败、请求 JSON 格式错误、缺少参数或参数类型不对 |
| 401 | `AUTHENTICATION_REQUIRED` | 未登录、凭据错误或会话失效 |
| 403 | `FORBIDDEN` | 当前角色无权执行操作 |
| 403 | `CSRF_VALIDATION_FAILED` | 缺少有效的 CSRF token，请刷新后重试 |
| 404 | `RESOURCE_NOT_FOUND` | 指定学院、专业或学生档案不存在、档案已逻辑删除，或请求的接口不存在 |
| 405 | `METHOD_NOT_ALLOWED` | 该路径不支持所用的 HTTP 方法 |
| 409 | `STATE_CONFLICT` | 编号/名称/登录编号重复；学号重复建档；同届已成功导入；重复删除；删除被引用数据 |
| 500 | `INTERNAL_ERROR` | 未预期的服务端错误，同时会在后端日志记录堆栈 |

### 提示文案约定

- 字段校验失败时，`message` 会直接点名是哪个字段、什么原因，例如「请求字段校验失败 —— 学院编号：学院编号不能为空」，`data.errors` 同时保留结构化字段。
- 违反业务规则时使用具体原因，例如「学院编号「ISE」已被使用，请换一个编号」「该学院下还有 2 个专业，请先删除这些专业，或改为停用学院」。
- 登录凭据错误统一返回「账号或密码错误」，不区分账号不存在与密码错误，避免泄露账号是否存在。
- 未预期异常只返回通用文案，同时在后端日志打印完整堆栈，便于按时间定位。
