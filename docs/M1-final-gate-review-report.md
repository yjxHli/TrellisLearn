# TrellisLearn M1 最终交付审查与 M1→M2 阶段门禁核查报告

> **审查日期：** 2026-12-18  
> **审查性质：** 只读审查（未修改任何既有项目文件，未执行测试/迁移/DDL/部署/Git 写操作，未解除 `@Disabled`，未调整任务状态，未进入 M2）  
> **审查仓库：** `E:\TrellisLearn`  
> **唯一交付物：** 本报告 `M1-final-gate-review-report.md`

---

## 1. 审查范围与环境

### 1.1 审查范围

- M1 任务：`T014`～`T032`、`T103`～`T110`、`T113`～`T117`（`M0` 任务 `T001`～`T013`、`T111`/`T112` 仅作为前置证据引用，不重新验收）。
- M1 实际涉及的后端、前端、测试与证据文件。
- 文档基线、任务状态、遗留缺口、M1 正式验收条件及 M1→M2 门禁条件。

### 1.2 审查环境与限制

- 操作系统/终端环境：Windows（PowerShell 5），工作目录 `E:\TrellisLearn`。
- 本轮**未重新运行**任何后端/前端测试或 E2E，**未连接或修改数据库**；所有测试结论均来自仓库内已保存的原始日志、Surefire 报告、截图与可读代码。  
  - 因此本报告对“测试通过”的确认是**对既有证据的核查**，不是本轮重新执行验证。
- 已核对的后端测试证据显示使用真实 MySQL 8.0.43（`trellislearn_m1_test`，非 H2）；E2E 证据显示使用真实后端、真实 MySQL 8.0.43 专用空库与本机回环假 OpenAI 服务（见第 4、7 节）。
- 未发现其他同名/历史版本报告与本报告混用；以根目录现行 `spec.md`、`db-design.md`、`plan.md`、`tasks.md` 及 `docs/evidence/m1/M1-execution-report.md` 为准。

---

## 2. 审查依据及文档版本

| 文档 | 已读取的版本/状态 | 路径 | 说明 |
|---|---|---|---|
| 项目开发宪法 | v3.2 | `.codebuddy/rules/constitution.md` | 治理最高优先；本轮只读审查严格遵守 |
| Agent 执行协议 | v3.2 | `AGENTS.md` | 规定先证后码、熔断、文档同步、失败显式 |
| 需求规格 | v0.9.8（2026-12-16 已冻结签核） | `spec.md` | 业务规则与 AC 唯一事实来源 |
| 数据库设计 | 2026-12-16 定稿签核版 | `db-design.md` | 表/字段/约束/事务边界基线 |
| 技术实施方案 | v0.13（2026-12-16 已冻结签核） | `plan.md` | 架构、接口、DTO、事务边界 |
| 任务清单 | v0.3（2026-12-15 修订；含 2026-12-18 任务行执行记录） | `tasks.md` | 任务拆解与状态依据；注意文首状态说明与逐行状态存在不一致（见第 8 节 ISS-08） |
| M1 执行报告 | 2026-12-18 | `docs/evidence/m1/M1-execution-report.md` | 执行方自述报告，本报告对其结论逐项复核 |

> 说明：`tasks.md` 文首第 9 行仍保留“当前仅获得 M0 阶段启动授权……M1+ 全部任务保持 `[ ]` 未开始”的 2026-12-17 历史状态表述；实际逐行任务已在 2026-12-18 执行记录中更新。本审查以逐行状态与执行记录为任务状态依据，但将该头尾不一致记为文档同步问题。

---

## 3. M1 任务完成情况核查表

> 图例：  
> - “已完成（证据存在）”= 有任务行实现记录 + 现有测试日志/测试类通过结果支持，且本次抽查未见与 Task 直接冲突的未闭合判据。  
> - “部分完成”= 任务标记 `[x]` 但任务正文/AC 标签/验证要求存在明确未完成项。  
> - “未完成/阻塞”“未开始”= 任务行 `[ ]` 且前置未满足。  
> - 对前序批次（T014～T027、T103/T104）本轮未重跑测试，依据现有证据日志与任务记录核对其结论。

| 任务 | tasks.md 状态 | 审查结论 | 核查依据 / 主要发现 |
|---|---|---|---|
| T014～T017 | `[x]` | 已完成（证据存在，本轮未重跑） | `docs/evidence/m1/T014-T017-identity.md`、`T014-red-tests.log`、`com.trellislearn.identity.OwnerAuthApiTest.txt`（15 项通过）、`OwnerRecoveryApiTest.txt`（5 项通过）；全量后端日志中对应测试类 0 失败。 |
| T018～T021 | `[x]` | 已完成（证据存在，本轮未重跑） | `docs/evidence/m1/T018-T021-material-ai.md`、`T018-T021-run.log`、`T020-run.log`、`T021-quota-run.log`；全量日志中 `MaterialUploadApiTest` 6、`AnalysisTaskFlowIntegrationTest` 6、`ModelConfigApiTest` 6、`ModelGatewayQuotaTest` 6 均通过。 |
| T022 | `[x]` | **部分完成** | 测试记录见 `tasks.md:126`、`docs/evidence/m1/T022-T027-knowledge.md`；但该任务 AC 标签含 `AC-04`，任务行执行记录自述“AC-04 重复上传提示裁决流程尚未实现（记录为缺口）”。状态标记 `[x]` 与 AC-04 未落实不一致。 |
| T023 | `[x]` | **部分完成** | 执行记录见 `tasks.md:127`，明确“遗留：AC-04 重复提示裁决流程未实现”；AC-04 对应任务标签仍为 T022/T023（`tasks.md:348` AC 矩阵行标注“待执行”）。 |
| T024、T025 | `[x]` | 已完成（证据存在） | `KnowledgeFlowApiTest` 5 项通过，覆盖页面/双向链接、主图谱隔离、导出快照、五层分支树；证据见 `docs/evidence/m1/T022-T027-knowledge.md`、`com.trellislearn.knowledge.KnowledgeFlowApiTest.txt`。 |
| T026 | `[x]` | **部分完成** | `tasks.md:130` AC 标签含 `AC-172`～`AC-177`、`AC-21/AC-22`；执行记录自述知识生命周期归档/废弃流转接口未实现、仅依赖治理完成。任务状态 `[x]` 与实际未覆盖 AC 不一致。 |
| T027 | `[x]` | **部分完成** | `tasks.md:131` 执行记录明确“知识生命周期归档/废弃/恢复（AC-172～177）与依赖变更触发学习计划调整提议……未完成，记录为缺口，当前返回计划引用为空”；代码 `DependencyService.java:429` 的 `ImpactSummary` 仅返回受影响知识点/条目/路径，不含计划引用。 |
| T028 | `[x]` | 已完成（有实现+测试证据） | 后端 `WorkspaceApiTest` 3/3 通过（`docs/evidence/m1/com.trellislearn.workspace.WorkspaceApiTest.txt`）；前端 `workspace-summary.spec.ts` 4/4、`app-shell.spec.ts` 通过（`docs/evidence/m1/T028-T106-T114-frontend-vitest.log`）；测试与实现同批交付偏差已记录（见 ISS-11）。 |
| T029 | `[x]` | 已完成（有实现+测试证据） | `workspace` 模块只读聚合、`GET/PUT /workspace/sections` 偏好；前端七入口导航与工作台页面；前端 typecheck/lint/test/build 证据见 `docs/evidence/m1/T029-frontend-*.log`、`T028-T106-T114-frontend-vitest.log`。限制：无 UI 原型可 1:1 对照；lint 438 warnings（仅样式规则，见 ISS-13）。 |
| T030 | `[x]` | 已完成（有测试证据；存在边界说明） | `PlanningApiTest` 7/7 通过（`docs/evidence/m1/com.trellislearn.planning.PlanningApiTest.txt`），覆盖 AC-15～22/165～171 的规划与统计场景；但 AC-21 提议为测试中显式创建，未验证“基于今日学习记录自动触发”的链路（见 ISS-09）。 |
| T031 | `[x]` | 已完成（基础计划范围；存在边界说明） | `planning` 模块含 `PlanScheduler`、`PlanCompletionCalculator`、`PlanningService`/`PlanningController`；`PlanningApiTest` 覆盖草案/确认/旧版 supersede、依赖过滤、六态与执行标记、双完成率与 `asOf` 回放、AC-20 矛盾裁决、手动调整保护、提议接受/拒绝/暂缓、TodoList。AC-20 采用关键词启发式（见 ISS-10）；调整提议仅显式入口（见 ISS-09）。 |
| T032 | `[x]` | 已完成（定向 E2E，证据存在） | `frontend/playwright.config.ts`（Chrome channel）、`frontend/tests/e2e/m1-main-flow.spec.ts`；`docs/evidence/m1/T032-e2e-run.log` 1/1 通过；截图 `docs/evidence/m1/T032-e2e-main-flow.png` 已实际打开核对（显示七入口导航、今日任务、50% 进度、最近记录等）。环境为假模型，不能证明真实模型/生产环境（见第 4.3、7 节）。 |
| T103、T104 | `[x]` | 已完成（证据存在，本轮未重跑） | Q-01 同端点重建在 `DependencyGovernanceApiTest` 5 项与 `docs/evidence/m1/T022-T027-knowledge.md` 中记录；撤销后同端点重建 pending 亦在 T113 的 `DependencyRevocationIntegrationTest` 中断言通过。 |
| T105 | `[x]` | 已完成（测试证据存在） | `docs/evidence/m1/com.trellislearn.ai.InvocationVerificationApiTest.txt` 6/6；`InvocationVerificationApiTest.java:314` 覆盖 422/404 契约。测试与 T107 同批交付偏差已记录。 |
| T106 | `[x]` | 已完成（前端测试证据存在） | `frontend/src/modules/settings/verification.spec.ts` 5/5（见 `T028-T106-T114-frontend-vitest.log`）；覆盖列表字段、三选项外无跳过/直接成功入口、四结论校验、409、非 Owner 隐藏。测试与 T108 同批偏差已记录。 |
| T107 | `[x]` | **部分完成/判据未完全闭合** | `InvocationVerificationService.java` 已实现 A/B/C/D 单事务、幂等、审计、账本；但 C 分支固定保持原 `status`（`InvocationVerificationService.java:223-235` 中 `updateInvocationResult(..., invocation.status(), ...)`），未实现“有证据支持时更新执行状态”的条件分支，接口也无执行结果证据字段；T107 完成判据字面未完全覆盖（见 ISS-06）。 |
| T108 | `[x]` | 已完成（实现+测试证据存在） | `frontend/src/modules/settings/components/PendingVerificationList.vue`、`VerificationForm.vue`、`VerificationPanel.vue`、`SettingsView.vue`；接口封装于 `frontend/src/modules/settings/api.ts`；前端测试 5/5。 |
| T109 | `[x]` | **部分完成（缺并发验证证据）** | `InvocationVerificationApiTest` 覆盖 A/B/C/D、幂等重放、审计、账本（TC-Q04-02～06/12/13），但测试文件中只有 6 个顺序 `@Test` 方法（`InvocationVerificationApiTest.java:108/209/253/314/352/383`），不存在任务 T109 验证要求中的“并发提交测试”；任务却标记 `[x]`（见 ISS-05）。 |
| T110 | `[x]` | 已完成（测试证据存在） | `InvocationVerificationApiTest.java:352` 未认证 401/非 Owner 403、`:314` 404；`:383` 通过重命名 `audit_event` 注入事务末段失败，断言状态/用量真实值/用量记录/账本/审计整体回滚。 |
| T113 | `[x]` | 已完成（六项断言均有测试证据） | `DependencyRevocationIntegrationTest` 3/3（`docs/evidence/m1/com.trellislearn.persistence.DependencyRevocationIntegrationTest.txt`、全量日志）：SET NULL、历史字段完整、源码+MyBatis SQL 捕获无 UPDATE SET NULL、BEFORE DELETE 触发器故障注入回滚、同端点重建 pending、其他外键 RESTRICT/全库无 CASCADE。 |
| T114 | `[x]` | 已完成（测试证据存在；偏差已记录） | 后端 `DependencyConfidenceDisplayTest` 1/1（`com.trellislearn.knowledge.DependencyConfidenceDisplayTest.txt`）；前端 `dependency-display.spec.ts` 3/3（Vitest 日志）；测试与 T115 同批偏差已记录。 |
| T115 | `[x]` | 已完成（实现+测试证据存在） | `DependencyTable.vue`、`DependencyGraphView.vue`、`CandidateConfirmPanel.vue`、`display.ts`、`KnowledgeView.vue`、`KnowledgeGraphView.vue`；列表/图谱/候选确认展示 confidence/rationale/evidence/sourceLayer/status；NULL 显示「未提供」不伪造 0；高/低置信度不自动确认；未改置信度算法/阈值/排序/两态治理。 |
| T116 | `[ ]` | 未完成（阻塞） | `ReuploadCorrectionTest.java:30-31` 仍为 `@Disabled`；方法 `tcAc25_1/2/3`（`:96/:114/:154`）；红测日志 `T116-red-tests.log` 显示 3 项中 1 通过 2 失败（`BUILD FAILURE`），失败点 `/api/v1/material/reuploads` 未实现；全量日志中该类 `Tests run: 3, Skipped: 3`。任务状态保持 `[ ]` 准确。 |
| T117 | `[ ]` | 未开始（设计前置缺失） | `tasks.md:301` 前置条件未满足：`plan.md#4.6.2` 明确匹配算法/持久化关联细节须先设计确认；`docs/` 下未发现 AC-25 设计确认文档；后端无 `reuploads` 路由/实现（grep 主代码无匹配），未发现未按设计抢先实现的 AC-25 代码。 |

