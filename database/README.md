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
| `DESTINATION_SUBMISSION` | 学生去向申请、状态、地点和审核意见 | 状态取 `PENDING`、`RETURNED`、`APPROVED`；生成列 `pending_student_id` 唯一，保证每名学生最多一条待审申请；`location_province`、`location_city` 保存就业地点或升学省市 |
| `CURRENT_DESTINATION` | 每名学生当前有效去向 | `student_profile_id` 唯一；`source_submission_id` 可空；删除写 `deleted_at`；同样保存 `location_province`、`location_city` |
| `DESTINATION_AUDIT` | 去向操作审计 | 记录操作人、类型、前后 JSON 快照和操作时间；类型固定四种 |

所有业务表以内部自增 `id` 作为主键。账号密码只保存 BCrypt 摘要。学院和专业采用启用状态保留历史关系，读取接口默认过滤停用项。

## 去向申请

`DESTINATION_SUBMISSION` 由学生首次提交写入，`status` 默认 `PENDING`；`review_comment`、`reviewer_id`、`reviewed_at` 预留给审核任务使用。提交前服务端会重新执行毕业日期资格与类别字段校验，校验失败时不写入任何记录。就业必须选择就业省份和城市，升学必须选择升学省份和城市，待业不保存地点；地点以 `location_province`、`location_city` 保存。

审核通过时更新 `status = APPROVED`、`reviewer_id`、`reviewed_at` 和可选的 `review_comment`，并在同一事务中写入或替换 `CURRENT_DESTINATION`，同时追加 `STUDENT_APPROVED` 审计；退回时更新 `status = RETURNED` 并强制保存退回意见，`review_comment` 必填。学院管理员只能处理本学院申请，超级管理员可处理全校。当前去向按学生唯一，已有记录时替换内容，逻辑删除后再次通过复用原行并清空 `deleted_at`；待审核或已退回期间保持旧记录不变，审核通过后才替换。

待审期间禁止重复提交由两条措施共同保证：服务层先检查同一学生是否存在 `PENDING`，数据库再用生成列 `pending_student_id` 与唯一约束 `uq_destination_submission_pending` 兜底；并发提交时最多一条成功。已执行的迁移文件不修改。

## 去向审计

`DESTINATION_AUDIT` 每次去向变更追加一条记录，包含学生档案、当前去向、来源申请、操作人、操作类型、变更前后 JSON 快照和操作时间。

- 审核通过写 `STUDENT_APPROVED`；管理员直接新增、修改、删除分别写 `ADMIN_CREATE`、`ADMIN_UPDATE`、`ADMIN_DELETE`
- 审计与业务写入在同一事务中提交，审计写入失败时申请状态、当前去向一起回滚
- 首次新增/首次通过时 `before_snapshot` 为 `NULL`；删除时 `after_snapshot` 包含 `deletedAt`
- 审计只追加，没有修改或删除接口，历史记录按时间追溯

## 并发控制

学生提交、审核、管理员直接维护和档案删除都以 `STUDENT_PROFILE` 行锁作为同一名学生的串行化入口，加锁顺序统一为“学生档案 → 去向申请 → 当前去向”。档案删除先完成时，后续提交、审核、直接维护都会看到已删除状态并被拒绝；审核先完成时，删除继续执行，该学生从日常读取中排除，账号停用。

## 学生档案事务接入

B 模块创建学生档案时，通过 Spring 注入 `AccountService` 并调用 `createStudentAccount(loginNo, rawPassword)`。在 B 的 `@Transactional` 服务方法里先后创建账号和档案，两个服务使用同一 Spring 数据源及事务管理器时，`AccountService` 默认加入外层事务。档案校验或写入失败时抛出异常，账号插入随事务回滚。

执行过的迁移文件视为不可变。需要变更结构时新增下一个版本的 Flyway SQL 文件，避免已共享数据库的迁移校验和不匹配。
