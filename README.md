# 毕业生信息管理系统

项目使用 Spring Boot、Vue 3、Vite 和 MySQL。当前 A 阶段交付覆盖认证、账号与权限基础、管理员账号、学院专业资料和公共前端布局。学生档案、名册导入、去向管理和校友统计由后续模块接入。

## 项目结构

```text
graduate-management/
├─ backend/       Spring Boot API 和 Flyway 迁移
├─ frontend/      Vue 3 单页应用
├─ database/      数据表说明
├─ docs/          API 和协作文档
└─ test-data/     虚构测试数据
```

## 本机配置

后端使用 Java 21、Maven、MySQL，前端使用 Node.js 20.19+ 或 22.12+ 和 npm。先创建本机数据库及仅供本机使用的 `backend/src/main/resources/application-local.yml`，填写 Spring Boot 数据源连接设置。该文件已加入 `.gitignore`，不要提交密码或其他本机密钥。

初始超级管理员通过环境变量 `APP_BOOTSTRAP_SUPER_ADMIN_LOGIN_NO` 和 `APP_BOOTSTRAP_SUPER_ADMIN_PASSWORD` 配置。两者都留空时不会创建账号，只设置其一会阻止应用启动。首次启动创建成功后，后续启动不会再创建第二个超级管理员。请通过 IDE 的运行配置或本机环境变量管理凭据，不要将真实密码写进仓库文件。

MySQL 表由 Flyway 自动创建，迁移文件位于 `backend/src/main/resources/db/migration`。不要修改已在共享数据库执行过的迁移文件，应以新增迁移方式更新结构。

## 启动服务

在 PowerShell 中启动后端：

```powershell
Set-Location 'graduate-management\backend'
$env:SPRING_PROFILES_ACTIVE = 'local'
mvn.cmd spring-boot:run
```

再开一个 PowerShell 启动前端：

```powershell
Set-Location 'graduate-management\frontend'
npm.cmd ci
npm.cmd run dev
```

打开 Vite 输出的本地地址，默认是 `http://127.0.0.1:5173`。开发服务器将 `/api` 请求代理到 `http://127.0.0.1:8080`。后端健康检查地址为 `http://127.0.0.1:8080/api/health`。

首次克隆后如果尚无 `frontend/package-lock.json`，运行一次 `npm.cmd install` 生成锁文件，再提交锁文件供其他成员使用 `npm.cmd ci`。停止服务时在各自终端按 Ctrl+C。

## A 阶段接口

- `POST /api/auth/login` 登录，成功后使用服务器会话 Cookie。
- `GET /api/auth/me` 查询当前会话用户。
- `POST /api/auth/logout` 退出并使会话失效。
- `GET /api/auth/csrf` 获取写请求所需的 CSRF token。
- `POST /api/admin/users` 创建绑定学院的普通管理员。
- `/api/colleges` 查询、创建和更新学院。
- `/api/majors` 查询、创建和更新专业。

完整请求字段、响应示例和角色权限见 [接口文档](docs/api.md)。

## 与 B 模块的账号服务交接

B 的 Spring 服务注入 `AccountService`，并在创建学生档案的外层事务中调用 `createStudentAccount(loginNo, rawPassword)`。该方法创建启用的 `STUDENT` 账号、使用 BCrypt 保存密码摘要，并通过 Spring 默认的 `REQUIRED` 传播加入调用方事务。B 应将账号创建和档案写入放在同一个 `@Transactional` 服务方法中，任一步失败都会回滚同一数据库事务。

## 与 D 模块的去向读取交接

D 的校友圈、综合查询和统计通过 `CurrentDestinationReader` 读取当前有效去向，不直接查询去向表。接口签名、字段和语义见 [当前去向只读接口](docs/destination-read-interface.md)。

## 验证

在 `backend` 目录运行：

```powershell
mvn.cmd test
mvn.cmd package
```

在 `frontend` 目录运行：

```powershell
npm.cmd run build
```

认证、账号和学院专业的接口测试使用 `local` 配置连接本机 MySQL。测试会创建并清理带 `handoff-test-` 或 `handoff-catalog-` 前缀的专用测试账号和学院。
