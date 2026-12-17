# TrellisLearn Web 实施任务清单（tasks.md）

> **版本：** 0.3（2026-12-15 按 D-09～D-12 批准新增 T114～T121 后修订）  
> **生成日期：** 2026-12-14  
> **需求基线：** `spec.md` v0.9.8（**2026-12-16 已冻结签核**）  
> **数据库基线：** `db-design.md`（**2026-12-16 定稿签核版**）  
> **技术基线：** `plan.md` v0.13（**2026-12-16 已冻结签核**）  
> **治理依据：** `.codebuddy/rules/constitution.md` v3.2、`AGENTS.md` v3.2（依据 Plan 1.1，已核对；执行前仍须读取仓库内现行文件）  
> **状态：** 任务规划（v0.3，2026-12-16 一致性修正）；全部任务未开始执行；**当前仅获得 M0 阶段（`T001`～`T013` + `T111`/`T112`）启动授权**；M1+ 业务开发、部署与上线仍须另行取得授权；**文档签核 ≠ 实现 ≠ 验证 ≠ DDL 门禁关闭**。 **2026-12-17 执行记录：** 已按 M0 授权执行，任务状态与证据追加在各任务行；`T001`～`T013`、`T111`、`T112` 全部已完成；`T004` 已通过专项收尾完成本地 Git、GitHub 远程与 GitHub Actions CI 验证；M1+ 全部任务保持 `[ ]` 未开始；未执行 `T014`+、`T113`+。
>
> **v0.3 变更摘要**：按项目所有者 2026-12-15 批准的 D-09～D-12 新增 AC-24/25/49/200 独立测试与实现任务 **T114～T121**（8 项，全部未开始）；更新 AC 双向追踪、8.1 里程碑门禁、11.x 审计与第 12 章变更记录；保留既有 T001～T113 及其状态、ID、依赖；不新增/关闭 DDL 门禁；不改变测试未执行状态。
>
> **v0.2 变更摘要**：① 新增 7.6 节三项裁决专项任务 T103～T113（Q-01 测试先行+实现、Q-04 契约/前端测试→实现→对账与异常、Q-06 DDL→MySQL 实测→集成测试）；② 0.3 事项状态表改为「已裁决/能力缺口」两类；③ 8.2 改为状态与解锁规则表；④ T022/T023 补 REQ-157、AC-223/AC-224（L1 只产生候选、已确认结构不得被静默改写）；⑤ T026/T027 解除 Q-01/Q-06 阻塞并按裁决改写；⑥ T004 移除无效标签 `[ARCH-01]`，改为 `[AD-03] [AD-04]`；⑦ 第 9 章 AC 矩阵修复 AC-124～AC-134 表格格式并为 227 条 AC 逐条补 `TC-AC-xxx-1` 用例 ID 列；⑧ 路径占位符统一为 `[待仓库核实]`。

---

## 0. 使用说明与预检结论

### 0.1 文档权威边界

1. `.codebuddy/rules/constitution.md` 约束工程治理，优先级高于 `AGENTS.md`；`AGENTS.md` 将治理原则转化为执行协议。
2. `spec.md` 是业务行为、范围边界、业务不变量、REQ、AC、NFR、TBD 与验收标准的唯一事实来源。
3. `db-design.md` 是已确认数据库实体、字段、关系、索引、约束、事务边界及数据生命周期的持久化设计基线。
4. `plan.md` 在 Spec 与 DB Design 约束下定义技术架构、模块边界、技术选型、接口契约、里程碑和实施验证策略。
5. 本文件只拆解执行任务，不得反向修改上述权威文档。发现业务语义、持久化结构、接口契约或关键约束冲突时，停止受影响任务并按治理流程先修订权威文档。

### 0.2 预检报告

| 检查项 | 结果 |
|---|---|
| Spec / DB Design / Plan 基线 | 已读取本轮提供的三份文件；版本与 Plan 页首基线一致 |
| 跨文档边界 | Plan 1.1 已明确业务事实优先级与数据库设计定位；任务清单遵循该边界 |
| 技术栈 | Java 21 LTS、Spring Boot 3.5.x、Spring MVC、MyBatis、MySQL 8.0.43 / InnoDB、Flyway（策略需统一）、Vue 3、TypeScript strict、Vite、Vue Router、Pinia、Vitest、Vue Test Utils、JUnit 5、Spring Test、Mockito、Testcontainers、Playwright |
| 架构形态 | 模块化单体；单一后端部署单元；Web SPA；数据库持久化任务 + 有界 Worker |
| 项目根目录 | **[待确认：实际仓库根目录]**。以下路径均以项目根目录为相对基准；不推断仓库绝对路径 |
| 后端目录 | Plan 3.3 明确为 `backend/` |
| 前端目录 | Plan 3.4 明确为 `frontend/` |
| 共享类型 / API 契约 | Plan 3.4 定义前端 `frontend/src/api/`；OpenAPI 3 在接口设计阶段维护，具体共享类型目录尚未明确，故不擅自新增 `shared/` |
| 数据库迁移目录 | Plan 3.3 建议 `backend/src/main/resources/db/migration/`；Flyway 与现有初始化脚本策略需在 M0 统一 |
| 治理文件 | Plan 1.1 记载 `.codebuddy/rules/constitution.md` v3.2、`AGENTS.md` v3.2 已提供并完成核对；本轮未附这两份文件，执行 Agent 开工前仍须读取仓库内现行文件 |
| 重大冲突 | 本轮未发现足以阻断整个任务清单编制的 Spec / DB Design / Plan 基线冲突；存在下列局部未决事项与实施门槛，必须按本清单隔离 |

### 0.3 事项状态与实施授权边界

**已裁决并落文、须生成实现任务的三项（2026-12-14）：**

| 编号 | 状态 | 本清单处理 |
|---|---|---|
| Q-01 | **已裁决 + 已落文**：撤销后同端点重建必须重新确认（`spec.md` 8.1.2，候选 A） | 生成场景 C 测试先行（T103）与实现（T104）；纳入正式验收基线 |
| Q-04 | **已裁决 + 已落文**：Owner 人工核查闭环（`spec.md` 8.12.3.1、`db-design.md` 9.4～9.6/11.1/15.3） | 生成契约/前端测试先行（T105/T106）→ 实现（T107/T108）→ 对账与异常（T109/T110）；不新增实体/字段/状态 |
| Q-06 | **已裁决 + 已落文**：`DependencyHistory.dependency_id` 采用 `ON DELETE SET NULL`（`db-design.md` 4.10/15.1/15.3） | 生成 DDL（T111）→ MySQL 8.0.43 实测（T112）→ 撤销持久化实现（T027）→ 同端点重建实现（T104）→ 集成测试与回滚（T113） |

**仍为能力缺口、不得转为实现任务的：**

| 编号 | 当前状态 | 本清单处理 |
|---|---|---|
| Q-02 | 历史分支快照缺失，本版不扩展 | 保留“当前推导值 / 无法还原”边界，不新增快照字段或实体 |
| Q-03 | `DataExportJob` 无幂等键，本版不扩展 | 不实现跨请求重复识别，不声称具备该能力 |
| Q-07 | 导出任务无步骤级持久化检查点，本版不扩展 | 不实现步骤级断点续跑或步骤明细，不声称具备该能力 |

**状态纪律：** 已裁决 ≠ 已实现 ≠ 已验证。T103～T113 全部为未开始状态；Q-01/Q-04/Q-06 的关闭以测试与实测证据齐备为准，不得因裁决落文即标记完成。

**一致性修订（2026-12-14，版本号保持 v0.2）：** ① T105 移除不匹配的 `AC-82` 关联（AC-82 配额前置拦截由既有 T020/T021、T053、T089 等承接，测试追踪未丢失）；② 7.6.2 补齐 Q-04 的 13 条核查用例追踪表（`TC-Q04-01`～`TC-Q04-13`），逐条对应 `plan.md#6.2`，并分别映射到 T105/T106/T109/T110，T107/T108 仍为实现任务；③ 不新增任务、不改变任何任务执行状态（全部未开始）。 **2026-12-15 AC 追踪一致性修订（版本号保持 v0.2）**：按任务实际职责与验证判据修正任务标签及第 9 章矩阵，保持双向一致；未新增/删除任务、未改任务状态与验证结论；未决事项见交付说明。 **2026-12-15 第三轮一致性修订（版本号保持 v0.2）**：① T027 的 Q-06 前置引用由 T090 更正为 T112，依赖调整为 T026、T112；② T105/T106 移除跨里程碑的 T053 前置，依赖收敛为 T021 / T006；③ T026 移除与 T103 重复的 Q-01 六组专项测试，T103 明确承接 Q-01 六组专项测试（先于 T104）；④ T012 移除「Q-06 未裁决」过期表述并明确基础迁移与 T111 独立迁移边界；⑤ AC-24/AC-25/AC-49/AC-200 复核后仍无直接任务，保留 `—` 并在 11.2 记录前置支撑与缺口；⑥ 8.1 增补 Q-06 局部门禁、8.2 补齐 Q-06 任务链中的 T027。未新增/删除任务，113 项全部保持未开始。 **2026-12-15 第五轮联合定点修订（版本号保持 v0.2）**：① 消除 T027/T104 的 Q-01 职责重叠：T027 仅承担通用依赖治理实现，T104 为 Q-01 场景 C 唯一专项实现（依赖保持 T027＝T026、T112；T104＝T103、T027）；② T008/T011/T012 补齐 DDL 前枚举词表与门禁判据（所有进入 DDL 的枚举字段须有明确取值、来源与确认依据；待确认项不得由实施 Agent 自造；T012 须待 DDL-01～05 全部关闭并完成核验/签核后执行）；③ AC-24/AC-25/AC-49/AC-200 复核仍无真实直接承接任务，矩阵改标「待补充任务（需用户确认）」，11.2 增列缺少工作、补齐里程碑与建议任务（未写入正式清单）；④ 7.6 开头补充跨阶段执行顺序说明（T111/T112 属 M0，T103～T110/T113 属 M1，文档排列不决定执行顺序）；⑤ 同步 8.2、11.1、11.2、11.4 与变更记录。未新增/删除任务，113 项全部保持未开始，未改变任何验收结论。

**数据库 40 项实施验证：** DB Design 19.4 的 DDL/IMP/DEP/TST/PAR/KEY/GRP 共 40 项均按台账状态管理；不得在本清单中预标记为通过。各项必须保留编号、执行证据与关闭记录。Q-06 的证据并入 DDL-02、DDL-03、TST-03 三项，**不新增 19.4 编号**。

**其他门槛：** Spec 13.3、15.4 中的部署/实测门槛不阻塞本任务清单编制；必须按功能所属里程碑执行，未取得证据不得验收、部署或宣称达标。

---

## 1. 全局执行规则

1. 里程碑严格遵循 Plan 7.1：M0 → M1 → M2 → M3 → M4 → M5。不得用通用 Phase 模板改写 Plan 的阶段顺序。
2. 所有任务初始状态均为 `[ ]`。只有执行并取得证据后才可改为 `[x]`。
3. 每项任务只标注直接前置依赖；不因编号先后自动建立依赖。
4. `[P]` 仅表示可并行，不代表可以忽略共享文件、迁移顺序、数据库锁或资源冲突检查。
5. S/M 为任务复杂度；不得创建 L 级任务。超过 M 的任务继续拆分。
6. 测试任务先于对应实现任务；领域规则先单测，应用服务先服务级测试，API 先契约/集成测试，前端先组件/API Client 测试，随后实现，最后跨层联调/E2E。
7. 业务测试关联真实 AC；数据库台账任务关联真实 DDL/IMP/DEP/TST/PAR/KEY/GRP 编号；架构任务关联真实 AD 编号或 Plan 章节。不得编造追踪标签。
8. 文件路径以 0.2 所述项目根目录为基准。目录未在 Plan 明确时统一标 `[待仓库核实]`，不得自行创建共享工程结构。
9. 后端是业务规则、权限、状态与持久化的权威执行端；前端不得复制并成为业务规则唯一执行位置。
10. 不得引入 Plan 1.5 明确排除的微服务、Kafka/RabbitMQ/Redis、CQRS、事件溯源、Outbox、BFF、微前端、RAG、离线同步、向量数据库或独立搜索集群。
11. `DataExportJob` 的幂等与步骤级检查点能力缺口按 Q-03/Q-07 保留；不得借助 DTO、内存缓存或日志伪造持久化保证。
12. 任何实现发现必须改变 Spec 业务规则或 DB Design 已冻结结构时，立即熔断受影响任务；先完成负责人裁决和权威文档修订，再恢复任务。

---

## 2. M0：架构与 DDL 准备

### 2.1 工程骨架与公共约束

- [x] **T001** [AD-04] [Phase M0] [Size: S] 锁定构建与运行版本：Java 21、Spring Boot 3.5.x、MyBatis Starter 3.0.x、Node/Vite/Vue 兼容版本；固定 Maven Wrapper 与前端 lockfile。依赖：无。文件：`backend/pom.xml`、`backend/.mvn/wrapper/`、`frontend/package.json`、`frontend/pnpm-lock.yaml`。验证：全新环境执行构建与依赖树检查。完成判据：版本可复现、无未解释的兼容冲突。来源：`plan.md#3.2`。 【执行记录 2026-12-17：已完成。JDK 21.0.8（`D:\Program Files\Java\jdk21`）、Maven Wrapper 3.9.12、Spring Boot 3.5.16、MyBatis Spring Boot Starter 3.0.5、Flyway 11.7.2、MySQL Connector/J 9.7.0、Testcontainers 1.21.4；Node 24.13.0 + pnpm 12.5.1 + Vue 3.5.47 + Vue Router 4.6.5 + Pinia 3.0.4 + Vite 7.3.8 + TypeScript 5.9.3 + Vitest 4.1.12 + ESLint 9.39.5；后端 Maven 构建/依赖树与前端 pnpm install/构建通过；路径回填 `frontend/<lockfile>` → `frontend/pnpm-lock.yaml`；证据：`docs/evidence/m0/T001-*`、`frontend/pnpm-lock.yaml`】
- [x] **T002** [AD-01] [AD-02] [Phase M0] [Size: S] 建立后端模块化单体骨架与模块依赖约束。依赖：T001。文件：`backend/src/main/java/com/trellislearn/`。验证：编译并检查模块依赖方向。完成判据：模块目录与 Plan 3.3 一致，Domain 不依赖 Web/MyBatis。来源：`plan.md#3.3`。 【执行记录 2026-12-17：已完成。11 个模块（common/identity/workspace/material/knowledge/assessment/planning/analytics/ai/systemconfig/governance）及 interfaces/application/domain/infrastructure 目录已建立；`ModuleDependencyTest` 4 项通过（模块目录、package-info、domain 禁依赖 Web/MyBatis/JDBC/HTTP、跨模块仅依赖 application/interfaces）；证据：`docs/evidence/m0/T002-T005-T007-backend-unit-tests.txt`、`docs/evidence/m0/com.trellislearn.architecture.ModuleDependencyTest.txt`】
- [x] **T003** [AD-06] [Phase M0] [Size: S] 建立 Vue 3 + TypeScript 前端骨架、路由、Pinia 与测试入口。依赖：T001。文件：`frontend/src/app/`、`frontend/src/api/`、`frontend/src/modules/`、`frontend/src/stores/`。验证：前端构建、lint/类型检查与空壳测试通过。完成判据：目录边界符合 Plan 3.4。来源：`plan.md#3.4`。 【执行记录 2026-12-17：已完成。Vue 3 + TS strict + Vite + Vue Router + Pinia + Vitest 骨架与 Plan 3.4 目录已建立；`pnpm run typecheck`、`pnpm run lint`、`pnpm run test`（含 `app-shell.spec.ts`）、`pnpm run build` 均 exit 0；证据：`docs/evidence/m0/T003-frontend-*.txt`、`docs/evidence/m0/T006-frontend-vitest.txt`】
- [x] **T004** [AD-03] [AD-04] [Phase M0] [Size: S] 建立 CI 基础流水线，执行后端构建、前端类型检查及单元测试。依赖：T002、T003。文件：`.github/workflows/ci.yml`。验证：提交触发流水线并得到可复现结果。完成判据：失败会阻止流水线通过。来源：`plan.md#7.1 M0`、`plan.md#6.1`。 【执行记录 2026-12-17（T004 专项收尾）：**已完成**。① 备份：完整备份至项目外 `E:\TrellisLearn_backup_M0_20261217`（关键文件 12/12 SHA-256 一致）；详见 `docs/evidence/m0/T004-backup-manifest.txt`。② 本地 Git：`git init -b main`，关联远程 `https://github.com/yjxHli/TrellisLearn.git`，保留远程 `README.md` 初始提交，新增本地初始提交 `dd18f42`；`.gitignore` 与 `.gitattributes` 已建立并核对；敏感内容扫描无真实凭据。③ 平台：GitHub 私有/公开仓库 + GitHub Actions；CI 配置 `.github/workflows/ci.yml`：后端 JDK21 + Maven Wrapper `verify` + `mysql:8.0.43` 临时服务容器（真实 MySQL 8.0.43，非 H2，测试库 `trellislearn_m0_test`）+ surefire 报告 artifact；前端 Node 24 + pnpm 12.5.1 冻结锁文件 + typecheck + lint + Vitest（JUnit 报告 artifact）+ build。④ 验证：推送 `main` 触发 Run `49998680019` 成功；临时失败探针分支 Run `49999062319` 后端与前端 Job 均失败（工作流 conclusion=failure）；回滚探针 Run `49999287410` 恢复成功，临时分支与失败测试已删除、未进入 main。⑤ 分支保护/Required Checks：公开 API `rules/branches/main` 返回 `[]`，当前未启用规则集；设置分支保护需管理员认证，本环境按授权未读取/输出凭据，已列为所有者补充设置。证据：`docs/evidence/m0/T004-ci-verification.md`、`T004-github-actions-runs.json`、`T004-git-init-and-preflight.txt`、`T004-branch-protection-probe.txt`】
- [x] **T005** [Phase M0] [Size: S] 实现统一 API 错误响应、traceId、异常映射和脱敏日志基线。依赖：T002。文件：`backend/src/main/java/com/trellislearn/common/`。验证：MockMvc 覆盖参数错误、未认证、资源不存在、冲突与未知异常。完成判据：不返回堆栈、SQL、密钥或服务商完整响应。来源：`plan.md#4.1`、`plan.md#4.5`、`plan.md#5.7`。 【执行记录 2026-12-17：已完成。`ApiErrorResponse`/`ErrorCode`/`ApiException` 子类/`GlobalExceptionHandler`/`TraceIdFilter`/`SensitiveDataRedactor`/`RedactingMessageConverter`/`logback-spring.xml` 已实现；`ApiErrorHandlingTest` 6 项（参数错误 400、未认证 401、资源不存在 404、冲突 409、校验失败 422、未知异常 500 且不含堆栈/SQL/密钥）与 `SensitiveDataRedactorTest` 1 项通过；证据：`docs/evidence/m0/T002-T005-T007-backend-unit-tests.txt`、`docs/evidence/m0/com.trellislearn.common.error.ApiErrorHandlingTest.txt`、`docs/evidence/m0/com.trellislearn.common.logging.SensitiveDataRedactorTest.txt`】
- [x] **T006** [AD-06] [Phase M0] [Size: S] 建立统一前端 API Client、错误归一化与请求/响应类型基础。依赖：T003、T005。文件：`frontend/src/api/`。验证：Vitest 覆盖成功响应、网络失败、统一错误结构。完成判据：业务页面不各自实现独立 HTTP 约定。来源：`plan.md#3.4`、`plan.md#4.1`、`plan.md#4.4`。 【执行记录 2026-12-17：已完成。`frontend/src/api/client.ts` 提供唯一 `apiRequest` 入口、`ApiError` / `NetworkError` 归一化与统一 `ApiErrorPayload` 类型；Vitest 4 项通过（成功响应、统一 409 错误、非统一错误降级 `HTTP_ERROR`、网络失败）；证据：`docs/evidence/m0/T006-frontend-vitest.txt`】

### 2.2 DDL 前必须关闭的数据库事项（DB Design 19.4.1）

