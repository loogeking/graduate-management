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
  "locationProvince": "江西省",
  "locationCity": "南昌市",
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
    "locationProvince": "江西省",
    "locationCity": "南昌市",
    "employmentDate": "2026-07-01",
    "enrollmentDate": null
  }
}
```

规则：

- 去向类别只能是 `EMPLOYED`、`FURTHER_STUDY`、`UNEMPLOYED`
- 就业必须填写就业单位，并选择就业省份和城市（就业地点）；只保留就业日期，升学专业和入学日期被清空
- 升学必须填写升学院校和升学专业，并选择升学省份和城市（升学省市）；只保留入学日期，就业日期被清空
- 待业不保存单位、院校、专业、地点和日期；从其他类别切换后这些字段会被清空
- 单位/院校最多 200 个字符，升学专业最多 100 个字符，省市名称最多 50 个字符；首尾空格会被去除
- 单位/院校和升学专业**只接受汉字**，含有字母、数字、空格或其他符号时返回 400 `VALIDATION_FAILED`（2026-12-07 需求）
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
    "locationProvince": "江西省",
    "locationCity": "南昌市",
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
- 已审核通过且没有待审申请的学生可以再次提交，作为**变更申请**；审核通过前旧当前去向继续有效
- 管理员访问返回 403，未登录返回 401
- 审核通过见“管理员审核去向”；退回、当前去向维护与审计见后续章节

## 查看本人申请记录

`GET /api/me/destination-submissions` 需要 `STUDENT`，按提交时间倒序返回本人全部申请。

`data` 为数组，元素结构与提交成功时的 `data` 一致，用于页面展示 `待审核 / 已退回 / 已通过` 状态和审核意见。

## 学生查看当前有效去向

`GET /api/me/current-destination` 需要 `STUDENT`，只按登录身份定位本人档案。

没有当前有效去向（从未审核通过或已被逻辑删除）时 `data` 为 `null`；存在时返回：

```json
{
  "code": "OK",
  "message": "查询成功",
  "data": {
    "id": 8,
    "studentProfileId": 12,
    "destinationType": "FURTHER_STUDY",
    "employerOrSchool": "示例大学",
    "studyMajor": "软件工程",
    "locationProvince": "江西省",
    "locationCity": "南昌市",
    "employmentDate": null,
    "enrollmentDate": "2026-09-01",
    "sourceSubmissionId": 5,
    "deletedAt": null,
    "createdAt": "2026-12-03T15:41:46",
    "updatedAt": "2026-12-04T13:20:11"
  }
}
```

- 只有审核通过才会写入或替换该记录
- 存在待审核申请时，这里仍返回旧的当前去向
- 学生档案不存在或已删除返回 404；非学生角色返回 403
- D 模块（校友圈、综合查询、统计）通过 Java 接口 `CurrentDestinationReader` 读取当前去向，见 [当前去向只读接口](destination-read-interface.md)

## 管理员审核去向

对应验收项 C-11、C-12、C-13（审核范围、退回意见、修改重交）。本步骤实现审核队列、审核通过与退回，以及学生修改后重新提交；审核通过会同时更新当前有效去向并写入审计。

### 审核队列

`GET /api/admin/destination-submissions` 需要 `ADMIN` 或 `SUPER_ADMIN`。

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `status` | string | 无 | `PENDING`、`RETURNED`、`APPROVED`；不传表示全部 |
| `collegeId` | long | 无 | 仅超级管理员可用；学院管理员固定只返回本学院 |
| `keyword` | string | 无 | 学号或姓名模糊匹配 |
| `page` | int | 1 | 页码 |
| `pageSize` | int | 20 | 每页条数，最大 100 |

返回 `page`、`pageSize`、`total`、`items`，每项包含：

- 学生与归属：`studentProfileId`、`studentNo`、`studentName`、`collegeId`、`collegeName`、`majorId`、`majorName`、`graduationDate`
- 去向内容：`destinationType`、`employerOrSchool`、`studyMajor`、`locationProvince`、`locationCity`、`employmentDate`、`enrollmentDate`
- 状态与审核：`status`、`reviewComment`、`reviewerId`、`reviewerLoginNo`、`reviewedAt`
- 当前有效去向（审核通过前保持旧值）：`currentDestinationType`、`currentEmployerOrSchool`、`currentStudyMajor`、`currentLocationProvince`、`currentLocationCity`、`currentEmploymentDate`、`currentEnrollmentDate`；学生暂无当前去向时这些字段为 `null`

学院管理员即使传入其他学院的 `collegeId` 也只会看到本学院申请；已逻辑删除档案的申请不出现。

### 审核通过

`POST /api/admin/destination-submissions/{id}/review` 需要 `ADMIN`（本学院）或 `SUPER_ADMIN`。

```json
{
  "decision": "RETURNED",
  "comment": "请补充单位地址"
}
```

上面是退回示例，通过时 `decision` 改为 `APPROVED`、`comment` 可省略。

- `decision` 可取 `APPROVED` 或 `RETURNED`
- `comment` 最多 500 个字符；`RETURNED` 时**必填**，空白返回 400 `VALIDATION_FAILED`
- 只有 `PENDING` 申请可以审核，重复审核返回 409 `STATE_CONFLICT`
- 学院管理员审核其他学院申请返回 403；学生档案已逻辑删除返回 409
- 成功返回更新后的申请：
  - 通过：`status = APPROVED`，写入 `reviewerId`、`reviewerLoginNo`、`reviewedAt` 和可选意见
  - 退回：`status = RETURNED`，写入退回意见、审核人和审核时间
- 退回后学生可以修改并重新提交；重新提交会新增一条 `PENDING` 申请，被退回的旧申请与意见保留可追溯
- 审核通过时，申请状态与当前有效去向在**同一事务**中提交，任一步失败一起回滚
- 每名学生至多一条当前去向：已有记录时替换内容；记录被逻辑删除后再次通过时复用原行并清空 `deleted_at`
- 审核通过前，旧当前有效去向保持不变；审核队列的 `current*` 字段展示的就是这份旧去向，审核通过后才替换
- 待审核或已退回期间，学生、校友圈和统计都应继续读取旧当前去向；退回不改变当前去向
- 审核通过会写入 `STUDENT_APPROVED` 审计，审计写入失败时申请与当前去向一起回滚

## 管理员直接维护当前去向

对应验收项 C-17、C-18（直接维护与待审互斥）。路径中的 `{studentId}` 是学生档案内部 id。

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| GET | `/api/admin/current-destinations/{studentId}` | 读取当前去向与待审状态 |
| POST | `/api/admin/current-destinations/{studentId}` | 新增当前去向，成功返回 201 |
| PATCH | `/api/admin/current-destinations/{studentId}` | 修改当前去向 |
| DELETE | `/api/admin/current-destinations/{studentId}` | 删除当前去向 |

GET 返回当前去向和维护状态：

```json
{
  "code": "OK",
  "message": "查询成功",
  "data": {
    "currentDestination": {
      "id": 8,
      "studentProfileId": 12,
      "destinationType": "EMPLOYED",
      "employerOrSchool": "示例科技公司",
      "studyMajor": null,
      "locationProvince": "江西省",
      "locationCity": "南昌市",
      "employmentDate": null,
      "enrollmentDate": null,
      "sourceSubmissionId": null,
      "deletedAt": null,
      "createdAt": "2026-12-03T15:41:46",
      "updatedAt": "2026-12-04T13:20:11"
    },
    "hasPendingSubmission": false,
    "pendingSubmissionId": null
  }
}
```

没有当前去向时 `currentDestination` 为 `null`；存在待审核申请时 `hasPendingSubmission` 为 `true`。

请求体与去向表单一致，按类别校验并清理字段：

```json
{
  "destinationType": "EMPLOYED",
  "employerOrSchool": "示例科技公司",
  "locationProvince": "江西省",
  "locationCity": "南昌市",
  "employmentDate": "2026-07-01"
}
```

规则：

- 读取允许跨学院；写操作学院管理员仅限本学院，超级管理员可维护全校
- 就业必须选择就业地点，升学必须选择升学省市；待业会清空地点
- 该学生已有有效当前去向时，新增返回 409 `STATE_CONFLICT`，应改用修改
- 没有有效当前去向时，修改和删除返回 404 `RESOURCE_NOT_FOUND`
- 删除采用标记方式（写 `deleted_at`）保留审计追溯；删除后再次新增复用原行并清空 `deleted_at`
- 管理员直接维护的记录 `sourceSubmissionId` 为空，表示不来自学生申请
- 学生档案已逻辑删除时返回 409；学生角色访问返回 403
- 该学生存在 `PENDING` 申请时，新增、修改、删除三种操作全部返回 409 `STATE_CONFLICT`，提示先完成审核
- 维护前会锁定学生档案行并与学生提交/审核互斥；审核退回或通过后解除限制

## 去向审计

每次当前有效去向变更都会追加一条审计记录，字段包括：学生档案、当前去向、来源申请、操作人、操作类型、变更前 JSON 快照、变更后 JSON 快照、操作时间。

| 操作 | 审计类型 | 来源申请 |
| --- | --- | --- |
| 审核通过 | `STUDENT_APPROVED` | 被通过的申请 |
| 管理员直接新增 | `ADMIN_CREATE` | 空 |
| 管理员直接修改 | `ADMIN_UPDATE` | 空 |
| 管理员删除 | `ADMIN_DELETE` | 原记录的来源申请（如有） |

规则：

- 审计与业务写入在**同一事务**中提交；审计写入失败时，申请状态、当前去向一起回滚
- 首次新增或首次审核通过时 `before_snapshot` 为 `NULL`，`after_snapshot` 为写入后的去向
- 删除时 `after_snapshot` 包含 `deletedAt`
- 审计只追加，不提供修改或删除接口
- 当前没有审计查询页面，可直接查询数据库：

```sql
SELECT action_type, operator_id, before_snapshot, after_snapshot, operated_at
FROM DESTINATION_AUDIT
WHERE student_profile_id = ?
ORDER BY id DESC;
```

## 全校综合查询

对应 D 模块的 D-QUERY。管理员在一个列表里同时看到有效学生档案和当前有效去向。

与 `GET /api/admin/student-profiles` 的分工：那个接口服务于档案维护，不返回去向；本接口服务于「看全校毕业生去哪儿了」，返回档案归属与当前去向。

`GET /api/admin/graduate-records` 需要 `ADMIN` 或 `SUPER_ADMIN`。学院管理员与超级管理员都读取全校。

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `page` | int | 1 | 页码，从 1 开始 |
| `pageSize` | int | 20 | 每页条数，超过 100 按 100 处理 |
| `collegeId` | long | 无 | 按学院筛选 |
| `majorId` | long | 无 | 按专业筛选 |
| `graduationYear` | int | 无 | 按 `graduation_date` 的年份筛选，**不是入学届** |
| `destinationType` | string | 无 | `EMPLOYED`、`FURTHER_STUDY`、`UNEMPLOYED`，或 `UNCONFIRMED` 表示没有当前有效去向 |
| `keyword` | string | 无 | 学号或姓名模糊匹配 |

```json
{
  "code": "OK",
  "message": "查询成功",
  "data": {
    "page": 1,
    "pageSize": 20,
    "total": 1,
    "items": [
      {
        "studentProfileId": 12,
        "studentNo": "2022001010101",
        "studentName": "示例学生",
        "collegeId": 1,
        "collegeName": "信息与软件工程",
        "majorId": 2,
        "majorName": "软件工程",
        "admissionYear": 2022,
        "graduationDate": "2026-06-30",
        "graduationYear": 2026,
        "hasCurrentDestination": true,
        "destinationType": "EMPLOYED",
        "employerOrSchool": "示例科技公司",
        "studyMajor": null,
        "locationProvince": "江西省",
        "locationCity": "南昌市",
        "employmentDate": "2026-07-01",
        "enrollmentDate": null
      }
    ]
  }
}
```

规则：

- 只返回未逻辑删除的档案；已删除档案即使仍保留当前去向记录也不会出现
- 只返回 `graduation_date <= 今天` 的档案：**尚未到毕业日期的学生不出现**（2026-12-07 口径变更），与分类统计一致；未毕业学生的档案仍可在「学生档案」里查看
- 当前去向经 `CurrentDestinationReader` 读取，已被逻辑删除的当前去向按「没有去向」处理，对应 `hasCurrentDestination` 为 `false`
- 没有当前有效去向时，`destinationType`、`employerOrSchool`、`studyMajor`、省市和两个日期字段全部为 `null`
- 默认排序（2026-12-07 需求）：先按去向类别「就业 → 升学 → 待业 → 待确认」，同一类别内按毕业年份倒序（晚一届在前），再按学号升序，翻页顺序稳定
- 去向类别不是 `STUDENT_PROFILE` 的列，服务端先取符合条件的档案、再用 `CurrentDestinationReader` 补齐去向，在内存里按类别过滤、排序后分页
- 去向类别取值非法时返回 400 `VALIDATION_FAILED`
- `STUDENT` 角色访问返回 403 `FORBIDDEN`，未登录返回 401

## 脱敏校友圈

对应 D 模块的 D-ALUMNI。已毕业的学生浏览同届同学的姓名和当前去向。

`GET /api/alumni-circle` 只对 `STUDENT` 开放，`ADMIN` 和 `SUPER_ADMIN` 访问返回 403。管理员看全校数据的入口是综合查询和统计报表。

**数据范围**：未删除档案 + 当前有效去向 + 已到毕业日期（`graduation_date <= 今天`）。三者是「并且」的关系：

- 档案已逻辑删除的学生不出现，即使仍保留当前去向记录
- 当前去向已被逻辑删除的学生按「没有去向」处理，不进入校友圈（这类学生属于「待确认」，只出现在统计报表里）
- 尚未到毕业日期的学生不出现；但访问权限不受毕业日期限制，未毕业学生也能打开本页，只是看不到自己

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `page` | int | 1 | 页码，从 1 开始 |
| `pageSize` | int | 20 | 每页条数，超过 100 按 100 处理 |
| `collegeId` | long | 无 | 按学院筛选 |
| `majorId` | long | 无 | 按专业筛选 |
| `graduationYear` | int | 无 | 按 `graduation_date` 的年份筛选，**不是入学届** |
| `destinationType` | string | 无 | 只接受 `EMPLOYED`、`FURTHER_STUDY`、`UNEMPLOYED`；`UNCONFIRMED` 返回 400 |

```json
{
  "code": "OK",
  "message": "查询成功",
  "data": {
    "page": 1,
    "pageSize": 20,
    "total": 10,
    "items": [
      {
        "studentName": "张三",
        "graduationYear": 2025,
        "collegeName": "信息与软件工程",
        "majorName": "软件工程",
        "destinationType": "FURTHER_STUDY",
        "employerOrSchool": "示例大学",
        "studyMajor": "计算机技术",
        "locationProvince": "江西省",
        "locationCity": "南昌市"
      }
    ]
  }
}
```

规则：

- 响应固定 9 个字段。**返回姓名 `studentName`，但不返回学号、联系方式、职务、详细地址，也不返回任何日期字段**（2026-12-07 需求变更：应产品要求加姓名，原 D-02「不返回姓名」不再适用）
- **不按人数隐藏**：`employerOrSchool` 和 `studyMajor` 在任何组合人数下都照常返回。原「同一组合少于 5 人时隐藏」的口径已于 2026-12-07 取消，不再执行
- 省市照常返回
- 排序为 `graduation_date` 倒序、再按学号升序，翻页顺序稳定
- 待审核的去向申请不影响本接口：只读取当前有效去向，申请通过前一直显示旧去向
- 缺省参数按默认值处理；参数类型不对返回 400 `VALIDATION_FAILED`，未登录返回 401

### 筛选选项

`GET /api/alumni-circle/filters`，只对 `STUDENT` 开放。

学生角色没有访问 `GET /api/colleges`、`GET /api/majors` 的权限，因此由本接口提供校友圈筛选下拉的选项。只返回校友圈数据里**实际出现过**的学院、专业和毕业年份，所以不会出现空选项或未来年份。

```json
{
  "code": "OK",
  "message": "查询成功",
  "data": {
    "colleges": [
      { "collegeId": 1, "collegeName": "信息与软件工程" }
    ],
    "majors": [
      { "majorId": 2, "majorName": "软件工程", "collegeId": 1 }
    ],
    "graduationYears": [2025, 2024]
  }
}
```

- 学院、专业按名称排序；毕业年份倒序
- 专业选项带 `collegeId`，前端可以在选定学院后只显示该学院的专业

## 分类统计

对应 D 模块的 D-STATS。管理员按学院、专业和毕业年份查看就业、升学、待业和待确认四类人数。

`GET /api/admin/statistics/destinations` 需要 `ADMIN` 或 `SUPER_ADMIN`。学院管理员与超级管理员都能看到全校统计。学生访问返回 403。

| 参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `collegeId` | long | 无 | 按学院筛选 |
| `majorId` | long | 无 | 按专业筛选 |
| `graduationYear` | int | 无 | 按 `graduation_date` 的年份筛选，**不是入学届** |

```json
{
  "code": "OK",
  "message": "查询成功",
  "data": {
    "totalStudents": 8,
    "summary": {
      "employed": 5,
      "furtherStudy": 1,
      "unemployed": 1,
      "unconfirmed": 1,
      "total": 8
    },
    "groups": [
      {
        "collegeId": 1,
        "collegeName": "信息与软件工程",
        "majorId": 2,
        "majorName": "软件工程",
        "graduationYear": 2026,
        "counts": {
          "employed": 5,
          "furtherStudy": 1,
          "unemployed": 1,
          "unconfirmed": 1,
          "total": 8
        }
      }
    ]
  }
}
```

统计口径：

- 统计对象是**档案未逻辑删除、且 `graduation_date <= 当前日期`** 的学生；尚未毕业和已删除档案都不计入
- 分组键是「学院 + 专业 + 毕业年份」。毕业年份取 `graduation_date` 的年份，**不使用 `admission_year`**（入学届可以比毕业年份早 4 年，用错会让同一届被拆成多组）
- 「待确认」表示没有当前有效去向：从未审核通过、申请被退回，或当前去向已被逻辑删除。当前去向只经 `CurrentDestinationReader` 读取，已删除的去向视为没有去向
- 四类之和必须等于合计，也等于 `totalStudents`；服务端由同一份计数结果生成，因此恒等
- `summary` 是当前筛选条件下的总体四类合计；`groups` 是明细，各分组 `total` 之和等于 `totalStudents`
- 分组按学院名称、专业名称升序，同一组内按毕业年份倒序
- 学生访问返回 403 `FORBIDDEN`，未登录返回 401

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