### 3.1 重点核查结论（T028～T031）

- **工作台只读聚合**：已实现 `GET /api/v1/workspace/summary`（`WorkspaceService.java`），只读查询 `learning_task`/`task_status_history`/待确认依赖、分支提议、计划提议、待核查调用；无独立任务/掌握度写入；`WorkspaceApiTest.java:157` 断言调用前后 `learning_task`、`learning_plan_version`、`task_status_history`、`knowledge_mastery` 行数不变。存在“待复习”依赖 `primary_mode='周期复习'` 数据源，M1 计划生成固定“新知识学习”，正常流程中该聚合可能为空，但聚合本身已覆盖并测试（测试通过 SQL 标记周期复习任务验证）。  
- **七个独立导航入口**：后端 `workspace` 响应与前端 `APP_NAVIGATION` 均为 6 业务 + 1 系统配置（共 7），工作台默认首页 `/`；TodoList 不单独成入口；`WorkspaceApiTest:43-94`、前端 `workspace-summary.spec.ts` 覆盖。  
- **模块顺序与显示偏好**：`dashboard_preference` 持久化 + `GET/PUT /workspace/sections`；测试覆盖更新顺序/可见性并回读；无唯一键/并发约束（低风险，未见冲突）。  
- **计划草案与确认/`active_flag` 唯一性**：`PlanningService.generatePlan` 草稿；`confirmPlan` 检查 draft 后 `activatePlanVersion` 锁当前 active、校验快照与任务非空、旧版 superseded、新版条件 `activatePlan(... WHERE status='draft')`；`PlanningApiTest` 覆盖旧 active supersede、全表 active=1、重复确认 409。数据库 `V1` 中 `active_flag` 生成列 `UNIQUE(active_flag)` 作为兜底。  
- **依赖约束**：`PlanScheduler` 仅接收 `planning.application.PlanningService.activeHardDependencies` 过滤后的“同分支、active、hard”依赖；`PlanningApiTest:84-155` 验证 A→B 不逆序、待确认 C→A 不约束、跨分支 D→A 不参与；`PlanningService` 快照记录 used/ignored 依赖。  
- **任务六态与执行标记**：`PlanningService.updateTaskStatus` 校验六态、终态保护、执行标记仅允许受限执行/阶段性完成；`task_status_history` 记录前后状态/标记；`PlanningApiTest` 覆盖合法流转、非法状态/标记 422、终态改写 409、状态变化不创建计划版本。  
- **双完成率与 `asOf`**：`PlanCompletionCalculator` 计算原始/有效完成率，受限/阶段性完成不计分子，取消/跳过仅从有效分母移除，有效分母为 0 返回「暂无有效任务」；`PlanningService.completion` 对 `asOf` 通过 `task_status_history` 回放；`PlanningApiTest:255-320` 覆盖。  
- **每日学习记录与 AC-20**：`PlanningService.recordDailyStudy` 记录内容到 `task_status_history.reason`，未勾选且命中完成关键词时返回 `awaitingDecision` 且不改状态；`PlanningApiTest:338-410` 覆盖。关键词启发式见 ISS-10。  
- **手动调整保护与提议**：`adjustTotalDays` 创建新版本并继承已执行状态；`decideProposal` accept 校验当前 active 仍等于提议基准版本，手动调整后旧提议返回 409；拒绝/暂缓不改 active；`PlanningApiTest:411-505` 覆盖。提议创建为显式 `POST /planning/proposals`（见 ISS-09）。

### 3.2 Q-04（T105～T110）核查结论

- **接口/实现**：`SettingsAiController` 新增 `GET /api/v1/settings/ai-invocations/pending-verification`、`POST /api/v1/settings/ai-invocations/{requestId}/verification`；`InvocationVerificationService` 使用 `findInvocationByRequestIdForUpdate` 行锁，复用既有 `AITask`/`AIInvocation`/`AIQuotaLedger`/`AIUsageRecord`/`AuditEvent`，未新增实体/字段/状态。  
- **A/B/C/D 落库与账本**：  
  - A：`status=succeeded`、`usage_truth_status=actual`、按真实总量写/更新 `AIUsageRecord`、逐策略 `settle` 幂等键 `mv:{requestId}:A:{policyId}` 并释放 `actual-reserved` 差额；  
  - B：`status=failed`、`usage_truth_status=unavailable`、不写用量记录、逐策略 `release`；  
  - C：`usage_truth_status=unavailable`、不写 actual、不释放预留；但 `status` 固定保持原值（`InvocationVerificationService.java:223-235`），未实现按证据更新执行状态条件分支（ISS-06）；  
  - D：保持 `running` 与 `pending_verification`、不释放、不重发；测试覆盖。  
