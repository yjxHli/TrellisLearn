# T009 / DDL-03 MySQL 8.0.43 通用约束能力实测差异说明

- **执行日期：** 2026-12-17
- **环境：** 本机真实 MySQL 8.0.43（Windows 服务 MySQL80，`SELECT VERSION()` = `8.0.43`），utf8mb4 / utf8mb4_0900_ai_ci。
- **脚本：** `backend/src/test/resources/db-capability/mysql-8-0-43-capability.sql`
- **执行输出：** `docs/evidence/m0/T009-mysql-capability-script-output.txt`（15 项用例全部 passed=1，`FAILED_CASES=0`）
- **Java 验证：** `MySqlConstraintCapabilityTest` 4 项测试全部通过（`docs/evidence/m0/T009-mysql-capability-test.txt`）

| DB Design 假设 | 实测结果 | 差异 |
|---|---|---|
| 引用 JSON 路径的 STORED 生成列（`JSON_CONTAINS_PATH(...,'one','$.threshold_percent_snapshot')`） | 支持，返回 1/0 | 无 |
| 含 `JSON_CONTAINS_PATH` 的生成列参与 CHECK 成对校验 | 支持，非法组合报错 3819 | 无 |
| 含 `TRIM(...) <> ''` 的 VARCHAR CHECK | 支持，全空白串被拒绝（3819） | 无 |
| `UNIQUE` 对 NULL 的语义（生成列 `active_flag` 与可空唯一列） | 支持：多个 NULL 允许，非 NULL 重复报 1062 | 无 |
| 组合外键依赖被引用唯一键左前缀（同列顺序） | 支持：匹配通过、跨父行组合报 1452；唯一键列顺序不符时建外键报 1822 | 无 |
| `TINYINT(1)` 写法 | MySQL 8.0.43 产生 1681 弃用警告（Integer display width deprecated），但 DDL 成功且语义不变 | 仅弃用警告，无需降级；如后续升级 MySQL 大版本需迁移为 TINYINT |

**结论：** 通用约束能力全部符合 DB Design 假设，**无需触发 DB Design 15.2 事务校验降级**。

## 待项目所有者报告的文档交叉引用问题（未擅自修改）

`db-design.md` 19.4.1 DDL-03 的「验证/实施要求」写有「不支持项按 DB Design 15.5 形成事务校验降级方案并回写设计」。经核对，15.5 实为《跨实体关联一致性约束矩阵》，15.2 才是《必须由事务化业务规则保证的约束》（15.5 说明中也写有「只能将该组合降级为 15.2 的显式事务校验」）。本次实测无降级，未触发该路径；按红线只报告、不修改已签核文档，等待项目所有者裁决是否修正引用。