- [x] **T007** [DDL-01] [AD-04] [Phase M0] [Size: S] 固化 UUID v7、BINARY(16) 字节序及应用层编解码规范。依赖：T001。文件：`docs/uuid-binary16-convention.md`（已核实项目根目录存在 `docs/`）。验证：往返、跨表引用、导出表示测试。完成判据：同一 public_id 写入/读取/引用/导出可无损还原。来源：`db-design.md#19.4.1 DDL-01`、`db-design.md#3.1-3.2`。 【执行记录 2026-12-17：已完成。规范文档与 `UuidV7` / `UuidBinary16Codec` 已固化（RFC 9562 v7、大端 16 字节、规范小写导出）；`UuidBinary16CodecTest` 7 项通过（版本/variant、时间戳位、时间有序、往返、大端字节序、跨表引用与导出无损、非法长度拒绝）；证据：`docs/uuid-binary16-convention.md`、`docs/evidence/m0/T007-uuid-codec.txt`】
- [x] **T008** [DDL-02] [AD-04] [Phase M0] [Size: M] 完成字段物理字典：枚举、字符串长度、排序规则例外、索引字段顺序与迁移策略。依赖：T007。文件：`docs/db-field-dictionary.md`（已核实）、`backend/src/main/resources/db/migration/`。验证：逐字段对照 DB Design 及 21.4 词表，逐项标注确认依据。完成判据：M0 建表所需全部枚举/受控词表字段均有明确取值定义、来源与确认依据（2026-12-15 D-02～D-07 七字段 + 2026-12-16 `AuditEvent.action_type`/`result_status`、`DeletionTombstone.backup_cleanup_status`、`KnowledgeSourceLink.locator_type` 已全部确认；`KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列、值域与聚合规则留待 M4/`T121` 前确认）；无未定义枚举值；索引顺序与 DB Design 第 14 章一致。来源：`db-design.md#19.4.1 DDL-02`。 【执行记录 2026-12-17：已完成。`docs/db-field-dictionary.md` 含 11 章完整字段字典（90 表/887 列自省生成）、类型长度规则、排序规则例外清单、索引顺序对照、迁移策略书面结论、Q-06 例外外键定义与例外清单、物理边界说明；词表对齐记录见 `docs/controlled-vocabulary-alignment.md`；证据：`docs/db-field-dictionary.md`、`docs/evidence/m0/T008-T012-schema-structure-summary.txt`】
- [x] **T009** [DDL-03] [Phase M0] [Size: M] 编写并执行 MySQL 8.0.43 约束能力最小验证脚本。依赖：T008。文件：`backend/src/test/resources/db-capability/`、`backend/src/test/java/com/trellislearn/persistence/`。验证：真实 MySQL 8.0.43 验证 JSON 生成列、CHECK、NULL UNIQUE、组合外键左前缀。完成判据：每类约束有脚本、输出和差异说明；不支持项按 DB Design 15.5 形成事务校验降级方案并回写设计。来源：`db-design.md#19.4.1 DDL-03`、`plan.md#3.2`。 【执行记录 2026-12-17：已完成。在真实 MySQL 8.0.43 执行 `mysql-8-0-43-capability.sql` 15/15 通过（FAILED_CASES=0）；`MySqlConstraintCapabilityTest` 4 项通过；全部能力符合设计假设，无需降级；差异说明记录 `TINYINT(1)` 弃用警告（1681，不影响语义）。**另报告文档交叉引用问题：** 本任务原文与 `db-design.md` 19.4.1 DDL-03 引用「DB Design 15.5」降级路径，实际 15.2 为事务化业务规则约束；本轮未触发降级，未修改已签核文档，等待所有者裁决。证据：`docs/evidence/m0/T009-mysql-capability-script-output.txt`、`docs/evidence/m0/T009-mysql-capability-test.txt`、`docs/evidence/m0/T009-difference-notes.md`】
- [x] **T010** [DDL-04] [Phase M0] [Size: S] 建立六项 `metric_code` 与 Spec 2.4.1 的一一映射。依赖：T008。文件：`docs/metric-code-mapping.md`、`backend/src/main/resources/db/migration/V1__baseline_schema.sql`（字段字典已登记）。验证：逐项核对名称、分子、分母、统计范围与周期。完成判据：六项代码 1:1，无多余/合并；指标 5 以 Spec 8.4.3 为唯一状态口径，指标 6 按五级区间至少升一级且不作因果归因。来源：`db-design.md#19.4.1 DDL-04`、`spec.md#2.4.1`、`spec.md#8.2.3`。 【执行记录 2026-12-17：已完成。六项代码固化：`parse_success_rate`、`point_extraction_usability_rate`、`auto_classification_accuracy`、`knowledge_entry_time_saving_rate`、`effective_plan_completion_rate`、`mastery_effective_improvement_rate`；映射表含名称/分子/分母/范围周期/达标线/样本要求及报告结构样例；`learning_report_metric.metric_code` 已落六值 CHECK；逐项核对 6/6 通过；证据：`docs/metric-code-mapping.md`、`docs/evidence/m0/T010-metric-code-check.txt`】
- [x] **T011** [DDL-05] [AD-04] [Phase M0] [Size: S] 将 DB Design 21.4 受控词表落实为列定义/CHECK。依赖：T008、T009。文件：`backend/src/main/resources/db/migration/`。验证：枚举正向/反向数据测试。完成判据：按 21.4 对 M0 已确认取值的全部字段落列定义与 CHECK（含 D-02～D-07 七字段及 2026-12-16 固化的 `AuditEvent.action_type`/`result_status`、`DeletionTombstone.backup_cleanup_status`、`KnowledgeSourceLink.locator_type`）；`KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 首批 DDL 仅建无 CHECK 的 `VARCHAR(32)` 列（值域与聚合规则留待 M4/`T121` 开工前确认）；字段名和值域与 21.4 一致，不增加 Spec 未定义状态。来源：`db-design.md#19.4.1 DDL-05`、`db-design.md#21.4`。 【执行记录 2026-12-17：已完成。21.4 全部已确认字段已落列定义与 CHECK（含 D-02～D-07、2026-12-16 固化项）；两项来源核实字段以无 CHECK 的 `VARCHAR(32)` 建列；`ControlledVocabularyAlignmentTest` 6 项通过（CHECK 元数据逐项核对、中文状态实际写入正反向验证、来源核实字段无 CHECK 且允许未知值、AuditEvent/DeletionTombstone/KeyVersion/知识条目 CHECK 正向与反向）；证据：`docs/controlled-vocabulary-alignment.md`、`docs/evidence/m0/T011-vocabulary-validation.txt`】
- [x] **T012** [AD-04] [Phase M0] [Size: M] 根据经核验签核的 DB Design 基线生成首批 Flyway DDL 迁移，并执行空库建库与重复迁移验证。依赖：T007～T011。文件：`backend/src/main/resources/db/migration/`。验证：MySQL 8.0.43 Testcontainers 执行迁移、校验表/列/索引/FK/CHECK。完成判据：须在**除 `T111`/`T112` 后置项外的 `DDL-01`～`DDL-05` 前置部分（`T007`～`T011`）全部关闭并取得证据**后执行；`KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 先以无 CHECK 的 `VARCHAR(32)` 建列；DDL 与 DB Design 一致；Flyway 与初始化脚本策略有书面结论；本任务只负责首批基础 Flyway DDL 迁移，不包含 Q-06 的 `DependencyHistory.dependency_id` 可空外键 + `ON DELETE SET NULL` 定义——该定义由 `T111` 在基础迁移完成后以独立迁移追加，其 MySQL 8.0.43 实测由 `T112` 承担，撤销事务集成与失败回滚由 `T113` 承担。来源：`plan.md#3.2`、`plan.md#7.1 M0`、`db-design.md#19.4.1`。 【执行记录 2026-12-17：已完成。V1 基础迁移在真实 MySQL 8.0.43 空库建 90 张业务表（887 列/303 索引/118 外键/82 唯一/84 CHECK），V1 不含 Q-06 外键；重复迁移 empty（migrationsExecuted=0）；Flyway 与初始化脚本策略书面结论见文档。本环境 Docker 引擎不可用，未使用 Testcontainers，按授权指令使用真实 MySQL 8.0.43 实例（非 H2）验证；测试基座已支持 Docker 可用时的 Testcontainers 路径。证据：`docs/evidence/m0/T013-persistence-tests.txt`、`docs/evidence/m0/T012-migration-structure.md`、`docs/evidence/m0/T012-flyway-history.txt`、`docs/evidence/m0/T008-T012-schema-structure-summary.txt`、`docs/flyway-migration-strategy.md`】
- [x] **T013** [DDL-03] [Phase M0] [Size: M] 建立通用持久化测试基座与核心表约束回归测试。依赖：T012。文件：`backend/src/test/java/com/trellislearn/persistence/`、`backend/src/test/resources/`。验证：Testcontainers 启动真实 MySQL 8.0.43，覆盖 PK/FK/UNIQUE/CHECK/组合外键与事务回滚。完成判据：禁止以 H2 结果替代 MySQL 验证。来源：`plan.md#6.1`、`db-design.md#15`。 【执行记录 2026-12-17：已完成。`MySqlTestSupport` 提供外部真实 MySQL 8.0.43（环境变量）优先、缺省 Testcontainers `mysql:8.0.43` 的基座，并校验 `SELECT VERSION()` 必须为 8.0.43；本环境 Docker 不可用，全部用例在真实 MySQL 8.0.43 外部实例执行，未使用 H2；`PersistenceConstraintRegressionTest` 7 项（PK/FK/UNIQUE/CHECK/生成列唯一/组合外键/事务回滚）与 `PersistenceMigrationTest` 2 项通过（共 9 项）；证据：`docs/evidence/m0/T013-persistence-tests.txt`、`docs/evidence/m0/com.trellislearn.persistence.PersistenceConstraintRegressionTest.txt`、`docs/evidence/m0/com.trellislearn.persistence.PersistenceMigrationTest.txt`】

---

## 3. M1：知识管理基础闭环（Spec 阶段一核心）

### 3.1 Owner 认证与会话

- [ ] **T014** [REQ-153] [AC-185] [AC-186] [AC-187] [AC-188] [AC-189] [AC-190] [AC-191] [AC-192] [Phase M1] [Size: S] 编写 Owner 初始化、登录、TOTP、会话、限速、恢复安全的后端 API 与应用服务测试。依赖：T013。文件：`backend/src/test/java/.../identity/`。验证：覆盖未认证拒绝、错误凭据、限速、CSRF、会话撤销及恢复边界。完成判据：每条对应 AC 有明确断言。来源：`spec.md#4.4-4.8`、`spec.md#9.3 AC-185～AC-192`、`plan.md#5.1`。
- [ ] **T015** [REQ-153] [AC-185] [AC-186] [AC-187] [AC-188] [AC-189] [AC-190] [AC-191] [Phase M1] [Size: M] 实现 Owner 初始化、密码认证、TOTP 校验、会话创建/撤销、CSRF 与限速。依赖：T014。文件：`backend/src/main/java/.../identity/`。验证：运行 T014 与安全集成测试。完成判据：业务 API 默认需要 Owner 会话；公网/不可信网络按 Spec 要求 TOTP；本机/局域网不默认免认证。来源：`spec.md#4`、`plan.md#5.1`、`db-design.md#13`。
- [ ] **T016** [REQ-153] [AC-192] [IMP-01] [Phase M1] [Size: M] 在恢复流程实现前完成恢复码方案、一次性使用、强哈希存储和恢复后旧会话失效的流程设计与安全评审。依赖：T014。文件：`docs/auth-recovery-design.md`（路径待确认）。验证：安全评审与恢复演练用例评审。完成判据：恢复机制满足 IMP-01 验收条件；未通过评审不得实现恢复入口。来源：`db-design.md#19.4.2 IMP-01`、`spec.md#4.7`。
- [ ] **T017** [REQ-153] [AC-192] [IMP-01] [Phase M1] [Size: M] 按已评审流程实现一次性恢复码、恢复校验、审计与旧会话撤销。依赖：T016。文件：`backend/src/main/java/.../identity/`。验证：恢复码重复使用失败、旧会话立即失效、恢复审计不泄露凭据。完成判据：IMP-01 安全演练通过并留证。来源：`db-design.md#19.4.2 IMP-01`、`spec.md#4.7`。

### 3.2 资料中心、AI 调用与知识抽取

- [ ] **T018** [REQ-01] [REQ-02] [REQ-90] [REQ-92] [AC-03] [AC-72] [AC-73] [AC-74] [AC-75] [AC-76] [AC-77] [AC-78] [AC-81] [AC-105] [Phase M1] [Size: M] 编写上传、PNG/Markdown 校验、异步分析任务、失败/重试、模型调用追踪的后端测试。依赖：T013、T015。文件：`backend/src/test/java/.../material/`、`backend/src/test/java/.../ai/`。验证：Happy Path、非法扩展名/MIME/内容、超限、重复提交、解析失败、调用超时与合法重试。完成判据：AnalysisTask 与 AITask/AIInvocation 三层标识断言清晰；AC-105 仅覆盖 M1 适用任务类型。来源：`spec.md#7.1 SCN-01`、`spec.md#7.2.1`、`spec.md#9.3`、`plan.md#3.5`、`plan.md#6.2`。
- [ ] **T019** [REQ-01] [REQ-02] [REQ-90] [REQ-92] [AC-02] [AC-72] [AC-73] [AC-74] [AC-75] [AC-76] [AC-77] [AC-78] [AC-81] [Phase M1] [Size: M] 实现 PNG/Markdown 上传、服务端内容校验、原文件持久化、分析任务入队及状态查询。依赖：T018。文件：`backend/src/main/java/.../material/`。验证：执行 T018 与上传资源边界测试。完成判据：文件先持久化、分析异步执行；用户指令可为空；失败原因与任务阶段可查询。来源：`spec.md#7.1 SCN-01`、`spec.md#7.2.1`、`plan.md#4.2`、`db-design.md#5`。
- [ ] **T020** [REQ-98] [REQ-100] [REQ-101] [REQ-102] [REQ-103] [REQ-104] [REQ-105] [REQ-106] [AC-79] [AC-80] [AC-81] [AC-82] [AC-83] [AC-84] [AC-85] [AC-125] [AC-126] [AC-129] [AC-131] [AC-132] [AC-133] [AC-134] [Phase M1] [Size: M] 编写模型配置、用途能力匹配、密钥保护、配额预留/结算/释放及 AI 调用追踪测试。依赖：T018。文件：`backend/src/test/java/.../ai/`。验证：模型连接/能力分离、用途不匹配拒绝、超限拒绝、并发争用最后额度、真实/估算用量区分、禁止静默备用模型切换。完成判据：每项模型能力未验证前不可用于对应任务；NFR-16 有并发与账本一致性断言。来源：`spec.md#7.2.4`、`spec.md#7.2.8`、`spec.md#8.12`、`plan.md#5.3`、`plan.md#6.2`。
- [ ] **T021** [REQ-98] [REQ-100] [REQ-101] [REQ-102] [REQ-103] [REQ-104] [REQ-105] [REQ-106] [AC-79] [AC-80] [AC-81] [AC-82] [AC-83] [AC-84] [AC-85] [AC-125] [AC-126] [AC-129] [AC-131] [AC-132] [AC-133] [AC-134] [Phase M1] [Size: M] 实现统一模型网关、OpenAI 兼容适配器、用途映射、AI 调用记录、三层硬配额及并发预留/结算/释放。依赖：T020。文件：`backend/src/main/java/.../ai/`。验证：执行 T020、真实服务商沙箱能力测试及 NFR-16 并发压测。完成判据：API Key 不暴露浏览器/日志；不静默切换模型；调用前预留、调用后结算/释放；调用状态与用量真实性分离。来源：`plan.md#1.4 AD-05`、`plan.md#3.5`、`plan.md#5.3`、`db-design.md#9`。
- [ ] **T022** [REQ-02] [REQ-05] [REQ-06] [REQ-07] [REQ-08] [REQ-09] [REQ-10] [REQ-156] [REQ-157] [AC-01] [AC-02] [AC-03] [AC-04] [AC-05] [AC-06] [AC-07] [AC-08] [AC-09] [AC-10] [AC-11] [AC-149] [AC-150] [AC-151] [AC-152] [AC-153] [AC-154] [AC-155] [AC-156] [AC-157] [AC-220] [AC-221] [AC-222] [AC-223] [AC-224] [Phase M1] [Size: M] 编写知识抽取、缓冲区隔离、确定性聚类、无法判定、分支提议与内容单元候选/维护测试。依赖：T018、T020。文件：`backend/src/test/java/.../knowledge/`。验证：相同输入重复运行、输入顺序变化、阈值边界、簇最小规模、无法判定不生成条目；**内容单元（REQ-157）：L1 自动抽取结果必须标记为候选（AC-223），用户新增/编辑/调整/合并/删除后系统保留操作记录且不得擅自修改已确认结构（AC-224）**。完成判据：覆盖 AC-01～AC-11 中对应知识治理规则、AC-149～AC-157、AC-220～AC-222 及 AC-223/AC-224 的候选标记与「不静默改写」断言。来源：`spec.md#7.1 SCN-01～SCN-03`、`spec.md#8.7`、`spec.md#8.3.7`、`spec.md#REQ-157`、`plan.md#2.4`、`plan.md#6.2`。
- [ ] **T023** [REQ-02] [REQ-05] [REQ-06] [REQ-07] [REQ-08] [REQ-09] [REQ-10] [REQ-156] [REQ-157] [AC-01] [AC-02] [AC-03] [AC-04] [AC-05] [AC-06] [AC-07] [AC-08] [AC-09] [AC-10] [AC-11] [AC-149] [AC-150] [AC-151] [AC-152] [AC-153] [AC-154] [AC-155] [AC-156] [AC-157] [AC-220] [AC-221] [AC-222] [AC-223] [AC-224] [Phase M1] [Size: M] 实现条目/知识点/缓冲区、Complete-linkage 确定性聚类、分支提议与用户确认/自动创建边界；**内容单元（REQ-157）实现要点：L1 抽取只写候选（须可区分候选/已确认），用户确认后才纳入正式结构；用户对已确认结构的维护操作有操作记录，系统重跑不得覆盖已确认内容（AC-223/AC-224）**。依赖：T022。文件：`backend/src/main/java/.../knowledge/`。验证：执行 T022 与 MySQL 持久化集成测试。完成判据：簇内任意两条目满足 0.82；自动建分支至少 3 条有效缓冲区条目；无法判定不生成条目、不进入缓冲区；候选与已确认结构在页面与接口上可区分。来源：`spec.md#8.7`、`spec.md#8.3.7`、`db-design.md#4.1-4.3`、`db-design.md#4.12`、`plan.md#2.4`。
- [ ] **T024** [REQ-11] [REQ-12] [REQ-13] [REQ-14] [AC-12] [AC-13] [AC-14] [AC-42] [AC-44] [Phase M1] [Size: M] 编写 Markdown 页面生成、主图谱隔离、分支导出快照与五层分支树测试。依赖：T023。文件：`backend/src/test/java/.../knowledge/`。验证：缓冲区不进入主图谱/导出；导出失败不生成损坏文件；层级上限阻止创建。完成判据：正常与异常断言覆盖对应 AC。来源：`spec.md#7.1 SCN-03`、`spec.md#8.7`、`db-design.md#4.1-4.3`。
- [ ] **T025** [REQ-11] [REQ-12] [REQ-13] [REQ-14] [AC-12] [AC-13] [AC-14] [AC-42] [AC-44] [Phase M1] [Size: M] 实现 Markdown 页面生成、主图谱查询、分支导出快照与分支树管理。依赖：T024。文件：`backend/src/main/java/.../knowledge/`。验证：执行 T024 与导出/图谱集成测试。完成判据：缓冲区隔离规则在查询、图谱、统计、导出边界一致。来源：`spec.md#7.1 SCN-03`、`plan.md#3.5`、`db-design.md#4`。
- [ ] **T026** [REQ-23] [REQ-24] [REQ-25] [REQ-26] [REQ-27] [REQ-28] [AC-15] [AC-16] [AC-17] [AC-18] [AC-19] [AC-20] [AC-21] [AC-22] [AC-23] [AC-26] [AC-43] [AC-47] [AC-48] [AC-51] [AC-52] [AC-172] [AC-173] [AC-174] [AC-175] [AC-176] [AC-177] [Phase M1] [Size: M] 编写通用知识依赖治理测试：知识维护、依赖创建/确认/拒绝/修订/替换/撤销、环检测、影响分析与生命周期。依赖：T023、T013。文件：`backend/src/test/java/.../knowledge/`。验证：覆盖候选不生效、同分支、无环、L3 最终裁决、实质变更重新确认、文字修订保持状态、端点替换 pending、缺 reason 422、局部阻塞。完成判据：上述通用依赖治理场景全部纳入正式验收基线；**Q-01 同端点撤销后重建六组专项测试由 T103 承接（测试先行）、对应专项实现由 T104 唯一承接（T027 仅承担通用依赖治理，不含 Q-01 场景 C 专项实现）；Q-06 撤销持久化路径由 T111～T113 专项任务验收（事务集成与失败回滚由 T113 承担）**。来源：`spec.md#8.1.2`、`spec.md#8.8`、`plan.md#2.3.2`、`plan.md#6.2`。
- [ ] **T027** [REQ-23] [REQ-24] [REQ-25] [REQ-26] [REQ-27] [REQ-28] [AC-15] [AC-16] [AC-17] [AC-18] [AC-19] [AC-20] [AC-21] [AC-22] [AC-23] [AC-26] [AC-43] [AC-47] [AC-48] [AC-51] [AC-52] [AC-172] [AC-173] [AC-174] [AC-175] [AC-176] [AC-177] [Phase M1] [Size: M] 实现通用知识维护、来源关联与依赖管理：依赖创建/确认/拒绝/修订/替换/撤销、两态治理、依赖历史记录、环检测与依赖影响分析；**撤销持久化路径依赖 T112 的 MySQL 8.0.43 外键实测（其直接前置为 T111 的 Q-06 独立 DDL 迁移）作为解锁前置**。依赖：T026、T112。文件：`backend/src/main/java/.../knowledge/`。验证：执行 T026 与并发事务测试。完成判据：候选依赖不约束顺序；L3 用户编辑不被旧候选覆盖；受影响计划只产生提议；通用依赖治理与 `spec.md` 8.1.2 通用确认规则及 `plan.md` 通用契约一致；**Q-01 同端点撤销后重建的专项实现由 T104 唯一承接，本任务不承担该专项逻辑**。来源：`spec.md#8.1.2`、`spec.md#8.8`、`db-design.md#4.9-4.13`、`plan.md#4.2`。
- [ ] **T028** [REQ-121] [REQ-154] [AC-193] [AC-194] [AC-195] [AC-196] [AC-197] [AC-198] [AC-199] [AC-201] [Phase M1] [Size: S] 编写工作台聚合与七个独立导航入口的 API/组件测试。依赖：T015、T019、T023。文件：`backend/src/test/java/.../workspace/`、`frontend/src/modules/workspace/`。验证：工作台只读聚合，不产生独立任务或掌握度数据；展示今日任务、待复习、待处理事项、学习进度、最近学习记录；知识库、计划、图谱、统计、资料中心、设置等快捷入口可用；模块顺序及显示调整生效；空数据状态显示初始化引导（AC-201）；TodoList 归属学习计划中心。完成判据：AC-193～199、AC-201 逐条有对应测试断言与证据。来源：`spec.md#8.14`、`spec.md#9.3`、`plan.md#2.1`。
- [ ] **T029** [REQ-121] [REQ-154] [AC-193] [AC-194] [AC-195] [AC-196] [AC-197] [AC-198] [AC-199] [AC-201] [Phase M1] [Size: M] 实现学习工作台聚合查询、首页和七个独立入口的前端导航。依赖：T028。文件：`backend/src/main/java/.../workspace/`、`frontend/src/modules/workspace/`、`frontend/src/app/`。验证：前后端联调及导航访问测试。完成判据：六个一级业务入口加独立系统配置入口；工作台聚合展示今日任务、待复习、待处理事项、学习进度与最近学习记录，快捷入口及模块配置可用；工作台只读聚合、不产生独立任务或掌握度数据（AC-201）。来源：`spec.md#8.14`、`plan.md#2.1`、`plan.md#3.4`。
- [ ] **T030** [REQ-15] [REQ-16] [REQ-17] [REQ-18] [REQ-19] [REQ-20] [REQ-21] [REQ-22] [REQ-96] [REQ-97] [AC-15] [AC-16] [AC-17] [AC-18] [AC-19] [AC-20] [AC-21] [AC-22] [AC-165] [AC-166] [AC-167] [AC-168] [AC-169] [AC-170] [AC-171] [Phase M1] [Size: M] 编写基础计划与 Todo 任务的服务测试，覆盖任务六态、计划草案/确认、手动调整保护、完成率分母分子和历史快照。依赖：T027。文件：`backend/src/test/java/.../planning/`。验证：受限执行/阶段性完成不计完成率；取消/跳过分母规则正确；拒绝提议不改 active 计划。完成判据：对应 AC 逐条断言。来源：`spec.md#8.4`、`spec.md#8.14`、`plan.md#2.3.5`、`plan.md#6.2`。
- [ ] **T031** [REQ-15] [REQ-16] [REQ-17] [REQ-18] [REQ-19] [REQ-20] [REQ-21] [REQ-22] [REQ-96] [REQ-97] [AC-15] [AC-16] [AC-17] [AC-18] [AC-19] [AC-20] [AC-21] [AC-22] [AC-165] [AC-166] [AC-167] [AC-168] [AC-169] [AC-170] [AC-171] [Phase M1] [Size: M] 实现基础计划生成、任务状态变更、TodoList 查询与每日学习记录入口。依赖：T030。文件：`backend/src/main/java/.../planning/`、`frontend/src/modules/planning/`。验证：执行 T030 并联调任务状态与双完成率。完成判据：计划结构确认后才激活；任务执行状态变化不创建计划版本。来源：`spec.md#8.4`、`db-design.md#7`、`plan.md#2.3.5`。
- [ ] **T032** [AC-72] [AC-73] [AC-75] [AC-77] [AC-105] [Phase M1] [Size: M] 完成 M1 资料→模型调用→知识治理→基础计划的跨层联调与 Playwright 主链路测试。依赖：T015、T019、T021、T023、T027、T029、T031。文件：`backend/src/test/java/.../e2e/`、`frontend/tests/e2e/`。验证：登录、上传 PNG/MD、任务状态、知识条目/缓冲区、用户治理、基础计划与 Todo。完成判据：Plan 7.1 M1 适用 AC 全部有报告；AC-105 仅 AnalysisTask/AITask/AIInvocation 基础链路通过。来源：`plan.md#7.1 M1`、`plan.md#6.1`。

