# D 模块端到端验收脚本

对应 `docs/acceptance-D.md` 的 44 项检查。脚本会：

1. 删除并重建干净库 `graduate_management_acceptance`；
2. 用 `mvn package` 打好的 jar 启动后端（端口 8081，`SPRING_PROFILES_ACTIVE=local`）；
3. 通过 Flyway 建表，灌入 `test-data/statistics-samples` 的 T-001～T-014；
4. 用真实 HTTP 接口完成校友圈、统计、综合查询、权限和 D-08 / D-09 审核流转的检查；
5. 输出 PASS / FAIL 表格，结束时自动停止后端。

## 使用前提

- 已执行 `mvn -DskipTests package`（`backend/target/` 下有可执行 jar）；
- 本机 MySQL 可用，账号密码写在 `backend/src/main/resources/application-local.yml`（该文件不入库）；
- MySQL 客户端路径与本机一致（脚本里是 `D:\MySQL\MySQL Server 8.0\bin\mysql.exe`）；
- 8081 端口没有被占用。

## 运行

```powershell
& '.\test-data\acceptance\run-acceptance.ps1'
```

后端日志写到 `test-data/acceptance/logs/`（已加入 `.gitignore`）。
脚本不会碰开发库 `graduate_management`，只操作专用的验收库。