- **幂等/冲突**：同 `requestId` 存在既有 `manual_verification` 审计时，同结论返回 `idempotentReplay=true` 且不重复写账本/审计，异结论 409；顺序测试覆盖（`InvocationVerificationApiTest`），并发场景无测试（ISS-05）。  
- **审计**：`AuditEvent.action_type=manual_verification`、`object_type=AIInvocation`、`object_public_id` 为 invocation public_id，`before_summary`/`after_summary` 含核查前后 status/usage_truth_status、outcome、evidenceRef、reason、账本事件、usageRecordRef、operation_id；测试断言不含 API Key、提示词、Bearer；审计 `actor` 固定 `owner`（与 session username 弱耦合，见 ISS-07）。  
- **权限**：过滤层未认证 401；服务 `requireOwner` 以 `session.username()` 与 `@Value("${trellis.auth.owner-username:owner}")` 比对，不等则 403，返回前不查询/不返回调用详情；测试通过将 owner 改名模拟非 Owner 验证 403 且无写入。  
- **事务回滚**：测试通过重命名 `audit_event` 注入核查末尾失败，500 后调用状态/用量/账本/审计/AITask 均保持原值；证据为自动化集成测试（未做独立人工 SQL 复核，但现有日志/断言明确）。  
- **测试分层**：`InvocationVerificationApiTest` 为真实 MySQL + Spring 上下文 + MockMvc 集成测试，另有 `ModelGatewayQuotaTest` 对结果未知触发边界做网关级测试；前端 `verification.spec.ts` 为组件/契约测试（mock API），两者不能互相替代；本审查确认证据层级明确。

### 3.3 T113（Q-06）核查结论

- 真实 MySQL 8.0.43 集成测试 `DependencyRevocationIntegrationTest` 3 个方法覆盖 T113 六项要求：  
  1. `revocationNullsHistoryDependencyIdViaDatabaseForeignKeyWithoutApplicationUpdate`：撤销后当前依赖删除、revoked 历史 `dependency_id` 为 NULL、两端 public_id/event_type/before_snapshot/decision_reason/actor/occurred_at 存在；源码检索 + 捕获 SQL 断言无 `UPDATE dependency_history`；  
  2. `midTransactionFailureRollsBackHistoryAndKeepsCurrentDependency`：创建 `BEFORE DELETE` 触发器注入失败，500 后 `dependency_history` 行数回到撤销前，当前依赖仍为 `active`；  
  3. `rebuildSameEndpointsAfterRevocationHitsPendingAndOtherForeignKeysRemainRestrict`：同端点重建返回 `pending`、`pendingReason=same_endpoints_rebuild`、`matchedRevokedHistoryRef` 非空，原 revoked 历史仍在且 dependency_id 为 NULL；其他外键删除被引用知识点 error code 1451，全库 `CASCADE` 计数 0、`SET NULL` 计数 1。  
- 证据文件：`com.trellislearn.persistence.DependencyRevocationIntegrationTest.txt`、`M1-full-backend-tests.log`（该类 3/3 通过）。  
- 说明：测试通过“重命名/触发器”实现故障注入，属于真实 MySQL 行为验证；未在报告中声称生产环境验证（T112/M0 也保留类似边界）。

### 3.4 T114/T115（AC-24）核查结论

- 后端 `DependencyConfidenceDisplayTest`（TC-AC-24-1）验证：L1（0.99）与 L2（0.10）候选均返回 `confidence`、`rationale`、`evidence`、`sourceLayer`、`status=pending`；不自动确认、不按置信度重排、不约束计划生成；用户确认后才 active；L3 新建 `confidence`/`evidence` 为 NULL；客户端提交 `sourceLayer` 422。  
- 前端 `dependency-display.spec.ts`（3/3）与组件实现验证列表/图谱/候选确认三个界面均展示上述字段；`formatConfidence(null)` 返回「未提供」，界面无 `0.00`；挂载不自动确认，`decide` 需要用户点击并携带非空原因；高/低置信度仍显示待确认。  
- 未发现修改置信度算法/阈值/来源层产生规则/依赖排序的代码；`DependencyService` 仍保持两态治理与 Q-01/Q-06 规则。  
- 说明：`DependencyTable.vue` 为只读字段表格，确认/拒绝对话在 `CandidateConfirmPanel.vue`；候选确认界面仅展示 pending 项，符合“候选确认”语义。

### 3.5 T032（M1 主链路 E2E）核查结论

- 测试文件 `frontend/tests/e2e/m1-main-flow.spec.ts`（`test('M1 主链路：登录、上传、模型调用追踪、知识治理与基础计划'`），配置 `frontend/playwright.config.ts` 使用 `channel: 'chrome'`、`headless: true`。  
- 实际覆盖链路：初始化/登录 UI → 通过 API 配置模型/用途映射（`knowledge_extraction` 与 `image_parse`）/配额 → `/material` 上传 PNG + Markdown（等待上传响应取 taskId，轮询任务状态并断言 `taskStatus=已完成`、`aiTask.invocations[0].status=succeeded`、`usageTruthStatus=actual`）→ `/knowledge` 查看 2 个条目进入缓冲区、创建分支、手动归类、L1 候选可见并点击确认 → `/knowledge/graph` 图谱可见已生效边 → `/planning` 创建目标、生成草案、确认激活、TodoList 填写学习内容并勾选完成 → `/` 工作台聚合显示今日任务/进度/最近记录。  
- 证据：`docs/evidence/m1/T032-e2e-run.log` 显示 `1 passed (10.1s)`（测试本体 6.4s）；`T032-e2e-main-flow.png`（32,067 字节）已打开核对，画面包含顶部七个导航入口、学习工作台、今日任务 2 项（已完成/待开始）、学习进度 50.00%（1/2）、最近学习记录与模块配置。  
- **能证明什么**：在假模型与测试专用 MySQL 空库条件下，前后端 M1 主链路（认证/上传/异步任务/调用链/知识治理/计划/Todo/工作台）可联通运行，关键页面文案与 API 状态一致。  
- **不能证明什么**：不能证明真实大模型服务兼容性/真实 OCR/抽取质量/真实付费调用行为，不能证明生产部署、真实网络、并发与安全边界；测试只覆盖一条 happy path，未覆盖 AC-04/AC-25/评估/分析等；测试依赖预先创建的空库及启动服务（见 ISS-12）。

---

## 4. 后端、前端及 E2E 测试核查结果

### 4.1 后端

- 证据文件：`docs/evidence/m1/M1-full-backend-tests.log`。  
- 原始日志汇总行：`[INFO] Tests run: 125, Failures: 0, Errors: 0, Skipped: 3`，`[INFO] BUILD SUCCESS`；与 `M1-execution-report.md:24-25` 报告一致。  
- 按测试类解析（24 个测试类，用例总数求和 = 125）：

| 测试类 | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `com.trellislearn.ai.InvocationVerificationApiTest` | 6 | 0 | 0 | 0 |
| `com.trellislearn.ai.ModelConfigApiTest` | 6 | 0 | 0 | 0 |
| `com.trellislearn.ai.ModelGatewayQuotaTest` | 6 | 0 | 0 | 0 |
| `com.trellislearn.architecture.ModuleDependencyTest` | 4 | 0 | 0 | 0 |
| `com.trellislearn.common.error.ApiErrorHandlingTest` | 6 | 0 | 0 | 0 |
| `com.trellislearn.common.id.UuidBinary16CodecTest` | 7 | 0 | 0 | 0 |
| `com.trellislearn.common.logging.SensitiveDataRedactorTest` | 1 | 0 | 0 | 0 |
| `com.trellislearn.identity.OwnerAuthApiTest` | 15 | 0 | 0 | 0 |
| `com.trellislearn.identity.OwnerRecoveryApiTest` | 5 | 0 | 0 | 0 |
| `com.trellislearn.knowledge.CompleteLinkageClustererTest` | 6 | 0 | 0 | 0 |
| `com.trellislearn.knowledge.DependencyConfidenceDisplayTest` | 1 | 0 | 0 | 0 |
| `com.trellislearn.knowledge.DependencyGovernanceApiTest` | 5 | 0 | 0 | 0 |
| `com.trellislearn.knowledge.KnowledgeFlowApiTest` | 5 | 0 | 0 | 0 |
| `com.trellislearn.material.AnalysisTaskFlowIntegrationTest` | 6 | 0 | 0 | 0 |
| `com.trellislearn.material.MaterialUploadApiTest` | 6 | 0 | 0 | 0 |
| `com.trellislearn.material.ReuploadCorrectionTest` | 3 | 0 | 0 | **3** |
| `com.trellislearn.persistence.ControlledVocabularyAlignmentTest` | 6 | 0 | 0 | 0 |
| `com.trellislearn.persistence.DependencyRevocationIntegrationTest` | 3 | 0 | 0 | 0 |
| `com.trellislearn.persistence.MySqlConstraintCapabilityTest` | 4 | 0 | 0 | 0 |
| `com.trellislearn.persistence.PersistenceConstraintRegressionTest` | 7 | 0 | 0 | 0 |
| `com.trellislearn.persistence.PersistenceMigrationTest` | 2 | 0 | 0 | 0 |
| `com.trellislearn.persistence.Q06ForeignKeyBehaviorTest` | 5 | 0 | 0 | 0 |
| `com.trellislearn.planning.PlanningApiTest` | 7 | 0 | 0 | 0 |
| `com.trellislearn.workspace.WorkspaceApiTest` | 3 | 0 | 0 | 0 |

