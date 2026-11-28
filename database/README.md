# 数据库说明

开发和测试使用 MySQL 8。后端通过 Flyway 管理结构，迁移按版本保存在 `backend/src/main/resources/db/migration`，首次启动时自动应用。

本地连接参数放入未跟踪的 `backend/src/main/resources/application-local.yml`。本机配置至少要设置 Spring Boot 数据源需要的 URL、用户名和密码。该文件已在仓库 `.gitignore` 中排除，禁止把连接密码或真实账号写入提交内容。

## 当前表

| 表 | 用途 | 核心约束 |
| --- | --- | --- |
| `SYS_USER` | 登录账号、密码摘要、角色、负责学院和启用状态 | `login_no` 唯一；角色为 `STUDENT`、`ADMIN` 或 `SUPER_ADMIN`；只有 `ADMIN` 可以绑定学院 |
| `COLLEGE` | 学院编号、名称和启用状态 | 学院编号与名称分别唯一 |
| `MAJOR` | 专业编号、名称、所属学院和启用状态 | 学院外键；同一学院内专业编号与名称分别唯一 |

所有业务表以内部自增 `id` 作为主键。账号密码只保存 BCrypt 摘要。学院和专业采用启用状态保留历史关系，读取接口默认过滤停用项。

## 学生档案事务接入

B 模块创建学生档案时，通过 Spring 注入 `AccountService` 并调用 `createStudentAccount(loginNo, rawPassword)`。在 B 的 `@Transactional` 服务方法里先后创建账号和档案，两个服务使用同一 Spring 数据源及事务管理器时，`AccountService` 默认加入外层事务。档案校验或写入失败时抛出异常，账号插入随事务回滚。

执行过的迁移文件视为不可变。需要变更结构时新增下一个版本的 Flyway SQL 文件，避免已共享数据库的迁移校验和不匹配。
