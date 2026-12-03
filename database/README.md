# 数据库说明

开发和测试使用 MySQL 8。后端通过 Flyway 管理结构，迁移按版本保存在 `backend/src/main/resources/db/migration`，首次启动时自动应用。

本地连接参数放入未跟踪的 `backend/src/main/resources/application-local.yml`。本机配置至少要设置 Spring Boot 数据源需要的 URL、用户名和密码。该文件已在仓库 `.gitignore` 中排除，禁止把连接密码或真实账号写入提交内容。

## 当前表

| 表 | 用途 | 核心约束 |
| --- | --- | --- |
| `SYS_USER` | 登录账号、密码摘要、角色、负责学院和启用状态 | `login_no` 唯一；角色为 `STUDENT`、`ADMIN` 或 `SUPER_ADMIN`；只有 `ADMIN` 可以绑定学院 |
| `COLLEGE` | 学院编号、名称和启用状态 | 学院编号与名称分别唯一 |
| `MAJOR` | 专业编号、名称、所属学院和启用状态 | 学院外键；专业编号与名称全局唯一 |
| `STUDENT_PROFILE` | 学生档案、毕业日期和逻辑删除时间 | 学号唯一；一名学生对应一个账号；`import_batch_id` 可空 |
| `IMPORT_BATCH` | 按入学届成功导入的批次登记 | `admission_year` 唯一，状态固定为 `SUCCEEDED` |
| `DESTINATION_SUBMISSION` | 学生去向申请、状态和审核意见 | 状态取 `PENDING`、`RETURNED`、`APPROVED`；生成列 `pending_student_id` 唯一，保证每名学生最多一条待审申请 |

所有业务表以内部自增 `id` 作为主键。账号密码只保存 BCrypt 摘要。学院和专业采用启用状态保留历史关系，读取接口默认过滤停用项。

## 去向申请

`DESTINATION_SUBMISSION` 由学生首次提交写入，`status` 默认 `PENDING`；`review_comment`、`reviewer_id`、`reviewed_at` 预留给审核任务使用。提交前服务端会重新执行毕业日期资格与类别字段校验，校验失败时不写入任何记录。

待审期间禁止重复提交由两条措施共同保证：服务层先检查同一学生是否存在 `PENDING`，数据库再用生成列 `pending_student_id` 与唯一约束 `uq_destination_submission_pending` 兜底；并发提交时最多一条成功。当前有效去向与审计表在后续任务通过新的迁移文件补充，已执行的迁移文件不修改。

## 学生档案事务接入

B 模块创建学生档案时，通过 Spring 注入 `AccountService` 并调用 `createStudentAccount(loginNo, rawPassword)`。在 B 的 `@Transactional` 服务方法里先后创建账号和档案，两个服务使用同一 Spring 数据源及事务管理器时，`AccountService` 默认加入外层事务。档案校验或写入失败时抛出异常，账号插入随事务回滚。

执行过的迁移文件视为不可变。需要变更结构时新增下一个版本的 Flyway SQL 文件，避免已共享数据库的迁移校验和不匹配。