- **3 项 Skipped 的精确归属**：全部来自 `com.trellislearn.material.ReuploadCorrectionTest`，对应 T116 的 3 个方法：  
  1. `tcAc25_1_exportIsSnapshotOnlyAndExternalEditDoesNotWriteBack`（`ReuploadCorrectionTest.java:96`）  
  2. `tcAc25_2_reuploadContractTargetSelectionVersionHistoryAndPendingDependencies`（`:114`）  
  3. `tcAc25_3_failedReuploadAnalysisKeepsExistingKnowledgeUnchanged`（`:154`）  
  原因：类级 `@Disabled("T117 开工前置……未满足，AC-25 实现未启动；本用例为 T116 先红用例……")`（`:30-31`）。该禁用是 T116 暂存措施，**不能把这 3 项计入通过数**；实际执行通过数为 122（125 含 3 skipped）。`BUILD SUCCESS` 仅说明构建未因 skipped 失败，不代表 AC-25 验证通过。  
- **T116 先红日志核查**：`docs/evidence/m1/T116-red-tests.log` 含 `Tests run: 3, Failures: 2, Errors: 0, Skipped: 0`、`BUILD FAILURE`，失败方法为 `tcAc25_2`、`tcAc25_3`（均因 `/api/v1/material/reuploads` 返回 `NoResourceFoundException`/404），与 M1 执行报告表述一致；`tcAc25_1` 导出快照回写测试已通过。  
- 后端测试日志中的异常行：`verificationTransactionRollsBackAtomicallyOnMidFailure` 的“bad SQL grammar”与 T113 的 BEFORE DELETE 触发器 `SQLState 45000` 属于刻意故障注入预期失败，已在测试结果中作为通过用例验证回滚；不是未处理缺陷。

### 4.2 前端

- 证据文件：`docs/evidence/m1/T029-frontend-typecheck.log`、`T029-frontend-lint.log`、`T028-T106-T114-frontend-vitest.log`、`T029-frontend-build.log`。  
- **typecheck**：日志内容为 PowerShell 包装 stderr（`pnpm.exe : $ vue-tsc --noEmit`）与空诊断；未见 TypeScript 编译错误；执行记录与逐项输出对应 exit 0。注意：日志本身未写入退出码，仅能依据无错误输出与执行记录判定通过（证据完整性见第 7 节）。  
- **lint**：日志末尾 `✖ 438 problems (0 errors, 438 warnings)`；规则分类统计为 `vue/max-attributes-per-line` 244、`vue/singleline-html-element-content-newline` 172、`vue/html-self-closing` 22，确属样式/格式类规则，0 errors；但警告数量较大（ISS-13）。  
- **Vitest**：日志明确 `Test Files 5 passed (5)`、`Tests 17 passed (17)`；5 个文件：`client.spec.ts` 4、`dependency-display.spec.ts` 3、`verification.spec.ts` 5、`workspace-summary.spec.ts` 4、`app-shell.spec.ts` 1，与报告一致。  
- **build**：日志 `✓ 90 modules transformed`、`✓ built in 1.62s`，产出 `dist/`，与报告一致。  
- 报告称“测试与实现同批交付”的偏差（T028/T030/T105/T106/T114/T115 等）在 `tasks.md` 任务行如实记录；除 T014/T116 等有先红日志外，其他任务未见独立先红证据（ISS-11）。

### 4.3 E2E

- `pnpm exec playwright test` 对应 `docs/evidence/m1/T032-e2e-run.log`：`Running 1 test using 1 worker`、`✓ ... (6.4s)`、`1 passed (10.1s)`。  
- 配置 `frontend/playwright.config.ts`：`testDir: './tests/e2e'`、`channel: 'chrome'`、`headless: true`、`trace: 'retain-on-failure'`、`screenshot: 'only-on-failure'`；测试内部在 `test.beforeAll` 启动 Node HTTP 回环假 OpenAI 服务（`127.0.0.1:18081`），通过 `context.request` 初始化/配置模型与配额，再用 UI 执行主链路。  
- 截图 `docs/evidence/m1/T032-e2e-main-flow.png` 已读取并目视核对，显示学习工作台、顶部七入口、今日任务、进度 50%（1/2）、最近记录（含“E2E 完成今日矩阵乘法学习”）等，与 E2E 断言对应。  
- **限制（报告已披露部分 + 审查补充）**：仅本机 Chrome、无跨浏览器；假模型非真实模型服务；E2E 依赖专用 MySQL 空库与人工启动的后端/前端服务（`playwright.config.ts` 未包含 `webServer`，测试无自带数据库清理/初始化，非空库重跑会因条目数断言失败）；未执行全量 E2E；`T032` 标签中的部分 AC（如 AC-73 非法格式拒绝、AC-75 失败状态、AC-105 重试/去重）并非由该 E2E 单独覆盖，需依赖 `MaterialUploadApiTest`、`AnalysisTaskFlowIntegrationTest` 等后端测试证据。  

---

## 5. T116/T117 AC-25 专项分析

### 5.1 设计缺口具体是什么

`plan.md#4.6.2`（`plan.md:678-683`）与 `spec.md#8.1.6`（`spec.md:1559-1564`）要求重新上传修正，同时明确：

- **已明确的行为**：导出仅快照不回写；`POST /api/v1/material/reuploads` 接收重新上传文件，经既有上传校验/持久化/分析链路处理；优先匹配并更新原条目；匹配不确定由用户选择目标；新 `KnowledgeVersion` 追加、旧版本保留；新增依赖仍须用户确认；实质变化不得沿用旧掌握度、旧评估保留；学习计划仅生成调整提议。
- **未明确、`plan.md#4.6.2` 明确保留待设计确认的关键点**：  
  1. **匹配算法**：文件名/内容/摘要/相似度/阈值？`matchStatus`（`matched`/`ambiguous`/`unmatched`）判定条件与候选条目排序/数量上限；  
  2. **匹配不确定时的用户选择与绑定持久化**：`reuploadId` 与 `AnalysisTask`/`OriginalFile`/目标 `KnowledgeEntry` 的持久化关联方式（现有 DDL 无对应关联字段/表，不能默认新增字段）；`POST /material/reuploads/{reuploadId}/target` 的状态前置、幂等、重复选择/已被处理后的行为；  
  3. **知识点更新映射规则**：重新分析产生的新知识点如何与既有 `KnowledgePoint` 对应（标题/顺序/ID 匹配），何时创建新知识点/新版本/删除或保留旧知识点；  
  4. **旧评估/掌握度适用性**：当前 M1 尚未实现评估模块与 `knowledge_mastery` 业务，实质变化后“旧评估保留并标记适用性”当前没有明确数据落点与接口形态；  
  5. **依赖重分析与计划提议**：受影响依赖如何重新分析、新增依赖如何进入 pending、计划调整提议如何生成与关联到 `planning` 现有 `AdaptationProposal`（依赖→计划提议联动本身亦未实现，见第 6.4 节）；  
  6. **失败/冲突场景**：分析失败、上传重复、目标条目已删除/归档、版本并发更新等响应契约。  
- 上述缺口并非“开发者擅自遗漏”，而是任务 T117 明确的前置设计确认；但当前仓库尚无对应设计确认文档，故 T117 不能开工。

### 5.2 是否影响 AC-25 完整验收

- **是，直接阻塞。** `spec.md` AC-25（`spec.md:2759`）要求“用户将修改后的内容重新上传 → 系统经分析后修改对应知识点；导出文件本身不构成回写通道”。当前生产代码无 `/material/reuploads` 及其目标选择流程（`backend/src/main/java` 下 grep `reuploads` 无匹配），仅 `MaterialService` 的上传幂等（同文件名/请求幂等返回既有任务的 `duplicate` 标记）不等于 AC-25；因此 AC-25 未实现、未验证，T116 先红用例 2 项失败，不能通过。  
- M1→M2 门禁（`tasks.md:318`）明确要求 “AC-25 直接测试与实现（T116/T117）完成并留存证据”，故 M1→M2 门禁**不通过**。

### 5.3 T116 当前状态是否准确

- 准确：`tasks.md` 中 T116 仍为 `[ ]`（未完成），执行记录说明已编写先红用例、因 T117 前置缺失而 `@Disabled` 暂存；`ReuploadCorrectionTest.java:30-31` 确实存在 `@Disabled`，全量日志显示该类 3 项 `Skipped: 3`，报告将 `Tests run: 125` 与 `Skipped: 3` 如实披露，**没有将 3 项 skipped 计入通过**，也没有将 T116 标记为完成。  
- 需注意：当前“全量测试 BUILD SUCCESS”包含 3 项 skipped，不能作为 AC-25 或 T116 已具备通过证据；任务状态与报告结论一致但整体正式验收仍不能通过。

### 5.4 T117 未开始是否符合任务依赖

- 符合。T117 的开工前置条件（`tasks.md:301`）包括：匹配算法及匹配不确定时的用户选择规则完成设计确认；知识版本更新/旧评估保留/依赖重新分析/计划提议处理规则明确；相关 API/DTO/持久化关联设计核验并落文；不得仅因 T116 测试完成自动启动。当前设计确认文档缺失且 `plan.md#4.6.2` 明确保留设计细节，T117 保持 `[ ]` 是合规的熔断/等待状态，不是遗漏。  
- 未发现生产代码提前实现 AC-25（无 `reuploads` 路由/服务/DTO，也无新增字段/表）；`ReuploadCorrectionTest` 属于测试先行占位，且因 `@Disabled` 不影响构建。