---

## 4. M2：知识评估基础闭环（Spec 阶段二）

- [ ] **T033** [REQ-42] [REQ-43] [REQ-44] [REQ-45] [REQ-46] [REQ-47] [REQ-48] [REQ-49] [REQ-50] [AC-28] [AC-29] [AC-30] [AC-31] [AC-32] [AC-33] [AC-34] [AC-35] [AC-45] [AC-46] [AC-64] [AC-65] [AC-86] [AC-178] [AC-179] [AC-180] [AC-181] [AC-182] [AC-183] [AC-184] [AC-215] [AC-216] [AC-217] [AC-218] [AC-219] [AC-225] [AC-226] [AC-227] [Phase M2] [Size: M] 编写评估、证据、掌握度、可信度、题目版本、错题/错因、证据有效期与复核测试。依赖：T031。文件：`backend/src/test/java/.../assessment/`。验证：缺失维度不按 0、无证据为待评估、证据与知识版本关联、历史不可覆盖、过期策略未定时保持 undetermined、首期 AC-33/34/35 仅验状态展示与提示。完成判据：所有列示 AC 逐条关联测试用例。来源：`spec.md#8.2`、`spec.md#9.3`、`plan.md#6.2`。
- [ ] **T034** [REQ-42] [REQ-43] [REQ-44] [REQ-45] [REQ-46] [REQ-47] [REQ-48] [REQ-49] [REQ-50] [AC-28] [AC-29] [AC-30] [AC-31] [AC-32] [AC-33] [AC-34] [AC-35] [AC-45] [AC-46] [AC-64] [AC-65] [AC-86] [AC-178] [AC-179] [AC-180] [AC-181] [AC-182] [AC-183] [AC-184] [AC-215] [AC-216] [AC-217] [AC-218] [AC-219] [AC-225] [AC-226] [AC-227] [Phase M2] [Size: M] 实现用户自建题目/题目版本、测试作答、评估证据、综合掌握度、可信度状态、错题错因和证据复核。依赖：T033。文件：`backend/src/main/java/.../assessment/`。验证：执行 T033 与真实 MySQL 事务测试。完成判据：测试题由用户创建维护；首期不实现 AI 自动出题；掌握度与可信度分离；评估历史追加保存。来源：`spec.md#7.1 SCN-07`、`spec.md#8.2`、`db-design.md#6`、`plan.md#7.1 M2`。
- [ ] **T035** [REQ-61] [REQ-62] [AC-178] [AC-179] [AC-180] [AC-181] [AC-182] [AC-183] [AC-184] [Phase M2] [Size: M] 实现证据有效期策略展示、复核触发和历史留存。依赖：T034。文件：`backend/src/main/java/.../assessment/`、`frontend/src/modules/assessment/`。验证：未确定期限不推断永久有效或已过期；过期证据不直接降低掌握度。完成判据：策略值与状态分离，历史证据保留。来源：`spec.md#8.2`、`db-design.md#6.4-6.5`。
- [ ] **T036** [REQ-51] [REQ-52] [REQ-53] [REQ-54] [REQ-55] [REQ-56] [REQ-57] [REQ-58] [REQ-59] [AC-27] [AC-215] [AC-216] [AC-217] [AC-218] [AC-219] [Phase M2] [Size: M] 将评估结果接入知识点掌握档案与学习计划读取链路，编写跨模块集成测试。依赖：T034、T035。文件：`backend/src/test/java/.../assessment/`、`backend/src/test/java/.../planning/`。验证：任务完成不推导掌握；新证据才触发评估；可信度不足提示补证；评估历史绑定知识版本。完成判据：M2 对应 AC 与 Plan 7.1 通过条件具备测试证据。来源：`spec.md#7.3`、`plan.md#2.4`、`plan.md#7.1 M2`。
- [ ] **T037** [REQ-51] [REQ-52] [REQ-53] [REQ-54] [REQ-55] [REQ-56] [REQ-57] [REQ-58] [REQ-59] [AC-218] [Phase M2] [Size: M] 实现评估结果驱动的掌握状态查询、薄弱知识点视图与计划调整触发信息。依赖：T036。文件：`backend/src/main/java/.../planning/`、`frontend/src/modules/assessment/`。验证：执行 T036。完成判据：只产生计划调整所需数据/提议，不自动改写正式计划。来源：`spec.md#7.3`、`plan.md#2.1`、`plan.md#7.1 M2`。

---

## 5. M3：自适应规划闭环（Spec 阶段三）

- [ ] **T038** [REQ-15] [REQ-16] [REQ-17] [REQ-29] [REQ-30] [REQ-31] [REQ-32] [REQ-33] [REQ-34] [REQ-51] [REQ-52] [REQ-53] [REQ-54] [REQ-55] [REQ-67] [AC-16] [AC-17] [AC-18] [AC-33] [AC-34] [AC-35] [AC-36] [AC-37] [AC-38] [AC-50] [AC-66] [AC-139] [AC-140] [AC-141] [AC-142] [AC-144] [AC-145] [AC-146] [AC-147] [AC-148] [AC-165] [AC-166] [AC-167] [AC-168] [AC-169] [AC-170] [AC-171] [AC-203] [AC-204] [AC-205] [AC-206] [AC-207] [AC-208] [AC-209] [AC-210] [Phase M3] [Size: M] 编写多目标、依赖前置资格、优先级、预计耗时、日程分配、内容单元临时通道与受限执行测试。依赖：T034、T037。文件：`backend/src/test/java/.../planning/`。验证：70%阈值边界、可信度与知识版本组合、仅同分支已生效硬依赖约束顺序、临时通道只开放独立内容、受限执行/阶段性完成不计正式完成；AC-50专项：指定不同学习目标后检查候选任务是否体现目标相关度，检查目标优先级变化是否影响候选任务排序，验证目标优先级不得覆盖有效硬依赖约束。完成判据：首期不启用正式自动解锁；AC-33/34/35 仅按 Spec 8.2.4 验证展示状态与提示，仅代表展示层行为，不代表底层掌握度计算、可信度计算及前置资格判定规则已经全部验证；AC-50 目标影响断言具有可追溯的测试证据。来源：`spec.md#8.1-8.6`、`spec.md#8.3`、`plan.md#2.3.4-2.3.5`。
- [ ] **T039** [REQ-29] [REQ-30] [REQ-31] [REQ-32] [REQ-33] [REQ-34] [REQ-51] [REQ-52] [REQ-53] [REQ-54] [REQ-55] [REQ-67] [AC-36] [AC-37] [AC-38] [AC-50] [AC-66] [AC-139] [AC-140] [AC-141] [AC-142] [AC-144] [AC-145] [AC-146] [AC-147] [AC-148] [AC-203] [AC-204] [AC-205] [AC-206] [AC-207] [AC-208] [AC-209] [AC-210] [Phase M3] [Size: M] 实现学习准备度判定、依赖约束排序、目标优先级、耗时分配与临时学习通道内容访问清单。依赖：T038。文件：`backend/src/main/java/.../planning/`。验证：执行 T038 与数据库组合外键/事务测试。完成判据：不把临时通道记作正式解锁、不更新掌握度、不提前完成任务；学习目标及其优先级能够影响候选任务与排序；目标影响不得绕过有效硬依赖约束（AC-50）。来源：`spec.md#8.1-8.6`、`db-design.md#4.7`、`plan.md#2.3.4`。
- [ ] **T040** [REQ-22] [REQ-39] [REQ-40] [REQ-41] [REQ-56] [REQ-57] [REQ-58] [REQ-59] [AC-39] [AC-40] [AC-41] [AC-165] [AC-166] [AC-167] [AC-168] [AC-169] [AC-170] [AC-171] [Phase M3] [Size: M] 编写计划调整提议、用户确认/拒绝、版本原子切换、并发与回滚测试。依赖：T039。文件：`backend/src/test/java/.../planning/`。验证：拒绝提议不变更 active 计划；切换失败整体回滚；同一时刻最多一个 active 版本；手动调整不被覆盖。完成判据：测试覆盖 Plan 2.3.5 与 DB Design 7.3-7.5 不变量。来源：`spec.md#8.4`、`plan.md#5.5`、`plan.md#6.1`。
- [ ] **T041** [REQ-22] [REQ-39] [REQ-40] [REQ-41] [REQ-56] [REQ-57] [REQ-58] [REQ-59] [AC-39] [AC-40] [AC-41] [Phase M3] [Size: M] 实现计划调整提议、用户确认/拒绝及正式计划版本切换。依赖：T040。文件：`backend/src/main/java/.../planning/`、`frontend/src/modules/planning/`。验证：执行 T040 与 API/前端组件测试。完成判据：只有用户确认后创建新正式版本；任务执行状态变化不创建计划结构版本。来源：`spec.md#8.4`、`db-design.md#7.3-7.10`、`plan.md#2.3.5`。
- [ ] **T042** [REQ-60] [REQ-61] [REQ-62] [AC-28] [AC-29] [AC-30] [AC-31] [AC-32] [AC-45] [AC-46] [Phase M3] [Size: S] 实现掌握度历史趋势、薄弱知识点与证据时间/类型/知识版本的前端展示。依赖：T034、T035。文件：`frontend/src/modules/assessment/`。验证：Vitest 覆盖加载、空数据、待评估、低可信度、证据过期/待复核。完成判据：掌握度与可信度分开展示，不把未定有效期显示为已过期。来源：`spec.md#7.1 SCN-09`、`spec.md#8.2`。

---

## 6. M4：治理、分析与数据保护增强

- [ ] **T043** [REQ-53] [REQ-54] [REQ-55] [REQ-56] [REQ-57] [REQ-58] [REQ-59] [REQ-80] [AC-53] [AC-54] [AC-55] [AC-56] [AC-57] [AC-58] [AC-59] [AC-60] [AC-61] [AC-62] [AC-63] [AC-64] [AC-65] [AC-66] [AC-67] [AC-68] [AC-69] [AC-70] [AC-71] [AC-87] [AC-88] [AC-143] [Phase M4] [Size: M] 编写学习分析报告、六项成功指标、质量扫描、耗时校准、审计查询与备份恢复测试。依赖：T034、T041。文件：`backend/src/test/java/.../analytics/`、`backend/src/test/java/.../governance/`。验证：报告快照不可变、抽样快照先固化、审计与运行日志分离、恢复先应用删除墓碑。完成判据：IMP-02/03 的前置规则纳入测试设计。来源：`spec.md#2.4`、`spec.md#8.10`、`plan.md#5.6-5.7`。
- [ ] **T044** [REQ-53] [REQ-54] [REQ-55] [REQ-56] [REQ-57] [REQ-58] [REQ-59] [REQ-80] [AC-53] [AC-54] [AC-55] [AC-56] [AC-57] [AC-58] [AC-59] [AC-60] [AC-61] [AC-62] [AC-63] [AC-64] [AC-65] [AC-66] [AC-67] [AC-68] [AC-69] [AC-70] [AC-71] [AC-87] [AC-88] [AC-143] [Phase M4] [Size: M] 实现报告快照、六项指标统计、质量扫描/问题处理、耗时校准、审计查询与基础备份恢复流程。依赖：T043。文件：`backend/src/main/java/.../analytics/`、`backend/src/main/java/.../governance/`。验证：执行 T043；报告口径按 Spec 2.4.1/8.4.3；备份恢复集成演练。完成判据：不将实测未达标指标表述为系统达标。来源：`spec.md#2.4`、`spec.md#8.10`、`db-design.md#10-16`。
- [ ] **T045** [REQ-107] [REQ-108] [REQ-109] [REQ-110] [REQ-111] [REQ-112] [REQ-113] [REQ-114] [AC-158] [AC-159] [AC-160] [AC-161] [AC-162] [AC-163] [AC-164] [AC-172] [AC-173] [AC-174] [AC-175] [AC-176] [AC-177] [AC-211] [AC-212] [AC-213] [AC-214] [Phase M4] [Size: M] 编写 JSON 知识导入、逐条校验、预览确认、归档/回收站/彻底删除、依赖复核与墓碑恢复测试。依赖：T027、T044。文件：`backend/src/test/java/.../governance/`、`backend/src/test/java/.../knowledge/`。验证：导入不触发重复 AI 分析；删除不自动级联；受影响依赖局部阻塞；恢复先应用墓碑。完成判据：覆盖 AC-158～164、172～177、211～214。来源：`spec.md#8.8`、`spec.md#8.10`、`spec.md#8.11`、`plan.md#5.6`。
- [ ] **T046** [REQ-107] [REQ-108] [REQ-109] [REQ-110] [REQ-111] [REQ-112] [REQ-113] [REQ-114] [AC-158] [AC-159] [AC-160] [AC-161] [AC-162] [AC-163] [AC-164] [AC-172] [AC-173] [AC-174] [AC-175] [AC-176] [AC-177] [AC-211] [AC-212] [AC-213] [AC-214] [Phase M4] [Size: M] 实现结构化知识 JSON 导入、逐条校验与结果留存，以及归档、回收站、彻底删除、依赖复核和删除墓碑流程。依赖：T045。文件：`backend/src/main/java/.../governance/`、`backend/src/main/java/.../knowledge/`。验证：执行 T045 与真实 MySQL 事务/恢复演练。完成判据：导入为独立流程，不进入原始资料 AI 分析链路；彻底删除前逐项处理依赖，不自动级联。来源：`spec.md#8.8`、`spec.md#8.11`、`db-design.md#16`。
- [ ] **T047** [REQ-115] [REQ-116] [REQ-117] [REQ-118] [REQ-119] [REQ-120] [REQ-122] [REQ-123] [REQ-124] [REQ-125] [REQ-126] [REQ-135] [REQ-136] [REQ-137] [REQ-138] [REQ-139] [REQ-140] [REQ-141] [REQ-142] [REQ-143] [REQ-144] [REQ-145] [REQ-146] [REQ-147] [AC-89] [AC-90] [AC-91] [AC-92] [AC-93] [AC-94] [AC-95] [AC-96] [AC-97] [AC-98] [AC-99] [AC-100] [AC-101] [AC-102] [AC-103] [AC-104] [AC-106] [AC-107] [AC-108] [AC-109] [AC-110] [AC-111] [AC-112] [AC-113] [AC-114] [AC-115] [AC-116] [AC-117] [AC-118] [AC-119] [AC-120] [AC-121] [AC-122] [AC-123] [AC-124] [AC-127] [AC-128] [AC-129] [AC-130] [AC-135] [AC-136] [AC-137] [AC-138] [AC-202] [Phase M4] [Size: M] 编写系统配置、通知、时间口径、模型用途/配额、日志脱敏、AI 调用追踪与性能、部署边界、数据保留清理测试。依赖：T021、T044。文件：`backend/src/test/java/.../systemconfig/`、`backend/src/test/java/.../ai/`。验证：UTC/部署时区/Asia/Shanghai 边界；调用状态与用量真实性分离；无静默备用模型；日志不泄露秘密。完成判据：Plan 6.3 对应 AC 逐条关联用例。来源：`spec.md#7.2.6-7.2.10`、`spec.md#8.12-8.13`、`plan.md#5.3-5.4`。
- [ ] **T048** [REQ-115] [REQ-116] [REQ-117] [REQ-118] [REQ-119] [REQ-120] [REQ-122] [REQ-123] [REQ-124] [REQ-125] [REQ-126] [REQ-135] [REQ-136] [REQ-137] [REQ-138] [REQ-139] [REQ-140] [REQ-141] [REQ-142] [REQ-143] [REQ-144] [REQ-145] [REQ-146] [REQ-147] [AC-89] [AC-90] [AC-91] [AC-92] [AC-93] [AC-94] [AC-95] [AC-96] [AC-97] [AC-98] [AC-99] [AC-100] [AC-101] [AC-102] [AC-103] [AC-104] [AC-106] [AC-107] [AC-108] [AC-109] [AC-110] [AC-111] [AC-112] [AC-113] [AC-114] [AC-115] [AC-116] [AC-117] [AC-118] [AC-119] [AC-120] [AC-121] [AC-122] [AC-123] [AC-124] [AC-127] [AC-128] [AC-129] [AC-130] [AC-135] [AC-136] [AC-137] [AC-138] [AC-202] [Phase M4] [Size: M] 实现系统配置中心、模型用途映射、通知、时间口径、AI 调用追踪/性能数据、数据保留清理及部署能力声明数据结构。依赖：T047。文件：`backend/src/main/java/.../systemconfig/`、`backend/src/main/java/.../ai/`。验证：执行 T047 与 API 集成测试。完成判据：业务配置有版本/历史；Token 周期按 Asia/Shanghai；不引入未裁决参数默认值。来源：`spec.md#8.12-8.13`、`db-design.md#9-13`、`plan.md#5.3-5.4`。
- [ ] **T049** [REQ-111] [AC-105] [Phase M4] [Size: S] 为 DataImportJob、BackupRecord、CleanupTask 分别建立 AC-105 按类型测试与证据；DataExportJob 只测试任务状态与失败原因。依赖：T045、T046。文件：`backend/src/test/java/.../governance/`。验证：逐类型核对 DB Design 15.4.1 与 Plan 7.1 能力矩阵。完成判据：不把 DataExportJob 的重复识别/步骤跳过标记为已实现。来源：`plan.md#7.1 AC-105 能力矩阵`、`db-design.md#15.4.1`、`plan.md#7.5 Q-03/Q-07`。
- [ ] **T050** [IMP-02] [Phase M4] [Size: M] 完成审计保留、正文销毁与脱敏字段级清单，覆盖归档、回收站、彻底删除、密钥销毁、快照、导出、备份和衍生产物。依赖：T044、T046。文件：`docs/audit-data-disposition-matrix.md`（路径待确认）。验证：逐字段评审并抽样扫描审计/快照/备份。完成判据：长期保留、必须销毁、脱敏后可追溯三类边界明确；无正文残留。来源：`db-design.md#19.4.2 IMP-02`。
- [ ] **T051** [IMP-03] [Phase M4] [Size: S] 固化指标 2/3 抽样清单及报告快照流程。依赖：T044。文件：`backend/src/main/java/.../analytics/`、`docs/metric-sampling-procedure.md`（路径待确认）。验证：核验前生成不可变抽样快照，复核后报告不随源数据变化。完成判据：报告如实标注 JSON 快照无 FK 强制能力。来源：`db-design.md#19.4.2 IMP-03`。
- [ ] **T052** [IMP-04] [Phase M4] [Size: S] 编写并执行历史条目归类来源回填/处置脚本。依赖：T023、T044。文件：`backend/src/main/resources/db/migration/`、`backend/src/test/java/.../knowledge/`。验证：无法还原来源的历史条目置 NULL 或 `unknown`，抽样核查统计口径。完成判据：不得伪造 `cluster_auto` 等来源；未知来源单独统计并排除自动归类分母。来源：`db-design.md#19.4.2 IMP-04`、`db-design.md#4.2`。
- [ ] **T053** [REQ-98] [REQ-100] [REQ-101] [REQ-102] [REQ-103] [REQ-104] [REQ-105] [REQ-106] [REQ-141] [REQ-142] [AC-82] [AC-133] [NFR-16] [NFR-35] [Phase M4] [Size: M] 完成 AI 配额并发压测与账本一致性核对。依赖：T021、T048。文件：`backend/src/test/java/.../ai/`、`docs/ai-quota-load-test.md`。验证：多请求争用最后额度、拒绝请求不发模型调用/不留预留、结算与释放无重复账。完成判据：NFR-16/NFR-35 有环境、样本、结果与证据。来源：`plan.md#6.4 NFR-16/NFR-35`、`spec.md#10`。
- [ ] **T054** [REQ-121] [AC-193] [AC-194] [AC-195] [AC-196] [AC-197] [AC-198] [AC-199] [AC-201] [Phase M4] [Size: S] 完成七个导航入口、工作台与 TodoList 归属的前端回归检查。依赖：T029、T031。文件：`frontend/tests/e2e/`。验证：逐一访问六个一级业务入口与独立系统配置入口。完成判据：工作台聚合展示今日任务、待复习、待处理事项、学习进度与最近学习记录，快捷入口与导航入口可用且只读聚合、不重复维护业务数据，覆盖导航入口与工作台聚合展示（AC-201）。来源：`spec.md#8.14`、`plan.md#7.1 M1`。

