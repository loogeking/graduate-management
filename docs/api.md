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

专业必须属于启用学院。同一学院内专业编号和名称分别唯一。

### 修改

`PATCH /api/majors/{id}` 仅 `SUPER_ADMIN` 可用。可以提交 `majorCode`、`majorName` 或 `enabled` 中的一个或多个字段，至少需要一个字段。

## 后端模块接入约定

- 注入 `CurrentUserService`，使用 `requireCurrentUser()` 读取当前 `CurrentUserPrincipal`，其字段为 `id`、`loginNo`、`role` 和 `collegeId`。
- 使用 `requireRole(role)` 执行角色检查。业务 API 仍应在 Spring Security 路由规则及服务层中落实所需权限。
- 涉及学院归属的写操作调用 `requireCollegeWriteAccess(targetCollegeId)`，超级管理员可跨学院写入，学院管理员只能写入负责学院。
- 注入 `AccountService`，通过 `createStudentAccount(loginNo, rawPassword)` 创建学生账号。该方法使用 BCrypt 生成摘要，角色为 `STUDENT`，账号默认启用，学院为空。
- 学生账号创建方法带有默认 `REQUIRED` 事务传播，可加入 B 模块档案服务的外层 Spring 事务。学生账号和档案需在同一事务方法中写入。

## 状态码

| HTTP | 错误码 | 含义 |
| --- | --- | --- |
| 400 | `VALIDATION_FAILED` | 字段校验失败、请求 JSON 格式错误或请求角色不允许 |
| 401 | `AUTHENTICATION_REQUIRED` | 未登录、凭据错误或会话失效 |
| 403 | `FORBIDDEN` | 当前角色无权执行操作 |
| 403 | `CSRF_VALIDATION_FAILED` | 缺少有效的 CSRF token，请刷新后重试 |
| 404 | `RESOURCE_NOT_FOUND` | 指定学院或专业不存在 |
| 409 | `STATE_CONFLICT` | 唯一编号、名称等与现有数据冲突 |
| 500 | `INTERNAL_ERROR` | 未预期的服务端错误 |