### 5.5 是否需要先补充设计决策，再恢复 T116 测试，最后实施 T117

- **建议顺序（不得由开发者自行裁决业务规则）**：  
  1. 项目所有者/设计责任人确认并落文 AC-25 设计决策（匹配算法与判定阈值、候选返回规则、目标选择与持久化关联、知识点映射/版本策略、旧评估/掌握度保留策略、依赖重分析与计划提议、失败/冲突响应）；  
  2. 依据确认后的设计可能需同步修订 `plan.md`/`spec.md`（如需新字段/新 API 契约/表结构，必须按治理流程先更新权威文档并重新签核；不得由实现阶段擅自加字段/表）；  
  3. 依据确认后的设计复核/调整 T116 先红用例（当前用例部分字段/行为契约基于 plan 4.2/4.3，需与实际设计对齐），恢复 `@Disabled` 并实现 T117；  
  4. T117 完成后运行 T116 全绿，执行 AC-25 端到端/失败场景验证并更新 `tasks.md` 证据与矩阵；  
  5. 任何涉及 DDL 的新增字段/表必须先走 DDL 门禁，不得绕过。

---

## 6. 其他遗留问题专项分析

### 6.1 知识生命周期 AC-172～177

- **需求要求**：`spec.md` 8.8（`spec.md:2184-2233`）与 AC-172～177（`spec.md:2906-2911`）要求知识点六态（尤其已归档/已废弃）、归档/废弃后不参与新计划/推荐/正式任务生成、恢复需审核确认、保留历史记录、存在下游有效依赖时触发依赖待复核且不得静默解除/替代/虚构替代关系、历史记录不删除。  
- **实际实现核查**：  
  - `backend/src/main/java/com/trellislearn/knowledge/` 无生命周期状态变更接口/服务/测试；grep `lifecycle`/`已归档`/`已废弃` 仅见查询投影字段（`KnowledgeMapper.java`、`KnowledgeService.java`、`KnowledgeDtos.java`）；  
  - 仅在计划查询中排除归档/废弃点：`PlanningMapper.java:123` 的 `listPointsForPlan` 包含 `p.lifecycle_status NOT IN ('已归档', '已废弃')`；但系统没有把知识点转为归档/废弃、恢复审核、依赖待复核/依赖复核记录、历史审计的路径；  
  - 无对应自动化测试（`DependencyGovernanceApiTest`、`KnowledgeFlowApiTest` 均未覆盖 AC-172～177；`M1-execution-report.md:59` 与 T026/T027 记录均承认缺口）。  
- **归属判定**：  
  - `tasks.md:130-131` 将 AC-172～177 直接列在 M1 的 T026/T027 标签；T026 任务正文明确包含“编写……影响分析与生命周期”测试；因此它们属于 **M1 计划内未完成事项**，而 T026/T027 却标记 `[x]`，任务状态与完成判据不一致；  
  - 同时 `tasks.md:164-165` 的 M4 任务 T045/T046 也标签 AC-172～177（实现完整归档/回收站/彻底删除/依赖复核/墓碑流程）；但 M4 承接完整治理流程不能自动豁免 M1 T026/T027 已承诺的 AC-172～177 验收；  
  - **判定建议**：当前应归为 **M1 未完成事项**（首选判定）；若项目所有者认为 AC-172～177 完整实现应统一延后至 M4，则必须先由人类裁决调整 M1 任务范围/标签并同步权威文档，再重评 M1 门禁；在未裁决前不得将其视为已延期闭环，也不得将 T026/T027 维持为已完成而不加保留。  
- **对门禁影响**：阻塞 M1 正式验收；因 M1→M2 门禁未通过，进而阻塞 M2 启动。

### 6.2 AC-04 重复上传三选项裁决

- **业务定义是否已确认**：已确认。`spec.md` REQ-03（`spec.md:736`）与 AC-04（`spec.md:2738`）明确：检测上传内容与已有条目高度重复时提示用户，并提供“合并到已有条目 / 仍作为新条目 / 取消”三个选项；用户选择前系统不产生任何变更。`plan.md:481` 也给出路由 `/api/v1/knowledge/entries/{id}/duplicate-decision`（POST，`merge/new/cancel`、`target`）。  
- **当前实现与需求/设计一致性**：不一致。  
  - 后端主代码 grep 无 `duplicate-decision`；`MaterialController`/`KnowledgeController` 无重复内容裁决接口；`MaterialService` 仅在上传响应有 `duplicate` 标志（同上传文件幂等返回既有任务，`MaterialService.java:214-229`），不是“新内容与既有条目高度重复”的条目级检测与裁决；  
  - 前端无三选项裁决 UI（grep 无 merge/cancel/duplicate-decision 入口）；  
  - `KnowledgeController` 无 `/knowledge/entries/{id}/duplicate-decision`；无检测算法/阈值实现；  
  - 测试：`KnowledgeFlowApiTest`/`MaterialUploadApiTest` 未覆盖 AC-04，`tasks.md:348` AC 矩阵仍标注 AC-04 “待执行”，虽然 T022/T023 任务行 `[x]` 且记录承认缺口。  
- **影响**：AC-04 明确属于 M1 T022/T023 标签，未实现即阻塞 M1 正式验收，也使 M1→M2 门禁不满足；不是 AC-25 的同一问题（AC-04 是上传重复内容三选项裁决，AC-25 是导出后外部修改重新上传更新原条目）。  
- **不能冒充其他重复能力**：请求幂等（`Idempotency-Key`）和文件重复上传识别不等于 AC-04 条目高度重复裁决；需单独设计/实现（检测算法与阈值尚未在 spec/plan 细化，需设计确认）。

### 6.3 依赖变更自动触发计划调整提议联动

- **业务触发条件**：`spec.md` 8.1.3（`spec.md:1531-1536`）要求依赖关系变化或失效时立即分析受影响知识点、学习顺序和现有计划并生成计划调整提议；只有用户确认后创建新正式计划版本；不得静默修改/删除/替换正在执行的 TodoList；同时 8.1.2 第 6 条、8.1.3 规定确认前不入强制顺序。T026/T027 标签含 AC-21/22 和“受影响计划只产生提议”。  
- **后端实现**：`DependencyService.computeImpact`（`DependencyService.java:383-429`）只返回 `impactedPointRefs`、`impactedEntryRefs`、`paths`；`DependencyService.ImpactSummary` 定义含 `affectedPlanVersionRefs`（`DependencyService.java:81`）但 `computeImpact` 构造时未填充（第 429 行仅三参，第四个列表为空/缺省）；`create`/`revise`/`replace`/`revoke`/`impact` 不调用 `planning` 模块、不创建 `AdaptationProposal`；`planProposalRef` 仅在 `DecisionResult` 等记录字段存在，未实现生成逻辑。  
- **前端提示与处理**：`KnowledgeView.vue` 展示依赖表和待确认候选，但未提示“依赖变更生成计划调整提议/影响计划”；无 TODO/提示跳转。  
- **任务与验收标准**：T026/T027 标签 AC-15～23/43/47/48/51/52，T026/T027 记录明确写“依赖变更触发学习计划调整提议……未完成，当前返回计划引用为空”。`tasks.md` 中 T040/T041（M3）也负责计划调整提议与版本切换；但 M1 的依赖治理“受影响计划只产生提议”没有证据。  
- **自动化测试与集成验证**：`DependencyGovernanceApiTest` 未验证依赖变更生成计划提议；`PlanningApiTest` 只验证显式 `POST /planning/proposals` 创建与 accept/reject/defer，未联动依赖变更。  
- **结论**：**尚未实现（仅完成影响分析的知识点/条目/路径子集）**；存在任务状态与完成判据不一致，阻塞 M1 正式验收与 M1→M2 门禁（若确认 M1 应包含该联动）。需注意：在 M3 实现自动规划引擎前，至少要明确“依赖变更事务内/后生成 proposal 的触发方式、幂等与失败语义、前端提示”；当前无代码。

### 6.4 其他审查发现

