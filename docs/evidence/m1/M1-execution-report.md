# TrellisLearn M1 执行报告（2026-12-18）

> 依据：`constitution.md` v3.2、`AGENTS.md` v3.2、`spec.md` v0.9.8、`db-design.md`（2026-12-16 定稿签核版）、`plan.md` v0.13、`tasks.md` v0.3。  
> 范围：仅执行 M1（`T014`～`T032`、`T103`～`T110`、`T113`、`T114`～`T117`）；未进入 M2+，未部署/上线，未推送代码到公开仓库。

## 1. 交付概览

| 批次 | 任务 | 状态 | 主要交付 |
|---|---|---|---|
| 1 | T014～T017 | 已完成（前序批次） | Owner 认证/会话/CSRF/限速/TOTP/恢复、认证恢复设计文档 |
| 2 | T018～T021 | 已完成（前序批次） | 资料上传与异步分析、AI 模型配置/用途映射/配额账本/统一模型网关 |
| 3 | T022～T027、T103～T104 | 已完成（前序批次） | 知识抽取与缓冲区、确定性聚类/分支提议、图谱/页面/导出、依赖两态治理、Q-01 同端点重建 |
| 4 | T028～T031 | 已完成（本批次） | 学习工作台只读聚合与七入口导航、基础学习计划/任务六态/执行标记/每日学习记录/双完成率/调整提议、TodoList、前端页面与统一 API Client |
| 5 | T105～T110、T113 | 已完成（本批次） | Q-04 Owner 人工核查后端+前端+对账/权限/回滚测试；Q-06 撤销事务集成测试与失败回滚 |
| 5 | T114～T115 | 已完成（本批次） | AC-24 依赖置信度/依据/来源层级/状态展示（后端契约 + 前端列表/图谱/候选确认） |
| 5 | T116 | 未完成（阻塞） | 已编写 AC-25 先红用例并留存红测日志；因 T117 设计前置未满足未转绿，`@Disabled` 暂存 |
| 5 | T117 | 未开始（设计前置缺失） | 仓库无匹配算法/持久化关联等设计确认文档，按任务前置条件保持 [ ] |
| 6 | T032 | 已完成（定向 E2E） | Playwright 单主链路（真实后端 + 真实 MySQL 8.0.43 + 本机回环假模型）通过 |

## 2. 测试与验证证据

### 2.1 后端（真实 MySQL 8.0.43，无 H2）

- 全量定向测试：`backend/` 执行 `mvnw -B test`，结果 `Tests run: 125, Failures: 0, Errors: 0, Skipped: 3`、`BUILD SUCCESS`；3 项 skipped 为 T116 `ReuploadCorrectionTest` 被 `@Disabled` 暂存的红测用例。
  - 日志：`docs/evidence/m1/M1-full-backend-tests.log`
- 本批次新增/关键测试：
  - `PlanningApiTest` 7/7：计划草案/确认/版本切换、依赖约束（AC-16/17/18）、任务六态与执行标记、手动调整保护（AC-22）、双完成率与历史回放（AC-165～171）、每日学习记录/矛盾裁决（AC-19/20）、提议 accept/reject/defer（AC-21/39/40）、TodoList/模式解释。证据：`docs/evidence/m1/com.trellislearn.planning.PlanningApiTest.txt`
  - `WorkspaceApiTest` 3/3：七入口结构、TodoList 不单独成入口、空态初始化引导、只读聚合不新增数据、模块顺序/显示偏好、未认证 401（AC-185/193～199/201）。证据：`docs/evidence/m1/com.trellislearn.workspace.WorkspaceApiTest.txt`
  - `InvocationVerificationApiTest` 6/6：Q-04 TC-Q04-01～13（列表、A/B/C/D、幂等重放、冲突 409、校验 422、404、401、非 Owner 403、审计完整性与脱敏、账本幂等键与 invocation 关联、审计表注入故障整体回滚）。证据：`docs/evidence/m1/com.trellislearn.ai.InvocationVerificationApiTest.txt`
  - `DependencyConfidenceDisplayTest` 1/1：AC-24 字段契约、NULL 不伪造 0、高/低置信度不自动确认/不重排/不约束计划、L3 不接受客户端 sourceLayer（TC-AC-24-1）。证据：`docs/evidence/m1/com.trellislearn.knowledge.DependencyConfidenceDisplayTest.txt`
  - `DependencyRevocationIntegrationTest` 3/3：Q-06 六项断言（SET NULL、历史字段完整、源码+SQL 捕获无 UPDATE SET NULL、触发器注入中途失败整体回滚、同端点重建 pending、其他外键 RESTRICT/无 CASCADE）。证据：`docs/evidence/m1/com.trellislearn.persistence.DependencyRevocationIntegrationTest.txt`
  - T116 红测日志：`docs/evidence/m1/T116-red-tests.log`（1 通过 / 2 失败，失败点为 `/material/reuploads` 未实现）。

