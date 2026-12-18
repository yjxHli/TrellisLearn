# TrellisLearn M1 最终阶段门禁审查报告（2026-12-18）

> 本报告为 2026-12-18 M1 收尾专项的最终门禁结论；原 `M1-final-gate-review-report.md` 保留为历史记录。

## 1. 文档变更

| 文件 | 版本变化 | 修改范围 |
|---|---|---|
| `plan.md` | v0.14 → **v0.15** | 页首授权/状态（M0 完成、M1 授权并完成、M1 正式验收通过、M2～M5 未启动）；4.5 Q-04 状态码与 C-2/幂等冲突；4.6.2 AC-25 设计细节；4.6.6 M1 收尾设计裁定（D-M1-01/02/04A/05/06、生命周期）；修订记录 |
| `tasks.md` | v0.4 → **v0.5** | 头部真实状态；T116/T117、T122～T125 置 `[x]` 并附证据；新增 T126～T129（O-3、AC-04）`[x]`；T105～T110 收尾证据；M1 AC 矩阵逐项更新；8.1/8.2 门禁、11.x 审计、12 章记录 |
| `spec.md` | 未修改（v0.9.8） | 业务规则不变 |
| `db-design.md` | 未修改（2026-12-16 定稿签核版） | 无字段/表/索引/词表/DDL 变更 |
| `docs/evidence/m1/` | 新增/更新 | 决策闭环、ISS 关闭、测试报告、AC 矩阵、本报告、日志与 JUnit XML |

## 2. 设计决策

| 决策 | 状态 | 落实说明 |
|---|---|---|
| D-M1-03 生命周期阶段归属（方案 1） | 已确定、已落实 | M1 实现 AC-172～177；M4 保持未开始、仅后续复用/回归 |
| D-M1-04 B 类（方案 B1） | 已确定、边界落实 | AC-21 M1 仅基础/显式提议；T040/T041（M3）未开始，不提前实现 |
| ISS-07（O-3） | 已确定、已落实 | 会话-唯一 Owner 账户身份关联；审计 actor 为实际会话主体 |
| D-M1-01 AC-25 | 已确定、已落实 | 嵌入条目标识/来源文件/候选匹配，用户目标选择，版本/评估/依赖/提议边界 |
| D-M1-02 AC-04 | 已确定、已落实 | 分析后入库前重复检测，三选项裁决，选择前零知识变更，幂等/409 |
| D-M1-04 A 类 | 已确定、已落实 | 依赖变化同事务生成/刷新 pending `AdaptationProposal`，真实返回计划引用 |
| D-M1-05 Q-04 C | 已确定、已落实 | C-2：可选 `executionOutcome`，状态/用量/账本/审计/幂等/409 |
| D-M1-06 T109 并发 | 已确定、已落实 | 真实 MySQL 并发集成测试；修复锁定读并发审计缺陷 |
| AC-49 / AC-200 | 仍待后续阶段 | T118～T121（M3/M4）保持 `[ ]` 未开始，本轮不启动 |
| 需再次裁决事项 | 无 M1 硬阻塞 | AC-49/AC-200 设计属于 M3/M4 后续阶段 |

## 3. 代码变更

**后端（`backend/src/main/java/com/trellislearn/`）**
- identity：新增 `OwnerIdentityService`（O-3 身份判定）。
- ai：`InvocationVerificationService`（O-3 actor、C-2 executionOutcome、幂等冲突）、`SettingsAiController`（DTO `executionOutcome`）、`AiMapper.findLatestAuditEvent` 锁定读。
- knowledge：`KnowledgeService`（生命周期 confirm/archive/deprecate/restore、历史、依赖待复核、A 类集成）、`KnowledgeIngestionService`（重复检测/merge/reupload 匹配与应用）、`DependencyService`（依赖操作→计划提议联动）、`KnowledgeMapper`/`KnowledgeDbRows`/`KnowledgeDtos`、`KnowledgeController`（生命周期/复核 API）、`ExtractionIngestion`。
- material：`AnalysisTaskWorker`（重复裁决拦截、重上传分支、失败处理）、`MaterialService`（duplicate-decision、reupload、target 选择、TaskDetail 候选）、`MaterialModels`、`MaterialController`、`MaterialMapper`/`MaterialDbRows`。
- planning：`PlanningService.createDependencyImpactProposal`、`PlanningMapper`（pending dependency 提议查询/刷新）、`PlanningMapper.listPointsForPlan` 过滤 pending 依赖复核。
- `application.yml` 未改；`V1`/`V2` Flyway 迁移未改；无新 DDL/字段/表/受控词表。

**后端测试（`backend/src/test/java/com/trellislearn/`）**
- 新增：`OwnerIdentityO3ApiTest`、`InvocationVerificationConcurrencyTest`、`KnowledgeLifecycleApiTest`、`DependencyPlanProposalApiTest`、`DuplicateDecisionApiTest`、`DailyStudyContradictionBoundaryTest`。
- 修改：`InvocationVerificationApiTest`（O-3 防御 403、C-2 用例）、`ReuploadCorrectionTest`（解除 `@Disabled`、扩展匹配/幂等/冲突/旧评估/计划提议）、`AuthenticatedApiTestBase`（公共 reset/工具、清理 assessment/knowledge_mastery/dependency_review）。