---

## 7. M5：部署验证与首期验收

### 7.1 部署前事项（DB Design 19.4.3）

- [ ] **T055** [DEP-01] [Phase M5] [Size: M] 在目标部署环境核实 KMS 稳定别名、旧版本保留、透明历史解包、可核验轮换记录四项能力。依赖：T048。文件：`docs/deployment-kms-capability-report.md`（路径待确认）。验证：逐项执行部署环境验证。完成判据：四项全部通过才可实施方案 A；任一不满足须重评方案 B 并另行裁决。来源：`db-design.md#19.4.3 DEP-01`、`db-design.md#11.4.3`。
- [ ] **T056** [DEP-02] [Phase M5] [Size: S] 核实密钥销毁结果查询与审计证据能力。依赖：T055。文件：`docs/kms-destruction-evidence.md`（路径待确认）。验证：在隔离环境验证可取得可信销毁证据。完成判据：无可信证据时保持 `destroy_pending` 并告警，不得标记 `destroyed`。来源：`db-design.md#19.4.3 DEP-02`、`db-design.md#11.4.2`。
- [ ] **T057** [DEP-03] [Phase M5] [Size: M] 实现并验证 OS 密钥库/本地加密密钥库/外部 KMS 的统一适配层。依赖：T055。文件：`backend/src/main/java/.../governance/`。验证：适配器契约测试与不支持能力的显式失败测试。完成判据：业务模块不直接依赖厂商实现；不得静默降级。来源：`db-design.md#19.4.3 DEP-03`、`plan.md#1.4 AD-07`。
- [ ] **T058** [DEP-04] [Phase M5] [Size: S] 完成部署能力声明登记，覆盖 Spec 8.10.10 七项。依赖：T055、T057。文件：`backend/src/main/java/.../governance/`、`docs/deployment-capability-report.md`。验证：初始化登记与实际环境抽查。完成判据：七项全部登记；不满足项显式限制功能。来源：`db-design.md#19.4.3 DEP-04`、`spec.md#8.10.10`。

### 7.2 实测与上线前事项（DB Design 19.4.4）

- [ ] **T059** [TST-01] [NFR-01] [Phase M5] [Size: S] 使用真实数据分布执行关键索引 EXPLAIN 与索引长度核验。依赖：T012、T044。文件：`docs/db-index-explain-report.md`。验证：核对 DB Design 第 14 章查询与索引。完成判据：关键查询命中预期索引；未达标项有修订记录。来源：`db-design.md#19.4.4 TST-01`。
- [ ] **T060** [TST-02] [Phase M5] [Size: S] 依据真实数据增量评估分区/归档必要性及追溯、删除影响。依赖：T044、T046。文件：`docs/db-partition-archive-assessment.md`。验证：对照历史追溯与正文销毁约束。完成判据：形成有证据的采用/不采用结论，不引入未经批准的分区设计。来源：`db-design.md#19.4.4 TST-02`。
- [ ] **T061** [TST-03] [NFR-16] [NFR-35] [Phase M5] [Size: M] 压测连接池、并发写入、长事务与锁等待。依赖：T012、T053。文件：`docs/db-concurrency-load-test.md`。验证：覆盖事务边界、锁顺序、并发冲突和连接池耗尽场景。完成判据：无连接耗尽或锁等待放大；不满足项有分析与整改记录。来源：`db-design.md#19.4.4 TST-03`、`plan.md#5.5`。
- [ ] **T062** [TST-04] [NFR-01] [Phase M5] [Size: M] 在软上限量级验证分页、局部图谱与查询性能。依赖：T059。文件：`docs/capacity-test-report.md`。验证：5 万条目、5～10 万知识点、单次 1,000 节点场景。完成判据：超限不删除数据、不静默截断；降级路径可用。来源：`db-design.md#19.4.4 TST-04`、`spec.md#10 NFR-01`。
- [ ] **T063** [TST-05] [Phase M5] [Size: M] 验证旧备份、旧密钥及其他恢复路径均无法恢复已彻底删除对象。依赖：T044、T056、T057。文件：`docs/irrecoverability-test-report.md`。验证：隔离环境执行抽样恢复与密钥访问测试。完成判据：抽样对象不可恢复；失败不得标记删除完成。来源：`db-design.md#19.4.4 TST-05`、`spec.md#8.10.7`。

### 7.3 业务参数与算法实测（DB Design 19.4.5）

- [ ] **T064** [PAR-01] [TBD-22A] [TBD-22B] [Phase M5] [Size: M] 实验确定评估可信度算法与最低阈值。依赖：T034。文件：`docs/mastery-confidence-experiment.md`。验证：固定样本重复计算并评估可复现性。完成判据：实验报告与配置记录齐全；未确认前不写入硬编码常量。来源：`db-design.md#19.4.5 PAR-01`、`spec.md#8.2`。
- [ ] **T065** [PAR-02] [REQ-155] [Phase M5] [Size: S] 按证据类型实测并确定有效期策略与起算口径。依赖：T034、T035。文件：`docs/evidence-validity-policy.md`。验证：逐类型记录依据与验证样本。完成判据：未定类型保持 `undetermined`，不得推断永久有效。来源：`db-design.md#19.4.5 PAR-02`、`spec.md#8.2`。
- [ ] **T066** [PAR-03] [Phase M5] [Size: S] 确定多学习目标相关程度聚合公式并提供可复算样例。依赖：T039。文件：`docs/multi-goal-aggregation.md`。验证：相同输入复算一致，输出可解释。完成判据：公式与输入快照有记录；未确认前不写默认值。来源：`db-design.md#19.4.5 PAR-03`、`spec.md#8.5`。
- [ ] **T067** [PAR-04] [Phase M5] [Size: S] 分别确定五类质量检测阈值与误报容忍度。依赖：T044。文件：`docs/quality-threshold-experiment.md`。验证：按检测类型使用真实/标注样本评估。完成判据：阈值随 rule_version 留痕，不写死未经验证的常量。来源：`db-design.md#19.4.5 PAR-04`。
- [ ] **T068** [PAR-05] [Phase M5] [Size: M] 使用有效学习时间记录校准预计耗时模型与异常值阈值。依赖：T039。文件：`docs/learning-time-calibration-report.md`。验证：校准样本与异常值保留/排除规则可追溯。完成判据：不静默丢弃异常值；模型参数有实验依据。来源：`db-design.md#19.4.5 PAR-05`、`spec.md#8.6`。
- [ ] **T069** [PAR-06] [Phase M5] [Size: M] 在目标部署环境实测上传大小/并发/队列容量并形成策略配置。依赖：T019、T021。文件：`docs/upload-queue-capacity-report.md`、`backend/src/main/java/.../material/`。验证：并发上传、队列饱和、超限拒绝。完成判据：超限在入队前明确拒绝，不静默截断。来源：`db-design.md#19.4.5 PAR-06`。
- [ ] **T070** [PAR-07] [NFR-20] [NFR-21] [NFR-22] [NFR-23] [Phase M5] [Size: M] 测量模型连接、各阶段延迟与成功率基准。依赖：T021。文件：`docs/model-performance-baseline.md`。验证：固定环境、模型版本、提示模板和样本。完成判据：只记录实测值，不预设或宣称未验证 SLA。来源：`db-design.md#19.4.5 PAR-07`、`plan.md#6.4`。
- [ ] **T071** [PAR-08] [NFR-01] [Phase M5] [Size: M] 使用真实中文语料评估全文检索准确性、召回率与分词效果。依赖：T023、T025。文件：`docs/chinese-search-evaluation.md`。验证：建立查询集与人工相关性判断。完成判据：不假定默认分词满足需求；不达标时记录限制与后续决策。来源：`db-design.md#19.4.5 PAR-08`。

### 7.4 密钥侧实测与分组参数（DB Design 19.4.5）

- [ ] **T072** [KEY-01] [Phase M5] [Size: S] 验证目标操作系统安全存储兼容范围。依赖：T055。文件：`docs/os-keystore-compatibility.md`。验证：目标 OS 安全存储读写、锁定、重启与权限测试。完成判据：不支持能力显式登记。来源：`db-design.md#19.4.5 KEY-01`。
- [ ] **T073** [KEY-02] [Phase M5] [Size: M] 选定并验证本地加密密钥库实现与独立解锁机制。依赖：T072。文件：`docs/local-keystore-implementation.md`。验证：解锁、锁定、异常与权限边界。完成判据：DEK/KEK 不以明文保存；解锁失败显式报错。来源：`db-design.md#19.4.5 KEY-02`。
- [ ] **T074** [KEY-03] [Phase M5] [Size: S] 确定口令派生参数与恢复密钥形式并完成恢复演练。依赖：T073。文件：`docs/key-derivation-and-recovery.md`。验证：恢复材料独立保护，不依赖同一份备份。完成判据：无明文保存密钥或恢复材料。来源：`db-design.md#19.4.5 KEY-03`。
- [ ] **T075** [KEY-04] [Phase M5] [Size: M] 验证外部 KMS/HSM 适配接口与轮换/销毁调用。依赖：T057。文件：`backend/src/main/java/.../governance/`、`docs/kms-adapter-test.md`。验证：契约测试与沙箱调用。完成判据：更换供应商不改变密钥分组规则。来源：`db-design.md#19.4.5 KEY-04`。
- [ ] **T076** [KEY-05] [Phase M5] [Size: M] 演练 KEK 轮换、别名切换、旧版本保留与历史解包。依赖：T055、T057、T073。文件：`docs/kek-rotation-rehearsal.md`。验证：T1/T2 场景完整执行。完成判据：轮换期间历史数据始终可解密；旧 KEK 无依赖前不销毁。来源：`db-design.md#19.4.5 KEY-05`。
- [ ] **T077** [KEY-06] [Phase M5] [Size: M] 演练密钥丢失、损坏与灾难恢复。依赖：T073、T076。文件：`docs/key-disaster-recovery.md`。验证：隔离环境执行丢失与恢复流程。完成判据：缺密钥时明确报告无法解密，不虚报恢复成功。来源：`db-design.md#19.4.5 KEY-06`。
- [ ] **T078** [KEY-07] [Phase M5] [Size: M] 实测组级密钥迁移耗时、并发与 30 天期限可达性。依赖：T076。文件：`docs/key-group-migration-performance.md`。验证：不同规模/并发的迁移样本。完成判据：实测结果可用于 30 天期限可达性判断；超期按 Spec 8.10.7 处置。来源：`db-design.md#19.4.5 KEY-07`、`spec.md#8.10.7`。
- [ ] **T079** [KEY-08] [Phase M5] [Size: S] 固化密钥销毁后不可恢复性验证步骤与判定标准。依赖：T056、T063、T076。文件：`docs/key-destruction-verification.md`。验证：隔离环境执行销毁与恢复尝试。完成判据：未通过不得置 `destroyed` 或宣称已删除。来源：`db-design.md#19.4.5 KEY-08`。
- [ ] **T080** [GRP-01] [Phase M5] [Size: S] 实测单组最大对象数量。依赖：T076。文件：`docs/key-group-capacity.md`。验证：不同对象数量下测量操作与迁移表现。完成判据：以实测值确定参数，不采用经验值。来源：`db-design.md#19.4.5 GRP-01`。
- [ ] **T081** [GRP-02] [Phase M5] [Size: S] 实测单组最大数据容量。依赖：T080。文件：`docs/key-group-capacity.md`。验证：逐级增加数据容量并记录边界。完成判据：参数由实测支撑。来源：`db-design.md#19.4.5 GRP-02`。
- [ ] **T082** [GRP-03] [Phase M5] [Size: S] 实测单组最大备份容量。依赖：T080。文件：`docs/key-group-capacity.md`。验证：执行备份与恢复样本。完成判据：容量参数与备份验证证据对应。来源：`db-design.md#19.4.5 GRP-03`。
- [ ] **T083** [GRP-04] [Phase M5] [Size: S] 实测单组最大迁移耗时并评估 30 天承诺可达性。依赖：T078、T080。文件：`docs/key-group-capacity.md`。验证：按组规模测量完整迁移周期。完成判据：超期风险明确，处置符合 Spec。来源：`db-design.md#19.4.5 GRP-04`、`spec.md#8.10.7`。
- [ ] **T084** [GRP-05] [Phase M5] [Size: S] 实测并发迁移数量及一致性。依赖：T078、T080。文件：`docs/key-group-capacity.md`。验证：并发迁移无解密失败、数据丢失或不一致。完成判据：并发参数有可复核实测记录。来源：`db-design.md#19.4.5 GRP-05`。
- [ ] **T085** [GRP-06] [Phase M5] [Size: M] 确定并演练迁移失败恢复策略。依赖：T078、T079、T084。文件：`docs/key-group-migration-recovery.md`。验证：失败回退、重试、已成功对象不重复迁移。完成判据：失败不产生不可识别半成品；不新增首期批次实体。来源：`db-design.md#19.4.5 GRP-06`。

### 7.5 Spec 13.3 / 15.4 专项门槛

- [ ] **T086** [NFR-02] [NFR-03] [NFR-14] [NFR-25] [Phase M5] [Size: M] 完成模型连接与分项能力验证：文本/视觉/流式/用量返回分别核验。依赖：T021。文件：`docs/model-capability-matrix.md`。验证：每种能力在对应服务商与模型上单独执行。完成判据：未验证能力不得映射到业务用途。来源：`plan.md#7.2`、`spec.md#13.3.7`。
- [ ] **T087** [REQ-100] [AC-80] [Phase M5] [Size: S] 验证模型用途映射与能力匹配，覆盖图片解析、文本分析、知识抽取。依赖：T086。文件：`backend/src/test/java/.../ai/`、`docs/model-purpose-validation.md`。验证：不匹配用途保存被拒绝并有记录。完成判据：用途映射与能力约束有证据。来源：`plan.md#7.2`、`spec.md#8.12`。
- [ ] **T088** [REQ-101] [REQ-103] [NFR-14] [NFR-25] [Phase M5] [Size: S] 验证单次调用 Token/上下文上限、超限分段或拒绝、超时与有限重试分类。依赖：T021、T086。文件：`backend/src/test/java/.../ai/`、`docs/model-limit-and-retry-validation.md`。验证：超限无静默截断；不可重试错误不自动重试。完成判据：每种模型用途有测试记录。来源：`plan.md#7.2`、`spec.md#8.12`。
- [ ] **T089** [REQ-102] [REQ-142] [AC-82] [NFR-16] [NFR-35] [Phase M5] [Size: M] 完成三层硬配额与并发预留/结算/释放验收。依赖：T021、T053。文件：`docs/ai-quota-acceptance.md`。验证：全局/单模型/单次上限与并发争用、账本逐笔核对。完成判据：无超额调用、无重复扣账、无悬挂预留。来源：`plan.md#7.2`、`plan.md#6.4`。
- [ ] **T090** [NFR-20] [NFR-21] [NFR-22] [NFR-23] [PAR-07] [Phase M5] [Size: M] 完成模型延迟分项与成功率基准报告。依赖：T070、T086。文件：`docs/model-performance-baseline.md`。验证：固定模型版本、环境、提示模板和样本。完成判据：只记录实际测量，不写未验证 SLA。来源：`plan.md#7.2`、`spec.md#13.3.7`。
- [ ] **T091** [NFR-31] [Phase M5] [Size: S] 完成 UTC、部署时区与 Asia/Shanghai Token 周期的跨日/跨月/夏令时测试。依赖：T005、T021。文件：`backend/src/test/java/.../common/time/`。验证：固定时钟覆盖边界。完成判据：Token 周期按 Asia/Shanghai，其他业务日期按部署时区。来源：`spec.md#8.13`、`plan.md#5.4`。
- [ ] **T092** [Phase M5] [Size: M] 完成跨模块状态流转、删除/归档/回收站/备份恢复/删除墓碑端到端一致性测试。依赖：T046、T044、T063。文件：`backend/src/test/java/.../e2e/`、`frontend/tests/e2e/`。验证：覆盖 Spec 15.4 第一、二项。完成判据：恢复前应用墓碑，删除状态与不可恢复证据一致。来源：`spec.md#15.4`。
- [ ] **T093** [Phase M5] [Size: M] 完成目标私人部署环境的上传、并发、队列、普通页面性能与 AI 延迟基准测试。依赖：T062、T069、T090。文件：`docs/deployment-performance-report.md`。验证：记录目标环境、样本、数据量、结果和限制。完成判据：Spec 15.4 第四项证据齐全。来源：`spec.md#13.3.6`、`spec.md#15.4`。
- [ ] **T094** [Phase M5] [Size: M] 完成聚类 8 项实测：特征提取、特征权重、相似度、中文预处理、OCR、性能、并列结果、0.82 阈值效果。依赖：T023。文件：`docs/clustering-validation-report.md`。验证：真实样本、重复运行和跨环境一致性。完成判据：Spec 13.3.1 八项逐项有证据；未经裁决不得擅改 0.82。来源：`spec.md#13.3.1`、`db-design.md#19.4.5`。
- [ ] **T095** [PAR-05] [Phase M5] [Size: S] 完成预计耗时模型七项实测并留存校准报告。依赖：T068。文件：`docs/learning-time-calibration-report.md`。验证：逐项核对 Spec 13.3.2。完成判据：七项均有责任人、环境、样本、结果与通过条件。来源：`spec.md#13.3.2`。
- [ ] **T096** [PAR-03] [Phase M5] [Size: S] 完成学习目标五项待验证事项。依赖：T066。文件：`docs/learning-goal-validation-report.md`。验证：逐项核对 Spec 13.3.3。完成判据：五项均有可复核结果；不填未经验证默认值。来源：`spec.md#13.3.3`。
- [ ] **T097** [KEY-01] [KEY-02] [KEY-03] [KEY-04] [KEY-05] [KEY-06] [KEY-07] [KEY-08] [GRP-01] [GRP-02] [GRP-03] [GRP-04] [GRP-05] [GRP-06] [Phase M5] [Size: M] 汇总密钥/备份八项与分组参数六项的设计、兼容、轮换、恢复、容量和不可恢复性证据。依赖：T055～T085。文件：`docs/key-backup-and-group-validation-index.md`。验证：逐项核对 Spec 13.3.4 与 DB Design 19.4。完成判据：14 项均有证据或明确未通过状态，不以汇总报告替代各编号原始证据。来源：`spec.md#13.3.4`、`db-design.md#19.4.5`。
- [ ] **T098** [TBD-22A] [TBD-22B] [REQ-155] [Phase M5] [Size: M] 完成证据有效期数值、可信度计算方法与最低阈值的设计验证。依赖：T064、T065。文件：`docs/evidence-and-confidence-validation.md`。验证：逐项确认可复算性与策略配置。完成判据：未验证前不得启用正式自动解锁；对应 TBD 状态与证据保持一致。来源：`spec.md#13.3.5`、`plan.md#1.3`。
- [ ] **T099** [Phase M5] [Size: S] 完成首期六项成功衡量指标基线评估报告。依赖：T010、T044、T051。文件：`docs/initial-success-metrics-report.md`。验证：满足 Spec 2.4.2 样本量与 2.4.3 统计口径；指标 6 仅认定至少上升一个掌握度等级的有效可比前后测，不作系统因果归因。完成判据：六项指标逐项报告，未达标如实登记。来源：`spec.md#2.4.1-2.4.5`、`spec.md#13.3.9`。
- [ ] **T100** [AC-185] [AC-186] [AC-187] [AC-188] [AC-189] [AC-190] [AC-191] [AC-192] [Phase M5] [Size: M] 完成认证与会话专项 8 项实测与恢复演练。依赖：T015、T017。文件：`docs/auth-session-acceptance-report.md`。验证：逐项核对 Spec 13.3.10。完成判据：八项有执行记录、结果和证据。来源：`spec.md#13.3.10`。
- [ ] **T101** [AC-158] [AC-159] [AC-160] [AC-161] [AC-162] [AC-163] [AC-164] [Phase M5] [Size: S] 完成 JSON 导入/导出专项五项校验门槛及导入测试。依赖：T046。文件：`docs/import-export-validation-report.md`。验证：逐项核对 Spec 13.3.11；导出能力缺口 Q-03/Q-07 不得以测试报告掩盖。完成判据：已支持范围有证据，未支持能力如实标记。来源：`spec.md#13.3.11`、`plan.md#7.5`。
- [ ] **T102** [Phase M5] [Size: M] 汇总 Spec 13.3、15.4 与 DB Design 19.4 所有适用门槛的最终验收证据及未达项清单。依赖：T055～T101。文件：`docs/release-readiness-report.md`。验证：逐项核对责任人、环境、样本、结果、通过条件与证据引用。完成判据：未通过项仍标未通过/待验证；本报告不授予部署或上线授权。来源：`spec.md#13.3`、`spec.md#15.4`、`plan.md#7.1 M5`、`plan.md#7.6`。

