# T112 / DDL-03 Q-06 外键真实 MySQL 8.0.43 实测结论

- **执行日期：** 2026-12-17
- **环境：** 本机真实 MySQL 8.0.43（`SELECT VERSION()` = 8.0.43），未使用 H2 或其他版本。
- **结构核对：** `docs/evidence/m0/T111-show-create-table.txt`
- **行为测试输出：** `docs/evidence/m0/T111-T112-q06-fk-test.txt`（`Q06ForeignKeyBehaviorTest` 5 项通过，包含 T111 结构断言与 T112 行为实测）
- **元数据实测：** `docs/evidence/m0/T112-mysql-fk-behavior-metadata.txt`

## 实测结果

| 验证项 | 结果 | 证据 |
|---|---|---|
| 删除被引用的父行（`knowledge_dependency`）后，子行 `dependency_history.dependency_id` 自动变为 NULL | 通过（应用层不执行 UPDATE ... SET NULL） | `Q06ForeignKeyBehaviorTest.deletingParentNullsDependencyIdAndPreservesHistory` |
| 历史行其余字段完整保留（两端 `public_id`、`event_type`、`before_snapshot`、`after_snapshot`、`decision_reason`、`actor`、`occurred_at`） | 通过 | 同上 |
| 父行包含 NULL 列（`evidence_snapshot`、`confirmed_at` 为 NULL）时的删除行为 | 通过：父行正常删除，子行 `dependency_id` 自动置 NULL | 同上 |
| 原本 `dependency_id` 为 NULL 的历史行在删除其他依赖后保持 NULL、不受影响 | 通过 | 同上 |
| 其他外键仍为默认 RESTRICT / NO ACTION | 通过：删除被依赖引用的知识点报 1451；全库 `delete_rule='CASCADE'` 数为 0；除 Q-06 例外外非默认规则数为 0 | `otherForeignKeysStillRestrictDeletingReferencedPoint`；metadata 输出 |
| `dependency_id` 索引是否足够 | 足够：`idx_dependency_history_dependency_id (dependency_id)` 为显式外键支撑索引；`EXPLAIN SELECT id FROM dependency_history WHERE dependency_id = 1` 命中该索引（`Using index`）；当前设计无按该列的组合查询需求，**无需额外索引** | `T112-mysql-fk-behavior-metadata.txt` |
| 与 DB Design 4.10/15.1 一致性 | 一致；未发现需降级的差异 | 全部上述证据 |

## 备注

- Q-06 完整闭环尚未完成：撤销持久化实现（M1 T027）、同端点重建实现（M1 T104）、撤销事务集成测试与失败回滚（M1 T113）本轮未获授权，未执行。本轮仅关闭 Q-06 局部数据库门禁。