**前端（`frontend/src/`）**
- `stores/auth.ts`：`isOwner` 改为已认证会话即唯一 Owner（不依赖固定用户名）。
- `modules/settings/components/VerificationForm.vue`/`Panel.vue`/`views/SettingsView.vue`/`api.ts`：C-2 执行结果证据选择、结果提示、认证加载后刷新待核查。
- `modules/material/api.ts`/`views/MaterialView.vue`：重复三选项裁决、重新上传与目标选择 UI/API。
- `modules/knowledge/api.ts`/`views/KnowledgeView.vue`：确认生效/归档/废弃/审核恢复、生命周期历史 API、依赖待复核列表与处理。
- 测试新增：`material/material-views.spec.ts`、`knowledge/lifecycle.spec.ts`、`stores/auth.spec.ts`；更新 `settings/verification.spec.ts`；E2E `tests/e2e/m1-main-flow.spec.ts` 扩展。

**数据库迁移**：无新增/修改；Flyway 仍为 V1 baseline + V2 q06 FK。

## 4. 任务状态

| 任务 | 状态 | 依据 |
|---|---|---|
| T116/T117（AC-25，M1） | `[x]` | `ReuploadCorrectionTest` 4/4、`material-views.spec.ts`、E2E；`@Disabled` 已解除 |
| T122/T123（AC-172～177，M1） | `[x]` | `KnowledgeLifecycleApiTest`、`lifecycle.spec.ts`、E2E |
| T124/T125（D-M1-04 A 类，M1） | `[x]` | `DependencyPlanProposalApiTest`、E2E 依赖撤销提议 |
| T126/T127（ISS-07 O-3，M1） | `[x]` | `OwnerIdentityO3ApiTest` 3/3、`auth.spec.ts`、后端/前端全量 |
| T128/T129（AC-04，M1） | `[x]` | `DuplicateDecisionApiTest`、`material-views.spec.ts`、E2E |
| T105～T110、T113（Q-04/Q-01/Q-06，M1） | `[x]` | C-2/并发/O-3 收尾记录 + 既有证据；测试重跑通过 |
| T030/T031（AC-21 M1 基础/显式提议） | `[x]` | 仅基础/显式提议；不宣称自动触发完成 |
| T040/T041（AC-21 自动触发，M3） | `[ ]` 未开始 | M3 未启动，保持阶段边界 |
| T045/T046、T101 等 M4 任务 | `[ ]` 未开始 | M4 未启动 |
| T118～T121（AC-49/AC-200，M3/M4） | `[ ]` 未开始 | 后续阶段 |
| 其他 M1 任务（T014～T032 等） | 保持既有 `[x]` 与证据 | 未删除历史记录 |

M1 责任任务无未关闭项；M2/M3/M4/M5 全部未开始。

## 5. AC 验收

逐条 M1 AC 追溯见 `docs/evidence/m1/M1-ac-traceability-matrix.md`（97 条，逐条 AC → 任务 → 测试用例标识 → 结果 → 证据）：
- AC-04：独立 T128/T129 三选项闭环，证据 `DuplicateDecisionApiTest` + 前端 + E2E。
- AC-24：T114/T115，`DependencyConfidenceDisplayTest` + `dependency-display.spec.ts`。
- AC-25：T116/T117，`ReuploadCorrectionTest` 4/4 + 前端 + E2E。
- AC-172～177：T122/T123，`KnowledgeLifecycleApiTest` + `lifecycle.spec.ts` + E2E。
- AC-22/AC-23 依赖变化提议部分：T124/T125，`DependencyPlanProposalApiTest` + E2E。
- AC-21：仅 M1 基础/显式提议验收通过，今日学习记录自动触发继续归 M3，**整体不得标记完成**。
- Q-04 C 语义、T109 并发、O-3：独立证据见 `InvocationVerificationApiTest`、`InvocationVerificationConcurrencyTest`、`OwnerIdentityO3ApiTest`。
- AC-158～164、AC-211～214、AC-49、AC-200 属 M4/M3，未开始，不计入 M1。

## 6. 测试结果

| 套件 | 命令 | 退出码 | 总数 | 通过 | 失败 | 错误 | Skipped | 证据 |
|---|---|---|---|---|---|---|---|---|
| 后端 | `.\mvnw.cmd -B clean verify` | 0 | 139 | 139 | 0 | 0 | 0 | `docs/evidence/m1/M1-final-backend-tests.log`、`surefire-reports-20261218/`（30 XML） |
| 前端 Vitest | `pnpm run test` | 0 | 23（8 files） | 23 | 0 | 0 | 0 | `docs/evidence/m1/M1-final-frontend-tests.log`、`frontend-vitest-junit.xml` |
| 前端类型检查 | `pnpm run typecheck` | 0 | — | 通过 | — | 0 errors | — | `T029-frontend-typecheck.log`（字节一致的唯一副本） |
| 前端 ESLint | `pnpm run lint` | 0 | — | 0 errors / 484 warnings | — | — | — | `M1-final-frontend-lint.log` |
| 前端构建 | `pnpm run build` | 0 | — | 成功 | — | — | — | `M1-final-frontend-build.log` |
| E2E | `pnpm exec playwright test` | 0 | 1 | 1 | 0 | 0 | 0 | `docs/evidence/m1/T032-e2e-run.log`、`T032-e2e-main-flow.png` |