---

## 7.6 三项裁决落文后的专项任务（2026-12-14 新增）

> **跨阶段执行顺序说明（2026-12-15 补充）**：本节按裁决主题集中收录跨阶段专项任务，**不按本节在文档中的排列位置决定执行顺序**。所有任务严格按各自 Phase 标签、直接依赖关系与第 8 章里程碑门禁执行：**T111、T112 属于 M0；T103～T110、T113 属于 M1**。文档排列顺序不决定执行顺序，第 8 章门禁仍然有效。

> 对应 2026-12-14 所有者裁决 PLAN-Q-01 / Q-04 / Q-06。三项裁决**已落文**（`spec.md` v0.9.8：8.1.2、8.12.3.1；`db-design.md` 第十轮：4.10、9.4～9.6、11.1、15.1、15.3、19.4；`plan.md` v0.12）。**落文 ≠ 实现 ≠ 验证**：下列任务全部未开始，Done 判据均要求可核验证据。

### 7.6.1 Q-01 撤销后同端点重建（测试先行 → 实现）

> **职责边界（2026-12-15 修订）**：T103 为 Q-01 六组专项测试的唯一承接任务；T104 为 Q-01 场景 C（同端点撤销后重建命中 pending）的唯一专项实现任务；T027 仅承担通用依赖治理实现，不包含 Q-01 场景 C 专项逻辑。

- [ ] **T103** [Q-01] [REQ-26] [AC-23] [Phase M1] [Size: S] **测试先行（Q-01 六组专项测试）**：场景 C 六组用例——① 同端点对（方向一致）存在 `revoked` 历史 → L3 新建必须 pending，并展示命中的历史撤销记录与重新确认原因；② 中间插入同分支其他历史事件（`changed`/`confirmed`）后仍 pending（历史存在性判断，不以紧邻上一条为唯一依据）；③ 反向端点（`B→A` 而历史为 `A→B`）不命中、按新建 active；④ 无 `revoked` 历史的真正全新 L3 依赖直接 active；⑤ pending 不参与排序/前置/解锁/计划强制约束；⑥ 确认后 active 并按既有规则执行影响分析（影响正式计划时只生成计划调整提议）、拒绝后追加 `rejected` 且不自动恢复原关系。依赖：T026。文件：`backend/src/test/java/.../knowledge/`。验证：六组用例先红后绿（先于 T104 提交失败用例）。完成判据：Q-01 六组专项测试由本任务承接（不重复记入 T026），用例 ID `TC-AC-023-1`～`-6` 可追溯，断言覆盖方向性要求，不新增依赖状态。来源：`spec.md#8.1.2`、`plan.md#2.3.2`、`plan.md#6.2`。
- [ ] **T104** [Q-01] [REQ-26] [AC-23] [Phase M1] [Size: M] **Q-01 场景 C 唯一专项实现**：按端点对（方向一致）检索 `DependencyHistory.revoked`，命中即 pending，响应返回 `pendingReason = same_endpoints_rebuild` 与 `matchedRevokedHistoryRef`；确认入口校验 pending 前置与历史回指。依赖：T103、T027。文件：`backend/src/main/java/.../knowledge/`。验证：T103 全绿 + 并发用例（并发撤销与重建不产生双 active）。完成判据：与 `spec.md` 8.1.2 第 1～8 条逐条对应，且不引入「紧邻上一条」判定；本任务是 Q-01 场景 C 专项实现的唯一承接任务，T027 仅承担通用依赖治理实现。来源：`spec.md#8.1.2`、`plan.md#4.2`、`plan.md#5.5`。

### 7.6.2 Q-04 结果未知调用的 Owner 人工核查

- [ ] **T105** [Q-04] [REQ-101] [REQ-102] [AC-81] [Phase M1] [Size: M] **API / 契约测试先行**：待核查列表与核查接口的契约用例——非 Owner 403、调用不存在 404、非待核查状态或结论冲突 409、`outcome` 非法 / 缺 `evidenceRef` / 缺 `reason` / `outcome≠A` 带 `actualTokens` / `A` 缺 `actualTokens` 均 422、重复核查返回 `idempotentReplay`。依赖：T021。文件：`backend/src/test/java/.../ai/`、`docs/openapi.yaml`（[待仓库核实]）。验证：契约测试先失败后通过与 OpenAPI 一致。完成判据：7.6.2 用例表中由 T105 承接的 `TC-Q04-01`～`TC-Q04-10` 逐条可追溯；调用不存在 404 等未列入 13 条用例的既定契约错误按 `plan.md#4.5` 保留。来源：`spec.md#8.12.3.1`、`plan.md#4.2`、`plan.md#4.5`。
- [ ] **T106** [Q-04] [AC-81] [Phase M1] [Size: S] **前端测试先行**：待核查列表展示（调用 ID、请求 ID、状态、用量真实性、失败分类、预留与账本摘要）、四结论表单校验、无权限时入口不可见、禁止展示项（密钥/认证头/提示词/正文）不出现。依赖：T006。文件：`frontend/src/modules/settings/`。验证：Vitest 组件测试先红后绿。完成判据：7.6.2 用例表中由 T106 承接的 `TC-Q04-01`、`TC-Q04-09`、`TC-Q04-10` 前端断言可追溯；不提供「跳过核查」或「直接置成功」入口。来源：`spec.md#8.12.3.1`、`plan.md#4.4`。
- [ ] **T107** [Q-04] [REQ-101] [AC-81] [Phase M1] [Size: M] **后端实现**：五步核查事务（校验 → 幂等键查询 → 按 A/B/C/D 更新 `status`/`usage_truth_status` → `settle`/`release`/不释放 + 结论 A 写 `AIUsageRecord` → `AuditEvent` → 提交），失败整体回滚。依赖：T105。文件：`backend/src/main/java/.../ai/`。验证：T105 全绿 + 账本一致性核对。完成判据：`AIInvocation.status` 使用已确认四态 `pending`/`running`/`succeeded`/`failed`（D-07）；`pending_verification` 不出现在 `status`；A→`succeeded`、B→`failed`、C 有证据才更新、D 保持 `running` 不改状态；C 类不释放预留；D 类不改状态不重发；`AuditEvent.action_type` 使用 2026-12-16 固化的统一人工核查动作 `manual_verification`，A/B/C/D 结论写 `result_status`（`succeeded`/`failed`）与 `after_summary`。来源：`spec.md#8.12.3.1`、`db-design.md#9.4-9.6`、`db-design.md#15.3`、`plan.md#5.5.1`。
- [ ] **T108** [Q-04] [AC-81] [Phase M1] [Size: S] **前端实现**：待核查列表页与核查表单接入 T107 接口，展示证据引用与账本处理结果。依赖：T106、T107。文件：`frontend/src/modules/settings/`。验证：组件测试与接口联调通过。完成判据：四结论分支均有明确结果反馈，冲突时展示 409 原因。来源：`plan.md#4.3`、`plan.md#4.4`。
- [ ] **T109** [Q-04] [AC-81] [Phase M1] [Size: S] **审计与账本对账验证**：同一 `requestId` 重复核查不重复 `settle`/`release`；账本事件 `invocation_id` 正确；`AuditEvent` 含核查人/时间/结论/证据/原因/前后状态且不含秘密与正文。依赖：T107。文件：`backend/src/test/java/.../ai/`。验证：重复提交与并发提交测试、审计抽样检查。完成判据：7.6.2 的 `TC-Q04-02`～`TC-Q04-06`、`TC-Q04-12`、`TC-Q04-13` 通过，重复核查下账本事件数不变，审计字段齐全。来源：`db-design.md#11.1`、`plan.md#6.2`。
- [ ] **T110** [Q-04] [AC-81] [Phase M1] [Size: S] **异常与权限测试**：事务中途失败整体回滚（状态、用量、账本、审计均不落地）；非 Owner 403；未认证 401；调用不存在 404。依赖：T107。文件：`backend/src/test/java/.../ai/`。验证：故障注入 + 权限矩阵测试。完成判据：7.6.2 的 `TC-Q04-10`、`TC-Q04-11` 通过，无半提交、无越权访问。来源：`plan.md#4.5`、`plan.md#5.5.1`。

**Q-04 13 条核查用例追踪（逐条对应 `plan.md#6.2`「未知结果调用的人工核查」表，2026-12-14）**

> 本表只为测试追踪建立用例 ID，不新增任务；T107、T108 继续承担实现任务，测试先于对应实现执行。每条用例的测试目标与预期结果均取自 `plan.md#6.2` 原文，不新增场景。

| 用例 ID | Plan 6.2 场景 | 对应任务 | 测试目标 | 预期结果 |
|---|---|---|---|---|
| TC-Q04-01 | 结果未知（超时/连接中断/进程中断/不可解析） | T105、T106 | 验证结果未知调用不置成功、用量真实性标记待核查、不自动重发并进入待核查列表 | `status` 不置成功；`usage_truth_status = pending_verification`；不自动重发；进入待核查列表 |
| TC-Q04-02 | 结论 A：有证据成功且用量可核验 | T105、T109 | 验证结论 A 的状态更新、用量记录写入与账本结算一致性 | `status` = 成功；`usage_truth_status = actual`；写/更新 `AIUsageRecord`；账本新增 1 条 `settle`；差额释放 |
| TC-Q04-03 | 结论 B：有证据未执行/失败且无费用 | T105、T109 | 验证结论 B 不写用量记录并幂等释放预留 | `status` = 失败；不写用量记录；账本新增 1 条 `release`；保留失败分类与证据 |
| TC-Q04-04 | 结论 C：已确认执行但用量不可得 | T105、T109 | 验证结论 C 标记用量不可得且不释放预留 | `usage_truth_status = unavailable`；不释放预留、不写 actual；后续凭账单追加 `adjust` |
| TC-Q04-05 | 结论 D：仍无法确定 | T105、T109 | 验证结论 D 保持待核查、不释放、不重发 | `status` 保持未终结；`usage_truth_status` 保持 `pending_verification`；不释放、不重发；持续告警 |
| TC-Q04-06 | 同一 `requestId` 重复核查（同结论） | T105、T109 | 验证同结论重复核查的幂等重放，不重复结算/释放 | 200 + `idempotentReplay = true`；账本事件数不变；不重复结算/释放 |
| TC-Q04-07 | 同一 `requestId` 重复核查（结论冲突） | T105 | 验证结论冲突时请求被拒绝且不改写既有终态 | 409；不改既有终态 |
| TC-Q04-08 | `outcome ≠ A` 携带 `actualTokens` / `A` 缺 `actualTokens` | T105 | 验证结论与 `actualTokens` 组合校验 | 422；不产生任何写入 |
| TC-Q04-09 | 缺少 `evidenceRef` 或 `reason` | T105、T106 | 验证 `evidenceRef` 与 `reason` 必填校验（接口契约与前端表单） | 422；不产生任何写入 |
| TC-Q04-10 | 非 Owner 调用核查或待核查列表 | T105、T106、T110 | 验证仅 Owner 可用、前端无权限入口不可见且不泄露调用详情 | 403；不泄露调用详情 |
| TC-Q04-11 | 核查事务中途失败 | T110 | 验证核查事务失败整体回滚，无部分落地 | 整体回滚：`status`、`usage_truth_status`、用量记录、账本事件、审计事件均不落地 |
| TC-Q04-12 | 审计完整性 | T109 | 验证人工核查审计记录字段齐全且不含敏感内容 | `AuditEvent` 含核查人、时间、结论、证据引用、原因、前后状态与账本结果；不含密钥、完整认证头与学习资料正文 |
| TC-Q04-13 | 账本事件与调用关联 | T109 | 验证账本事件与被核查调用关联且幂等键可追溯 | 每条 `settle`/`release`/`adjust` 的 `invocation_id` 指向被核查调用，幂等键由 `(requestId, outcome)` 派生 |

### 7.6.3 Q-06 外键删除行为（DDL → 实测 → 集成测试）

- [x] **T111** [Q-06] [DDL-02] [Phase M0] [Size: S] **Q-06 独立 DDL 迁移**：在 T012 首批基础 Flyway DDL 迁移完成后，以独立后续迁移为 `DependencyHistory.dependency_id` 落实可空 FK + `ON DELETE SET NULL` 定义，并写入字段字典的「例外外键清单」；确认不引入任何 `ON DELETE CASCADE`；不重复创建 T012 已创建的表、字段或其他约束。依赖：T008、T012。文件：`backend/src/main/resources/db/migration/`、`docs/db-field-dictionary.md`（已核实）。验证：在 T012 基础迁移完成后执行后续迁移并重复执行验证；`SHOW CREATE TABLE` 核对 Q-06 外键定义。完成判据：外键定义与 `db-design.md` 4.10/15.1 一致，其他外键仍 RESTRICT/NO ACTION；迁移历史体现「基础迁移（T012）→ Q-06 独立迁移（T111）」。来源：`db-design.md#4.10`、`db-design.md#15.1`、`plan.md#2.3.2`。 【执行记录 2026-12-17：已完成。新增 `V2__q06_dependency_history_fk.sql`：仅创建 `idx_dependency_history_dependency_id` 索引与 `fk_dependency_history_dependency` 可空外键 `ON DELETE SET NULL`，不重建其他对象；`SHOW CREATE TABLE dependency_history` 核对通过（列可空、引用 `knowledge_dependency.id`、SET NULL、无 CASCADE）；其他外键默认 RESTRICT/NO ACTION（非默认规则计数 0）；字段字典 §7.1 已登记唯一例外汇键清单；迁移历史 V1→V2；证据：`docs/evidence/m0/T111-show-create-table.txt`、`docs/evidence/m0/T111-T112-q06-fk-test.txt`、`docs/evidence/m0/T012-flyway-history.txt`、`docs/db-field-dictionary.md#L82-L93`】
- [x] **T112** [Q-06] [DDL-03] [Phase M0] [Size: S] **MySQL 8.0.43 外键实测**：删除父行后子行 `dependency_id` 自动置空；父行为 NULL 列时的行为；是否需额外索引。依赖：T111。文件：`backend/src/test/resources/db-capability/`。验证：**真实 MySQL 8.0.43 实例**执行脚本并记录版本号（不得以 H2 替代）。完成判据：实测输出与设计假设一致；不一致则按 DB Design 15.5 降级并回写，不得两者都不做。来源：`db-design.md#19.4.1 DDL-03`、`plan.md#7.6`。 【执行记录 2026-12-17：已完成。真实 MySQL 8.0.43（`SELECT VERSION()`=8.0.43）执行 `Q06ForeignKeyBehaviorTest` 5 项通过：父行（含 NULL 列 `evidence_snapshot`/`confirmed_at`）删除后子行 `dependency_id` 自动置 NULL 且历史其他字段完整；原本 NULL 的历史行不受影响；其他外键保持 RESTRICT/NO ACTION；全库无 CASCADE；`idx_dependency_history_dependency_id` 已存在且 EXPLAIN 命中（`Using index`），无需额外索引；与 `db-design.md` 4.10/15.1 一致，无需降级（15.5 引用问题同 T009 报告）。证据：`docs/evidence/m0/T112-mysql-fk-behavior.md`、`docs/evidence/m0/T112-mysql-fk-behavior-metadata.txt`、`docs/evidence/m0/T111-T112-q06-fk-test.txt`】
- [ ] **T113** [Q-06] [TST-03] [Phase M1] [Size: M] **撤销事务集成测试与失败回滚**：① 删除当前行后历史 `dependency_id` 为 NULL；② 历史两端 `public_id`/`event_type`/`before_snapshot`/`after_snapshot`/`actor`/`reason`/`occurred_at` 完整；③ 应用层无额外 `UPDATE ... SET NULL`（代码检索 + SQL 日志核对）；④ 事务中途失败时历史与当前依赖整体回滚；⑤ 删除成功后可按相同端点重建并命中 T104 的 pending；⑥ 其他外键行为不受影响。依赖：T112、T104。文件：`backend/src/test/java/.../persistence/`。验证：Testcontainers + MySQL 8.0.43。完成判据：6 项断言全部通过并留存输出；未通过不得标记 Q-06 已完成。来源：`db-design.md#19.4.4 TST-03`、`plan.md#6.1`、`plan.md#7.6`。

---

## 7.7 AC-24/AC-25/AC-49/AC-200 补充任务（2026-12-15 D-09～D-12 批准）

> 本节按 D-09～D-12 批准新增独立测试/实现任务 **T114～T121**，全部为 `[ ]` 未开始。任务按各自 `[Phase]` 标签、直接依赖与第 8 章门禁执行；文档/任务新增不表示实现完成或测试通过。AC-25、AC-49、AC-200 的设计细节缺口（见 Plan 4.6 与本报告 7.2）须在对应实现前按已批准设计边界确认，不得编造算法/字段/状态值。**T117 与 T121 须满足任务正文列明的开工前置条件方可启动；设计未确认时保持未开始；T120 可先针对 Spec 已明确业务行为编写测试，但不得自行假设未确定状态值、聚合优先级或同步算法。**

