# 毕业生信息管理系统

面向高校就业工作的毕业生信息管理系统，覆盖学生档案、名册导入、毕业去向登记与审核、当前去向维护、分类统计、综合查询和校友圈等完整业务。后端使用 Spring Boot + MySQL + Flyway，前端使用 Vue 3 + Vite，界面为校园主题的单页应用，已适配桌面与移动端。

## 功能概览

### 超级管理员

- 查看全校工作台：毕业生规模、去向分布、学院分布、待审核与最近毕业生
- 管理账号：创建/停用学院管理员、重置密码、调整负责学院
- 维护学院与专业基础资料（增删改、启用/停用）
- 导入学生名册（Excel），查看导入批次与错误明细
- 维护学生档案、当前去向，查看审核记录
- 查看分类统计、综合查询与校友圈数据

### 学院管理员

- 查看本学院学生档案与去向审核队列（写操作限本学院）
- 审核学生提交的去向申请（通过 / 退回并填写原因）
- 维护本学院学生档案与当前去向
- 查看分类统计（按文档约定可见全校汇总）

### 学生

- 登录后查看个人工作台、档案与毕业资格
- 在线登记毕业去向并提交审核，查看审核状态与退回原因
- 查看当前有效去向与个人时间线
- 浏览校友圈动态

## 技术栈

| 层 | 技术 |
| --- | --- |
| 后端 | Java 21、Spring Boot、Spring Security、Spring Data JPA、Flyway |
| 数据库 | MySQL 8 |
| 前端 | Vue 3.5、Vue Router 4、Vite 7（无第三方 UI / 图标库，图标为内联 SVG） |
| 构建 | Maven、npm |

## 项目结构

```text
graduate-management/
├─ backend/       Spring Boot API、Flyway 迁移与后端测试
├─ frontend/      Vue 3 单页应用（校园主题 UI）
├─ database/      数据表说明
├─ docs/          API、统计口径、名册模板与验收文档
└─ test-data/     虚构测试数据（名册、演示数据、统计样例、验收脚本）
```

## 本机环境

- Java 21、Maven
- MySQL 8
- Node.js 20.19+ 或 22.12+、npm

先创建本机数据库，并在 `backend/src/main/resources/application-local.yml` 中填写数据源连接。该文件已加入 `.gitignore`，不要提交密码或其他本机密钥。

初始超级管理员通过环境变量 `APP_BOOTSTRAP_SUPER_ADMIN_LOGIN_NO` 和 `APP_BOOTSTRAP_SUPER_ADMIN_PASSWORD` 配置。两者都留空时不会创建账号，只设置其一会阻止应用启动。首次启动创建成功后，后续启动不会再创建第二个超级管理员。请通过 IDE 运行配置或本机环境变量管理凭据，不要将真实密码写进仓库文件。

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

## 演示数据与演示账号

导入虚构名册后，可执行 `test-data/demo/seed-demo-data.sql` 补充一套完整的演示数据（账号、2025 届去向、审核记录与统计分布）。执行方式和自检结果见 [演示数据说明](test-data/demo/README.md)。

| 角色 | 账号 | 密码 |
| --- | --- | --- |
| 超级管理员 | `demo_super` | `Demo@2026` |
| 学院管理员 | `demo_admin` | `Demo@2026` |
| 学生 | `2021001010101` | `Campus@1010101` |

演示数据规模：2025 届 150 人，就业 85 / 升学 40 / 待业 10 / 待确认 15；申请已通过 135、待审核 10、已退回 6。

> 所有学生、单位、院校、城市均为虚构，仅用于本机与课程演示。演示账号与 SQL 不得进入生产启动流程。

## 相关文档

- [API 接口约定](docs/api.md)
- [统计与综合查询口径](docs/query-and-statistics.md)
- [当前去向只读接口](docs/destination-read-interface.md)
- [名册模板说明](docs/roster-template.md)
- [D 模块端到端验收](docs/acceptance-D.md)
- [测试数据说明](test-data/README.md)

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