- **`tasks.md` 状态/矩阵同步**：文首仍写“仅 M0 授权，M1+ 全部 `[ ]`”，与逐行 30 个 `[x]` 冲突；AC 矩阵中 AC-04、AC-24、AC-25、AC-172～177 仍为“待执行；须补测试用例标识与证据”（`tasks.md:348/368/369/516-521`），而 T114/T115、T105 等已勾选且证据存在；证据追踪列未同步更新。  
- **Q-04 C 分支**：`InvocationVerificationService.java:223-235` 固定保持调用原 `status`；请求 DTO `VerificationRequest` 仅有 `outcome/actualTokens/evidenceRef/reason/confirmation`，无表示“执行结果证据支持成功或失败”的字段，因此无法覆盖“仅在执行结果有证据支持时更新执行状态”的分支；现有测试只断言 `status=running`、`usageTruthStatus=unavailable`、不释放、不写 usage。  
- **Q-04 Owner 判定配置**：`InvocationVerificationService` 使用 `@Value("${trellis.auth.owner-username:owner}")` 与 session username 比较（`:51-58`、`:328-334`），`application.yml` 未显式配置 `owner-username`；`AuthService.initialize` 允许任意用户名初始化 Owner。若部署初始化使用非 `owner` 用户名，合法 Owner 调用 Q-04 接口会被 403 拒绝；测试通过 SQL 改名模拟非 Owner 也依赖该假设。  
- **T109 并发测试缺失**：`InvocationVerificationApiTest` 无并发/多线程调用（文件 grep 无 `ExecutorService`/线程工具），尽管任务 T109 验证要求“重复提交与并发提交测试”。当前“重复核查幂等”仅顺序重复请求验证；数据库行锁下的并发竞争（尤其 MySQL REPEATABLE READ 快照可见性、审计查询与事务冲突）没有测试证据；代码上 `findInvocationByRequestIdForUpdate` 加锁逻辑看似正确，但“源码实现”不能替代集成并发验证。  
- **AC-21 自动触发**：`PlanningService.createReorderProposal` 需手工调用 `POST /planning/proposals` 并传入 `reason/fromDate`；未实现“系统基于今日学习记录自动提出重排提议”的触发（`M1-execution-report.md:49`、任务记录承认“未实现由历史记录自动触发重算提议”）；`PlanningApiTest:411-505` 在测试中显式调用创建提议，验证了 accept/reject/defer 与手动调整保护，但未验证自动触发。  
- **AC-20 检测规则**：`PlanningService.contentIndicatesCompletion` 使用关键词列表（“已学完/学完了/完成/掌握了/看完…”）判断自由输入是否表明完成；该检测口径未在 spec/plan 约定，可能产生误判/漏判；测试仅用固定关键词“这一节我已经学完了”验证等待裁决；属于实现选择而非权威规则，应记录为限制或后续确认。  
- **测试先行偏差**：`tasks.md` 任务记录承认 T022/T023、T026/T027、T028/T030、T105/T106、T114/T115 等测试与实现同批交付（先红证据缺失，除 T014/T116 等有 `*-red-tests.log`）；`constitution.md` 第 3 条与 `AGENTS.md` 第 4 条要求新功能先写失败测试，偏差已记录但未改变流程风险。  
- **E2E 可复现性**：`frontend/playwright.config.ts` 未配置 `webServer`；测试不负责建库/清库；`m1-main-flow.spec.ts` 在已有数据的数据库上重跑会因 `data-entry-id` 数量断言/条目标题重复失败（需人工先重建 `trellislearn_m1_e2e`/清库并重启后端、前端）；该环境前置仅在测试注释中说明，未脚本化，影响 CI 复现（不建议把当前 1/1 结果外推为自动可重复 CI E2E）。  
- **前端 lint**：438 warnings（`vue/max-attributes-per-line` 244、`vue/singleline-html-element-content-newline` 172、`vue/html-self-closing` 22），0 errors；不阻塞当前验收但建议后续格式化/规则配置。  
- **前序批次未重验部分**：本审查仅核对已有 `docs/evidence/m1/T014-T017-identity.md`、`T018-T021-material-ai.md`、`T022-T027-knowledge.md` 与全量日志类级结果；未对前序批次代码逐行重做全面审计，相关结论基于现有证据存在且一致；若需对 T014～T027 做代码级二次审查需另行执行。

---

## 7. 测试证据完整性检查

| 证据项 | 路径 | 核查结果 | 完整性/限制 |
|---|---|---|---|
| 后端全量测试汇总 | `docs/evidence/m1/M1-full-backend-tests.log` | 存在，111,397 字节；汇总 125 run / 0 fail / 0 error / 3 skipped，BUILD SUCCESS；24 个类逐项结果核对相加 125 | 日志为原始 Maven 输出；3 项 skipped 明确来自 `ReuploadCorrectionTest`（T116）；该日志不是本轮重跑所得 |
| 后端各测试类报告 | `docs/evidence/m1/com.trellislearn.*.txt`（含 Planning/Workspace/InvocationVerification/DependencyConfidence/DependencyRevocation） | 存在；各类计数与全量日志一致（如 Planning 7、Workspace 3、Invocation 6、DependencyConfidence 1、DependencyRevocation 3） | Surefire 摘要报告存在；不含外部模型/生产环境验证 |
| T116 先红日志 | `docs/evidence/m1/T116-red-tests.log` | 存在，42,509 字节；`Tests run: 3, Failures: 2, Errors: 0, Skipped: 0`，`BUILD FAILURE`；失败点 `/api/v1/material/reuploads` 404 | 是历史红测原始输出；当前测试类已被 `@Disabled`，未重新执行 |
| 前序批次证据摘要/日志 | `T014-T017-identity.md`、`T014-red-tests.log`、`T015-auth-tests.log`、`T017-recovery-tests.log`、`T018-T021-material-ai.md`、`T018-T021-run.log`、`T020-run.log`、`T021-quota-run.log`、`T022-T027-knowledge.md`、`T022-T027-run.log` | 文件均存在；摘要自述的测试类与全量日志通过结果一致 | 本轮未重跑/未逐行复算其原始 JUnit XML；部分证据为摘要 md + Maven 日志，属“现有证据可读”而非本轮独立复测 |
| 前端 typecheck | `docs/evidence/m1/T029-frontend-typecheck.log` | 存在，336 字节；内容为 PowerShell 包装 `$ vue-tsc --noEmit`，无 TS 诊断输出 | 日志未记录 shell 退出码；执行记录称 exit 0；建议后续日志显式输出 `$LASTEXITCODE` |
| 前端 lint | `docs/evidence/m1/T029-frontend-lint.log` | 存在，60,645 字节；原文含 `✖ 438 problems (0 errors, 438 warnings)`；规则分类全部 `vue/*` 格式规则 | 0 errors 已核实；438 style warnings 为事实限制 |
| 前端 Vitest | `docs/evidence/m1/T028-T106-T114-frontend-vitest.log` | 存在，1,273 字节；`Test Files 5 passed (5)`、`Tests 17 passed (17)`；各文件通过数明确 | 测试为组件/单测（mock API），非真实浏览器集成；`T032` E2E 另行覆盖 |
| 前端 build | `docs/evidence/m1/T029-frontend-build.log` | 存在，910 字节；`✓ 90 modules transformed`、`✓ built in 1.62s` | 构建成功记录存在；同 typecheck，未显式记录退出码 |
| E2E 日志 | `docs/evidence/m1/T032-e2e-run.log` | 存在，199 字节；`1 passed (10.1s)`，`m1-main-flow.spec.ts:77` 1 test | 仅 1 条主链路；假模型；依赖人工前置环境；无自动 CI 证据 |
| E2E 截图 | `docs/evidence/m1/T032-e2e-main-flow.png` | 存在，32,067 字节；已实际打开查看，显示七导航/工作台/今日任务/进度 50%（1/2）/最近记录 | 反映运行结果页面；不能证明真实模型或生产环境；未做安全/视觉逐像素审计 |
| 执行报告 | `docs/evidence/m1/M1-execution-report.md` | 存在，10,361 字节；测试数量与主要证据对应；明确声明 AC-25/生命周期/AC-04 缺口和 M1→M2 未整体通过 | 其“M1 计划内任务完成”相关自述偏宽（各 `[x]` 任务中仍有部分未闭合）；本报告做了独立纠正 |

**证据完整性结论**：所有报告引用的关键日志/截图文件均实际存在且关键数字与原始输出一致；未发现伪造通过数或将 skipped 计入通过的情况。但前端 typecheck/build 日志未携带退出码，前序批次未全部保留逐用例完整原始 surefire XML（但摘要/日志/全量类级结果可交叉印证）；T116 证据为“红测日志 + 当前禁用状态”，不能作为 AC-25 通过证据。所有未独立复核项按“既有证据核查/未重跑”标注。

---

## 8. 发现问题及风险分级

> 说明：以下问题均为只读审查记录，不直接修复；未发现需要判为 P0 的已证实核心数据错误/安全漏洞（安全底线测试如密钥不泄露、未认证拒绝、Q-06 外键、回滚等均有证据）。以下按严重度列出。

