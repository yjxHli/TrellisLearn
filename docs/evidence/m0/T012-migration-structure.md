# T012 首批 Flyway 迁移与结构核对证据

- **执行日期：** 2026-12-17
- **环境：** 真实 MySQL 8.0.43（`trellislearn_m0_test` schema），Flyway 11.7.2（Spring Boot 3.5.16 BOM 管理）
- **迁移文件：**
  - `backend/src/main/resources/db/migration/V1__baseline_schema.sql`（T012 首批基础迁移）
  - `backend/src/main/resources/db/migration/V2__q06_dependency_history_fk.sql`（T111 独立后续迁移）
- **自动化验证：** `docs/evidence/m0/T013-persistence-tests.txt`（`PersistenceMigrationTest`：空库执行 V1、重复迁移 `migrationsExecuted = 0`、V1 不含 Q-06 外键、完整迁移历史为 `1`→`2`）
- **结构统计：** `docs/evidence/m0/T008-T012-schema-structure-summary.txt`（90 张业务表、887 列、303 索引、118 外键、82 唯一约束、84 CHECK 约束）
- **迁移历史：** `docs/evidence/m0/T012-flyway-history.txt`（V1 baseline schema success=1；V2 q06 dependency history fk success=1）
- **字段字典：** `docs/db-field-dictionary.md`
- **迁移策略书面结论：** `docs/flyway-migration-strategy.md`

## 核对结论

1. 空库 `flyway.clean()` 后 `target=1` 迁移成功：创建 90 张业务表，`dependency_history` 无外键（符合「首批迁移不包含 Q-06 例外外键」）。
2. 重复执行 `flyway.migrate()` 返回 `migrationsExecuted = 0` 且不报错。
3. 执行完整迁移后历史记录为 V1 → V2；V2 仅新增 `dependency_id` 索引与 `ON DELETE SET NULL` 外键，不重复创建其他对象。
4. 迁移与初始化脚本策略已形成书面结论（Flyway 为唯一入口），见上述策略文档。
5. 已知交叉引用问题：`db-design.md` 19.4.1 DDL-03 将降级路径引用为 15.5（实际应为 15.2）；本次未触发降级，未修改已签核文档，已如实报告。