### 2.2 前端（Vue 3 + TypeScript strict + Vitest + Playwright）

- `pnpm run typecheck`：exit 0（`docs/evidence/m1/T029-frontend-typecheck.log`）
- `pnpm run lint`：0 errors（仅样式类 warnings，exit 0；`docs/evidence/m1/T029-frontend-lint.log`）
- `pnpm run test`：5 个测试文件、17 项通过（`docs/evidence/m1/T028-T106-T114-frontend-vitest.log`）
  - `workspace-summary.spec.ts` 4/4：七入口/TodoList 非入口/聚合展示/空态与「暂无有效任务」/模块配置调整
  - `verification.spec.ts` 5/5：Q-04 列表与表单、四结论校验与反馈、409、非 Owner 隐藏
  - `dependency-display.spec.ts` 3/3：AC-24 列表/图谱/候选确认、缺失值「未提供」、不自动确认
  - `app-shell.spec.ts`、`client.spec.ts` 回归通过
- `pnpm run build`：成功（`docs/evidence/m1/T029-frontend-build.log`）
- T032 定向 E2E：`pnpm exec playwright test` 1/1 通过（`docs/evidence/m1/T032-e2e-run.log`），截图 `docs/evidence/m1/T032-e2e-main-flow.png`。未执行全量 E2E。

## 3. 本批次重要实现说明

1. **工作台只读聚合**：`GET /api/v1/workspace/summary` 仅聚合其他模块既有数据（今日任务、周期复习、待确认依赖/提议/待核查调用、双完成率进度、最近状态历史、快捷入口、空态引导）；`dashboard_preference` 仅保存界面模块顺序/可见性，不建立独立任务/掌握度/学习记录。
2. **计划中心**：`LearningPlanVersion` 单一 active 受控切换（锁 active → 校验完整 → 旧版 superseded → 新版条件激活）；`PlanScheduler` 确定性拓扑排序，仅同分支已生效硬依赖参与；预计耗时缺失显式保守估算 30 分钟且写入 `estimate_snapshot` 依据，不伪造精确估算；每日预算不足返回 422 而非压缩耗时；任务六态与执行标记分离，状态变化不创建计划版本；双完成率与 `asOf` 历史回放基于 `task_status_history`；`AC-20` 采用确定性关键词提示并等待用户裁决，裁决前不改状态。
3. **Q-04 人工核查**：新增 `InvocationVerificationService` 与两个接口，完全复用 `AITask`/`AIInvocation`/`AIQuotaLedger`/`AIUsageRecord`/`AuditEvent`，不新增实体/字段/状态；`AIInvocation.status` 仅 `pending/running/succeeded/failed`；`usage_truth_status` 独立；A/B/C/D 落库、幂等键 `mv:{requestId}:{outcome}:{policyId}` 与 `audit_event.operation_id` 关联；C 类在无执行结果强证据时不将 `status` 置成功、不释放预留；D 保持待核查并继续出现在列表；Owner 校验使用 `trellis.auth.owner-username`（默认 `owner`）以支持非 Owner 403 边界。
4. **Q-06 验证**：应用层未写任何 `UPDATE dependency_history`，通过源码检索 + MyBatis SQL 捕获 + 数据库触发器故障注入验证 `ON DELETE SET NULL` 与事务整体回滚。
5. **AC-24 展示**：不修改置信度算法/阈值/来源层级规则/排序；缺失 `confidence` 显示「未提供」，不伪造 0，不暗示已确认；待确认候选须用户确认/拒绝并记录原因。