| 编号 | 级别 | 问题描述 | 对应 AC / 任务 ID | 涉及文件 / 章节 / 代码位置 | 当前证据 | 风险与影响 | 建议处理方式 | 阻塞 M1 验收？ | 阻塞 M2 启动？ |
|---|---|---|---|---|---|---|---|---|---|
| ISS-01 | **P1** | AC-25 重新上传修正未设计确认、未实现；T117 合法保持未开始，T116 先红用例被 `@Disabled` 暂存，3 项 skipped | AC-25；T116、T117 | `plan.md#4.6.2`（`plan.md:678-683`）、`spec.md#8.1.6`（`:1559-1564`）、`tasks.md:300-301`、`ReuploadCorrectionTest.java:30-31/96/114/154`、`backend/src/main/java` 无 `reuploads` 实现 | `T116-red-tests.log` 1 通过/2 失败；全量日志该类 Skipped 3；无 `/material/reuploads` 路由 | AC-25 完全不可用；M1→M2 门禁明确要求 AC-25 完成；若直接开始 M2 将带着未关闭设计/验收项 | 项目所有者确认匹配算法、目标选择/持久化、版本更新、旧评估、依赖重分析、计划提议等设计并落文；再恢复 T116、实现 T117、补全失败场景与证据 | **是** | **是**（门禁明确项） |
| ISS-02 | **P1** | AC-04 重复内容提示与“合并/仍作为新条目/取消”三选项裁决未实现；仅有上传文件幂等 `duplicate` 标志；T022/T023 却标记 `[x]` | AC-04；T022、T023 | `spec.md` REQ-03（`:736`）、AC-04（`:2738`）；`plan.md:481` 路由；`MaterialService.java:214-229`；`KnowledgeController.java` 无 `duplicate-decision`；前端无裁决 UI；`tasks.md:126-127/348` | grep 无 `duplicate-decision`/merge 裁决；`KnowledgeFlowApiTest`/`MaterialUploadApiTest` 无 AC-04 测试；任务记录承认缺口；AC 矩阵仍“待执行” | 违反明确确认业务规则；重复条目可能无序产生；M1 AC 证据不完整；任务状态不准确 | 先由人类确认重复检测算法/阈值与裁决持久化设计（不编造规则）；补后端检测/裁决接口、前端三选项 UI、测试；同步修正任务状态/矩阵 | **是** | **是**（M1 门禁未闭合） |
| ISS-03 | **P1** | 知识点生命周期 AC-172～177（归档/废弃/恢复审核/依赖待复核/历史保留）未实现、未测试；仅计划查询过滤归档/废弃状态；T026/T027 标记 `[x]` 与 AC 标签不符 | AC-172～177；T026、T027（另有 T045/T046 M4） | `spec.md##8.8`（`:2184-2233`）；`PlanningMapper.java:123`（仅过滤）；`knowledge` 服务无生命周期流转接口；`tasks.md:130-131/516-521` | grep 仅有查询字段/过滤；无生命周期测试；M1 报告与任务记录承认缺口 | 知识点无法归档/废弃/恢复；依赖待复核与审计缺失；M1 AC 验收缺失；状态标记误导评审 | 人类裁决 M1 范围（补齐实现或正式调整任务标签并同步文档）；实现归档/废弃/恢复/依赖复核/历史记录并补测试；不得以未来 M4 自动豁免 | **是** | **是**（M1 门禁未闭合） |
| ISS-04 | **P1** | 依赖变更后未自动生成计划调整提议；影响分析仅返回知识点/条目/路径，`affectedPlanVersionRefs` 未填充，无 `planProposalRef` 联动，无前端提示/集成测试 | AC-21/22、Spec 8.1.3；T026、T027（T030/T031 关联） | `spec.md#8.1.3`（`:1531-1536`）；`DependencyService.java:81/383-429`；`PlanningService.createReorderProposal`（显式接口）；`KnowledgeView.vue` | `ImpactSummary` 构造仅三参；任务记录 T027 承认“计划引用为空”；测试无依赖→proposal 断言 | 依赖变更不能按要求提出调整建议；用户需手工创建；M1 依赖治理任务完成判据未闭合 | 确认依赖变更触发时机/事务边界/幂等与前端交互；在 `planning` 集成生成 pending proposal（不自动改 active）并补集成测试 | **是** | **是**（M1 门禁未闭合） |
| ISS-05 | **P1** | T109 缺并发核查测试：仅有顺序重复核查幂等测试，无并发线程竞争下的幂等/账本/审计验证；任务验证要求明确“重复提交与并发提交测试” | AC-81；T109 | `tasks.md:263`；`InvocationVerificationApiTest.java:108/209/253/314/352/383`（无并发工具/线程） | 测试文件无 `ExecutorService`/并发方法；报告称 T109 已完成 | 并发场景下行锁/事务快照/重复结算风险无集成证据；T109 完成状态缺乏必要验证 | 增加并发核查集成测试（同 requestId 多线程同/异 outcome、断言单一账本/审计与 200 幂等/409 冲突）并更新证据 | **是**（T109 验收） | **否**（独立测试缺口，但 M1 门禁已因 ISS-01/02/03/04 不通过） |
| ISS-06 | **P1** | Q-04 结论 C 未实现“有证据支持时更新执行状态”条件分支：实现固定保持原 `status`，请求 DTO 无执行结果证据字段，现有测试仅覆盖保持 `running` | AC-81；T107（Spec 8.12.3.1） | `spec.md#8.12.3.1`（`:2569-2572`）；`tasks.md:261`；`InvocationVerificationService.java:223-235`；`SettingsAiController.java` 的 `VerificationRequest`；`InvocationVerificationApiTest.java:253` | 代码 `updateInvocationResult(..., invocation.status(), ...)`；测试只断言 usage=unavailable/不释放 | 不违反“不得置成功/不释放”的底线，但 T107 完成判据字面未闭合；若审计期望 C 在有结果证据时更新 succeeded/failed，当前无能力且无测试 | 先明确“执行结果证据”由何字段/依据表达，再决定补充请求字段与状态更新逻辑/测试，或由人类确认 C 仅表示执行已发生且保持未终结并同步任务判据 | **是**（完成判据未闭合） | **否**（安全底线未破坏，但受整体 M1 门禁限制） |
| ISS-07 | **P2** | Q-04 Owner 判定耦合于默认用户名 `owner`：`@Value("${trellis.auth.owner-username:owner}")`，但 `AuthService.initialize` 允许任意用户名且 `application.yml` 未显式配置 `owner-username`；审计 actor 固定 `owner` | AC-81、AC-185；T105～T110 | `InvocationVerificationService.java:51-58/328-334`；`AuthService.java` initialize；`application.yml` | 代码核查；测试仅在 username=`owner` 并通过 SQL 改名模拟非 Owner | 若生产部署 Owner 用户名非 `owner`，合法 Owner 访问 Q-04 将被 403，且审计 actor 与实际用户名不一致；属于配置/身份映射风险 | 方案需人类确认：以 Owner 账户/角色而非硬编码用户名判权，或在部署配置/初始化中强制/同步 owner username 并记录文档；补自定义用户名权限测试 | **否**（在测试配置下通过，但部署配置未验证） | **否**（但应在后续修复/配置明确） |
| ISS-08 | **P2** | `tasks.md` 文档状态不同步：文首仍写 M1 未授权/全部 `[ ]`；AC 追溯矩阵 AC-04/24/25/172～177 仍标“待执行”；T022/T023/T026/T027 以 `[x]` 掩盖已记录缺口；T107/T109 判据未闭合却标记 `[x]` | 治理/全部 M1 任务；AC-04/24/25/172～177 | `tasks.md:9`（文首）、`:126-127/130-131`、`:259-264`、`:348/368-369/516-521` | 对比逐行状态与 AC 矩阵/头尾文本 | 任务状态和追溯矩阵不可信，后续阶段/CI 审计会误判；违反文档同步/真理原则 | 由授权人员统一修正任务头、状态、执行记录和 AC 矩阵；对部分完成项改为准确状态/记录未闭合项及证据 | **否**（文档治理问题不改变代码事实，但会阻碍正式验收审计） | **否**（但会削弱门禁证据可信度） |
| ISS-09 | **P2** | AC-21 计划调整提议未绑定“基于今日学习记录自动触发”；当前仅 `POST /planning/proposals` 显式创建，需人工传 reason/fromDate；测试只验证显式创建后的处理行为 | AC-21；T030、T031（关联 T040/T041 M3） | `spec.md#8.4.7`、AC-21（`:2755`）；`PlanningService.createReorderProposal`；`PlanningApiTest.java:411-505`；`M1-execution-report.md:49` | 代码核查；任务记录承认“未实现由历史记录自动触发重算提议”；测试无自动触发断言 | AC-21 前半段触发条件未实现/未验证；用户无法得到系统主动推荐；与“系统应基于今日记录提出重排”存在差距 | 明确是 M1 必须还是 M3 规划引擎范围（文档同步）；若 M1 保留，补充基于今日学习记录/任务状态的确定性触发规则与集成测试；不得编造未确认算法 | **否**（若 M1 范围认定仅显式提议；需人类裁决） | **否**（非门禁硬条件，但范围不清） |
| ISS-10 | **P2** | AC-20 矛盾检测采用未文档化的关键词启发式（“已学完/完成/掌握/看完”等），可能误判/漏判；仅测固定短语 | AC-20；T030、T031 | `spec.md#8.4.1`/AC-20（`:2754`）；`PlanningService.contentIndicatesCompletion`；`PlanningApiTest.java:362-410` | 代码与测试核查 | 误判会导致等待裁决流程不稳定；漏判会导致未勾选但已学完不提示；缺少规则依据 | 记录为已知实现假设；由人类确认是否需要更明确判定规则/扩展关键词/明确“仅提示等待裁决”，补边界测试 | **否** | **否** |
| ISS-11 | **P2** | 若干任务测试与实现同批交付，缺少严格“先红”证据（T022/T023/T026/T027/T028/T030/T105/T106/T114/T115）；TDD 偏差已记录在 tasks，但不符合宪法/AGENTS 的先证后码要求 | 治理；多任务 | `.codebuddy/rules/constitution.md` 第 3 条、`AGENTS.md` 第 4 条；各任务记录 | `tasks.md` 任务行自述“测试与实现同批”；除 T014/T116 等外无对应 red 日志 | 测试可能后验贴合实现，降低测试独立性；评审无法证明失败先行 | 后续任务严格先红后绿并保留 red 日志；本轮不等同于伪造已通过；正式验收中记为过程缺陷 | **否**（过程缺陷，已有测试覆盖缓解） | **否** |
| ISS-12 | **P2/P3** | E2E 依赖人工准备：需专用空库、人工启动后端/前端，`playwright.config.ts` 无 `webServer`/DB 初始化；非空库重跑会失败；仅假模型单主链路，无跨浏览器/真实模型验证 | AC-25 之外的 M1 E2E；T032 | `frontend/playwright.config.ts`；`frontend/tests/e2e/m1-main-flow.spec.ts:77`；`T032-e2e-run.log` | 配置/测试源码核查；日志仅 1 条；测试注释说明前置 | CI/回归复现困难；容易被误当生产/真实模型证据；失败会在干净环境外出现假阳性/假阴性 | 增加可重复的 E2E 启动/建库/清理脚本或 Playwright `webServer`；显式 CI 标识 fake model；补充失败场景 E2E（可选） | **否** | **否** |
| ISS-13 | **P3** | 前端 lint 存在 438 warnings（全部 vue 格式类：244/172/22），0 errors | 工程质量 | `docs/evidence/m1/T029-frontend-lint.log` | 原始 lint 输出统计 | 噪声掩盖新警告，影响后续评审；不阻塞功能 | 统一格式化/调整 ESLint 规则或修复格式；后续 CI 设告警门限需谨慎 | **否** | **否** |
| ISS-14 | **P3** | 前序批次（T014～T027、T103/T104）本轮只核对摘要/类级日志，未逐用例重跑/逐行代码复审；部分证据为 md 摘要+Maven 日志，surefire 原文仅在部分类 | 审查完整性 | `docs/evidence/m1/` | 文件存在性与类级日志一致 | 前序批次的潜在缺陷可能未被本审查发现 | 若需要更强正式验收，补充对前序批次逐测试报告/代码抽查与可复现执行记录 | **否**（已有证据支持；风险声明） | **否** |