- [ ] **T114** [REQ-26] [AC-24] [Phase M1] [Size: S] **测试先行（AC-24 依赖边置信度与依据展示）**：编写 API/契约与前端组件测试，覆盖依赖列表/依赖图谱/候选确认界面展示 `confidence`、`rationale`、`evidence`、`sourceLayer`、`status`（L1 场景）；覆盖 `confidence NULL`、证据缺失、非 L1 边；验证高/低置信度均不得替代用户确认、不得仅凭置信度改变生效状态、不得绕过既有确认规则，不新增排序规则。输入：`plan.md` 4.2/4.3/4.6.1、`db-design.md` 4.9；输出：失败测试用例/契约与证据。依赖：T026。文件：`backend/src/test/java/.../knowledge/`、`frontend/src/modules/knowledge/`。验证：先红后绿（先于 T115 提交失败用例）。完成判据：AC-24 逐条断言、`TC-AC-24-1` 用例标识/证据可追溯；纳入 M1→M2 门禁。来源：`spec.md#9.3 AC-24`、`spec.md#8.1.1-8.1.2`、`plan.md#4.6.1`。
- [ ] **T115** [REQ-26] [AC-24] [Phase M1] [Size: M] **实现（AC-24 依赖边置信度与依据展示）**：确保依赖查询/详情响应按 `DependencyCandidateDTO` 返回 `confidence`/`rationale`/`evidence`/`sourceLayer`/`status`，实现前端依赖列表/图谱/候选确认界面的置信度与判定依据展示；不修改置信度算法/阈值、L0/L1/L2/L3 产生规则、依赖两态治理规则，不新增排序规则。输入：T114 失败用例、T027 依赖治理实现；输出：可运行前后端展示与测试证据。依赖：T114、T027。文件：`backend/src/main/java/.../knowledge/`、`frontend/src/modules/knowledge/`。验证：T114 全绿 + 前后端联调。完成判据：AC-24 展示断言通过、缺失值处理不伪造 0/不暗示已确认；纳入 M1→M2 门禁。来源：`plan.md#4.6.1`、`tasks.md#9 AC-24`。
- [ ] **T116** [REQ-27] [AC-25] [Phase M1] [Size: M] **测试先行（AC-25 导出后外部修改与重新上传）**：编写服务/集成/E2E 测试：导出文件仅快照不回写；外部修改仅通过重新上传；优先匹配并更新原条目，匹配不确定时用户选择目标；重分析更新知识点/依赖且新增依赖仍需确认；实质知识变化不沿用旧掌握度、旧评估保留；计划只产生调整提议（需用户确认）；覆盖匹配不确定/分析失败/导出文件修改等失败场景。输入：`spec.md` 8.1.6、`plan.md` 4.2/4.3/4.6.2、`db-design.md` 4.8/4.13/12.3；输出：失败测试用例与证据。依赖：T019、T025。文件：`backend/src/test/java/.../material/`、`backend/src/test/java/.../knowledge/`、`frontend/tests/e2e/`。验证：先红后绿（先于 T117）。完成判据：AC-25 与 8.1.6 四条逐条断言、用例标识/证据可追溯；纳入 M1→M2 门禁。来源：`spec.md#8.1.6`、`spec.md#9.3 AC-25`、`plan.md#4.6.2`。
- [ ] **T117** [REQ-27] [AC-25] [Phase M1] [Size: M] **实现（AC-25 重新上传、分析更新与不回写）**：按 `plan.md` 4.6.2 实现重新上传匹配/目标选择接口与流程、受影响知识点/依赖重分析、新 `KnowledgeVersion` 与旧评估保留、计划调整提议边界；导出产物仅作为普通上传输入，不提供回写通道；优先复用既有实体，不新增未确认字段/不编造匹配算法参数。**开工前置条件（2026-12-15 定点补充）：① 重上传匹配算法及匹配不确定时的用户选择规则已完成设计确认；② 知识版本更新、旧评估保留、依赖重新分析、计划调整提议的处理规则已经明确；③ 相关 API、DTO、持久化关联设计已经完成核验并落文（DB Design/Plan）；④ 不得仅因 T116 测试完成就自动启动实现，设计尚未确认时 T117 必须保持未开始，不得以临时实现或开发自行决定替代设计确认。** 输入：T116 失败用例、T019/T025/T023/T027 既有实现及完成后的设计确认；输出：API/DTO/流程实现与回归证据。依赖：T116、T019、T025、T023、T027。文件：`backend/src/main/java/.../material/`、`backend/src/main/java/.../knowledge/`、`frontend/src/modules/knowledge/`。验证：T116 全绿 + 回归 T019/T025。完成判据：设计确认证据齐备且 AC-25 全绿、无导出回写路径、实质变化不沿用旧掌握度；纳入 M1→M2 门禁。来源：`plan.md#4.6.2`、`tasks.md#9 AC-25`。
- [ ] **T118** [REQ-66] [REQ-68] [AC-49] [AC-66] [Phase M3] [Size: S] **测试先行（AC-49 学习模式与建议原因展示）**：编写服务/API/前端组件测试，验证每个候选/正式任务唯一主模式（新知识学习/薄弱巩固/周期复习）及建议原因/依据展示；覆盖无有效评估→新知识学习/待评估、掌握度低于阈值或可信度不足→薄弱巩固、同时符合巩固/复习的边界；验证已生效硬依赖始终优先、不被模式/目标/排序绕过；不新增排序规则。输入：`spec.md` 8.4.5、`plan.md` 4.3/4.6.3、`db-design.md` 7.3/7.4；输出：失败测试用例与证据。依赖：T038。文件：`backend/src/test/java/.../planning/`、`frontend/src/modules/planning/`。验证：先红后绿（先于 T119）。完成判据：AC-49/AC-66 相关断言、用例标识/证据可追溯；纳入 M3→M4 门禁。来源：`spec.md#8.4.5`、`spec.md#9.3 AC-49`、`plan.md#4.6.3`。
- [ ] **T119** [REQ-66] [REQ-68] [AC-49] [Phase M3] [Size: M] **实现（AC-49 学习模式与建议原因展示）**：实现/补齐任务主模式与建议原因、依据输出（`GET /api/v1/planning/tasks/{id}/mode-explanation`）及前端展示；优先复用既有 `plan_snapshot`/`generation_basis`/`PlanProposalDTO.reasons/basis`，不默认新增数据库字段，具体持久化/快照细节按已批准设计边界确认；已生效硬依赖始终优先，不新增排序规则。输入：T118 失败用例、T039 规划实现；输出：接口/DTO/展示与回归证据。依赖：T118、T039。文件：`backend/src/main/java/.../planning/`、`frontend/src/modules/planning/`。验证：T118 全绿 + 联调。完成判据：AC-49 通过、模式唯一且原因可解释、硬依赖未绕过；纳入 M3→M4 门禁。来源：`plan.md#4.6.3`、`tasks.md#9 AC-49`。
- [ ] **T120** [REQ-108] [AC-200] [Phase M4] [Size: M] **测试先行（AC-200 多来源追踪、定位与来源复核）**：编写 API/组件/集成测试，覆盖知识点多来源列表与定位（页码/章节/小节/段落）、定位不可用如实表达不完整（不伪造）、手动创建/标记来源、来源更新触发待复核提示但不自动使知识失效、来源不明待核实、来源数量不代表正确性；覆盖 `KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 两层职责边界（具体值域/聚合规则待设计确认，不编造断言值）。**T120 可以先针对 Spec 已明确的业务行为编写测试，但不得自行假设尚未确定的状态值、聚合优先级或同步算法。** 输入：`spec.md` 8.9.5、`plan.md` 4.2/4.3/4.6.4、`db-design.md` 4.2/4.13；输出：失败测试用例与证据。依赖：T023、T027。文件：`backend/src/test/java/.../knowledge/`、`frontend/src/modules/knowledge/`。验证：先红后绿（先于 T121）。完成判据：AC-200 逐条断言/证据；纳入 M4→M5 门禁。来源：`spec.md#8.9.5`、`spec.md#9.3 AC-200`、`plan.md#4.6.4`。
- [ ] **T121** [REQ-108] [AC-200] [Phase M4] [Size: M] **实现（AC-200 多来源追踪、定位与来源复核）**：按 `plan.md` 4.6.4 实现来源查询/手动关联/复核接口与展示、来源定位及不完整表达、来源更新待复核提示、两层核实字段职责与一致性边界；优先复用既有 `KnowledgeSourceLink`/`KnowledgeVersion` 等实体，不默认新增数据库字段。**开工前置条件（2026-12-15/16 更新）：① `KnowledgeSourceLink.locator_type`（2026-12-16 已固化：`page`/`section`/`paragraph`/`unspecified`）；② `KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 是否同时保留、各自值域、多来源聚合与一致性规则已完成正式设计确认；③ 上述两字段（首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列）在 M4 补加的约束及设计已落入 DB Design 和 Plan。设计未完成时 T121 不得启动实现，不得编造状态值/聚合优先级/同步算法。** 输入：T120 失败用例、T023/T027 既有实现与完成后的来源字段设计确认；输出：API/DTO/流程实现与测试证据。依赖：T120、T023、T027。文件：`backend/src/main/java/.../knowledge/`、`frontend/src/modules/knowledge/`。验证：T120 全绿 + 回归 T023/T027。完成判据：开工前置设计确认证据齐备且 AC-200 通过、定位不伪造、来源更新不自动失效；纳入 M4→M5 门禁。来源：`plan.md#4.6.4`、`tasks.md#9 AC-200`。

---

## 8. 任务依赖与执行门禁

### 8.1 关键门禁

| 门禁 | 必须满足的条件 | 未满足时的处理 |
|---|---|---|
| M0 → M1（全局门禁） | T001～T013 完成；除 `T111`/`T112` 后置项外的 `DDL-01`～`DDL-05` 前置部分均有证据；MySQL 8.0.43 通用能力核验（`T009`）通过或已按 DB Design 15.5 完成正式降级修订 | 不执行依赖相关 DDL/持久化实现 |
| M0 → M1（Q-06 局部门禁） | T111（Q-06 独立 DDL 迁移）、T112（MySQL 8.0.43 外键实测）完成；涉及 Q-06 撤销持久化的业务实现（T027）必须等待 T111、T112 完成，不得绕过其数据库验证；T104（Q-01 同端点撤销后重建 pending 实现）完成后，T113 才可执行涉及同端点重建 pending 的集成验证；T113 必须等待 T112、T104 完成（T113 的直接前置为 T112、T104；T104 的前置包含 T027，T027 的前置包含 T026、T112。因此，T027 通过 T104 的依赖关系传递保证，T112 同时也是 T113 的直接前置） | 仅阻塞涉及 Q-06 撤销持久化的实现任务及确需该实现的下游验证（如 T027、T113 依赖链）；其他不依赖 Q-06 的 M1 任务不因此整体阻塞 |
| 认证与资料链路启动 | Owner 认证测试基线建立；数据库迁移可重复执行 | 不接入业务 API |
| M1 → M2 | Plan 7.1 M1 对应 AC 与端到端主链路有证据；缓冲区/依赖/计划硬约束无违规；**AC-24 直接测试与实现（T114/T115）、AC-25 直接测试与实现（T116/T117）完成并留存证据** | 不进入评估中心正式实现 |
| M2 → M3 | 掌握度、可信度、证据版本关联与历史留存通过；AC-33/34/35 首期验收边界未被扩大 | 不开放正式自动放行 |
| M3 → M4 | 计划确认、版本切换、双完成率、临时通道与受限执行测试通过；**AC-49 直接测试与实现（T118/T119）完成并留存证据** | 不开展依赖这些数据的报告验收 |
| M4 → M5 | 归档/删除/备份/恢复/墓碑、AI 配额、导入导出按能力矩阵有证据；**AC-200 直接测试与实现（T120/T121）完成并留存证据** | 不开展部署验收 |
| M5 → 部署/上线申请 | Spec 13.3/15.4 与 DB Design 19.4 适用项有证据；DEP/KEY/TST/GRP 门槛关闭；未达项清单完成 | 仍须另行取得部署/上线授权 |

### 8.2 Q 项状态与解锁规则（2026-12-14 更新；2026-12-15 第三/四轮修订）

| 编号 | 状态 | 对应任务 | 说明 |
|---|---|---|---|
| Q-01 | **已裁决 + 已落文**（`spec.md` 8.1.2） | T103（测试先行）→ T104（唯一专项实现） | 场景 C 已解除阻塞，纳入正式验收基线；T027 仅承担通用依赖治理实现 |
| Q-04 | **已裁决 + 已落文**（`spec.md` 8.12.3.1、`db-design.md` 9.4～9.6/11.1/15.3） | T105/T106（测试先行）→ T107/T108（实现）→ T109/T110（对账与异常） | 流程已定义；不新增实体/字段/状态 |
| Q-06 | **已裁决 + 已落文**（`db-design.md` 4.10/15.1/15.3/19.4） | T111（DDL）→ T112（MySQL 实测）→ T027（撤销持久化实现）→ T104（Q-01 同端点重建 pending 实现）→ T113（集成测试与回滚）；既有关系保留：T026 → T027、T103 → T104 | DDL 与实测未完成前，撤销能力不得声称已验证 |
| Q-02 | 能力缺口保留（本版不扩展） | — | 历史分支快照：不新增字段；如需扩展须先裁决与 DB Design 变更 |
| Q-03 / Q-07 | 能力缺口保留（本版不扩展） | — | 导出任务幂等键与步骤级检查点：不新增字段/步骤表，不得声称具备 |

- 已裁决事项**不得**回退为候选方案；如后续需要改变，须重新裁决并先修订 `spec.md` / `db-design.md`。
- 三项裁决的任务**完成 ≠ 关闭**：T104/T107/T113 的 Done 必须附测试证据；Q-01/Q-04/Q-06 的最终关闭以证据齐备为准。

---

## 9. AC-01～AC-227 逐条追踪矩阵

> 本矩阵是任务级逐条追踪索引，不以 Plan 6.3 的连续编号分组替代逐条映射。每条 AC 均保留独立编号。下表中的任务 ID 指向上文测试任务；具体测试用例文件/测试方法名须在测试实现时补入执行证据。若复核发现某条 AC 与所列任务不匹配，必须修正矩阵，不能仅保留编号。