## 4. 未完成 / 阻塞 / 已知缺口（如实声明）

| 项 | 状态 | 说明与证据 |
|---|---|---|
| AC-25 / T116 / T117 | **阻塞，未完成** | `plan.md#4.6.2` 要求的重新上传匹配算法、匹配不确定用户选择规则、知识版本/旧评估/依赖重分析/计划提议处理规则、API/DTO/持久化关联设计未在仓库形成正式设计确认文档；T117 按前置条件保持未开始，T116 先红用例已编写（`ReuploadCorrectionTest`，`@Disabled` 暂存）且有红测日志。**M1→M2 门禁该项未通过**。 |
| 知识生命周期 AC-172～177 | 缺口（前序批次记录） | 知识点归档/废弃/恢复流转与依赖复核联动未实现（T026/T027 已记录缺口）。 |
| AC-04 重复上传裁决流程 | 缺口（前序批次记录） | 重复内容提示与三选项裁决流程未实现。 |
| 依赖变更触发计划调整提议联动 | 缺口（前序批次记录） | 当前依赖变更影响分析返回计划引用为空；计划提议提供显式创建入口，未与依赖变更事务自动串联。 |
| 任务 `mode-explanation` 持久化细节 | 设计边界 | 当前复用 `plan_snapshot`/`generation_basis` 生成解释，未新增字段；AC-49 属 M3 任务（T118/T119）另行确认。 |
| UI 原型 1:1 | 无法核对 | 工作区未提供 UI 原型文件；前端按功能结构与统一风格实现，不宣称 1:1 还原。 |
| 评估/分析中心 | 后续里程碑 | `/assessment`、`/analytics` 为独立可访问占位页，未在 M1 实现业务。 |
| 部署/上线/推送 | 未执行 | 未部署、未上线；未执行 git commit/push；公开仓库保持不推送 M1 代码。 |

## 5. M1→M2 门禁核查（不自动进入 M2）

| 门禁条件（tasks.md 8.1） | 核查结果 | 证据/说明 |
|---|---|---|
| Plan 7.1 M1 对应 AC 与端到端主链路有证据 | **部分通过（存在未关闭缺口）** | M1 主链路 E2E 1/1 通过（`T032-e2e-run.log`、`T032-e2e-main-flow.png`）；但 AC-25 未完成、AC-04 与知识生命周期 AC-172～177 为前序批次已记录缺口。 |
| 缓冲区/依赖/计划硬约束无违规 | 通过（已测范围） | 缓冲区隔离（T022/T023/T025 测试）、依赖两态/同分支/环/确认（T026/T027/T103/T104）、计划同分支硬依赖不逆序、待确认/跨分支不约束、单一 active 与回滚（PlanningApiTest / WorkspaceApiTest）。 |
| AC-24 直接测试与实现（T114/T115）完成并留存证据 | **通过** | `DependencyConfidenceDisplayTest` + `dependency-display.spec.ts` 3/3 + 证据日志已留存。 |
| AC-25 直接测试与实现（T116/T117）完成并留存证据 | **不通过（阻塞）** | T117 设计前置未确认保持未开始；T116 先红用例未转绿。 |
| 其他 | 未进入 M2 | 未启动 M2+ 编码、未部署、未推送。 |

**结论**：M1 绝大部分任务已完成并有自动化测试与证据；**M1→M2 门禁未整体通过**，阻塞点为 AC-25（T116/T117 设计确认前置）及已记录的知识生命周期/AC-04 缺口。需人类完成 AC-25 设计确认并落文、并对剩余缺口范围作出裁决后，方可判断是否进入 M2。本次执行**未自动开始 M2**。