> 补充说明：未发现任何“假模型 E2E 通过被报告为真实模型/生产通过”的虚假陈述——`M1-execution-report.md` 与 `T032` 测试注释均明确假模型回环环境；本报告仅将“不能证明真实模型/生产”作为证据边界记录，不列为问题。

---

## 9. M1 正式验收判定

### A. M1 计划内实施工作完成情况

**结论：部分完成。**

判断依据：

1. M1 任务清单共 32 项（T014～T032、T103～T110、T113～T117）；逐行状态 30 项 `[x]`、2 项 `[ ]`（T116、T117）。  
2. 其中至少以下已 `[x]` 任务存在明确未闭合判据：  
   - T022/T023：AC-04 重复上传三选项裁决未实现（`tasks.md:126-127/348`）；  
   - T026/T027：AC-172～177 生命周期未实现、依赖变更→计划调整提议联动未实现（`tasks.md:130-131`、`DependencyService.java:429`）；  
   - T107：C 结论“有证据才更新 status”条件分支未闭合（`InvocationVerificationService.java:223-235`）；  
   - T109：缺 `tasks.md:263` 明确要求的并发提交测试；  
   - T030/T031 关联的 AC-21 自动提议触发未实现/未验证。  
3. 其余工作（认证、资料/AI 基础、聚类/分支/内容单元、知识依赖两态/Q-01/Q-06、工作台/导航、基础计划与完成率/Todo、Q-04 主体实现/测试、AC-24 展示、M1 主链路 E2E）有实际实现与测试/证据支持，且后端 122 项实际执行测试通过、前端 17 项 Vitest 与 build 通过、E2E 1/1 通过。  
4. 因此：**不能判定为“完成”，也不能判定为“未完成”；准确结论为“部分完成”。** 且 `tasks.md` 中部分 `[x]` 状态与实际完成程度不一致（ISS-08）。

### B. M1 正式验收

**结论：不通过。**

判断依据（需求/设计/实施/测试四层）：

- **需求覆盖不完整**：AC-25（`spec.md:2759`）完全未实现；AC-04（`:2738`）未实现；AC-172～177（`:2906-2911`）未实现；Spec 8.1.3 依赖变更→计划提议未实现；T107 C 边界与 T109 并发验证未闭合。  
- **设计/文档治理未闭环**：AC-25 缺少设计确认；`tasks.md` 文首/AC 矩阵与逐行状态不一致；部分任务 `[x]` 与任务正文/完成判据矛盾，无法作为正式验收的可靠基线。  
- **实施与测试证据**：核心工作实现质量与自动化证据较强（见第 3、4 节），但“已通过项存在”不能替代“未覆盖 AC/未闭合判据”；正式验收要求所有 M1 验收项有相符证据，当前不满足。  
- **E2E 证据仅为假模型定向主链路**，不构成真实模型/生产验证；不据此扩大验收结论。  

因此正式验收不能给“有条件通过”（有条件通过会掩盖明确未完成 AC 与任务状态失真）；应判定 **不通过**，待缺口处理与文档同步后重新申请验收。

### C. M1→M2 准入条件

**结论：不通过。**

依据 `tasks.md:318` M1→M2 门禁与任务前置条件：

1. “Plan 7.1 M1 对应 AC 与端到端主链路有证据”不满足：AC-25、AC-04、AC-172～177、依赖→计划提议等缺失证据；E2E 只覆盖部分主链路且为假模型定向测试。  
2. “AC-24 直接测试与实现（T114/T115）完成并留存证据”满足（`DependencyConfidenceDisplayTest` + `dependency-display.spec.ts` 3/3 + 日志）。  
3. “AC-25 直接测试与实现（T116/T117）完成并留存证据”明确不满足：T116 测试 `@Disabled` 且红测未转绿，T117 未开始，设计确认缺失。  
4. “缓冲区/依赖/计划硬约束无违规”在已测范围内未发现违规（证据存在），但不能抵消上述硬门禁未满足。  
5. M2 所需前置设计决策尚未关闭：AC-25 设计、AC-04 重复检测/裁决设计、AC-172～177 生命周期归属/范围裁决、依赖变更→计划提议设计；需先由人类裁决并落文。  

因此 **M1→M2 门禁不通过，不应进入 M2**。不得因 M1 大部分已完成而放行。

---

## 10. 建议的后续处理顺序

> 以下仅为审查建议，不修改任何文件/代码；需等待项目所有者批准后另立执行任务。

1. **人类范围/设计裁决（最高优先，不进入实现）**：  
   - AC-25：按 `plan.md#4.6.2` 前置，完成匹配算法/阈值、目标选择与持久化关联、知识点映射与版本策略、旧评估保留、依赖重分析与计划提议、失败/冲突契约设计确认并落文；  
   - AC-04：确认重复检测判定规则/阈值、重复裁决持久化与三选项交互设计；  
   - AC-172～177：明确是 M1 补充实现还是正式调整 M1 范围到 M4，并同步 `tasks.md`/`plan.md`/`spec`（如涉及）；  
   - 依赖变更→计划调整提议：确认触发条件/事务边界/前端提示与验收归属；  
   - T107 C 判据与 T109 并发测试口径；  
   - Owner 身份配置规范（`trellis.auth.owner-username` 或角色模型）。  
2. **文档同步（由授权人员）**：修正 `tasks.md` 文首状态、AC 矩阵状态、部分任务 `[x]`/记录、证据引用；若设计变更需更新 `plan.md`/`spec.md` 并按治理流程重新签核；不得由实现者擅自改权威文档。  
3. **补齐阻塞项实现与测试（按依赖顺序）**：  
   - 恢复 T116 用例并实现 T117（在 AC-25 设计确认后）；  
   - 实现 AC-04 重复检测/裁决与测试；  
   - 实现或正式调整 AC-172～177 生命周期/依赖复核；  
   - 实现依赖变更→计划调整提议联动与前端提示；  
   - 闭合 T107 C 分支并补 T109 并发核查测试；  
   - 确认/处理 AC-21 自动提议、AC-20 启发式规则边界。  
4. **回归与证据重建**：重新运行后端全量测试、前端 typecheck/lint/test/build、扩展 E2E（含失败场景/可复现启动脚本），保留原始日志与退出码；更新证据目录与报告。  
5. **重新执行门禁审查**：按本报告同一标准复核 AC 覆盖、任务状态一致性、测试证据真实性；只有所有 M1 验收项与 M1→M2 硬门禁满足后，才讨论进入 M2。  
6. **非阻塞项后续处理**：前端 lint 格式化、E2E CI 化、前序批次逐用例证据补强。

---

## 11. 最终审查结论

- **M1 计划内实施工作：部分完成。** 大部分 M1 任务有实际实现、自动化测试与原始证据（后端 122 项执行通过、前端 17 项通过、E2E 1/1 通过），但 `T116`/`T117` 未完成/未开始，且 AC-04、AC-172～177、依赖变更→计划调整提议、T107 C 判据、T109 并发验证存在明确未闭合项；部分任务 `[x]` 状态与实际完成程度不一致（ISS-01～06、ISS-08）。  
- **M1 正式验收：不通过。** 存在多个 P1 缺口与任务完成判据/验收标准不一致，交付报告自身也承认 M1→M2 门禁未整体通过；不能以“大部分任务已完成”替代完整验收。  
- **M1→M2 门禁：不通过。** 明确硬门禁 AC-25（T116/T117）未完成且设计前置缺失，M1 对应 AC（AC-04、AC-172～177 等）证据不完整，相关设计决策未关闭；不得启动 M2。

> 本轮审查输出仅为本报告；未修改任何其他文件、未执行修复、未进入 M2、未执行 Git 操作。建议项目所有者审阅本报告并明确下一步裁决后，再决定是否启动后续工作。
