# TrellisLearn Flyway 迁移与初始化脚本策略（T012 书面结论）

> **日期：** 2026-12-17  \n> **状态：** M0 书面结论，已在真实 MySQL 8.0.43 上验证

1. **唯一迁移入口**：使用 Flyway 版本化迁移，目录 `backend/src/main/resources/db/migration/`；不维护第二套手工初始化 DDL。应用与持久化测试均通过同一 `classpath:db/migration` 执行。
2. **迁移文件**：
   - `V1__baseline_schema.sql`：T012 首批基础 DDL（90 张业务表；不含 Q-06 的 `DependencyHistory.dependency_id` 外键）。
   - `V2__q06_dependency_history_fk.sql`：T111 独立后续迁移（仅追加 Q-06 索引与 `ON DELETE SET NULL` 外键；不重建 V1 已有对象）。
   - 后续结构变更一律新增版本文件，禁止修改已发布迁移文件。
3. **命名规范**：`V<递增序号>__<小写语义>.sql`，序号连续；结构迁移不使用 `R__` 可重复脚本，避免不可审计的隐式改表。
4. **空库建库**：在空 schema 上执行，Flyway 创建 `flyway_schema_history` 并按序执行 V1 → V2；测试已核对 90 张业务表与迁移历史（`1`、`2` 均 `success = 1`）。
5. **重复迁移**：`flyway.migrate()` 重复执行时为空操作（`migrationsExecuted = 0`），不报错、不重复执行 DDL；Flyway 校验和不匹配时显式失败。
6. **运行环境策略**：生产部署不依赖应用启动自动改表；是否在启动时自动迁移由部署阶段环境配置决定并须经过审批；本阶段仅验证迁移脚本本身与测试基座可重复执行。
7. **测试基座**：`MySqlTestSupport` 使用真实 MySQL 8.0.43（外部实例环境变量优先，缺省时 Testcontainers `mysql:8.0.43`），禁止 H2；每个用例通过 Flyway `clean` + `migrate` 从空库验证。
8. **验证证据**：`docs/evidence/m0/T012-migration-structure.md`、`docs/evidence/m0/T013-persistence-tests.txt`、`docs/evidence/m0/T111-show-create-table.txt`。