针对性证据：`T109-O3-C2-backend-tests.log`、`T109-concurrency-backend-tests.log`、`T122-T125-backend-tests.log`、`T116-T117-AC04-backend-tests.log`、`T116-T117-reupload-extended-tests.log`、`ISS10-AC20-boundary-tests.log`。

## 7. 遗留问题

**M1 硬阻塞：无。**

非阻塞/后续阶段事项（如实列出，不影响 M1 范围通过）：
1. AC-21 今日学习记录自动触发与自适应规划：属 M3 T040/T041，未开始。
2. AC-49（T118/T119，M3）、AC-200（T120/T121，M4）及 AC-158～164、AC-211～214、M4 删除治理：后续阶段未开始。
3. 前端 ESLint 484 warnings（0 errors）；未扩大格式化范围处理。
4. 历史任务 TDD 先红后绿偏差如实保留，未补造历史 red 日志；本轮 T109 真实暴露并发缺陷（红→修复→绿）与 AC-25 原红基线保留；其余新增测试为测试先行编写并与实现同批验证通过，未保留独立先红日志（如实记录，非阻塞）。
5. E2E 使用本机回环 Fake Model，不代表真实第三方服务商能力验证；高并发压力测试按 D-M1-06 方案 A 留待 M5 T061。
6. 单 Owner 模型无真实第二非 Owner 账户，非 Owner 403 通过服务层防御会话与既有契约测试覆盖，未以修改用户名模拟。
7. DDL 台账/生产部署等仍按 `db-design.md` 19.4 与后续阶段治理流程管理。

## 8. M1 门禁判定

| 通过条件（任务说明 9.2） | 判定 | 依据 |
|---|---|---|
| 1. Plan 7.1 M1 责任范围全部有对应实现 | 满足 | T014～T032、T103～T129 相关 M1 任务完成；代码清单见第 3 节 |
| 2. M1 必需 AC 全部通过 | 满足 | `M1-ac-traceability-matrix.md` 97 条逐项通过（AC-21 按 M1 范围） |
| 3. AC-04、AC-25 独立验收闭环完成 | 满足 | `DuplicateDecisionApiTest`、`ReuploadCorrectionTest`、前端、E2E |
| 4. AC-172～177 基础生命周期完整通过 | 满足 | `KnowledgeLifecycleApiTest`、`lifecycle.spec.ts`、E2E |
| 5. 依赖变化触发计划调整提议完整通过 | 满足 | `DependencyPlanProposalApiTest`、E2E |
| 6. Q-04 A/B/C/D 满足已确认语义 | 满足 | `InvocationVerificationApiTest` 8/8（含 C-2） |
| 7. T109 真实 MySQL 并发测试通过 | 满足 | `InvocationVerificationConcurrencyTest` 3/3 |
| 8. Owner O-3 身份权限与审计主体测试通过 | 满足 | `OwnerIdentityO3ApiTest` 3/3、`auth.spec.ts` |
| 9. 所有必须执行的后端和前端测试通过 | 满足 | 后端 139/139；前端 23/23；typecheck/build 成功；lint 0 errors |
| 10. M1 E2E 主链路无未解释失败 | 满足 | 1 passed；覆盖主链路与新增扩展 |
| 11. 未违反缓冲区/依赖/计划/知识版本/权限硬约束 | 满足 | 既有约束测试 + 本轮测试全部通过 |
| 12. AC 矩阵、任务状态、Plan 门禁、证据一致 | 满足 | `plan.md` v0.15、`tasks.md` v0.5、AC 矩阵、日志一致 |
| 13. 未解决问题如实列出且无未关闭 M1 硬阻塞 | 满足 | 第 7 节列明非阻塞/后续阶段事项 |

## 9. 最终结论

# **M1 正式验收通过（2026-12-18）**

依据：M1 责任范围内全部必需 AC 有逐条实现、测试与证据；后端 139/139、前端 23/23、E2E 1/1 全部通过，类型检查/构建成功，lint 0 errors；AC-04、AC-25、AC-172～177、依赖变化计划提议、Q-04 C-2、T109 并发与 Owner O-3 均已闭环；无未关闭 M1 硬阻塞。

**说明**：`plan.md` v0.15 与 `tasks.md` v0.5 待项目所有者复核签核；本结论仅代表 M1 正式验收判断，不构成 M2 启动授权。

## 10. 下一阶段前置条件（不启动 M2）

M2 启动前须由项目所有者：
1. 复核并签核 `plan.md` v0.15、`tasks.md` v0.5 与 M1 最终验收证据；
2. 明确授权启动 M2 知识评估阶段（含相应任务启动范围）；
3. 确认 M1 遗留的非阻塞后续事项（lint warnings、Fake Model E2E 边界等）按后续阶段计划处理。