| AC | 关联任务（测试/实现） | 主要模块 | 测试用例 ID | 当前覆盖状态与证据 |
|---|---|---|---|---|
| AC-01 | T022,T023 | 资料中心/知识库 | TC-AC-01-1 | 待执行；须补测试用例标识与证据 |
| AC-02 | T019,T022,T023 | 资料中心/知识库 | TC-AC-02-1 | 待执行；须补测试用例标识与证据 |
| AC-03 | T018,T022,T023 | 资料中心/知识库 | TC-AC-03-1 | 待执行；须补测试用例标识与证据 |
| AC-04 | T022,T023 | 资料中心/知识库 | TC-AC-04-1 | 待执行；须补测试用例标识与证据 |
| AC-05 | T022,T023 | 资料中心/知识库 | TC-AC-05-1 | 待执行；须补测试用例标识与证据 |
| AC-06 | T022,T023 | 资料中心/知识库 | TC-AC-06-1 | 待执行；须补测试用例标识与证据 |
| AC-07 | T022,T023 | 资料中心/知识库 | TC-AC-07-1 | 待执行；须补测试用例标识与证据 |
| AC-08 | T022,T023 | 资料中心/知识库 | TC-AC-08-1 | 待执行；须补测试用例标识与证据 |
| AC-09 | T022,T023 | 资料中心/知识库 | TC-AC-09-1 | 待执行；须补测试用例标识与证据 |
| AC-10 | T022,T023 | 资料中心/知识库 | TC-AC-10-1 | 待执行；须补测试用例标识与证据 |
| AC-11 | T022,T023 | 资料中心/知识库 | TC-AC-11-1 | 待执行；须补测试用例标识与证据 |
| AC-12 | T024,T025 | 资料中心/知识库 | TC-AC-12-1 | 待执行；须补测试用例标识与证据 |
| AC-13 | T024,T025 | 资料中心/知识库 | TC-AC-13-1 | 待执行；须补测试用例标识与证据 |
| AC-14 | T024,T025 | 资料中心/知识库 | TC-AC-14-1 | 待执行；须补测试用例标识与证据 |
| AC-15 | T026,T027,T030,T031 | 知识库/学习计划 | TC-AC-15-1 | 待执行；须补测试用例标识与证据 |
| AC-16 | T026,T027,T030,T031,T038 | 知识库/学习计划 | TC-AC-16-1 | 待执行；须补测试用例标识与证据 |
| AC-17 | T026,T027,T030,T031,T038 | 知识库/学习计划 | TC-AC-17-1 | 待执行；须补测试用例标识与证据 |
| AC-18 | T026,T027,T030,T031,T038 | 知识库/学习计划 | TC-AC-18-1 | 待执行；须补测试用例标识与证据 |
| AC-19 | T026,T027,T030,T031 | 知识库/学习计划 | TC-AC-19-1 | 待执行；须补测试用例标识与证据 |
| AC-20 | T026,T027,T030,T031 | 知识库/学习计划 | TC-AC-20-1 | 待执行；须补测试用例标识与证据 |
| AC-21 | T026,T027,T030,T031 | 知识库/学习计划 | TC-AC-21-1 | 待执行；须补测试用例标识与证据 |
| AC-22 | T026,T027,T030,T031 | 知识库/学习计划 | TC-AC-22-1 | 待执行；须补测试用例标识与证据 |
| AC-23 | T026,T027,T103,T104 | 知识库/学习计划 | TC-AC-23-1 | 待执行；须补测试用例标识与证据 |
| AC-24 | T114,T115 | 知识库/学习计划 | TC-AC-24-1 | 待执行；T114 测试先行→T115 实现，纳入 M1→M2 门禁 |
| AC-25 | T116,T117 | 知识库/学习计划 | TC-AC-25-1 | 待执行；设计确认→T116 测试先行→T117 实现，纳入 M1→M2 门禁 |
| AC-26 | T026,T027 | 知识库/学习计划 | TC-AC-26-1 | 待执行；须补测试用例标识与证据 |
| AC-27 | T036 | 知识库/学习计划 | TC-AC-27-1 | 待执行；须补测试用例标识与证据 |
| AC-28 | T033,T034,T042 | 知识评估 | TC-AC-28-1 | 待执行；须补测试用例标识与证据 |
| AC-29 | T033,T034,T042 | 知识评估 | TC-AC-29-1 | 待执行；须补测试用例标识与证据 |
| AC-30 | T033,T034,T042 | 知识评估 | TC-AC-30-1 | 待执行；须补测试用例标识与证据 |
| AC-31 | T033,T034,T042 | 知识评估 | TC-AC-31-1 | 待执行；须补测试用例标识与证据 |
| AC-32 | T033,T034,T042 | 知识评估 | TC-AC-32-1 | 待执行；须补测试用例标识与证据 |
| AC-33 | T033,T034,T038 | 知识评估 | TC-AC-33-1 | 待执行；须补测试用例标识与证据 |
| AC-34 | T033,T034,T038 | 知识评估 | TC-AC-34-1 | 待执行；须补测试用例标识与证据 |
| AC-35 | T033,T034,T038 | 知识评估 | TC-AC-35-1 | 待执行；须补测试用例标识与证据 |
| AC-36 | T038,T039 | 学习计划/知识评估 | TC-AC-36-1 | 待执行；须补测试用例标识与证据 |
| AC-37 | T038,T039 | 学习计划/知识评估 | TC-AC-37-1 | 待执行；须补测试用例标识与证据 |
| AC-38 | T038,T039 | 学习计划/知识评估 | TC-AC-38-1 | 待执行；须补测试用例标识与证据 |
| AC-39 | T040,T041 | 知识评估 | TC-AC-39-1 | 待执行；须补测试用例标识与证据 |
| AC-40 | T040,T041 | 知识评估 | TC-AC-40-1 | 待执行；须补测试用例标识与证据 |
| AC-41 | T040,T041 | 知识评估 | TC-AC-41-1 | 待执行；须补测试用例标识与证据 |
| AC-42 | T024,T025 | 知识评估 | TC-AC-42-1 | 待执行；须补测试用例标识与证据 |
| AC-43 | T026,T027 | 知识库管理 | TC-AC-43-1 | 待执行；须补测试用例标识与证据 |
| AC-44 | T024,T025 | 知识库管理 | TC-AC-44-1 | 待执行；须补测试用例标识与证据 |
| AC-45 | T033,T034,T042 | 知识评估 | TC-AC-45-1 | 待执行；须补测试用例标识与证据 |
| AC-46 | T033,T034,T042 | 知识评估 | TC-AC-46-1 | 待执行；须补测试用例标识与证据 |
| AC-47 | T026,T027 | 知识依赖图谱 | TC-AC-47-1 | 待执行；须补测试用例标识与证据 |
| AC-48 | T026,T027 | 知识依赖图谱 | TC-AC-48-1 | 待执行；须补测试用例标识与证据 |
| AC-49 | T118,T119 | 学习计划中心 | TC-AC-49-1 | 待执行；T118 测试先行→T119 实现，纳入 M3→M4 门禁 |
| AC-50 | T038,T039 | 知识依赖图谱 | TC-AC-50-1 | 待执行；须补测试用例标识与证据 |
| AC-51 | T026,T027 | 知识依赖图谱 | TC-AC-51-1 | 待执行；须补测试用例标识与证据 |
| AC-52 | T026,T027 | 知识依赖图谱 | TC-AC-52-1 | 待执行；须补测试用例标识与证据 |
| AC-53 | T043,T044 | 学习分析/治理 | TC-AC-53-1 | 待执行；须补测试用例标识与证据 |
| AC-54 | T043,T044 | 学习分析/治理 | TC-AC-54-1 | 待执行；须补测试用例标识与证据 |
| AC-55 | T043,T044 | 学习分析/治理 | TC-AC-55-1 | 待执行；须补测试用例标识与证据 |
| AC-56 | T043,T044 | 学习分析/治理 | TC-AC-56-1 | 待执行；须补测试用例标识与证据 |
| AC-57 | T043,T044 | 学习分析/治理 | TC-AC-57-1 | 待执行；须补测试用例标识与证据 |
| AC-58 | T043,T044 | 学习分析/治理 | TC-AC-58-1 | 待执行；须补测试用例标识与证据 |
| AC-59 | T043,T044 | 学习分析/治理 | TC-AC-59-1 | 待执行；须补测试用例标识与证据 |
| AC-60 | T043,T044 | 学习分析/治理 | TC-AC-60-1 | 待执行；须补测试用例标识与证据 |
| AC-61 | T043,T044 | 学习分析/治理 | TC-AC-61-1 | 待执行；须补测试用例标识与证据 |
| AC-62 | T043,T044 | 学习分析/治理 | TC-AC-62-1 | 待执行；须补测试用例标识与证据 |
| AC-63 | T043,T044 | 学习分析/治理 | TC-AC-63-1 | 待执行；须补测试用例标识与证据 |
| AC-64 | T033,T034,T043,T044 | 知识评估/版本 | TC-AC-64-1 | 待执行；M2 评估（T033/T034）与 M4 治理（T043/T044）承接，须补测试用例标识与证据 |
| AC-65 | T033,T034,T043,T044 | 知识评估/错题 | TC-AC-65-1 | 待执行；M2 评估（T033/T034）与 M4 治理（T043/T044）承接，须补测试用例标识与证据 |
| AC-66 | T038,T039,T043,T044,T118 | 学习计划/分析 | TC-AC-66-1 | 待执行；须补测试用例标识与证据 |
| AC-67 | T043,T044 | 学习分析/治理 | TC-AC-67-1 | 待执行；须补测试用例标识与证据 |
| AC-68 | T043,T044 | 学习分析/治理 | TC-AC-68-1 | 待执行；须补测试用例标识与证据 |
| AC-69 | T043,T044 | 学习分析/治理 | TC-AC-69-1 | 待执行；须补测试用例标识与证据 |
| AC-70 | T043,T044 | 学习分析/治理 | TC-AC-70-1 | 待执行；须补测试用例标识与证据 |
| AC-71 | T043,T044 | 学习分析/治理 | TC-AC-71-1 | 待执行；须补测试用例标识与证据 |
| AC-72 | T018,T019,T032 | Web/资料中心/AI | TC-AC-72-1 | 待执行；须补测试用例标识与证据 |
| AC-73 | T018,T019,T032 | Web/资料中心/AI | TC-AC-73-1 | 待执行；须补测试用例标识与证据 |
| AC-74 | T018,T019 | Web/资料中心/AI | TC-AC-74-1 | 待执行；须补测试用例标识与证据 |
| AC-75 | T018,T019,T032 | Web/资料中心/AI | TC-AC-75-1 | 待执行；须补测试用例标识与证据 |
| AC-76 | T018,T019 | Web/资料中心/AI | TC-AC-76-1 | 待执行；须补测试用例标识与证据 |
| AC-77 | T018,T019,T032 | Web/资料中心/AI | TC-AC-77-1 | 待执行；须补测试用例标识与证据 |
| AC-78 | T018,T019 | Web/资料中心/AI | TC-AC-78-1 | 待执行；须补测试用例标识与证据 |
| AC-79 | T020,T021 | Web/资料中心/AI | TC-AC-79-1 | 待执行；须补测试用例标识与证据 |
| AC-80 | T020,T021,T087 | Web/资料中心/AI | TC-AC-80-1 | 待执行；须补测试用例标识与证据 |
| AC-81 | T018,T019,T020,T021,T105,T106,T107,T108,T109,T110 | Web/资料中心/AI | TC-AC-81-1 | 待执行；须补测试用例标识与证据 |
| AC-82 | T020,T021,T053,T089 | Web/资料中心/AI | TC-AC-82-1 | 待执行；须补测试用例标识与证据 |
| AC-83 | T020,T021 | Web/资料中心/AI | TC-AC-83-1 | 待执行；须补测试用例标识与证据 |
| AC-84 | T020,T021 | Web/资料中心/AI | TC-AC-84-1 | 待执行；须补测试用例标识与证据 |
| AC-85 | T020,T021 | Web/资料中心/AI | TC-AC-85-1 | 待执行；须补测试用例标识与证据 |
| AC-86 | T033,T034 | Web/资料中心/AI | TC-AC-86-1 | 待执行；须补测试用例标识与证据 |
| AC-87 | T043,T044 | Web/资料中心/AI | TC-AC-87-1 | 待执行；须补测试用例标识与证据 |
| AC-88 | T043,T044 | Web/资料中心/AI | TC-AC-88-1 | 待执行；须补测试用例标识与证据 |
| AC-89 | T047,T048 | 系统配置/跨模块治理 | TC-AC-89-1 | 待执行；须补测试用例标识与证据 |
| AC-90 | T047,T048 | 系统配置/跨模块治理 | TC-AC-90-1 | 待执行；须补测试用例标识与证据 |
| AC-91 | T047,T048 | 系统配置/跨模块治理 | TC-AC-91-1 | 待执行；须补测试用例标识与证据 |
| AC-92 | T047,T048 | 系统配置/跨模块治理 | TC-AC-92-1 | 待执行；须补测试用例标识与证据 |
| AC-93 | T047,T048 | 系统配置/跨模块治理 | TC-AC-93-1 | 待执行；须补测试用例标识与证据 |
| AC-94 | T047,T048 | 系统配置/跨模块治理 | TC-AC-94-1 | 待执行；须补测试用例标识与证据 |
| AC-95 | T047,T048 | 系统配置/跨模块治理 | TC-AC-95-1 | 待执行；须补测试用例标识与证据 |
| AC-96 | T047,T048 | 系统配置/跨模块治理 | TC-AC-96-1 | 待执行；须补测试用例标识与证据 |
| AC-97 | T047,T048 | 系统配置/跨模块治理 | TC-AC-97-1 | 待执行；须补测试用例标识与证据 |
| AC-98 | T047,T048 | 系统配置/跨模块治理 | TC-AC-98-1 | 待执行；须补测试用例标识与证据 |
| AC-99 | T047,T048 | 系统配置/跨模块治理 | TC-AC-99-1 | 待执行；须补测试用例标识与证据 |
| AC-100 | T047,T048 | 系统配置/跨模块治理 | TC-AC-100-1 | 待执行；须补测试用例标识与证据 |
| AC-101 | T047,T048 | 系统配置/跨模块治理 | TC-AC-101-1 | 待执行；须补测试用例标识与证据 |
| AC-102 | T047,T048 | 系统配置/跨模块治理 | TC-AC-102-1 | 待执行；须补测试用例标识与证据 |
| AC-103 | T047,T048 | 系统配置/跨模块治理 | TC-AC-103-1 | 待执行；须补测试用例标识与证据 |
| AC-104 | T047,T048 | 系统配置/跨模块治理 | TC-AC-104-1 | 待执行；须补测试用例标识与证据 |
| AC-105 | T018,T032,T049 | 资料分析任务/AI 调用/后台任务能力矩阵 | TC-AC-105-1 | 待执行；按任务类型分阶段验收 |
| AC-106 | T047,T048 | 系统配置/跨模块治理 | TC-AC-106-1 | 待执行；须补测试用例标识与证据 |
| AC-107 | T047,T048 | 系统配置/跨模块治理 | TC-AC-107-1 | 待执行；须补测试用例标识与证据 |
| AC-108 | T047,T048 | 系统配置/跨模块治理 | TC-AC-108-1 | 待执行；须补测试用例标识与证据 |
| AC-109 | T047,T048 | 系统配置/跨模块治理 | TC-AC-109-1 | 待执行；须补测试用例标识与证据 |
| AC-110 | T047,T048 | 系统配置/跨模块治理 | TC-AC-110-1 | 待执行；须补测试用例标识与证据 |
| AC-111 | T047,T048 | 系统配置/跨模块治理 | TC-AC-111-1 | 待执行；须补测试用例标识与证据 |
| AC-112 | T047,T048 | 系统配置/跨模块治理 | TC-AC-112-1 | 待执行；须补测试用例标识与证据 |
| AC-113 | T047,T048 | 系统配置/跨模块治理 | TC-AC-113-1 | 待执行；须补测试用例标识与证据 |
| AC-114 | T047,T048 | 系统配置/跨模块治理 | TC-AC-114-1 | 待执行；须补测试用例标识与证据 |
| AC-115 | T047,T048 | 系统配置/跨模块治理 | TC-AC-115-1 | 待执行；须补测试用例标识与证据 |
| AC-116 | T047,T048 | 系统配置/跨模块治理 | TC-AC-116-1 | 待执行；须补测试用例标识与证据 |
| AC-117 | T047,T048 | 系统配置/跨模块治理 | TC-AC-117-1 | 待执行；须补测试用例标识与证据 |
| AC-118 | T047,T048 | 系统配置/跨模块治理 | TC-AC-118-1 | 待执行；须补测试用例标识与证据 |
| AC-119 | T047,T048 | 系统配置/跨模块治理 | TC-AC-119-1 | 待执行；须补测试用例标识与证据 |
| AC-120 | T047,T048 | 系统配置/跨模块治理 | TC-AC-120-1 | 待执行；须补测试用例标识与证据 |
| AC-121 | T047,T048 | 系统配置/跨模块治理 | TC-AC-121-1 | 待执行；须补测试用例标识与证据 |
| AC-122 | T047,T048 | 系统配置/跨模块治理 | TC-AC-122-1 | 待执行；须补测试用例标识与证据 |
| AC-123 | T047,T048 | 系统配置/跨模块治理 | TC-AC-123-1 | 待执行；须补测试用例标识与证据 |
| AC-124 | T047,T048 | 部署安全/系统配置 | TC-AC-124-1 | 待执行；须补测试用例标识与证据 |
| AC-125 | T020,T021 | AI 调用追踪/模型调用 | TC-AC-125-1 | 待执行；须补测试用例标识与证据 |
| AC-126 | T020,T021 | AI 调用追踪/模型调用 | TC-AC-126-1 | 待执行；须补测试用例标识与证据 |
| AC-127 | T047,T048 | 数据保留/系统配置 | TC-AC-127-1 | 待执行；须补测试用例标识与证据 |
| AC-128 | T047,T048 | 数据保留/系统配置 | TC-AC-128-1 | 待执行；须补测试用例标识与证据 |
| AC-129 | T020,T021,T047,T048 | 时间口径/AI 配额 | TC-AC-129-1 | 待执行；须补测试用例标识与证据 |
| AC-130 | T047,T048 | 离线边界/系统配置 | TC-AC-130-1 | 待执行；须补测试用例标识与证据 |
| AC-131 | T020,T021 | AI 调用追踪/模型调用 | TC-AC-131-1 | 待执行；须补测试用例标识与证据 |
| AC-132 | T020,T021 | AI 调用追踪/模型调用 | TC-AC-132-1 | 待执行；须补测试用例标识与证据 |
| AC-133 | T020,T021,T053 | AI 调用追踪/模型调用 | TC-AC-133-1 | 待执行；须补测试用例标识与证据 |
| AC-134 | T020,T021 | AI 调用追踪/模型调用 | TC-AC-134-1 | 待执行；须补测试用例标识与证据 |
| AC-135 | T047,T048 | AI 调用追踪/聚类追溯 | TC-AC-135-1 | 待执行；须补测试用例标识与证据 |
| AC-136 | T047,T048 | AI 调用追踪/聚类追溯 | TC-AC-136-1 | 待执行；须补测试用例标识与证据 |
| AC-137 | T047,T048 | AI 调用追踪/聚类追溯 | TC-AC-137-1 | 待执行；须补测试用例标识与证据 |
| AC-138 | T047,T048 | AI 调用追踪/聚类追溯 | TC-AC-138-1 | 待执行；须补测试用例标识与证据 |
| AC-139 | T038,T039 | 学习计划/预计耗时 | TC-AC-139-1 | 待执行；须补测试用例标识与证据 |
| AC-140 | T038,T039 | 学习计划/预计耗时 | TC-AC-140-1 | 待执行；须补测试用例标识与证据 |
| AC-141 | T038,T039 | 学习计划/预计耗时 | TC-AC-141-1 | 待执行；须补测试用例标识与证据 |
| AC-142 | T038,T039 | 学习计划/预计耗时 | TC-AC-142-1 | 待执行；须补测试用例标识与证据 |
| AC-143 | T043,T044 | 学习分析/耗时校准 | TC-AC-143-1 | 待执行；须补测试用例标识与证据 |
| AC-144 | T038,T039 | 学习计划/每日预算 | TC-AC-144-1 | 待执行；须补测试用例标识与证据 |
| AC-145 | T038,T039 | 学习计划/学习目标 | TC-AC-145-1 | 待执行；须补测试用例标识与证据 |
| AC-146 | T038,T039 | 学习计划/学习目标 | TC-AC-146-1 | 待执行；须补测试用例标识与证据 |
| AC-147 | T038,T039 | 学习计划/学习目标 | TC-AC-147-1 | 待执行；须补测试用例标识与证据 |
| AC-148 | T038,T039 | 学习计划/学习目标 | TC-AC-148-1 | 待执行；须补测试用例标识与证据 |
| AC-149 | T022,T023 | 知识库/确定性聚类 | TC-AC-149-1 | 待执行；须补测试用例标识与证据 |
| AC-150 | T022,T023 | 知识库/确定性聚类 | TC-AC-150-1 | 待执行；须补测试用例标识与证据 |
| AC-151 | T022,T023 | 知识库/确定性聚类 | TC-AC-151-1 | 待执行；须补测试用例标识与证据 |
| AC-152 | T022,T023 | 知识库/确定性聚类 | TC-AC-152-1 | 待执行；须补测试用例标识与证据 |
| AC-153 | T022,T023 | 知识库/确定性聚类 | TC-AC-153-1 | 待执行；须补测试用例标识与证据 |
| AC-154 | T022,T023 | 知识库/确定性聚类 | TC-AC-154-1 | 待执行；须补测试用例标识与证据 |
| AC-155 | T022,T023 | 知识库/确定性聚类 | TC-AC-155-1 | 待执行；须补测试用例标识与证据 |
| AC-156 | T022,T023 | 知识库/确定性聚类 | TC-AC-156-1 | 待执行；须补测试用例标识与证据 |
| AC-157 | T022,T023 | 知识库/确定性聚类 | TC-AC-157-1 | 待执行；须补测试用例标识与证据 |
| AC-158 | T045,T046,T101 | JSON 导入导出 | TC-AC-158-1 | 待执行；须补测试用例标识与证据 |
| AC-159 | T045,T046,T101 | JSON 导入导出 | TC-AC-159-1 | 待执行；须补测试用例标识与证据 |
| AC-160 | T045,T046,T101 | JSON 导入导出 | TC-AC-160-1 | 待执行；须补测试用例标识与证据 |
| AC-161 | T045,T046,T101 | JSON 导入导出 | TC-AC-161-1 | 待执行；须补测试用例标识与证据 |
| AC-162 | T045,T046,T101 | JSON 导入导出 | TC-AC-162-1 | 待执行；须补测试用例标识与证据 |
| AC-163 | T045,T046,T101 | JSON 导入导出 | TC-AC-163-1 | 待执行；须补测试用例标识与证据 |
| AC-164 | T045,T046,T101 | JSON 导入导出 | TC-AC-164-1 | 待执行；须补测试用例标识与证据 |
| AC-165 | T030,T031,T038,T040 | 学习计划统计 | TC-AC-165-1 | 待执行；须补测试用例标识与证据 |
| AC-166 | T030,T031,T038,T040 | 学习计划统计 | TC-AC-166-1 | 待执行；须补测试用例标识与证据 |
| AC-167 | T030,T031,T038,T040 | 学习计划统计 | TC-AC-167-1 | 待执行；须补测试用例标识与证据 |
| AC-168 | T030,T031,T038,T040 | 学习计划统计 | TC-AC-168-1 | 待执行；须补测试用例标识与证据 |
| AC-169 | T030,T031,T038,T040 | 学习计划统计 | TC-AC-169-1 | 待执行；须补测试用例标识与证据 |
| AC-170 | T030,T031,T038,T040 | 学习计划统计 | TC-AC-170-1 | 待执行；须补测试用例标识与证据 |
| AC-171 | T030,T031,T038,T040 | 学习计划统计 | TC-AC-171-1 | 待执行；须补测试用例标识与证据 |
| AC-172 | T026,T027,T045,T046 | 生命周期/依赖复核 | TC-AC-172-1 | 待执行；须补测试用例标识与证据 |
| AC-173 | T026,T027,T045,T046 | 生命周期/依赖复核 | TC-AC-173-1 | 待执行；须补测试用例标识与证据 |
| AC-174 | T026,T027,T045,T046 | 生命周期/依赖复核 | TC-AC-174-1 | 待执行；须补测试用例标识与证据 |
| AC-175 | T026,T027,T045,T046 | 生命周期/依赖复核 | TC-AC-175-1 | 待执行；须补测试用例标识与证据 |
| AC-176 | T026,T027,T045,T046 | 生命周期/依赖复核 | TC-AC-176-1 | 待执行；须补测试用例标识与证据 |
| AC-177 | T026,T027,T045,T046 | 生命周期/依赖复核 | TC-AC-177-1 | 待执行；须补测试用例标识与证据 |
| AC-178 | T033,T034,T035 | 证据有效期/复核 | TC-AC-178-1 | 待执行；须补测试用例标识与证据 |
| AC-179 | T033,T034,T035 | 证据有效期/复核 | TC-AC-179-1 | 待执行；须补测试用例标识与证据 |
| AC-180 | T033,T034,T035 | 证据有效期/复核 | TC-AC-180-1 | 待执行；须补测试用例标识与证据 |
| AC-181 | T033,T034,T035 | 证据有效期/复核 | TC-AC-181-1 | 待执行；须补测试用例标识与证据 |
| AC-182 | T033,T034,T035 | 证据有效期/复核 | TC-AC-182-1 | 待执行；须补测试用例标识与证据 |
| AC-183 | T033,T034,T035 | 证据有效期/复核 | TC-AC-183-1 | 待执行；须补测试用例标识与证据 |
| AC-184 | T033,T034,T035 | 证据有效期/复核 | TC-AC-184-1 | 待执行；须补测试用例标识与证据 |
| AC-185 | T014,T015,T100 | 认证与会话 | TC-AC-185-1 | 待执行；须补测试用例标识与证据 |
| AC-186 | T014,T015,T100 | 认证与会话 | TC-AC-186-1 | 待执行；须补测试用例标识与证据 |
| AC-187 | T014,T015,T100 | 认证与会话 | TC-AC-187-1 | 待执行；须补测试用例标识与证据 |
| AC-188 | T014,T015,T100 | 认证与会话 | TC-AC-188-1 | 待执行；须补测试用例标识与证据 |
| AC-189 | T014,T015,T100 | 认证与会话 | TC-AC-189-1 | 待执行；须补测试用例标识与证据 |
| AC-190 | T014,T015,T100 | 认证与会话 | TC-AC-190-1 | 待执行；须补测试用例标识与证据 |
| AC-191 | T014,T015,T100 | 认证与会话 | TC-AC-191-1 | 待执行；须补测试用例标识与证据 |
| AC-192 | T014,T016,T017,T100 | 认证与会话 | TC-AC-192-1 | 待执行；须补测试用例标识与证据 |
| AC-193 | T028,T029,T054 | 导航/工作台 | TC-AC-193-1 | 待执行；须补测试用例标识与证据 |
| AC-194 | T028,T029,T054 | 导航/工作台 | TC-AC-194-1 | 待执行；须补测试用例标识与证据 |
| AC-195 | T028,T029,T054 | 导航/工作台 | TC-AC-195-1 | 待执行；须补测试用例标识与证据 |
| AC-196 | T028,T029,T054 | 导航/工作台 | TC-AC-196-1 | 待执行；须补测试用例标识与证据 |
| AC-197 | T028,T029,T054 | 导航/工作台 | TC-AC-197-1 | 待执行；须补测试用例标识与证据 |
| AC-198 | T028,T029,T054 | 导航/工作台 | TC-AC-198-1 | 待执行；须补测试用例标识与证据 |
| AC-199 | T028,T029,T054 | 导航/工作台 | TC-AC-199-1 | 待执行；须补测试用例标识与证据 |
| AC-200 | T120,T121 | 来源追踪/部署边界 | TC-AC-200-1 | 待执行；设计确认→T120 测试先行→T121 实现，纳入 M4→M5 门禁 |
| AC-201 | T028,T029,T054 | 来源追踪/部署边界 | TC-AC-201-1 | 待执行；须补测试用例标识与证据 |
| AC-202 | T047,T048 | 来源追踪/部署边界 | TC-AC-202-1 | 待执行；须补测试用例标识与证据 |
| AC-203 | T038,T039 | 临时学习通道/内容单元 | TC-AC-203-1 | 待执行；须补测试用例标识与证据 |
| AC-204 | T038,T039 | 临时学习通道/内容单元 | TC-AC-204-1 | 待执行；须补测试用例标识与证据 |
| AC-205 | T038,T039 | 临时学习通道/内容单元 | TC-AC-205-1 | 待执行；须补测试用例标识与证据 |
| AC-206 | T038,T039 | 临时学习通道/内容单元 | TC-AC-206-1 | 待执行；须补测试用例标识与证据 |
| AC-207 | T038,T039 | 临时学习通道/内容单元 | TC-AC-207-1 | 待执行；须补测试用例标识与证据 |
| AC-208 | T038,T039 | 临时学习通道/内容单元 | TC-AC-208-1 | 待执行；须补测试用例标识与证据 |
| AC-209 | T038,T039 | 临时学习通道/内容单元 | TC-AC-209-1 | 待执行；须补测试用例标识与证据 |
| AC-210 | T038,T039 | 临时学习通道/内容单元 | TC-AC-210-1 | 待执行；须补测试用例标识与证据 |
| AC-211 | T045,T046 | 删除治理 | TC-AC-211-1 | 待执行；须补测试用例标识与证据 |
| AC-212 | T045,T046 | 删除治理 | TC-AC-212-1 | 待执行；须补测试用例标识与证据 |
| AC-213 | T045,T046 | 删除治理 | TC-AC-213-1 | 待执行；须补测试用例标识与证据 |
| AC-214 | T045,T046 | 删除治理 | TC-AC-214-1 | 待执行；须补测试用例标识与证据 |
| AC-215 | T033,T034,T036 | 评估/掌握档案 | TC-AC-215-1 | 待执行；须补测试用例标识与证据 |
| AC-216 | T033,T034,T036 | 评估/掌握档案 | TC-AC-216-1 | 待执行；须补测试用例标识与证据 |
| AC-217 | T033,T034,T036 | 评估/掌握档案 | TC-AC-217-1 | 待执行；须补测试用例标识与证据 |
| AC-218 | T033,T034,T036,T037 | 评估/掌握档案 | TC-AC-218-1 | 待执行；须补测试用例标识与证据 |
| AC-219 | T033,T034,T036 | 评估/掌握档案 | TC-AC-219-1 | 待执行；须补测试用例标识与证据 |
| AC-220 | T022,T023 | 聚类无法判定 | TC-AC-220-1 | 待执行；须补测试用例标识与证据 |
| AC-221 | T022,T023 | 聚类无法判定 | TC-AC-221-1 | 待执行；须补测试用例标识与证据 |
| AC-222 | T022,T023 | 聚类无法判定 | TC-AC-222-1 | 待执行；须补测试用例标识与证据 |
| AC-223 | T022,T023 | 内容单元候选/维护 | TC-AC-223-1 | 待执行；须补测试用例标识与证据 |
| AC-224 | T022,T023 | 内容单元候选/维护 | TC-AC-224-1 | 待执行；须补测试用例标识与证据 |
| AC-225 | T033,T034 | 证据复核 | TC-AC-225-1 | 待执行；须补测试用例标识与证据 |
| AC-226 | T033,T034 | 证据复核 | TC-AC-226-1 | 待执行；须补测试用例标识与证据 |
| AC-227 | T033,T034 | 证据复核 | TC-AC-227-1 | 待执行；须补测试用例标识与证据 |


