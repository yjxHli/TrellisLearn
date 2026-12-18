# TrellisLearn M1 最终后端测试报告（2026-12-18）

## 执行环境

- 工作目录：`E:\TrellisLearn\backend`
- JDK：Java 21（`D:\Program Files\Java\jdk21`）
- 数据库：真实 MySQL 8.0.43，测试库 `trellislearn_m1_test`
- 环境变量：`TRELLIS_TEST_MYSQL_URL` / `TRELLIS_TEST_MYSQL_USERNAME=root` / `TRELLIS_TEST_MYSQL_PASSWORD=***`
- 未使用 H2 替代 MySQL。

## 最终执行命令与结果

| 项 | 值 |
|---|---|
| 命令 | `.\mvnw.cmd -B clean verify` |
| 退出码 | `0` |
| 构建结果 | `BUILD SUCCESS` |
| 测试总数 | **139** |
| 通过数 | **139** |
| 失败数 | **0** |
| 错误数 | **0** |
| Skipped 数 | **0** |
| 原始日志 | `docs/evidence/m1/M1-final-backend-tests.log` |
| JUnit XML | `docs/evidence/m1/surefire-reports-20261218/*.xml`（30 份 XML 与对应 txt） |

## 本轮新增/变更的测试覆盖

| 任务/决策 | 测试类 | 结果 |
|---|---|---|
| T109 / D-M1-06 并发核查 | `InvocationVerificationConcurrencyTest` | 3/3 通过 |
| T107 / D-M1-05 C-2 | `InvocationVerificationApiTest`（C 证据/无证据/校验/幂等/冲突） | 8/8 通过 |
| T126/T127 / ISS-07 O-3 | `OwnerIdentityO3ApiTest`（默认/自定义用户名 Owner、401/403 防御、审计 actor） | 3/3 通过 |
| T122/T123 / AC-172～177 | `KnowledgeLifecycleApiTest` | 通过 |
| T124/T125 / D-M1-04 A 类 | `DependencyPlanProposalApiTest` | 2/2 通过 |
| T128/T129 / AC-04 | `DuplicateDecisionApiTest` | 通过 |
| T116/T117 / AC-25 | `ReuploadCorrectionTest`（解除 `@Disabled`，含扩展匹配/幂等/冲突/旧评估/计划提议） | 4/4 通过 |
| ISS-10 / AC-20 | `DailyStudyContradictionBoundaryTest` | 通过 |
| 其余 M1 回归 | 既有 24+ 测试类（知识、依赖、计划、模型网关/配额、认证/恢复、工作区、持久化/DDL 约束、模块依赖等） | 全部通过 |

## 说明

- 本轮 `clean verify` 为真实重跑；历史日志未被覆盖。
- 全部 139 项测试通过，无 Skipped/Disabled 计为通过；AC-25 原 `@Disabled` 已解除并转绿。
- 测试中未发现未解释的失败；并发测试暴露并修复了 `findLatestAuditEvent` 在 REPEATABLE READ 下的并发重复审计问题（改为锁定读）。
- 本报告仅代表测试执行结果，不替代 UAT/生产部署验收；Fake Model 相关测试不代表真实第三方服务商能力验证。