---

## 10. DB Design 19.4 逐项承接核对

> 下表列出 40 个实施待关闭编号与本任务清单任务的 1:1 对应关系。任务创建不代表事项已关闭。

| DB Design 编号 | 任务 ID | 关闭阶段 | 当前状态 |
|---|---:|---|---|
| DDL-01 | T007 | DDL 前 | **已关闭（2026-12-17）**；证据见 `docs/evidence/m0/T007-uuid-codec.txt`、`docs/uuid-binary16-convention.md` |
| DDL-02 | T008、T111 | DDL 前 | **已关闭（2026-12-17）**（含 Q-06 例外外键写入字段字典）；证据见 `docs/db-field-dictionary.md`、`docs/evidence/m0/T111-show-create-table.txt` |
| DDL-03 | T009、T112 | DDL 前 | **已关闭（2026-12-17）**（含通用能力实测与 `ON DELETE SET NULL` 实测；MySQL 8.0.43）；证据见 `docs/evidence/m0/T009-*`、`docs/evidence/m0/T112-*` |
| DDL-04 | T010 | DDL 前 | **已关闭（2026-12-17）**；证据见 `docs/metric-code-mapping.md`、`docs/evidence/m0/T010-metric-code-check.txt` |
| DDL-05 | T011 | DDL 前 | **已关闭（2026-12-17）**；证据见 `docs/controlled-vocabulary-alignment.md`、`docs/evidence/m0/T011-vocabulary-validation.txt` |
| IMP-01 | T016、T017 | 功能实现前 | 待执行 |
| IMP-02 | T050 | 功能实现前 | 待执行 |
| IMP-03 | T051 | 功能实现前 | 待执行 |
| IMP-04 | T052 | 功能实现前 | 待执行 |
| DEP-01 | T055 | 部署前 | 待执行 |
| DEP-02 | T056 | 部署前 | 待执行 |
| DEP-03 | T057 | 部署前 | 待执行 |
| DEP-04 | T058 | 部署前 | 待执行 |
| TST-01 | T059 | 实测/上线前 | 待执行 |
| TST-02 | T060 | 实测/上线前 | 待执行 |
| TST-03 | T061、T113 | 实测/上线前 | 待执行（**含 Q-06 撤销依赖集成测试与失败回滚**） |
| TST-04 | T062 | 实测/上线前 | 待执行 |
| TST-05 | T063 | 实测/上线前 | 待执行 |
| PAR-01 | T064 | 业务验证阶段 | 待执行 |
| PAR-02 | T065 | 业务验证阶段 | 待执行 |
| PAR-03 | T066 | 业务验证阶段 | 待执行 |
| PAR-04 | T067 | 业务验证阶段 | 待执行 |
| PAR-05 | T068 | 业务验证阶段 | 待执行 |
| PAR-06 | T069 | 业务验证阶段 | 待执行 |
| PAR-07 | T070 | 业务验证阶段 | 待执行 |
| PAR-08 | T071 | 业务验证阶段 | 待执行 |
| KEY-01 | T072 | 部署/验收前 | 待执行 |
| KEY-02 | T073 | 部署/验收前 | 待执行 |
| KEY-03 | T074 | 部署/验收前 | 待执行 |
| KEY-04 | T075 | 部署/验收前 | 待执行 |
| KEY-05 | T076 | 部署/验收前 | 待执行 |
| KEY-06 | T077 | 部署/验收前 | 待执行 |
| KEY-07 | T078 | 部署/验收前 | 待执行 |
| KEY-08 | T079 | 部署/验收前 | 待执行 |
| GRP-01 | T080 | 部署/验收前 | 待执行 |
| GRP-02 | T081 | 部署/验收前 | 待执行 |
| GRP-03 | T082 | 部署/验收前 | 待执行 |
| GRP-04 | T083 | 部署/验收前 | 待执行 |
| GRP-05 | T084 | 部署/验收前 | 待执行 |
| GRP-06 | T085 | 部署/验收前 | 待执行 |

---

## 11. 任务清单完整性审计（初版）

### 11.1 覆盖情况

| 审计项 | 结果（v0.3） | 说明 |
|---|---|---|
| Spec AC 编号 | 227/227 已建立逐条索引，并为每条补 `TC-AC-xxx-1` 用例 ID | 用例 ID 为占位编号，须在测试实现时替换为真实测试方法名并附证据；索引 ≠ 已执行；AC-24→T114/T115、AC-25→T116/T117、AC-49→T118/T119、AC-200→T120/T121（D-09～D-12 批准新增，均未开始）；设计细节缺口见 11.2 第 8 条 |
| DB Design 19.4 | 40/40 已建立任务对应（Q-06 证据并入 DDL-02/03、TST-03） | 全部初始状态为待执行；未关闭、未验证 |
| Plan 里程碑 | M0～M5 均有任务；新增 7.6 专项任务挂 M0/M1 | 顺序沿用 Plan 7.1 |
| 架构决策 | AD-01～AD-08 已按相关任务/来源章节承接 | 不为每项决策另造业务功能 |
| NFR | 适用 NFR 已附于专项任务 | 尚需补齐逐条 NFR→任务→测试证据矩阵 |
| 业务需求 REQ | 主要 REQ 已附于领域任务（新增 REQ-157 落点 T022/T023） | 仍需自动化/人工反查确认 REQ-01～REQ-157 每条均有落点 |
| 业务不变量 BI | 由相应领域测试承接 | 尚未形成 BI-01～BI-99 独立逐条矩阵 |
| SCN | 由 M1～M5 端到端场景承接 | 尚未形成 SCN-01～SCN-16 独立逐条矩阵 |
| 三项裁决任务（T103～T113） | 11 项，全部未开始 | 测试先行任务（T103/T105/T106）先于实现任务（T104/T107/T108） |
| AC 缺口补充任务（T114～T121） | 8 项，全部未开始 | AC-24/25/49/200 各自测试先行（T114/T116/T118/T120）→实现（T115/T117/T119/T121）；纳入对应里程碑门禁；设计细节缺口见 11.2 第 8 条 |

### 11.2 当前已知阻塞与待确认项

1. **Q-01 / Q-04 / Q-06 已裁决并落文**（2026-12-14），不再阻塞任务编制；对应实现由 T103～T113 承接，**尚未开始，不得视为已实现或已验证**。
2. Q-02、Q-03、Q-07 的范围缺口继续存在；本版不扩展。
3. DB Design 19.4 的 40 项验证全部未执行；Q-06 的证据并入 DDL-02 / DDL-03 / TST-03，不新增 19.4 编号。
4. Spec 13.3 与 15.4 的实测门槛尚未取得证据。
5. 项目根目录绝对路径、CI 平台与若干 `docs/` 文件路径需在仓库内确认（统一标 `[待仓库核实]`，由 M0 首批任务 `T001`/`T004`/`T007` 建仓初始化时一并确定并回填）。
6. 执行前须由 Agent 读取仓库现行 `.codebuddy/rules/constitution.md` v3.2 与 `AGENTS.md` v3.2 并再次核验。
7. `spec.md` v0.9.8、`db-design.md`（2026-12-16 定稿签核版）与 `plan.md` v0.13 均已于 **2026-12-16 完成核验与签核**；当前仅获得 **M0 阶段（`T001`～`T013` + `T111`/`T112`）启动授权**，**DDL-01～DDL-05 仍须在 M0 阶段通过脚本与真实 MySQL 8.0.43 实测关闭，文档签核不代表门禁已关闭**。
8. **AC 缺口补充任务已按 D-09～D-12 批准新增（2026-12-15）**：原 AC-24/AC-25/AC-49/AC-200 无直接任务的缺口已由 T114～T121 承接（均 `[ ]` 未开始）：
   - **AC-24**（M1）：T114 测试先行 → T115 实现；展示依赖边 `confidence`/`rationale`/`evidence`/`sourceLayer`/`status`；不修改置信度算法/阈值/层产生规则，不新增排序规则；纳入 M1→M2 门禁。
   - **AC-25**（M1）：先按已批准设计边界补全/确认重上传匹配算法与持久化关联细节（不得编造算法/字段），再执行 T116 测试先行 → T117 实现；不并入 T019/T025/T045/T046；纳入 M1→M2 门禁。
   - **AC-49**（M3）：T118 测试先行 → T119 实现；优先复用既有 `plan_snapshot`/`generation_basis`/`PlanProposalDTO.reasons/basis`，不默认新增数据库字段；任务级建议原因持久化结构为设计细节待实现前确认；纳入 M3→M4 门禁。
   - **AC-200**（M4）：先完成来源核实两字段设计确认；T120 测试先行 → T121 实现；`KnowledgeSourceLink.locator_type`（`page`/`section`/`paragraph`/`unspecified`）已确认，但 `KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 具体值域/是否都保留/多来源聚合规则/一致性规则留待 M4（`T121` 开工前）确认，首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列；纳入 M4→M5 门禁。
   - 设计细节缺口（不影响 M0 启动与建表，但影响对应 M1/M3/M4 实现开工前置）：AC-25 匹配算法/存储关联细节；AC-49 原因持久化细节；AC-200 来源核实两字段值域/聚合规则。
9. **T113 依赖已补齐（2026-12-15 第四轮修订记录）**：T113 已增加 T104 直接前置（直接依赖为 T112、T104），确保第⑤项同端点重建 pending 集成断言在对应实现完成后执行；T027 经 T111 → T112 → T027 → T104 → T113 传递保证。

### 11.3 依赖图完整性

本初版依赖关系按任务直接前置关系编写，尚未通过实际仓库脚本进行 DAG 校验。正式执行前应自动校验：

- 所有 `依赖：Txxx` 均引用存在的任务；
- 不存在自依赖与循环依赖；
- 不存在对未来里程碑任务的反向依赖；
- `[P]` 任务之间不存在文件/迁移/资源冲突；
- M0→M5 门禁不存在绕过路径。

**2026-12-15 v0.3 修订后静态核对（人工 + 一次性只读解析脚本，非仓库 DAG 校验器）：** 任务共 121 项（T001～T121）无重复、全部未开始；所有直接依赖均指向存在的任务；无自依赖；无循环依赖；无跨里程碑反向依赖；新增链：T114→T115（依赖 T026/T027）、T116→T117（依赖 T019/T025/T023/T027）、T118→T119（依赖 T038/T039）、T120→T121（依赖 T023/T027）；既有 Q-06/Q-01/Q-04 依赖链保持不变。上述为静态结构核对，不代表测试执行或通过；正式执行前仍须以仓库脚本复验。

### 11.4 当前限制

本文件是可供评审的任务基线，不是最终可执行排期。AC 逐条矩阵把 Plan 6.3 的 AC 责任分组映射到候选测试任务，并已为 227 条 AC 补占位用例 ID（`TC-AC-xxx-1`）；**占位 ID 不等于测试已编写**，编写测试时必须逐条对照 `spec.md` 第 9.3 节的 Given/When/Then 原文确认映射准确，不能仅凭编号落入区间就认定覆盖。发现任务标签与 AC 实际语义不符时，必须修正任务与矩阵。

**v0.3 未消除的限制：**

1. 依赖 DAG 尚未用仓库脚本自动校验（已做人工静态检查与一次性只读解析核对：121 个任务 ID 无重复、无悬空依赖、无自依赖、无循环依赖、无跨里程碑反向依赖）。
2. 项目根目录、CI 平台与部分 `docs/` 路径仍为 `[待仓库核实]`。
3. REQ / BI / SCN / NFR 尚未形成独立逐条矩阵。
4. T103～T121 的实现细节须在开工时结合 `spec.md`、`plan.md` 与 `db-design.md` 对应章节再细化；AC-25 匹配算法/存储关联、AC-49 原因持久化、AC-200 来源字段值域/聚合等设计细节未唯一确定，不得凭本清单编造。
5. AC 矩阵结构无法区分直接实现、直接测试、展示层验证与前置支撑关系；AC-24/25/49/200 已由 T114～T121 直接承接（非前置支撑），但均未开始、未编写/执行测试，不得宣称已覆盖验收通过。

---

## 12. 变更与完成记录

| 版本 | 日期 | 变更 | 状态影响 |
|---|---|---|---|
| 0.1 | 2026-12-14 | 初版任务清单（T001～T102、AC 矩阵、19.4 承接、门禁） | 全部未开始 |
| 0.2 | 2026-12-14 | 按 2026-12-14 三项裁决（Q-01/Q-04/Q-06）落文：新增 T103～T113；0.3/8.2 改为「已裁决 / 能力缺口」两类；T022/T023 补 REQ-157、AC-223/AC-224；T026/T027 解除阻塞并改写；T004 修标签；AC 矩阵修 AC-124～AC-134 格式并为 227 条补用例 ID；路径占位符统一 `[待仓库核实]` | 新增任务全部未开始；未关闭任何 19.4 事项；未改变既有任务完成状态 |
| 0.2（第三轮一致性修订） | 2026-12-15 | 一致性修订（版本号保持 v0.2）：① T027 依赖与正文 Q-06 前置引用由 T090 更正为 T112，依赖改为 T026、T112；② T105/T106 移除跨里程碑 T053 前置，依赖收敛为 T021 / T006；③ T026 移除重复的 Q-01 六组专项测试，T103 明确承接 Q-01 六组专项测试（先于 T104）；④ T012 移除「Q-06 未裁决」过期表述并明确基础迁移与 T111 独立迁移边界，T111 不重复建表/字段/约束；⑤ AC-24/25/49/200 复核后仍无直接任务，保留 `—` 并细化 11.2 缺口，T045 完成判据收敛至实际标签范围；⑥ 8.1 增补 Q-06 局部门禁，8.2 补齐 Q-06 任务链 T027 | 未新增/删除任务；113 项任务全部保持未开始；未关闭任何 19.4 事项；未改变任务验证结论 |
| 0.2（第四轮定点修订） | 2026-12-15 | T113 增加 T104 直接前置：依赖由 T112、T027 调整为 T112、T104，补齐第⑤项同端点重建 pending 集成断言与对应实现任务之间的依赖缺口；同步 8.1 Q-06 局部门禁、8.2 Q-06 任务关系（T111 → T112 → T027 → T104 → T113，保留 T026 → T027、T103 → T104）、11.2 第 9 项与 11.3 依赖链说明；T113 六项测试内容未改动 | 未新增或删除任务；未改变任何任务状态；未改变任何测试执行状态或验收结论；113 项任务全部保持未开始 |
| 0.2（第五轮联合定点修订） | 2026-12-15 | 配合四文档联合定点修订（仅改 tasks.md，版本保持 v0.2）：① 拆分 T027/T104：T027 仅保留通用依赖管理与撤销持久化前置（依赖 T026、T112），移除 Q-01 场景 C 专项实现与相关完成判据；T104 标注为 Q-01 场景 C 唯一专项实现（依赖 T103、T027 不变）；同步 T026、7.6.1、8.2；② T008/T011 完成判据补充枚举字段取值、来源与确认依据要求（含 `AIInvocation.status`、`AuditEvent.action_type` 待确认、不得自造、未确认不得写入 DDL），T012 明确须待 DDL-01～05 全部关闭并核验/签核后执行，T107 补 `status` 取值按 21.4 固化、不得自造；③ AC-24/AC-25/AC-49/AC-200 复核仍无真实直接承接任务，矩阵改标「待补充任务（需用户确认）」，11.1/11.2/11.4 记录缺少工作、补齐里程碑与建议任务（仅建议、未写入正式任务清单）；④ 7.6 开头补跨阶段执行顺序说明（T111/T112 属 M0，T103～T110/T113 属 M1） | 未新增/删除/合并/拆分任务；任务 ID、里程碑、复杂度、数量（113）不变；全部任务保持未开始；未改变测试执行状态或验收结论；19.4 仍全部未关闭 |
| 0.3 | 2026-12-15 | 按 D-09～D-12 批准新增 AC-24/AC-25/AC-49/AC-200 独立任务 T114～T121（T114/T115 AC-24、T116/T117 AC-25、T118/T119 AC-49、T120/T121 AC-200），测试先行+实现分离、不并入既有任务；更新 AC 矩阵、8.1 里程碑门禁、11.1/11.2/11.3/11.4、7.7 节与页首基线（plan v0.13/db-design 2026-12-15 修订版） | 新增 8 项正式任务全部未开始；既有 T001～T113 状态/ID/依赖不变；任务总数 121；未关闭任何 DDL 门禁；未执行测试；未改变既有任务完成状态 |
| 0.3（定点修订） | 2026-12-15 | 定点补充开工门禁与状态口径（不改任务数量/ID/依赖/状态）：① T117 增加 AC-25 重上传匹配/用户选择/版本评估/依赖重分析/计划提议/API-DTO-关联设计确认开工前置，不得仅因 T116 完成自动启动；② T121 增加来源字段值域/物理约束、两字段保留/职责/聚合/一致性正式设计、T012 首批表范围、全部入 DDL 字段完成 D-01 审批及设计落文 DB/Plan 的开工前置；③ T120 明确可先按 Spec 已知业务行为写测试，不得假设未确定状态值/聚合优先级/同步算法；④ 页首同步 plan v0.13 为基于原冻结基线的受控修订版、未完成架构复核/签核 | 未新增/删除任务；T001～T121 ID/依赖/执行状态不变；未关闭 DDL 门禁；未执行测试；未将未签核文档写成已冻结 |
| 0.3（一致性修正与 M0 放行） | 2026-12-16 | ① 解除 `T012` ↔ `DDL-02` ↔ `T111` 门禁死锁（`T012` 依赖前置部分 `T007`～`T011`，`T111`/`T112` 在 `T012` 后闭环）；② 同步 `T008`/`T011`/`T107`/`T121` 与 `db-design.md` 21.4 固化词表及 M4 来源核实两字段分期边界；③ 修正第 9 章 AC 矩阵与任务标签错配（AC-36～38、AC-43～44、AC-49、AC-64～66、AC-124/127/128/130、AC-139～157）；④ 同步 `spec.md` v0.9.8、`db-design.md`、`plan.md` v0.13 已完成 2026-12-16 冻结/定稿签核，并登记项目所有者授权启动 **M0 阶段（`T001`～`T013` + `T111`/`T112`）** | 121 项任务仍全部未开始；DDL-01～05 仍待 M0 阶段实测关闭；已授权启动 M0，M1+ 仍须另行授权 |

- 任务状态只能在完成对应验证并留存证据后由执行 Agent 更新。
- 关闭 DB Design 19.4 项目时，必须记录关闭日期、证据引用，并同步 DB Design 第 21 章修订记录。
- 任何需求、架构、数据库结构或接口契约变化，先更新相应权威文档，再更新本任务清单。
- 任务清单更新不得将待确认事项、范围限制或未执行验证改写为已解决；**已裁决也不得改写为已实现**。
- M5 完成不自动构成部署或上线授权；须按项目治理流程另行申请。
