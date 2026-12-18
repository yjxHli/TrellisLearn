# TrellisLearn M1 遗留问题集中梳理与设计决策准备包

> **编制日期：** 2026-12-18  
> **阶段性质：** 设计决策准备（非代码实施、非文档修订、非 M2 实施）  
> **边界声明：** 本轮仅只读复核现有文件、源码与证据，并生成本文件；未修改 `spec.md`、`db-design.md`、`plan.md`、`tasks.md`、任何源码/测试/配置/数据库，未执行 DDL/迁移/部署/Git 操作，未改变任务状态，未解除任何 `@Disabled`，未启动 T117 或 M2。  
> **唯一交付物：** `docs/evidence/m1/M1-open-issues-decision-package.md`  
> **使用方式：** 本文件将问题拆成需要项目所有者确认的决策项；在所有者逐项明确确认前，不得将任何推荐方案视为既定规则，不得据此直接改文档或开发。

---

## 1. 审查范围和文档版本

### 1.1 本轮读取的权威/依据文档

| 文档 | 当前实际读取状态 | 版本/状态（以文件页首/实际内容为准） |
|---|---|---|
| `.codebuddy/rules/constitution.md` | 已读取全文 | v3.2 |
| `AGENTS.md` | 已读取全文 | v3.2 |
| `spec.md` | 已读取版本页首、相关 8.1/8.4/8.8/8.12.3.1/9.3 AC 条款 | **v0.9.8（2026-12-16 已冻结签核）** |
| `db-design.md` | 已读取版本页首、4.x/6.x/7.x/9.x/11.x/15.x/21.x 相关章节 | **2026-12-16 定稿签核版** |
| `plan.md` | 已读取版本页首、4.2/4.3/4.6/5.5/6.2/7.1 等相关章节 | **v0.13（2026-12-16 已冻结签核）** |
| `tasks.md` | 已读取 M1 任务行、AC 矩阵、门禁章节、第 7.6/7.7 节 | v0.3（任务行含 2026-12-18 M1 执行记录；但文首仍保留历史 M0 状态说明，见 1.3） |
| `decision-closure-report.md` | 已读取页首、1～9 节、7.2 已批准决策、第 8 节未决事项及附录相关条目 | 独立决策报告（最新修订 2026-12-16，历史分析+已批准决策记录）；**仅作为已批准决策 D-01～D-14 的依据，不把其历史执行状态当作当前事实** |
| `M1-final-gate-review-report.md` | 已读取（本文件复核入口） | 2026-12-18 只读审查报告（ISS-01～ISS-14） |
| `docs/evidence/m1/M1-execution-report.md` | 已读取 | 2026-12-18 执行报告 |
| M1 实际源码/测试/证据 | 已按需读取：`planning`/`workspace`/`knowledge`/`material`/`ai` 模块、前端 `modules/*`、`docs/evidence/m1/` 日志/Surefire/截图 | 以当前文件实际内容为准（本轮未重新执行测试） |

### 1.2 当前权威事实基线（摘录）

- 业务事实优先级：`spec.md` > `plan.md` > `tasks.md` > 既有代码；数据库结构以 `db-design.md` 为准（`constitution.md` 1.2）。
- 已批准决策 D-02～D-14 不得被本轮擅自重新打开（`decision-closure-report.md` 7.2；`constitution.md` 1、7）。其中与本题直接相关：
  - D-07：`AIInvocation.status` 四态 `pending/running/succeeded/failed`；结果未知保持 `running` + `usage_truth_status=pending_verification`；A/B/C/D 为核查结果不是执行状态；`AITask.status` 独立（`decision-closure-report.md:806`）。
  - D-10：AC-25 先补 Plan/DB 重上传设计，再新增 T116/T117；匹配算法、持久化关联保留为设计细节（`:809`）。
  - D-08：`AuditEvent.action_type` 使用既有词表，Q-04 统一核查动作单一动作，不按 A/B/C/D 拆；具体代码值仍需按现有 DDL/词表核实（`:807`）；注意现有 V1 CHECK 已含 `manual_verification` 等枚举，若新增其他动作代码将涉及受控词表/DDL 影响。
  - D-01：所有进入正式 DDL 的枚举/受控词表字段仍需遵循审批机制；新字段/新值域不得由实现自行编造。
- 现有 `tasks.md` 任务状态：M1 任务 30 项 `[x]`、T116/T117 两项 `[ ]`；但 `M1-final-gate-review-report.md` 已指出若干 `[x]` 任务存在未闭合项（AC-04、AC-172～177、依赖→计划提议、T107 C、T109 并发等），需结合本轮决策决定如何修正记录/范围。

### 1.3 与审查报告/历史报告不一致之处（不机械沿用）

1. **`decision-closure-report.md` 页首历史状态已过时**：其页首/9 节写“spec v0.9.8 未重新冻结签核、db-design/plan 未重新签核、T001～T121 全部未开始”。当前文件页首与证据显示 `spec.md` v0.9.8 已于 2026-12-16 冻结签核、`db-design.md` 2026-12-16 定稿签核、`plan.md` v0.13 2026-12-16 冻结签核，`tasks.md` 已有 2026-12-18 M1 执行记录。该报告仅用于其 7.2 已批准决策与第 8 节待补证据事项，**不采用其过期执行状态**。另外该报告 2.1 节称 Plan 全文无重新上传设计是 2026-12-15 历史分析；现行 `plan.md` 4.2/4.3/4.6.2 已补路由/DTO/边界说明，但具体算法与持久化关联仍未定（与 M1 审查报告 ISS-01 一致）。
2. **`tasks.md` 文首与逐行状态不一致**：文首第 9 行仍写“仅 M0 授权、M1+ 全部 `[ ]`”，逐行有 30 项 M1 `[x]` 与 2 项 `[ ]`；AC 追溯矩阵 AC-04/AC-24/AC-25/AC-172～177 仍写“待执行；须补测试用例标识与证据”。这是文档同步问题（ISS-08），在本决策包中作为待处理治理事项保留。
3. **`M1-final-gate-review-report.md` 的 ISS-01～ISS-14 结论复核**：本轮核对当前源码与文档后，核心结论均仍成立（AC-25 无实现、AC-04 无实现、AC-172～177 无生命周期实现、依赖→计划提议未联动、`InvocationVerificationApiTest` 无并发测试、C 分支固定保持 status、Owner 判定依赖 `owner` 用户名、tasks.md 状态/矩阵未同步、E2E 环境限制等）；唯一需要补充的细微差异是：
   - ISS-06 的“C 有证据才更新”涉及 spec 原文条件语义解释，是否属实现缺陷取决于所有者对 C 的语义裁决（本包 D-M1-05 提供两种解释），不能仅凭当前实现直接断言缺陷，也不能直接把现状视为完成；
   - `tasks.md` 中 `T022/T023`、`T026/T027` 的任务记录已自述 AC-04/AC-172～177 缺口，并非完全隐瞒，但 `[x]` 状态仍不准确（本包要求如实保留/修正）。
   - 其余对测试日志、Skipped 归属、E2E 截图、前端 17/17、lint 0 errors+438 warnings 的核对结果与审查报告一致。

---

## 2. M1 遗留问题复核表（ISS-01～ISS-14）

> 说明：所有“仍需所有者裁决”的事项均不得由实施者代替决定；下表对每个问题给出确认结论、门禁影响及推荐处理。

| 编号/级别 | 1. 原报告结论 | 2. 当前权威需求/设计依据 | 3. 当前实际代码与测试情况 | 4. 是否确认仍存在 | 5. 阻塞 M1 正式验收？ | 6. 阻塞 M1→M2？ | 7. 需所有者业务/范围裁决？ | 8. 推荐处理方式 |
|---|---|---|---|---|---|---|---|---|
| **ISS-01 / P1** AC-25 重上传修正 | T116 先红测试 `@Disabled` 暂存、T117 因设计前置未启动，AC-25 未实现 | `spec.md#8.1.6`（`:1559-1564`）、AC-25（`:2759`）、REQ-27/BI-09；`plan.md#4.6.2`（`:678-683`）、4.2 路由、4.3 DTO；D-10 已批准先补设计 | 主代码无 `reuploads` 路由/服务/DTO；仅通用上传幂等 `duplicate`（`MaterialService.java:68-117`）；`ReuploadCorrectionTest.java:30-31/96/114/154` 仍 `@Disabled`；红测日志 1 过 2 败（`T116-red-tests.log`）；全量日志该类 Skipped 3 | **是** | **是** | **是**（门禁明确要求 AC-25 T116/T117 完成） | **是**（D-M1-01：匹配算法/阈值、目标选择、持久化、版本/评估/依赖/计划提议/异常） | 先做 D-M1-01 设计确认并落文；再恢复/调整 T116 用例、实现 T117、补失败与冲突测试；不得用普通上传幂等冒充 AC-25 |
| **ISS-02 / P1** AC-04 三选项裁决 | AC-04 重复上传提示与合并/仍新/取消未实现；T022/T023 却 `[x]` | `spec.md` REQ-03（`:736`）、AC-04（`:2738`）：三选项已明确；`plan.md:481` 有重复裁决路由骨架；无检测算法/阈值/流程细节 | `MaterialService` 仅有 `duplicate` 幂等返回既有任务；主代码无 `duplicate-decision`；`KnowledgeController.java` 无相关路由；前端无三选项；测试无 AC-04 | **是**（三选项业务已确认，检测/持久化设计缺口仍存在） | **是** | **是**（M1 AC 证据缺失） | **是**（D-M1-02：检测规则、阈值、候选、裁决持久化/API 修正、合并/新建/取消实现细节） | 确认 D-M1-02 设计（检测算法、候选、裁决流程/接口及“选择前无知识变更”边界），新增/补齐测试与实现；修正 T022/T023 状态/矩阵 |
| **ISS-03 / P1** AC-172～177 生命周期 | 归档/废弃/恢复审核/依赖待复核/历史保留未实现，仅计划过滤状态；T026/T027 却 `[x]` | `spec.md##8.8`（`:2184-2233`）、AC-172～177（`:2906-2911`）；`plan.md` 6.3 分组、7.1 M1/M4 均列 AC-172～177；`db-design.md` 4.3/4.11 已有 `lifecycle_status`、`dependency_review_status`、`dependency_review` | `PlanningMapper.java:123` 仅查询排除归档/废弃；`knowledge` 无生命周期流转/恢复审核/依赖复核服务；`dependency_review` 表存在无业务代码；`KnowledgeFlowApiTest`/`DependencyGovernanceApiTest` 无 AC-172～177 测试 | **是** | **是** | **是**（M1 计划与门禁仍未闭合） | **是**（D-M1-03：M1 基础生命周期 vs M4 完整治理的逐项归属与阶段范围） | 采用 D-M1-03 推荐的逐项阶段划分，修改/确认 T026/T027 与 T045/T046 职责及权威文档任务映射；若留 M1 则补生命周期实现/测试，若延期 M4 则同步修改计划/任务并重审门禁 |
| **ISS-04 / P1** 依赖变更→计划提议 | 依赖变更未自动生成计划调整提议；影响分析仅返回知识点/条目/路径，计划引用为空 | `spec.md#8.1.3`（`:1531-1536`）、AC-21/22（`:2755-2756`）、8.1.2 第 6 条；`plan.md` 2.3.2/5.5 事务 2；T026/T027 标签/完成判据、T030/T031 | `DependencyService.java:383-429` `computeImpact` 仅返回三列表；`DependencyService.java:81` `ImpactSummary.affectedPlanVersionRefs` 未填充；无 `planProposalRef` 联动；`PlanningService.createReorderProposal` 仅显式接口；测试无依赖→proposal 断言；前端无提示 | **是** | **是** | **是**（M1 依赖治理与计划 AC 证据未闭合） | **是**（D-M1-04：与 M3 自动规划边界、提议生成细节/事务/幂等） | 按 D-M1-04 明确 A 类依赖触发方案及 M1/M3 分工；实现 pending `AdaptationProposal` 联动、返回 `affectedPlanVersionRefs`/`planProposalRef` 并补测试；不得修改 active 计划 |
| **ISS-05 / P1** T109 并发测试 | T109 缺并发核查测试；只有顺序重复 | `tasks.md:263` 验证含“重复提交与并发提交测试”；`spec.md#8.12.3.1` 幂等/核查；1522-1528? 设计规则（实际 8.12.3.1）、`plan.md:597-608` | `InvocationVerificationApiTest.java` 6 个顺序 `@Test`（`:108/209/253/314/352/383`），无 `ExecutorService`/并发测试；`InvocationVerificationService.verify` 有 `@Transactional` + `findInvocationByRequestIdForUpdate`（`:124-133`） | **是**（缺测试证据，非已证实代码错误） | **是**（T109 完成判据未满足） | **否**（单独测试缺口；但 M1 门禁已因其他项不通过） | 否（测试方案可由技术负责人确认；无需业务规则变更） | 按 D-M1-06 补真实 MySQL 8.0.43 并发集成测试（同/异 outcome、审计/账本/用量唯一、200 replay/409），区分最低必要与后续压力测试 |
| **ISS-06 / P1** Q-04 C 语义 | C 固定保持原 status，DTO 无执行结果证据字段；T107 字面“C 有证据才更新”未闭合 | `spec.md#8.12.3.1`（`:2569-2572`）：“已确认服务商执行，但无法取得真实用量：仅在执行结果有证据支持时更新执行状态；usage_truth_status=unavailable；不得伪造 actual；不得仅因核查释放预留”；`db-design.md` 9.4 表：“C…有证据支持时才更新（否则保持 running）”；D-07 四态不变 | `InvocationVerificationService.java:223-235` C 分支 `updateInvocationResult(..., invocation.status(), ...)` 保持原状态；`SettingsAiController.java:144-145` `VerificationRequest` 仅 outcome/actualTokens/evidenceRef/reason/confirmation；`InvocationVerificationApiTest.java:253` 仅断言 C status=running/usage=unavailable/不释放 | **是**（语义/契约未闭合；是否属缺陷取决于语义确认） | **是**（若按现有 T107 字面判据） | **否**（安全底线未破坏；需与 Q-04 验收口径一起确认） | **是**（D-M1-05：C 仅确认执行且无结果证据保持原状态 vs 证据支持执行结果时更新状态） | 由所有者按 spec 原文确认 C 语义；推荐 D-M1-05 的受控证据更新方案或明确“无结果证据”边界；同步更新 plan DTO/任务判据/测试，不改 D-07 状态取值 |
| **ISS-07 / P2** Owner 身份判定 | Q-04 权限用 `owner-username` 默认 `owner` 判断，与初始化用户名/审计 actor 不一致 | `spec.md` 单一 Owner 模型（REQ-135/153、AC-185～192）；`db-design.md` 13.1 `owner_account` 单 Owner；`plan.md` 4.3/—；T105～T110 | `InvocationVerificationService.java:51-58/328-334` `session.username().equalsIgnoreCase(ownerUsername)`，`application.yml` 无 `owner-username` 配置；`AuthService.initialize` 允许任意用户名；`AuthService.authenticate` 总是取唯一 Owner；审计 actor 固定 `"owner"`（`InvocationVerificationService.java:42/263`）；测试仅用 `owner` 与 SQL 改名模拟 | **是** | **否**（测试配置通过，但存在部署配置风险） | **否**（配置/设计风险，非硬门禁） | **是**（选择固定用户名/配置化/明确 Owner 身份方案） | 推荐 Owner 身份基于已认证会话对应的唯一 Owner 账户/角色（或初始化强约束用户名并配置化），使权限与审计 actor 一致；补自定义用户名与 403 边界测试；不改已批准认证架构，必要时更新 plan/测试 |
| **ISS-08 / P2** tasks.md 状态/矩阵不同步 | 文首历史 M0 状态、AC 矩阵 AC-04/24/25/172～177 待执行、部分 `[x]` 与未闭合判据不符 | `constitution.md` 真理/演进原则；`AGENTS.md` 文档同步；`tasks.md:9/126-131/348/368-369/516-521` | 当前文件实测文首与逐行不一致；AC 矩阵未同步；T022/T023/T026/T027 记录承认缺口但仍 `[x]`；T107/T109 `[x]` | **是** | **否**（不改变代码事实，但影响验收审计） | **否**（不改变硬阻塞，但门禁证据可信度受损） | 否（由所有者/治理授权统一修正，不需业务裁决） | 由授权人员一次性同步 `tasks.md`（修正状态/记录/AC 矩阵/门禁）；不得在本轮改动；对未闭合项如实标注部分完成/待补证据 |
| **ISS-09 / P2** AC-21 自动提议触发 | 当前仅显式 `POST /planning/proposals`，未实现基于今日学习记录自动触发；测试仅验证显式创建后的处理 | `spec.md` 8.4.7（`:1883-1888`）、AC-21（`:2755`）、AC-22；`plan.md` 7.1 M1 含 AC-21/22、M3 T040/T041；T030/T031 | `PlanningService.createReorderProposal` 需手工传 reason/fromDate；无今日记录自动触发；`PlanningApiTest:411-505` 显式调 API；`M1-execution-report.md:49` 承认未实现自动触发 | **是** | **否**（若 M1 范围仅显式提议；但 AC-21 字面存在缺口） | **否**（非硬门禁，但范围不清） | **是**（D-M1-04/决策：M1 基础重排 vs M3 自动规划边界） | 按 D-M1-04 区分 A/B 触发；建议 B 自动触发归 M3 T040/T041 完整规划，M1 保留显式/按需触发并同步阶段范围；若所有者要求 M1 自动触发则补确定性规则与测试 |
| **ISS-10 / P2** AC-20 关键词检测 | 当前关键词启发式未文档化，可能误判/漏判；仅测固定短语 | `spec.md` 8.4.1/AC-20（`:2754`）：“系统检测到该矛盾→提示并等待裁决；裁决前不修改状态”；未规定检测算法 | `PlanningService.contentIndicatesCompletion` 关键词表；`PlanningApiTest:362-410`；行为始终返回 `awaitingDecision` 不改状态 | **是**（实现假设未落文档；不直接违反“不改状态”） | **否** | **否** | **是**（明确规则是否需要 spec/plan 补充，或仅接受提示启发式） | 保持“仅提示、不改状态、需用户裁决”的安全边界；由所有者确认检测规则/关键词集是否写入 plan/spec 或作为已知启发式限制；补边界/负向测试 |
| **ISS-11 / P2** TDD 先红证据不足 | 多任务测试与实现同批，除 T014/T116 等外缺 red 日志 | `constitution.md` 3；`AGENTS.md` 4 条；`tasks.md` 记录自述同批 | `tasks.md:126-135/259-264/298-299` 记录偏差；`docs/evidence/m1/` 仅见 T014 等 red 日志；T116 有 red 日志但禁用 | **是**（过程偏差） | **否**（已有测试覆盖减轻，但验收证据独立性受影响） | **否** | 否（执行规范/证据模板由所有者批准流程） | 不重写已通过历史测试；后续严格先写失败测试并留存 red 日志与失败断言；在 `tasks.md` 如实保留偏差；新任务采用统一证据模板（red/green/log/命令） |
| **ISS-12 / P2/P3** E2E 可复现性 | 依赖人工建库/启动服务/假模型；仅 1 条主链路；非空库重跑可能失败 | `plan.md` 6.1 验证；`tasks.md` T032 验证；`spec.md` 验收中 E2E 只是证据之一 | `playwright.config.ts` 无 `webServer`；`m1-main-flow.spec.ts` 假定空库、仅 fake server、单 happy path；`T032-e2e-run.log` 1/1；截图已核对 | **是** | **否**（已披露限制；不把假模型 E2E 等同于真实模型/生产验证） | **否**（非业务门禁项，但影响 CI 可复现性） | 否（测试工程方案由技术负责人确认） | 按第 4 节方案脚本化专用 e2e 库创建/清理、服务启动/健康等待、假模型配置、数据隔离；M1 业务验收不以 E2E CI 化为前置 |
| **ISS-13 / P3** 前端 Lint 438 warnings | 0 errors、438 条 vue 格式 warnings | `plan.md` 技术栈/质量基线；无阻断门禁 | `T029-frontend-lint.log`：`✖ 438 problems (0 errors, 438 warnings)`；全部 `vue/max-attributes-per-line` 244、`vue/singleline-html-element-content-newline` 172、`vue/html-self-closing` 22 | **是** | **否** | **否** | 否 | 不阻塞 M1 重新验收；安排独立格式化/规则调整任务；保持 `lint` 0 errors 门禁，后续可逐步减少 warnings |
| **ISS-14 / P3** 前序批次证据完整性 | 前序批次仅有摘要+部分日志，未全部保留逐用例原始输出/本轮未重跑 | `constitution.md` 3 验证原则；`tasks.md` 证据要求 | `docs/evidence/m1/` 有 `T014-T017-identity.md` 等摘要、`T014-red-tests.log`、`T015/T017`、`T018-T021` 日志、`T022-T027` 日志，以及 Surefire 类级报告；全量日志类级结果一致；`T029-frontend-typecheck.log` 未含退出码 | **是**（证据可增强，不影响已核对通过结论） | **否** | **否** | 否 | 后续证据模板保留原始命令、退出码、JUnit XML/日志与测试方法名；不重跑或改写历史结果；若正式验收要求逐用例原件可授权补一次可复现执行记录 |

---

## 3. 六项 P1 决策准备（统一格式）

### 决策 D-M1-01：AC-25 重新上传修正

#### 一、当前事实

**权威文档：**

- `spec.md#8.1.6`（`spec.md:1559-1564`）：①重新上传时优先匹配并更新原条目；匹配不确定时由用户选择目标条目；②更新后重新分析受影响知识点和依赖关系，新增依赖仍须用户确认；③实质性知识变化不得直接沿用旧掌握度作为新版本有效掌握度，旧评估记录保留；④学习计划只提出受影响范围的调整建议，用户确认后才更新正式计划。
- `spec.md` AC-25（`:2759`）、REQ-27（`:863`）、BI-09（`:610`）：导出仅快照不回写；外部修改只能通过重新上传进入系统，经分析后修改对应知识点。
- `plan.md#4.6.2`（`:678-683`）：D-10 批准先补设计再实现；明确列出待设计细节：匹配算法（文件名/内容/相似度等）、持久化关联细节、不默认新增字段、优先复用既有实体；T116/T117 不并入其他任务。
- `plan.md` 4.2（`:470-471`）路由骨架：`POST /api/v1/material/reuploads`（multipart files、optional instruction、`sourceFileId?`、`targetEntryId?`、idempotency key；响应 `reuploadId`/`analysisTaskRef`/`matchStatus`/`matchedEntryRef?`/`candidateEntries[]`/`requiresTargetSelection`）；`POST /api/v1/material/reuploads/{reuploadId}/target`（`targetEntryId` 必填、reason 可选/按留痕要求）。
- `plan.md` 4.3（`:628-630`）DTO 轮廓：`ReuploadCreateResponse`、`ReuploadTargetRequestDTO`、`ReuploadResultDTO`（含更新条目/知识点引用、新 `KnowledgeVersion` 引用、受影响依赖摘要、旧评估保留/失效说明、`planProposalRef?`）。
- `decision-closure-report.md` 7.2 D-10 已批准；第 8 节第 2 项明确 AC-25 匹配算法及持久化关联细节仍待设计确认。

**现有数据模型/实现事实：**

- `original_file`：`original_name`、`checksum_sha256`、`storage_path`、`mime_type`、`upload_status`、`uploaded_at`、`deleted_at`（V1 `:180-196`）；无“来源导出文件/目标条目”字段。
- `analysis_task`：`original_file_id`、`user_instruction`、`task_status` 六态、`processing_stage`（VARCHAR(32) 可空）、`idempotency_key` UNIQUE、`retry_of_task_id`、`failure_category/reason`（V1 `:198-224`）；`analysis_task_history.detail` 为 JSON（`:226-237`）；**无 target_entry_id 字段**。
- `parsing_artifact`：按任务/文件保存模型输出版本与文件路径（`:239-260`）。
- `knowledge_entry`：`source_analysis_task_id` 可空 FK、`buffer_status`、`branch_id` 等（`:319-348`）；`knowledge_point`：`lifecycle_status`、`dependency_review_status`、`source_verification_status`（`:361-382`）；`knowledge_version`：`knowledge_point_id`、`version_number`、`content_snapshot`、`change_summary`、`source_analysis_task_id` 可空 FK（`:423-438`）；`knowledge_source_link`：原文件/解析产物/定位/来源快照（`:553` 附近读取）；`knowledge_dependency`/`dependency_history`/`dependency_review` 已存在（`:440-502`）；`adaptation_proposal` 已存在（V1 `:918-940`）；`knowledge_mastery.current_knowledge_version_id` 与 `assessment_record.knowledge_version_id` 已存在（`:580-632`、`db-design.md` 6.1/6.2）。
- 当前实现：`MaterialService.upload` 仅做通用上传校验/保存 `original_file`/创建 `analysis_task`（`MaterialService.java:67-118`）；`AnalysisTaskWorker` 在模型成功后写 `parsing_artifact` 并调用 `ExtractionIngestion.ingest`（`AnalysisTaskWorker.java:144-190`）；`KnowledgeIngestionService.ingest` 每次新建 `knowledge_entry`/points/v1 version/source link/L1 candidate content units/pending deps（`KnowledgeIngestionService.java:38-114`）；`KnowledgeService` 导出 Markdown 时写入 `条目标识：<entryPublicId>` 和知识点标题/正文（`KnowledgeService.java:379-398`），无回写接口；无更新已有 `KnowledgePoint`/追加 `KnowledgeVersion` 的 service/mapper 方法（`KnowledgeMapper` 仅 `insertVersion`；无 updatePoint 方法）。
- 现有 `ReuploadCorrectionTest.java:30-31` 被 `@Disabled`；主代码 grep 无 `reuploads` 路由/服务/DTO；无新增表/字段提前实现。

#### 二、当前缺口（逐项）

1. **匹配算法**未定：是否用文件名、导出内嵌 `条目标识`、`sourceFileId`、内容哈希、标题/知识点文本相似度；是否允许跨分支匹配；是否只匹配已归类条目或含缓冲区条目；数量/排序/展示。
2. **匹配阈值及状态判定**未定：`matched`/`ambiguous`/`unmatched` 的规则、阈值、候选数量上限、是否多候选即 ambiguous、是否允许人工强制指定。
3. **目标选择/绑定流程**未定：上传时 `targetEntryId` 指定时是否跳过匹配；匹配不确定时是否暂停分析/入库（分析前还是抽取后匹配）；等待裁决期间任务状态/processing_stage 如何表达；目标选择接口幂等/冲突行为。
4. **持久化关联**未定：`reuploadId`、`AnalysisTask`、`OriginalFile`、`KnowledgeEntry`、`KnowledgePoint`、`KnowledgeVersion` 之间如何关联；现有 `analysis_task` 无 target_entry_id；`retry_of_task_id` 的语义是重试不是 reupload 来源；是否允许复用 `analysis_task_history.detail` JSON 或需最小字段/表变更。
5. **映射规则**未定：新抽取的 point 如何映射已有 `KnowledgePoint`（按标题/顺序/外部标识？缺失/新增/消失如何处理）；是否改已有 point 的 title/content；旧版本保留；旧/新 point 关系；是否触发旧 point 归档（依赖 D-M1-03）。
6. **实质变化判定**未定：内容比较是否忽略空白/标点/格式；何时生成新 `KnowledgeVersion`（`db-design.md:210` 提“实质性语义修改生成完整知识快照；格式/标点调整不生成语义版本”）；无统一规范化算法。
7. **旧评估/掌握度**未定：M2 评估模块尚未实现，当前仅有表字段；新版本追加后如何不沿用旧掌握度且保留旧评估：可复用 `knowledge_mastery.current_knowledge_version_id`/`assessment_record.knowledge_version_id`，但置空/保持旧指针/标记待评估需所有者确认。
8. **依赖重分析**未定：新抽取候选依赖如何进入 pending（可复用 L1 同条目相邻顺序规则）；原有 active 硬依赖若端点内容变化如何复核（`dependency_review` 表 available）；不得静默删除/替换 L3 依赖。
9. **计划提议联动**未定：受影响有效计划版本怎么算（依赖 D-M1-04）、`AdaptationProposal` 如何生成与关联、事务边界/失败处理；当前 `PlanningService.createReorderProposal` 仅按计划重排，无依赖/重上传触发入口。
10. **异常处理**未定：上传失败、分析失败（保留原文件和失败记录且不覆盖既有知识）、目标已删除/已归档/已废弃、目标条目并发被修改/版本冲突、重复选择目标、重复执行任务、取消/超时/重试的响应码和状态。
11. **API 契约与幂等**未定：上传幂等 key 如何作用于多文件/多任务；`reuploadId` 与 `analysisTaskRef` 是否可为同一标识；目标选择请求的幂等/冲突；`matchStatus` 与 `requiresTargetSelection` 的组合约束。

#### 三、可选方案

**方案 A（推荐）：复用既有实体 + 最小可空外键/状态承载，不新建表**

- 数据：
  - 建议在 `analysis_task` 增加一个可空列 `reupload_target_entry_id BIGINT UNSIGNED NULL`（FK → `knowledge_entry(id)`，`ON DELETE` 采用默认 RESTRICT 或按目标删除规则；若目标删除后处理需设计）或在 `analysis_task_history.detail` JSON 存绑定（见方案 B）；匹配候选/来源/请求参数存 `analysis_task_history.detail`（append-only）与 `parsing_artifact`（已有分析结果）。
  - `reuploadId` 可由独立 UUID 或复用任务 public_id（推荐以 `analysis_task.public_id` 或 `original_file.public_id` 作为外部引用，避免新建映射表；具体字段名称需设计确认；如要求独立 `reuploadId` 且可检索，则新增极少量列或专用记录，需 DDL）。
  - 未确认目标时：任务暂不进入知识入库；可复用 `processing_stage='reupload_awaiting_target'` 与现有 `task_status`（建议保持 `待执行`/`部分完成` 由所有者确认；不新增任务状态），等待用户选择目标；目标确认后再完成知识点更新/入库；失败/取消保留原文件、任务与失败记录，不生成/修改知识条目。
- 匹配规则（待所有者确认具体阈值）：
  - 优先**确定性线索**：请求 `targetEntryId`（用户显式指定）→ 导出 Markdown 内嵌 `条目标识：<entryPublicId>`（`KnowledgeService.java:382`）→ `sourceFileId`（若提供且可定位原任务/条目，需确认 `sourceFileId` 语义）→ 原文件名与 `original_file.original_name` 唯一匹配。
  - 以上唯一命中 → `matched`；多个候选/仅有内容相似 → `ambiguous`；无候选 → `unmatched`，返回 `candidateEntries[]`；若需内容相似度，建议复用现有 `TextFeatureExtractor`（char-bigram TF 余弦）作为候选排序辅助，阈值独立确认（不直接默认 0.82；若所有者选择参考值需明文批准），候选上限由所有者确认（建议不超过 5 条，按精确线索→相似度降序→entry public_id 升序确定性排序）。
  - 未知/低置信度不静默更新；`matched` 时才按用户请求或规则自动继续，否则必须用户 `POST /target` 绑定；`targetEntryId` 显式指定可覆盖匹配结果但需校验目标存在、非删除/归档/废弃（取决于 D-M1-03）且同一分支/访问权限。
- 映射与版本：
  - 目标条目内知识点按规范化标题精确匹配（回应保留公开 `pointId` 的扩展导出？建议先按标题+顺序；若用户需稳定映射可在导出 Markdown 增加 point 标识，属于导出格式/plan 变更需确认）；命中已有 point：更新内容并追加 `knowledge_version`（`version_number = max + 1`，`source_analysis_task_id` 指向 reupload task，`change_summary` 记录原因与旧/新摘要），旧版本永久保留；未命中提取 point：创建新 point + v1 version + source link；旧 point 无对应提取内容：**不自动删除/不静默丢弃**，默认保留并在结果 `removedPointRefs`/摘要中提示（是否允许用户确认删除另行决定，M1 不做）。
  - `knowledge_source_link` 追加新来源链接（关联新 original_file/parsing_artifact；`locator_type` 遵循已确认词表/来源定位规则，不足如实 `unspecified`）；`knowledge_version.source_analysis_task_id` 使用既有列。
- 实质变化与评估：
  - 规范化比较（忽略空白/标点/格式的文本归一化；具体算法由所有者确认）判定实质变化；实质变化追加新 `KnowledgeVersion`、不复制旧掌握度；不修改/不删除旧 `assessment_record`/`knowledge_mastery` 行；建议保留 `knowledge_mastery.current_knowledge_version_id` 为旧版本（从而旧掌握度不适用于新版本），或在评估模块实现后由评估流程处理；响应 `oldAssessmentRetentionStatus`/版本引用说明。**不新增字段**（既有字段可承载版本级关联）；若所有者要求明确“待评估”标记需 M2 评估设计配合，不在 AC-25 里伪造新字段。
- 依赖与计划：
  - 新拆出的 L1 依赖按既有同条目相邻顺序生成 `pending`（复用 `KnowledgeIngestionService` 逻辑，不自动 active）；原 active/L3 边不静默改动；被修改 point 的受影响 active 边按 D-M1-03/依赖治理决定是否生成 `dependency_review`（M1 至少记录影响摘要，不自动解除）。
  - 更新事务内/后调用 `planning` 的提议服务，按 D-M1-04 生成 pending `AdaptationProposal`（若当前 active 计划包含受影响知识点任务），返回 `planProposalRef`；不修改 active 计划/TodoList；失败处理与 D-M1-04 统一。
- 异常：上传验证失败沿用现有 400/413/415/422/429；分析失败保留原文件/任务/失败记录且不改变目标条目/版本（既有条目不变）；目标删除 404/409；目标归档/废弃按 D-M1-03 确认（建议拒绝 409）；并发版本变更使用目标条目/知识点行锁或版本比较，冲突 409 并整体回滚；重复目标选择同目标 200 幂等/异目标 409（已绑定已执行）；重复上传同 Idempotency-Key 返回既有任务/结果（复用 `analysis_task.idempotency_key` 命名空间，如 `reupload:{key}:{index}`）；分析任务重试复用既有业务任务、新建调用（沿用 plan 5.5/重试规则）。

**方案 B：零 DDL，完全复用现有 JSON/历史承载**

- 不加任何列/表：用 `analysis_task_history.detail` JSON 保存 `reupload` 标识、匹配状态、候选、目标绑定；`reuploadId` 复用 `analysis_task.public_id`；`processing_stage` 表达待选择/等待状态；`parsing_artifact` 保存抽取结果；`knowledge_entry.source_analysis_task_id`/`knowledge_version.source_analysis_task_id` 记录来源；其他映射/版本/评估/依赖/计划同上。
- 优点：完全不触发 DDL 门禁；快速落地。
- 缺点/风险：目标条目无 FK 完整性，目标删除/并发依赖应用检查；查询/幂等需扫描历史 JSON（无索引）；`processing_stage` 语义承载重上传状态，审计与运维可读性较弱；`reuploadId` 与 `analysisTaskRef` 混用可能违反 plan DTO 独立标识语义；若未来查询/约束要求高，仍需补字段/表。适合作为“零 DDL 备选”，不优先推荐。

**方案 C：新增独立 `reupload_request` 表/多条列（完整持久化）**

- 新建 reupload 请求实体保存 `reupload_id`、源文件、候选匹配、目标条目 FK、状态、请求人/时间；与 `analysis_task` 关联。
- 优点：模型清晰、FK/唯一/查询强、便于审计与幂等；缺点：新增表/字段及迁移，需修改 `db-design.md`、重新签核/DDL 门禁与 Flyway 迁移，超出“优先复用既有实体”的约束，M1 时间成本最大；仅在 A/B 无法满足并发/FK 完整性要求时选。

#### 四、推荐方案

**推荐方案 A（复用既有实体 + 最小可空绑定字段，优先确定性线索匹配）**，匹配阈值/候选上限/`sourceFileId` 语义等参数由所有者按下方待确认事项填入确认值；若所有者决定零 DDL，则选方案 B 但须接受应用级完整性与查询风险。方案 C 不推荐为首期默认方案（除非 A/B 被确认无法满足目标删除/并发/幂等约束）。

理由：符合 `plan.md#4.6.2` 的“优先复用既有实体、不默认新增字段”，同时避免把关键绑定/幂等完全埋在 append-only JSON 中；现有 `knowledge_version.source_analysis_task_id`、`knowledge_source_link`、`knowledge_mastery.current_knowledge_version_id`、`assessment_record`、`dependency_review`、`adaptation_proposal` 已覆盖版本/来源/评估/复核/计划提议的主要关联；导出 Markdown 已含 `条目标识` 可作为确定性匹配锚点（`KnowledgeService.java:382`）。

#### 五、业务影响

- 用户从分支导出 Markdown → 外部修改 → 通过 `/material/reuploads` 重新上传，可在匹配明确时更新原条目并追加版本；匹配不明时系统暂停入库并要求选择目标，不会静默覆盖错误条目；分析失败/目标异常时原知识不变；旧版本与旧评估保留，后续评估不把旧掌握度直接当作新版本结论；涉及计划只出现 pending 提议，不自动改 TodoList。

#### 六、技术影响

- **数据模型**：方案 A 需 1 个可空绑定列/或复用历史 JSON（最终字段名/是否加列待设计确认）；方案 B 零 DDL；均不新增知识状态枚举；若新增列/新 action_type 涉及 DDL/词表门禁，需先改 `db-design.md` 并走审批/迁移。
- **API/DTO**：需按 plan 4.2/4.3 定义/实现 `POST /material/reuploads`、`POST /material/reuploads/{reuploadId}/target` 及结果 DTO；需要明确 response 的 `matchStatus`/`requiresTargetSelection`、错误码（目标不存在/归档/并发 404/409/422）；如有独立 `reuploadId` 需确定生成/存储。
- **后端模块**：`material`（上传/任务/目标选择/Worker 暂停与后续入库）、`knowledge`（已有 point 更新、版本追加、来源链接、L1 pending 依赖）、`planning`（受影响计划查询与 pending proposal 生成，依赖 D-M1-04）；跨模块调用 `knowledge.application`/`planning.application`；不修改既有普通上传语义。
- **前端交互**：资料中心需支持“重新上传”入口、匹配结果/候选选择/目标选定、分析状态/失败提示；知识库展示新版本/旧版本/依赖待确认/计划提议提示（可复用现有依赖候选与规划提议页面）。
- **事务及幂等**：上传幂等（idempotency key 命名空间、任务唯一约束）、目标选择幂等/冲突、Worker 条件领取（只执行一次）、版本追加并发保护（行锁/版本号条件更新）、失败整体回滚（不能出现条目已改但版本/来源/依赖/提议不一致）；目标选择/重分析/版本/依赖/计划提议的原子边界需设计确认。
- **自动化测试**：恢复/重写 T116 用例（导出快照不回写、matched/ambiguous/unmatched、目标选择、版本追加旧版本保留、新增依赖 pending、旧评估/掌握度不沿用、计划仅 pending）、失败/冲突/并发/幂等测试；复用真实 MySQL 8.0.43 + FakeOpenAiServer；可能需要前端组件/E2E；不得把普通上传 `duplicate` 测试当 AC-25。

#### 七、文档修改影响

| 文档 | 是否需要修改 | 原因 |
|---|---|---|
| `spec.md` | 原则上**不需要**（业务规则 8.1.6/AC-25 已明确；若确认改变业务规则如匹配必须自动或重新定义 C 才需要，须所有者裁决） | 保持 AC-25 原文；不得用实现/设计反向削弱 spec |
| `db-design.md` | **取决于方案 A/C**：若增加可空 `analysis_task.reupload_target_entry_id`（或独立表/字段），需补字段/外键/索引说明并重新核验/签核（触发 DDL 门禁）；方案 B 不需要；如需新 AuditEvent action_type 值域也需评估 DDL CHECK | 以不新增未确认字段为原则；任何新增列/表必须写设计依据 |
| `plan.md` | **需要**：补 4.2/4.3 具体匹配规则/阈值/候选/目标选择/幂等/失败契约、4.6.2 设计细节、5.5 事务边界、测试/门禁说明；如改任务职责/阶段也需补 7.1 | 现 plan 4.6.2 保留设计细节待确认；实现前必须落文 |
| `tasks.md` | **需要**：更新 T116/T117 描述/依赖/前置条件、AC-25 矩阵证据状态（设计确认后再改），补充失败场景测试与文档同步；不改其他无关任务 | 记录设计确认结果与后续实施任务 |

#### 八、任务影响

- **T116**：待 D-M1-01 设计确认后，按确认契约修订/恢复测试（当前 `@Disabled` 暂存，未转绿），新增匹配/目标选择/冲突/幂等用例；保留现有红测历史但不得把禁用测试计入通过。
- **T117**：依赖 D-M1-01 设计确认 + T116（先红→绿）；如需新增数据库字段/迁移，增加 DDL 门禁/迁移任务前置（由授权流程处理），不得绕过。
- **关联**：`planning` 侧若引入依赖触发提议方法，与 D-M1-04 联动任务；`knowledge` 侧已有 point 更新/版本追加能力需增补/测试（可能与 D-M1-02 合并行为共享实现）；`material` 侧新增重新上传及目标选择接口/前端。**未分配正式新任务 ID，待所有者批准后在 `tasks.md` 落文**。

#### 九、风险

- 匹配算法/阈值未经真实样本验证可能误匹配或产生大量 ambiguous；首期应先确定性线索+人工选择，避免自动覆盖。
- 新增列/表触发 DDL 门禁及迁移签核；方案 B 的 JSON 承载可能带来并发与数据一致性隐患。
- 目标条目归档/删除、旧评估版本适用性跨 M1/M2 边界，若不在设计确认中明确，会造成后续实现返工。
- 重新上传与计划提议事务联动增加跨模块事务复杂度，需明确失败回滚语义。

#### 十、待项目所有者确认的事项

1. 是否批准方案 A（最小可空绑定列）还是方案 B（零 DDL，全 JSON/历史承载）或方案 C（独立实体/表）？
2. 匹配依据优先级与是否使用内容相似度？若使用，具体算法/阈值/候选上限/排序规则为何（`matched`/`ambiguous`/`unmatched` 判定）？
3. `sourceFileId` 字段的语义（导出源 original_file？原分析任务？可空？）与 `targetEntryId` 上传时指定的行为？
4. 匹配不确定时是否必须暂停入库直至 `POST /target`？等待期间 `analysis_task` 的状态/`processing_stage` 如何表达（不得新增任务状态的前提下）？
5. `reuploadId` 是否独立生成，与 `analysisTaskRef` 的关系？幂等键命名与重试/冲突规则？
6. 新/旧 `KnowledgePoint` 映射规则（标题/顺序/扩展导出 point 标识？）、旧点无匹配时是保留还是允许用户删除？
7. 实质性变化判定规则（空白/标点/格式归一化）及旧评估/掌握度指针处理（保持旧 `current_knowledge_version_id` 还是置空/待评估）？
8. 归档/废弃目标是否允许重新上传更新；目标删除/归档/并发修改的响应码与处理？
9. 更新后的依赖重分析范围（只新增 pending 候选还是也触发旧 active 边 `dependency_review`）？
10. 与 D-M1-04 的提议生成事务边界/幂等/失败策略是否按 D-M1-04 推荐执行？

---

### 决策 D-M1-02：AC-04 重复上传三选项裁决

#### 一、当前事实

- **已确认业务规则**：`spec.md` REQ-03（`:736`）要求检测上传内容与已有条目是否高度重复，重复时提示用户，在“合并到已有条目 / 仍作为新条目 / 取消”中选择；AC-04（`:2738`）要求三个选项、用户选择前系统不产生任何变更。三选项含义已由 spec 确认，**不得重新解释或替换**。
- `plan.md:481` 有接口骨架 `POST /api/v1/knowledge/entries/{id}/duplicate-decision`（merge/new/cancel、target；409/422），但全文未定义重复检测算法、阈值、候选排序、重复判定触发点、持久化流程、合并/新建/取消行为及 DTO；`db-design.md` 无独立重复裁决表/字段说明。
- 当前代码：`MaterialService.upload` 仅有请求幂等 key 的 `duplicate` 标记（同 key 重提返回既有任务，`MaterialService.java:88-93`、`buildUploadResult`）；`AnalysisTaskWorker` 解析成功后直接 `KnowledgeIngestionService.ingest` 创建 `knowledge_entry`（`KnowledgeIngestionService.java:54-113`）；`KnowledgeController` 无 `duplicate-decision` 路由；前端无三选项；无 AC-04 测试。**普通上传幂等不等于 AC-04。**
- `T022/T023` 任务标签含 AC-04 且状态 `[x]`，任务记录自述 AC-04 未实现，AC 矩阵行标“待执行”（`tasks.md:126-127/348`）。

#### 二、当前缺口

- 检测算法/依据/阈值；何时检测（抽取前或抽取后、上传前无法解析 PNG？）；检测范围（buffer/assigned、归档/废弃条目是否参与、是否同分支）；多候选排序/展示/上限；用户选择前的“无变更”边界（是否允许保留 `original_file`/`analysis_task`/`parsing_artifact`/历史记录）；待裁决状态持久化（现有表无专门字段/表）；裁决 API 路由与当前 `plan` 以 `/knowledge/entries/{id}` 为路径但裁决前可能尚未创建 entry 的矛盾；合并/新建/取消的持久化/历史/审计；重复裁决/并发/幂等；合并对版本/知识点/依赖/计划/生命周期的影响。

#### 三、可选方案

**方案 A（推荐）：抽取后/入库前拦截 + 复用现有任务/产物承载待裁决状态 + 确定性检测（无需新表）**

- 检测在 `AnalysisTaskWorker` 成功解析、调用 `ExtractionIngestion.ingest` 之前执行；对已抽取的条目标题/知识点文本与已有 `knowledge_entry`（建议范围：未删除且未归档/废弃；是否仅同分支待确认）做检测；不调用大模型决定是否重复（复用 `TextFeatureExtractor`/规范化文本比较；阈值/候选数由所有者确认；推荐确定性规则：精确标题/内容摘要匹配优先，相似度仅作候选排序/提示阈值）。
- 待裁决状态：复用 `analysis_task.processing_stage`（如 `duplicate_decision_pending`）+ `analysis_task_history.detail` JSON 保存候选/检测依据/决策记录；`parsing_artifact` 保存抽取结果；不创建 `knowledge_entry`/points/versions/deps；`task_status` 建议保持现有六态之一（推荐 `部分完成` 或 `待执行` 的明确阶段，待所有者确认，不新增状态）。用户选择前仅保留分析任务/原件/产物记录（是 AC-04 允许的追溯记录；需所有者确认“任何变更”仅指知识数据）。
- API：现有 `/knowledge/entries/{id}/duplicate-decision` 需修正/明确为基于待裁决任务或候选标识的端点（例如 `/material/tasks/{taskId}/duplicate-decision` 或 `/knowledge/duplicate-decisions/{id}`，具体路径由所有者批准并在 `plan.md` 更新；**不擅自新增契约**）；请求 `decision=merge|new|cancel` + `targetEntryRef`（merge 时必填）+ reason；同决策重复幂等 200，已处理后不同决策 409，目标不存在/不可用 404/409，缺少 reason/非法参数 422；响应返回结果状态/引用。
- 合并：复用 D-M1-01 的知识更新/版本追加/来源链接/依赖重分析机制：将新抽取内容合并到目标 `KnowledgeEntry`/`KnowledgePoint`（按标题/顺序映射，追加 `KnowledgeVersion`、保留旧版本、追加来源、L1 新依赖 pending；记录 `AuditEvent`/历史；若合并涉及实质内容变化，评估/计划按 D-M1-01/D-M1-04 处理，不自动改 active plan）；目标归档/废弃/删除时拒绝合并（依赖 D-M1-03 规则）。
- 仍作为新条目：待裁决状态转为正常入库（复用 `KnowledgeIngestionService` 创建新 entry in_buffer、v1、L1 候选）；记录决策历史/审计；不误合并。
- 取消：不创建/修改任何知识数据；将待裁决任务标记取消/结束（建议复用 `analysis_task` 已有 `已取消` 状态与历史原因，待所有者确认），原文件/任务/失败/取消记录保留；重复取消幂等；之后重新上传同内容需新任务（不自动重新提示旧裁决，除非重新上传）。
- 并发/幂等：`analysis_task` 行锁/条件更新防并发重复决策，同任务仅一个有效决策；上传 Idempotency-Key 复用现有唯一约束避免重复任务；不使用新的 `duplicate_decision` 表（若需长期多候选审计，可在 `AuditEvent.after_summary`/任务历史 JSON 留存）。

**方案 B：预创建缓冲区候选条目并标记待裁决（entry 级状态）**

- 检测到重复时先创建 `knowledge_entry`（in_buffer）+ 标记待裁决（需复用 `knowledge_entry` 现有字段？`organization_note` 不适合做状态；`buffer_status` 只有 in_buffer/assigned；没有 pending duplicate 状态），或在 `analysis_task` 保留同时创建 entry；需要额外状态字段/新表或把待裁决状态藏在 note/历史 JSON，且违反“用户选择前不产生任何变更”（若选择取消需删除/撤销 entry，可能留下审计痕迹）；**不推荐**（除非所有者明确允许先创建候选条目并视为非正式数据）。

#### 四、推荐方案

**推荐方案 A（入库前拦截、复用任务/产物/历史承载待裁决、三选项按 spec 严格实现、与 D-M1-01 共享知识更新能力）**。理由：满足 AC-04“选择前不产生知识变更”；不新增表/状态（符合 D-06/DDL 约束与极简原则）；复用现有分析任务/解析产物/版本/来源/依赖机制；无需新 DDL（若选现有 AuditEvent action_type 可用 `confirm`/`update`/`reject` 等语义；是否新增专门 action 代码见下文风险）。方案 B 与“选择前无变更”冲突且需要新增状态，不推荐。

#### 五、业务影响

- 用户上传可能重复的内容时，分析后看到重复候选与既有条目摘要，必须在合并/仍作为新条目/取消中明确选择；选择前知识库、图谱、计划引用均不变化；合并保留来源与版本历史，取消不产生新知识；解决普通上传幂等无法覆盖的重复条目问题。

#### 六、技术影响

- **数据模型**：方案 A 不加表/字段（待裁决状态放 `analysis_task.processing_stage`/历史 JSON；需确认是否接受 JSON 查询/索引限制）；若决定新增专用状态字段/裁决表则需改 `db-design.md` 并触发 DDL 门禁；`AuditEvent.action_type` 现有 CHECK 已列值不含 `merge/new/cancel`，建议复用 `confirm`/`update`/`reject` 或另案申请扩展词表（会触发 DDL-05/迁移核验）。
- **API/DTO**：需要修正/确认重复裁决端点路径（现 plan 路径以 entry 为 key 与入库前无 entry 的矛盾）、请求/响应 DTO、错误码；不改变三选项语义。
- **后端模块**：`material`（Worker 重复检测/拦截/待裁决状态）、`knowledge`（检测函数/相似度/合并/入库/版本/来源/依赖/审计）、可能需要 `knowledge` 暴露给 `material` 的查询/检测端口（跨模块走 application）；`planning` 仅经 D-M1-04（若合并触发计划影响）。
- **前端交互**：分析任务展示“待重复裁决”状态与三选项表单/候选列表；展示“选择前无变更”提示；选择后显示结果（合并目标、仍新条目引用、取消）；不提供“自动合并”。
- **事务及幂等**：检测到候选→保存状态不写知识数据；裁决单事务执行合并或新建/取消并写历史/审计；并发裁决行锁/条件更新；同请求幂等重放/异决策 409；取消后重复提交返回原取消结果；目标条目并发修改/删除需 409/404。
- **自动化测试**：必须先补 AC-04 测试（`KnowledgeFlowApiTest`/新增测试类）：重复检测/三选项目标/选择前无知识变更/合并后新旧版本与来源/仍为新条目/取消/重复提交幂等/并发裁决/目标异常/普通上传幂等不被误用；真实 MySQL 8.0.43；前端组件测试三选项。

#### 七、文档修改影响

| 文档 | 是否需要修改 | 原因 |
|---|---|---|
| `spec.md` | 原则上**否**（REQ-03/AC-04 三选项已确认；不改变三选项语义） | 仅在设计需要改变选项含义/新增状态时才需，不应擅自改 |
| `db-design.md` | **可能**：若选方案 A 复用现有字段则无需；若新增裁决表/字段/action_type 值域则必须补设计并核验/签核（触发 DDL 门禁） | 明确待裁决状态/审计的持久化方式 |
| `plan.md` | **需要**：补重复检测算法/阈值/候选/裁决流程/API 路径修正/DTO/失败码/事务边界/测试要求 | 现有 plan 仅有路由骨架，缺设计细节且路径与“选择前无 entry”可能冲突 |
| `tasks.md` | **需要**：修正 T022/T023 状态/记录/AC 矩阵；新增或明确 AC-04 的 M1 测试/实现任务，更新依赖与 M1 门禁证据 | AC-04 在 M1 任务标签中但未完成 |

#### 八、任务影响

- 建议新增/拆分 M1 任务（待批准后分配正式 ID，不擅自占号）：AC-04 契约/集成测试任务（先红）→ 实现任务（检测/待裁决状态/裁决接口/前端三选项/合并/新建/取消）；或明确并入 T022/T023 并重开其完成判据。
- 若方案涉及知识更新/版本/依赖，与 D-M1-01 的知识更新实现共享或按依赖排序；与 D-M1-03 目标归档/废弃限制联动；与 D-M1-04/D-M1-01 计划提议规则一致。
- 现有 T022/T023 必须先修正 `[x]` 与缺口一致性（由治理授权文档修订任务处理）。

#### 九、风险

- 检测阈值/算法未经确认可能导致大量误报或漏报；需先确定性规则+用户确认，避免自动合并造成数据污染。
- 待裁决状态放在 `processing_stage`/JSON 的可查询性、任务状态语义（`部分完成`/`待执行`）可能不直观，需 UI 明确展示并避免 Worker 重复领取。
- 合并与版本/依赖/计划/评估联动跨模块复杂，失败回滚与并发控制必须严格；若新增审计 action code/字段会触发 DDL 门禁。
- “用户选择前不产生任何变更”边界若不明确（是否允许原件/任务记录），可能出现合规解释分歧。

#### 十、待项目所有者确认的事项

1. 是否接受方案 A（入库前拦截、复用任务/产物/历史承载，无新表）？若要求新增专用表/状态字段，是否接受相应 `db-design.md` 修订与 DDL 门禁？
2. 重复检测范围：仅同分支还是全局已归类+缓冲区？是否排除已归档/已废弃/已删除条目？
3. 检测算法/阈值/候选数量与排序（是否复用 `TextFeatureExtractor`、阈值数值、是否多候选必须由用户选、候选上限）；是否允许精确标题/内容摘要优先？
4. “用户选择前不产生任何变更”是否允许保留 `original_file`/`analysis_task`/`parsing_artifact` 分析记录（仅禁止知识点/条目/版本/依赖/来源等知识数据变更）？
5. 待裁决任务状态/阶段命名（`待执行` vs `部分完成` + `processing_stage`），以及裁决 API 的最终路径/DTO（是否修正 plan 现有 `/knowledge/entries/{id}/duplicate-decision`）？
6. 合并的映射/版本/来源/依赖/旧评估/计划提议规则是否与 D-M1-01 完全一致？合并目标为已归档/已废弃是否一律拒绝？
7. 取消后的任务状态（建议 `已取消`）、重复取消/重复裁决幂等与冲突响应（200 replay/409）是否按方案 A？
8. 审计动作是否复用既有 `AuditEvent.action_type` 值（若需新增动作代码，是否接受 DDL/词表审批）？

---

### 决策 D-M1-03：AC-172～177 知识生命周期的阶段归属

#### 一、当前事实与逐项 AC-任务对应表

**权威要求**：`spec.md` 8.8（`:2184-2233`）、AC-172～177（`:2906-2911`）；`plan.md` 7.1：M1 通过条件明确列 AC-165～177，M4 通过条件也列 AC-172～177（`plan.md:1064/1067`）；`plan.md` 6.3 将 AC-172～177 归“生命周期与依赖复核”；`db-design.md` 4.3 已有 `knowledge_point.lifecycle_status`（六态 CHECK）、`dependency_review_status`（VARCHAR(24) NULL 独立标记），4.11 `dependency_review` 表已存在（`id/knowledge_point_id/dependency_id/trigger_reason/impact_snapshot/status(pending/resolved/dismissed)/resolution/created_at/resolved_at`，V1 `:486-502`）；4.8 `knowledge_version` 供版本快照（`:423-438`）；4.2 `knowledge_entry.buffer_status` 独立；4.11/15.1/15.3 删除/历史/事务规则；`knowledge_point` 无独立生命周期历史表（需用 `AuditEvent`/既有表或明确不足）。

**当前实现**：
- `PlanningMapper.java:123` `listPointsForPlan` 仅过滤 `lifecycle_status NOT IN ('已归档','已废弃')`；无将知识点流转到已归档/已废弃/恢复的 API/服务。
- `KnowledgeService`/`KnowledgeController` 仅查询/编辑内容单元/分支/依赖等；没有 lifecycle transition、review、dependency_review 业务；`KnowledgeMapper` 只有查询投影字段，无更新 lifecycle/dependency_review_status 的写方法（grep `lifecycle` 仅查询字段）。
- `KnowledgeDependency` 依赖治理/影响分析/历史/撤销已实现（T026/T027/T103/T104/T113）；`dependency_review` 表未使用、无 service/mapper；依赖变更→计划提议未实现（ISS-04，D-M1-04）。
- `tasks.md`：T026/T027（M1，`[x]`）标签含 AC-172～177，T026 正文要求“编写……影响分析与生命周期”测试；T045/T046（M4，`[ ]`）同时标签 AC-158～164、AC-172～177、AC-211～214（JSON 导入、归档/回收站/彻底删除、依赖复核、墓碑恢复）。
- `spec.md` AC-211～214 与删除三态（8.8.6/8.8.7）属于回收站/彻底删除/墓碑完整治理，不包含在 AC-172～177（除历史记录不得自动删除、依赖待复核外）；M4 T045/T046 同时承接这两组。

**逐项拆分表：**

| AC | 规则摘要 | 当前实现/字段 | 归属候选（M1/M4） | 可拆分性/前置 |
|---|---|---|---|---|
| AC-172 | 已归档不入新计划/推荐/日常任务；知识内容/来源/历史评估/学习记录/必要关联保留 | 仅计划过滤 `PlanningMapper:123`；状态字段存在，无归档操作/历史审计 | **M1 基础生命周期**（计划过滤已具备）+ M4 完整治理衔接 | 可拆：归档状态转换+计划过滤+保留测试可作 M1；与 AC-174/176 紧密 |
| AC-173 | 已废弃不入新计划/推荐/正式任务/新前置判断；保留内容/来源/历史/关联 | 仅计划过滤；无废弃操作；前置判断/推荐尚未实现（后续 M2/M3） | **M1 基础生命周期** + M2/M3 前置判断消费其状态 | 可拆：废弃转换+排除；新前置判断验收依赖后续阶段但状态过滤可测 |
| AC-174 | 已归档恢复为有效须审核+用户确认；保留原因/操作来源/历史 | 无恢复/审核服务 | **M1 基础生命周期**（若保留 M1 范围） | 与 AC-172 转出配套，建议一起做；需 API/审计/确认 |
| AC-175 | 已废弃重新启用须重新审核内容并经用户确认；不得自动恢复 | 无 | **M1 基础生命周期**（若保留 M1 范围） | 需明确审核/确认交互与历史记录；动作/审计字段可能涉及 action_type |
| AC-176 | 归档/废弃不自动删除历史学习/测试/必要审计 | 现有 FK 无级联删除（V1 无 CASCADE）；无归档流程；无专门测试；评估/学习表已存在 | **M1 基础生命周期**（保留测试）+ M4 完整删除治理 | 可用真实数据构造+操作后查询验证；依赖 AC-172/173 |
| AC-177 | 归档/废弃存在下游有效依赖→触发依赖待复核；不得静默解除/转移/虚构替代 | `dependency_review` 表、`dependency_review_status` 字段、依赖影响分析/历史/撤销已存在；无 review 创建/处理/阻塞联动 | **M1 基础依赖复核**（推荐）+ M4 删除/替代完整治理 | 可复用 `dependency_review` 与 `DependencyService.computeImpact`；需明确 `dependency_review_status` 值/写法（D-01 受控词表！）与 pending/resolved 逻辑；与 D-M1-04 计划提议联动（依赖变化只提议） |
| 删除三态/回收站/彻底删除/墓碑 AC-211～214、AC-158～164 | 默认归档→移入回收站 30 天恢复→彻底删除逐条确认/墓碑恢复等 | 字段/表存在（`deletion_tombstone`、`cleanup_task`等），无实现 | **明确归 M4 T045/T046** | 不属于 AC-172～177 本体；不要把 M4 删除能力误当作 M1 生命周期验收替代 |

#### 二、当前缺口

- 无生命周期状态流转/恢复审核/依赖复核业务与 API；无 `knowledge_point` 生命周期更新 mapper/审计/历史实现；`dependency_review` 表/字段未使用；`dependency_review_status` 的值域/触发/解除/阻塞规则未设计（受 D-01 词表约束，不能自造）；无 AC-172～177 测试；T026/T027 任务标签/描述与 M1 完成状态不一致；`tasks.md` 与 `plan.md` M1/M4 双列 AC-172～177 造成范围归属不清。
- `Spec 8.8` 的“审核”具体交互/确认流程、归档/废弃是否允许直接操作、是否有替代知识点字段/表（目前无替代关系字段/表；AC-173 仅要求存在替代时记录、不存在不得虚构——当前不可记录替代，需确认是否需要设计）未定。

#### 三、可选方案（至少两种阶段划分）

**方案 1（推荐）：M1 补齐“基础生命周期治理”（AC-172～177），M4 T045/T046 仅负责回收站/彻底删除/墓碑/JSON 导入等完整数据治理**

- 划分：
  - **M1**：知识点状态流转（有效→已归档/已废弃；已归档/已废弃→有效，经审核确认；禁止普通恢复绕过审核；未允许其他转换需保持无效），状态变更原因/操作来源/审计/历史记录；计划生成过滤归档/废弃（已有，补测试）；归档/废弃不自动删除历史评估/学习/测试/审计（无 CASCADE+测试）；下游有效依赖触发 `dependency_review`（pending/resolved/dismissed），`knowledge_point.dependency_review_status` 按确认值域维护，不静默解除/转移/虚构替代，局部阻塞/影响提示；依赖变化生成计划提议（D-M1-04）。
  - **M4 T045/T046**：JSON 知识导入（AC-158～164）、归档后移入回收站/30天恢复/彻底删除/依赖逐条处理/删除墓碑（AC-211～214）及完整删除治理；删除流程可调用 M1 生命周期/依赖复核能力，不再把 AC-172～177 作为 M4 主体验收项（或仅做回归）。
- 需要结构/接口：现有 `lifecycle_status`/`dependency_review_status`/`dependency_review` 表/依赖治理历史可复用；**不需要新增表/字段**（若审计动作/`dependency_review_status` 值域需要新枚举，需先按 D-01 确认/更新 db-design CHECK；现有字段为 VARCHAR 无 CHECK 的 `dependency_review_status`，但要确认值域）。需新增/修改 API/DTO（生命周期/恢复/复核接口）、service/mapper、前端知识库管理操作（至少 API 与测试；前端可视范围确认）。无需把回收站/墓碑纳入 M1。
- 文档修改：`plan.md` 7.1 修订明确 M1 基础生命周期 vs M4 完整治理，消除 AC-172～177 双列重复；`tasks.md` 调整 T026/T027 与 T045/T046 标签/描述/依赖/AC 矩阵/任务状态（T026/T027 重开或新增 M1 生命周期实施/测试任务，不能仅留 `[x]`）；`db-design.md` 若需确认 `dependency_review_status` 值域/action_type 代码/替代关系需按 D-01/设计更新（可能触发 DDL/CHECK 门禁）；`spec.md` 业务规则不变（除非审核/替代规则补充解释）。

**方案 2：将 AC-172～177 整体（或除最小前置外）正式延期至 M4，M1 T026/T027 仅承担依赖治理，不再挂 AC-172～177**

- 划分：M1 仅保留已实现的“计划过滤归档/废弃状态”作为查询过滤，不实现流转/恢复/依赖复核；T026/T027 标签/描述/AC 矩阵移除 AC-172～177（或注明基础过滤不构成验收）；M4 T045/T046 完整实现 AC-172～177 + AC-211～214。
- 优点：不扩大 M1 范围/不延迟 M1，T026/T027 可合法为已完成（仅依赖治理）；缺点：明确违反当前 `plan.md` 7.1 M1 通过条件列 AC-165～177（需同步修订 plan.md 7.1 M1 范围并经所有者批准），且 M1 缺生命周期能力可能影响后续评估/计划/工作台展示（M1 已做计划过滤但有字段无业务，功能不完整）；M2 评估/后续阶段可能需要归档/废弃知识状态语义（如知识版本适用性/评估范围），会形成后续返工或跨阶段依赖。
- 文档修改：`plan.md` 7.1 M1/ M4 范围与 6.3；`tasks.md` T026/T027 标签/描述/AC 矩阵、T045/T046 及门禁说明；`spec.md` 不变；`db-design.md` 无需为延期新增（若后续实现需值域确认）。

**方案 3（可选折中）：M1 只做最小基础（AC-172/173/176 + 计划过滤 + 无删除保全），将 AC-174/175/177 恢复审核/依赖复核延期 M4**

- 缺点：AC-174/175 与 AC-172/173 状态机直接配套，拆分会导致出现无法恢复的归档/废弃状态、生命周期状态机不完整；AC-177 依赖待复核是依赖治理核心安全边界，若 M1 只做归档但无下游复核，可能违反 spec 8.8 的“不得静默解除/替代/待复核”。因此**不推荐**，若选必须明确为临时受限并仍是 M1 验收缺口/门禁阻塞项。

#### 四、推荐方案

**推荐方案 1（M1 补齐基础生命周期 AC-172～177；M4 T045/T046 聚焦回收站/彻底删除/墓碑/JSON 导入等完整治理）**。理由：当前 `plan.md` 7.1 明确把 AC-165～177 列入 M1 通过条件；现有 `lifecycle_status`、`dependency_review_status`、`dependency_review` 表、计划过滤、依赖治理/影响分析/历史记录已提供实现基础，无需新表；相比延期 M4，方案 1 保持 M1 计划闭环且不把完整删除治理混入 M1；M4 仍保留完整删除/回收站/墓碑，不丢失治理能力。若所有者选择方案 2，必须先批准修改 `plan.md` 7.1 M1/M4 范围及 `tasks.md` 标签/AC 矩阵，否则不能以此规避 M1 门禁。

#### 五、业务影响

- 方案 1：用户可归档/废弃知识点，归档/废弃后不再进入新计划/日常任务；恢复需审核确认并留痕；下游依赖被标记待复核并局部阻塞，不静默失效；历史记录保留；符合 Spec 8.8 完整体验。方案 2：M1 无归档/废弃/恢复操作，只有未来 M4 才可用；M1 验收范围缩小但需文档明确变更。

#### 六、技术影响

- **数据模型**：方案 1 复用现有 `knowledge_point.lifecycle_status`（已有六态 CHECK）、`dependency_review_status`（需确认值域/是否 D-01 词表）、`dependency_review` 表（已有 pending/resolved/dismissed CHECK）、`AuditEvent`/`KnowledgeVersion`/依赖历史；无需新增表/字段（替代知识点关系无字段/表，建议首期不虚构替代，AC-173 仅在存在替代时记录；若需替代关系字段/表需另立设计+DDL，非必须）。`AuditEvent.action_type` 现有 CHECK 是否支持归档/废弃/恢复动作需核对（已有 `archive`/`restore`/`confirm`/`reject`/`update` 等；`已废弃`可能需要 `update` 或新增代码；新增代码需 DDL/词表审批）。方案 2 无 schema 变化但需文档范围修改。
- **API/DTO**：需新增/明确知识点生命周期转换/恢复审核/依赖复核查询处理 API、DTO、权限/确认要求、错误码（409 非法状态转换/413/422 等）；`plan.md` 4.2 需补/调整路由契约；`KnowledgeController` 扩展；前端知识库管理需展示/操作/确认/历史（最小范围由所有者确认）。
- **后端模块**：`knowledge`（lifecycle service、dependency review、审计/历史、事件/影响）、`planning`（计划过滤已存在，可能需要依赖复核阻塞/影响任务；D-M1-04 联动提议）、`governance` 审计写入（按现有 AuditEvent）；遵循跨模块 application 边界。
- **前端交互**：知识点生命周期状态/归档/废弃/恢复审核/待复核标识与确认；归档/废弃对计划影响的提示；依赖复核列表/处理；无删除/回收站（M4）。
- **事务及幂等**：状态转换与审计/历史/依赖复核触发同事务；并发生命周期变更行锁/条件更新；恢复审核确认幂等/重复提交；失败整体回滚；依赖复核与计划提议的事务边界按 D-M1-04。
- **自动化测试**：方案 1 新增真实 MySQL 8.0.43 集成测试：六态转换合法/非法、归档/废弃计划排除（新生成计划、已有计划任务影响/不静默改）、恢复审核/确认、历史评估/学习/测试/审计不删除、依赖待复核创建/不静默解除/转移/虚构替代、局部阻塞、并发/回滚/审计；前端组件测试（如范围包含）；T026/T027 重开/新增任务。方案 2 只需测试/文档同步既有过滤与依赖治理，AC-172～177 无 M1 验收。

#### 七、文档修改影响

| 文档 | 是否需要修改 | 原因 |
|---|---|---|
| `spec.md` | **一般否**；若明确“审核流程/替代知识点/不存在的替代规则”业务补充需所有者批准 | 8.8/AC-172～177 已有业务规则；不把未定细节写成既定 |
| `db-design.md` | 方案 1 若复用现有字段/表**无需结构修改**；若确认 `dependency_review_status` 值域/CHECK、或新增替代关系/生命周期历史表、或扩展 `AuditEvent.action_type` 代码值，需要按 D-01 更新并核验/签核（触发 DDL 门禁）；方案 2 一般无需 | 值域/枚举/新增字段必须走 D-01 |
| `plan.md` | **需要**：明确 M1 基础生命周期与 M4 完整删除/回收站/墓碑的边界；补 API/DTO/流程/事务/测试与 `7.1` 双列冲突修订；方案 2 则修改 M1 范围 | 当前 M1/M4 均列 AC-172～177 + M1 任务标签不一致 |
| `tasks.md` | **需要**：重划/修正 T026/T027 与 T045/T046 的标签、正文、依赖、AC 矩阵、状态；新增/重开基础生命周期测试/实现任务（若方案 1）；同步门禁章节 | 任务归属与验收状态必须准确；不得只在报告说明延期 |

#### 八、任务影响

- **方案 1**：建议新增/重开 M1 生命周期测试任务（先红）与实现任务（可拆分为生命周期状态/恢复审核/依赖复核/测试），或明确扩展 T026/T027 并重开其完成判据（需所有者/治理批准）；T045/T046 保留 M4 回收站/彻底删除/墓碑/JSON 导入，移除或降级 AC-172～177 重复主体验收；依赖 D-M1-04 计划提议、D-M1-01/02 知识更新/合并对归档目标限制；门禁 M1 需补证据；可能需 D-01/DDL 任务前置仅当值域/字段变更。
- **方案 2**：不新增 M1 实现任务；修改 T026/T027 标签/记录/AC 矩阵并保留依赖治理；T045/T046 承接 AC-172～177 + AC-211～214；修改 plan 7.1 M1 通过条件并获批准；M1→M2 门禁不再以 AC-172～177 卡关（但需其他 P1 关闭）。
- **方案 3**：明确为不推荐，若选需新增 M1 部分任务并记录 AC-174/175/177 延期/阻塞，门禁仍需按老板裁决。

#### 九、风险

- 方案 1：扩大 M1 范围、延迟验收；需新增 API/前端/测试，且 `dependency_review_status`/action_type 值域若未确认有 D-01 风险；并发状态转换/依赖复核事务复杂；`dependency_review` 与计划任务局部阻塞联动需设计。
- 方案 2：需修改已签核 `plan.md` 7.1 和任务映射，若未获批准则违反治理；M1 生命周期能力缺失可能影响后续 M2 评估/知识版本适用性/计划推荐；验收范围变化可能引起质量风险。
- 复用现有字段时需确认历史记录/审计是否满足“变更原因、操作来源和历史记录”全部要求（可能需补充审计事件字段/查询）。

#### 十、待项目所有者确认的事项

1. 选择方案 1（M1 补齐基础生命周期 AC-172～177，M4 删除/回收站/墓碑）+ 还是方案 2（AC-172～177 正式延期 M4 并修改 plan 7.1/tasks 标签与门禁）？是否接受方案 3 折中（明确不推荐理由）？
2. 若选方案 1：是否允许先重开/调整 T026/T027 或新增 M1 生命周期任务（需要正式任务 ID 与字段）？是否包含前端 UI 到 M1？
3. 生命周期转换的 API/交互细节：归档/废弃/恢复审核确认的请求字段、是否需要额外审核角色/状态（当前仅 `owner`）、是否允许普通 API 直接归档/废弃（需确认）。
4. `dependency_review_status` 及 `AuditEvent.action_type` 具体值/代码（是否沿用现有 `archive`/`restore`/`confirm`/`update` 等；若需新值是否接受 D-01/DDL 检查）。
5. AC-173 的“存在替代知识点时记录替代关系”当前无字段/表：首期是否明确不提供替代关系记录（仅保证不虚构）还是需要设计新增字段/表（会触发 DDL 门禁）？
6. `dependency_review` 的触发/解除/阻塞/计划提议边界与 AC-174/175/177 的验收测试口径；是否需要与 D-M1-04 同时设计？

---

### 决策 D-M1-04：依赖变更触发学习计划调整提议（与今日学习记录触发区分）

#### 一、当前事实

- **权威要求**：`spec.md` 8.1.3（`:1531-1536`）：依赖关系变化或失效时立即分析受影响知识点、学习顺序和现有计划并生成计划调整提议；只有用户确认后才创建新的正式计划版本；不得静默修改/删除/替换正在执行的 TodoList 任务；拒绝调整保留当前有效计划。8.1.2 第 6 条、AC-21（`:2755`）/AC-22（`:2756`）：系统基于今日学习记录提出重排提议；用户确认则剩余计划按提议变更，拒绝则不变；系统不得静默覆盖用户手动调整。8.4.7（`:1883-1888`）：用户手动调整保护、提议须展示原因/任务增删移动/顺序/预计时间变化、用户确认后才创建新版本，拒绝/暂不处理保持当前有效计划。
- `plan.md` 2.3.2/5.5.2?（事务边界条目）：依赖变更确认/创建/修订/替换/撤销与历史/影响分析同事务；影响正式计划时只生成 `AdaptationProposal`，不创建计划版本（`plan.md:757`）。`tasks.md` T026/T027 标签含 AC-21/22 且完成判据含“受影响计划只产生提议”；T030/T031 标签 AC-21/22 基础计划；T040/T041（M3）标签 AC-39/40/41/165～171 负责“计划调整提议、用户确认/拒绝及正式计划版本切换”。`plan.md` 7.1 M1 通过条件含 AC-15～26（含 AC-21/22），M3 含 AC-28～41/49 等。
- **当前代码**：
  - `PlanningService`（M1 已实现）：`createReorderProposal(reason, fromDate)` 基于当前 active 计划创建 pending `AdaptationProposal`（未变更 active）；`decideProposal` accept/reject/defer（接受时校验 active 与提议基准一致、生成新 active 版本；拒绝/暂缓不改 active；网关/手动调整保护）；无依赖变更/知识变化入参，仅显式 HTTP 调用 `POST /planning/proposals`（`PlanningController`/`PlanningService`）。
  - `DependencyService`：`computeImpact`（`DependencyService.java:383-429`）返回 `impactedPointRefs`、`impactedEntryRefs`、`paths`，构造 `new ImpactSummary(refs, entries, paths)`（`:429`），未填充 `affectedPlanVersionRefs`；`create`/`revise`/`replace`/`revoke`/`decide` 只生成 `ImpactSummary`，不调用 `planning` 服务，不创建 `AdaptationProposal`；`DecisionResult` 等有 `planProposalRef` 字段但无生成逻辑（search 仅字段定义）。
  - 前端 `KnowledgeView` 依赖表/候选确认无计划影响/提议提示；`PlanningView` 展示 `proposals` 列表/接受拒绝暂缓（基于手动创建），但无依赖变更来源展示/过滤（最新版仅列出全部）。
  - 测试：`DependencyGovernanceApiTest`/`DependencyConfidenceDisplayTest`/T113 测试未验证依赖变更生成计划提议；`PlanningApiTest:411-505` 只验证显式创建提议的 accept/reject/defer 与手动调整保护；无今日学习记录自动触发测试。`M1-execution-report.md:49` 与任务记录承认未自动触发由历史记录重算提议；T027 记录承认计划引用为空。

#### 二、当前缺口

- 触发分类未明确拆分：A 知识依赖新增/修改/撤销/失效（含端点替换、拒绝/撤销、归档/废弃导致的依赖失效，见 D-M1-03）；B 今日学习记录/任务完成情况触发剩余计划重排建议（显式/自动、日期口径、输入数据、算法）。
- A 类：如何识别受影响的有效计划版本（`learning_plan_version` status=active? 全部保留版本? 仅 active 的 tasks 关联受影响 point？`affectedPlanVersionRefs` 返回值）；如何生成 proposal（重用 `PlanScheduler` 重新生成/只调整受影响任务/保留手动调整？）；`planProposalRef` 与 `AdaptationProposal` 关联；事务边界（依赖变更同事务失败回滚 vs 提交后异步失败？）；创建失败处理/重试/幂等；多个 pending 提议；不静默修改 active 计划/Todo；前端展示。
- B 类：AC-21 是否要求自动触发（当前仅显式 `POST /planning/proposals`）；M1 基础 vs M3 完整自适应规划职责边界；输入/算法未确认（今日学习记录来源 `learning_time_record`/`task_status_history`/`daily_task_group`？如何重排？用户手动调整保护如何纳入 basis？）。
- `impact` API/响应中 `affectedPlanVersionRefs` 为空；接口契约未定义依赖变更响应 `planProposalRef`；前端无提示。

#### 三、可选方案

**A 类（依赖变化触发）方案 A1（推荐）：同事务检测受影响 active 计划并生成 pending `AdaptationProposal`，复用现有 `PlanningService` 调度/接受流程**

- 步骤：依赖变更事务内（依赖写入/历史/影响分析后）查询当前 active `learning_plan_version`（若不存在则 `affectedPlanVersionRefs=[]`、不生成）；从 active 计划任务/快照中筛选其 `knowledge_point_id` 属于 `impactedPointRefs` 的任务；若有受影响任务，调用/提供 `planning` 新方法（例如 `createDependencyImpactProposal(trigger...)`）基于 active 计划快照和当前依赖图用现有 `PlanScheduler`（同分支、同 dailyBudget/startDate、同 goal/estimate snapshot、仅 active hard 依赖约束）重新生成候选计划，计算 diff（新增/移除/日期/顺序/时间变化），创建 `adaptation_proposal`（status pending，`current_plan_version_id=active.id`，`basis_snapshot` 标记 `triggerType=dependency_change`、依赖变更标识/事件引用、planRef，`reason_snapshot` 展示受影响依赖/原因，`diff_snapshot` 展示任务变化/时间变化），返回 `planProposalRef`；**不修改 active plan/任务状态/TodoList**（不执行 proposal，用户才决定）。
- 幂等：同一 active plan version 的 pending proposal 处理：可用 `PlanningMapper.lockActivePlan()` 串行化/或检查当前 pending 提议的 `basis_snapshot` 触发标识；若无变更（diff 空）不创建或返回已有；重复同一依赖变更事件不重复创建（建议以 `dependencyChangeRef`/proposal `basis_snapshot` 匹配，必要时用应用级锁；不新增唯一键以免 DDL）；不同依赖变更连续发生时可更新/保留原 pending 或产生新 pending 需所有者确认（推荐：仅保留一个 pending，按最新 active 重新生成/记录替换关系需设计）。
- 失败处理：同事务若 proposal 生成失败抛业务异常→整个依赖变更回滚并显式报错（强一致；或者若所有者选择依赖变更必须成功而提议可重试，则需持久化重试机制，不能用静默失败/内存队列；建议首期同事务失败回滚，避免半状态）。
- 用户接受：复用 `decideProposal` accept，校验当前 active 未被手动调整/替换（已有基准校验，手动调整后旧提议 409），生成新 active 版本；拒绝/暂缓保持不变。
- 前端：依赖变更/确认/撤销响应及依赖影响页展示受影响计划版本与 `planProposalRef`，链接到计划中心待确认提议；提议列表标注来源/原因/差异。

**A 类备选 A2：依赖变更后异步/后置生成提议（仅提交依赖事务，提议生成失败记录待重试）**

- 优点：不因提议生成失败阻塞依赖变更；缺点：需持久化待重试任务/状态（不得用内存/日志伪造；现有 `AdaptationProposal` 无失败状态；需新增表/字段或扩展 job 模型→可能 DDL 门禁）、存在短暂不一致/丢失风险；不推荐首期。
- 备选 A3：只返回影响分析/受影响计划引用，不自动生成 proposal，由用户手动点击创建（当前行为）；不满足 spec 8.1.3“并生成计划调整提议”及 T027 完成判据；只能作为临时限制，需所有者明确批准范围变更。

**B 类（今日学习记录触发）方案 B1（推荐）：M1 仅保留“按需/显式生成重排提议”（现有算法覆盖剩余任务重排），自动触发归 M3 T040/T041 完整自适应规划**

- 依据：M1 目标是基础计划与 Todo；`planning` 已实现基础 `createReorderProposal`（基于当前 active/剩余任务重排）与手动调整保护；M3 T040/T041 正是完整计划调整提议/自动规划；建议 M1 明确 AC-21 的前半段“系统已提出提议”由显式/按需入口触发（或今日记录保存后用户操作生成），自动触发/优先级/耗时/掌握度驱动归 M3；需同步修改 `plan.md`/`tasks.md` 范围与 AC-21 验收证据说明（如果所有者同意）。 
- 若所有者要求 M1 实现自动触发：M2 方案 B2：在保存每日学习记录/任务状态完成时调用现有重排算法生成 pending proposal（使用 `task_status_history`/`learning_time_record`/当前 active 任务剩余；保持只生成 proposal、不改 active）；需要定义触发时机（每次记录？每日结束？去重/幂等）、输入口径、与手动调整保护（basis snapshot 记录手动调整）、测试；可增加轻量服务方法，但不应扩展成完整 M3 优先级/耗时/评估驱动引擎。 
- A/B 共享提议实体与接受/拒绝/暂缓流程（`AdaptationProposal` + `decideProposal`）；差异在 `basis_snapshot`/`reason_snapshot` 的 `triggerSource` 标记（如 `dependency_change` / `today_study_record` / `reupload_correction` / `manual`）和生成输入；建议共享实体和确认流程，不新增表/字段（JSON 承载来源/依据），前端按 source 展示。

#### 四、推荐方案

- **A 类推荐 A1**：依赖变更同事务生成 pending `AdaptationProposal`（复用 `PlanScheduler` 与现有接受流程），返回 `affectedPlanVersionRefs` 与 `planProposalRef`，不修改 active/Todo；失败回滚显式报错；幂等和 pending 共存策略见待确认事项。
- **B 类推荐 B1**：M1 保留基础/按需重排提议（或经所有者批准最小自动触发），完整自动规划/优先级/耗时/掌握度驱动归 M3 T040/T041；不建议在 M1 重建完整自动规划引擎。
- 两者**共享 `AdaptationProposal` 实体与接受/拒绝/暂缓流程**；建议用 `basis_snapshot`/`reason_snapshot` JSON 区分触发来源（不新增字段/表）。

#### 五、业务影响

- 依赖变化后用户会在计划中心看到受影响计划/任务变化说明及 pending 提议，可确认/拒绝/暂缓；未确认前现有计划/Todo 不变，避免静默改动。今日学习记录驱动的“自动建议”在 M1 若按 B1 则需要用户手动触发/后续 M3 自动；如选 B2 则在记录后自动出现 pending 提议。

#### 六、技术影响

- **数据模型**：复用现有 `adaptation_proposal` 全部字段（`current_plan_version_id`、`proposed_plan_snapshot`、`diff_snapshot`、`reason_snapshot`、`basis_snapshot`、状态等），无需新表/字段；若需要独立幂等键/失败重试状态则可能需要新增字段/表→DDL 门禁（建议 A1 同事务避免）。
- **API/DTO**：依赖 create/revise/replace/revoke/decision 响应需明确返回/填充 `affectedPlanVersionRefs`、`planProposalRef`（现有 `ImpactSummary`/`DecisionResult` 字段可复用；需 plan 4.2/4.3 明确）；规划 API 现有 `/planning/proposals`/decision 可复用；如需查询提议来源/过滤需 DTO 扩展。
- **后端模块**：`knowledge.application.DependencyService` 需调用 `planning.application` 新增方法（跨模块仅 application 层）；`PlanningService` 新增基于依赖/受影响计划生成 proposal 的方法（锁 active、复用 `PlanScheduler`、diff 计算、手动调整保护）；同事务（同一 `@Transactional`/数据源）或明确事务边界；避免循环依赖（planning 不反向依赖 knowledge，或通过接口参数传递受影响 point refs/task diff）。
- **前端交互**：知识库依赖变更结果/影响面板显示受影响计划与提议入口；计划中心提议列表显示来源/原因/任务差异/时间变化/顺序变化，保留接受/拒绝/暂缓及手动调整保护；`Workspace` 待处理事项已统计 pending plan proposals（无需改）。
- **事务及幂等**：A1 同事务：依赖变更 + 历史 + 影响分析 + proposal 创建；失败整体回滚并显式错误；`lockActivePlan` 防并发；proposal diff 空不创建/返回已有；同触发重复幂等；提醒：依赖变更事务与 `adaptation_proposal` 均为同库 MySQL，可原子；若采用跨模块 proxy，确保传播 REQUIRED。
- **自动化测试**：依赖变更（创建/修订实质变化/替换/撤销/拒绝/归档废弃联动）→ 受影响 active plan 识别、proposal 生成/pending/diff/reason/basis、`planProposalRef`、失败回滚、并发/幂等、拒绝/暂缓不改 active、接受创建新版本且手动调整保护 409；今日记录触发按范围选择补测；真实 MySQL 8.0.43。

#### 七、文档修改影响

| 文档 | 是否需要修改 | 原因 |
|---|---|---|
| `spec.md` | 若仅按现有 8.1.3/AC-21 实现则**无需**；若决定将 AC-21 自动触发延期 M3/调整范围，需所有者评估是否仅修订 plan/tasks 范围（不改变 spec AC 原文） | 不改写既定业务规则；区分实现阶段归属 |
| `db-design.md` | 方案 A1/B1 复用表/JSON 字段**无需**；若选 A2 需持久化失败/重试/唯一键或扩展 proposal 字段则需设计/核验；若新增触发来源字段/表触发 DDL 门禁 | 保持现有表结构优先 |
| `plan.md` | **需要**：补充 8.1.3 实现流程/事务/API/DTO、`planProposalRef` 契约、A/B 触发边界、M1/M3 职责（T040/T041 与 T027/T031）、测试要求；明确 B1 范围 | 现 plan 仅原则性要求；T030/T031/T040/T041 职责需清晰 |
| `tasks.md` | **需要**：T026/T027 完成判据/记录与 AC-21/22 证据；新增/调整 M1 依赖→提议实现/测试任务（或明确 T027/T031 扩展）；明确 B 类自动触发归 M3 T040/T041/或 M1；更新 AC 矩阵/门禁 | 修复 ISS-04/ISS-09 与任务状态不一致 |

#### 八、任务影响

- A 类：新增/扩展 M1 任务（可并入 T027/T031 但需重开完成判据，或新增“依赖变更→计划提议集成测试/实现”任务），依赖 T027/T031 与 D-M1-03（生命周期触发）；与 D-M1-01（重新上传重分析触发）共享 planning proposal 接口。
- B 类：若选 B1，T030/T031 基础提议完成，AC-21 自动触发/完整规划归 M3 T040/T041，同步 plan/tasks；若选 B2，M1 增加今日记录触发实现/测试任务（不替代 T040/T041 完整引擎）。
- 任务依赖：A1 依赖 `DependencyService` 影响分析 + `PlanningService` 提议应具有一定消息/接口；建议先完成 D-M1-03 范围决策（因为归档/废弃可能触发依赖变化），再实施 A1；A 与 B 共用 proposal 接受流程无需重复开发。

#### 九、风险

- A1 把提议生成放进依赖变更事务会扩大事务范围/锁持有时间，可能与计划锁顺序产生死锁风险；需固定锁顺序（依赖行锁→分支锁→active 计划锁）并测试并发；若失败回滚依赖变更，用户操作可能失败（需显式错误、可重试）。
- `PlanScheduler` 基于当前分支/目标/预算快照重生成可能覆盖用户手动调整；必须把当前 active/手动调整作为基准/保留，建议只对受影响任务提出 diff 或校验手动调整并记录 basis；需测试 AC-22。
- A2 无持久化重试会导致静默丢失（违反失败显式原则）；A3 不满足 spec 8.1.3。
- B 类范围不清会导致 M1/M3 重复/弱化；AC-21 自动触发若不明确算法可能产生任意规划规则，违反“不虚构优先级/权重”。

#### 十、待项目所有者确认的事项

1. A 类是否按 A1（依赖变更同事务生成 pending proposal）实施？失败时是回滚依赖变更并报错，还是允许依赖变更成功但记录失败（后者需持久化重试设计）？
2. 受影响计划范围：仅当前 active 计划，还是全部保留历史版本（建议仅 active 生成 proposal；`affectedPlanVersionRefs` 是否含 superseded 需确认）？
3. A 类生成 proposal 的算法：是否复用当前 `PlanScheduler` 按 active 快照重新生成并只做 diff？是否保留用户手动调整（如何标记/保护）？受影响任务局部修改还是整计划重算？
4. 提议幂等/共存：同一 active 版本多次依赖变更是否只保留一个 pending（更新/替换）还是允许多个？是否需要在 `basis_snapshot` 记录触发事件 ref（不新增字段）？并发锁顺序？
5. B 类 AC-21 在 M1 的验收边界：按 B1 保留显式/按需提议、自动触发归 M3，还是要求在 M1 实现基于今日学习记录自动触发（B2）？若 B2，触发时机/输入/算法/去重规则是什么？
6. 前端展示范围：依赖变更响应/知识页提示/计划中心提议来源与差异展示是否纳入 M1 前端任务？
7. 是否接受用 `basis_snapshot`/`reason_snapshot` JSON 的 `triggerSource` 标记来源而不新增表/字段；若需要独立幂等键/失败重试字段，是否接受 DDL 门禁？

---

### 决策 D-M1-05：Q-04 结论 C 的语义闭环

#### 一、当前事实

- `spec.md#8.12.3.1`（`:2569-2572`）：C 定义标题“已确认服务商执行，但无法取得真实用量”；正文：“**仅在执行结果有证据支持时**更新执行状态；`usage_truth_status` 标记为 `unavailable`；**不得伪造** actual Token 或费用；**不得仅因 Owner 完成核查就自动释放全部额度预留**；后续账本调整必须依据可核验的服务商账单或其他可靠证据，并追加 `adjust` 事件。”
- `db-design.md` 9.4（`:685`）表：C 行 “`status`：有证据支持时才更新（否则保持 `running`）；`usage_truth_status`：`unavailable`；用量记录：不得伪造 actual 用量；账本事件：不得仅凭核查释放全部预留；后续按可核验账单追加 `adjust`”。D-07（`decision-closure-report.md:806`）已批准 status 四态/AITask 独立。
- `plan.md` 4.2（`:532`）/4.3（`:603`/`:618`）：POST verification 请求 DTO 轮廓字段 `outcome`（A/B/C/D）、`actualTokens?`（仅 A 必填）、`evidenceRef`（必填）、`reason`（必填）、`confirmation`；C 描述“仅在有证据时更新 `status`、`usage_truth_status=unavailable`、不释放预留（后续凭账单 `adjust`）”。`plan.md` 5.5.1（`:821-834`）事务步骤含 C 不释放/不改用量记录，等待证据后 `adjust`。
- `tasks.md` T107（`:261`）完成判据：“A→`succeeded`、B→`failed`、C 有证据才更新、D 保持 `running` 不改状态”；TC-Q04-04（`:275`）预期：“`usage_truth_status = unavailable`；不释放预留、不写 actual；后续凭账单追加 `adjust`”（未明确 status 断言）；TC-Q04-02/03 明确 A/B status。
- 当前代码：`InvocationVerificationService.java:223-235` case "C" 调用 `updateInvocationResult(invocation.id(), invocation.status(), ...)` 固定保持原执行状态，设置 `usage_truth_status=unavailable`；不写用量/不释放；`resultStatus="succeeded"`（审计行 result_status，不是 invocation status）；`SettingsAiController.java:144-145` 请求 DTO 只有 outcome/actualTokens/evidenceRef/reason/confirmation，没有执行结果证据字段；`InvocationVerificationApiTest.java:253-311` C 测试断言 status=running、usageTruthStatus=unavailable、不释放/不写用量/无 ledger；D 保持 running+pending。
- DTO/DB：无需新增 DB 字段即可改变 `status`（四态已存在；`usage_truth_status` 已有 `unavailable`）；但若增加请求字段属于 API/DTO 契约变更，需更新 `plan.md` 4.2/4.3/6.2 及测试；可选地不复用 `actualTokens` 字段（C 不应带 actualTokens，现有校验禁止非 A 带）。

#### 二、当前缺口

- C 的“执行结果已确认/执行结果未知”与“有证据支持更新 status”的具体业务定义未闭合：`evidenceRef` 是必填核查依据，但未说明它是否、如何证明执行结果成功/失败；请求 DTO 无结构化字段表达证据支持的结果；TC-Q04-04 与 T107 判据对 status 的期待不完全一致；审计 after_summary 目前记录 statusAfter 原值；若 C 要更新状态，需要明确允许取值（仅 `succeeded`/`failed` 或也可保持原值）、需要哪些证据类型/引用、失败/矛盾处理、幂等/冲突、AITask 状态是否联动、审计与测试。

#### 三、可选方案（至少两种合理解释）

**解释 C-1（保持现状，语义收窄）：C 仅表示“已确认服务商执行过，但用量不可取得且未提供可确认执行成败的执行结果证据”，因此 `status` 保持原值（通常 `running`）**

- 设计：`evidenceRef` 仅作为“已执行”的依据；不解释为成功/失败证据；C 永不改变 `status`（保持 `running`）；`usage_truth_status=unavailable`；不写用量/不释放/不 settle；审计 outcome=C、前后 status 相同、usage 变化记录；幂等/冲突按现有规则。
- 与 spec 一致性：满足“不得伪造/不释放/不置成功”安全底线；但 spec 原文“仅在执行结果有证据支持时更新执行状态”中的“有证据支持时更新”永不在 C-1 触发（除非证据只证明执行），属于对条款限缩解释；需在 plan/tasks 明确“C 请求仅证明已执行，不构成执行结果证据；若需更新状态必须另有独立证据流程”——当前无独立证据流程，因此只能保持原状态。若所有者接受此业务事实，T107 完成判据“C 有证据才更新”应改为“C 无结果证据时保持原状态”或补充说明。
- 影响：无需 API/DTO/DB 变更；只需明确文档/测试；T107 C 判据需修订（或承认字面未闭合）；后续若要执行结果更新另立设计。

**解释 C-2（推荐，受控证据字段）：C 表示已确认服务商执行但用量不可得；当请求携带可核验的“执行结果证据”时，允许在证据支持范围内更新 `status`（仅 `succeeded` 或 `failed`），否则保持原 `running`**

- 设计：
  - 在 `VerificationRequest` 增加可选/条件字段（具体命名待所有者确认，例如 `executionOutcome` 或 `evidenceStatus`，取值仅 `succeeded`/`failed`；不得任意字符串；若不带此字段则按 C-1 保持原状态）；`evidenceRef` 仍必填且必须说明来源（实际实现可记录类型/引用字符串；不验证外部真实性但记录证据引用/原因）；
  - C + `executionOutcome=succeeded` → `status=succeeded`；C + `failed` → `status=failed`；C 无该字段 → 保持原状态；同时 `usage_truth_status=unavailable`；不写 actual 用量、不 settle/release；不因状态更新释放预留；保留 `failure_category`/证据/原因；`completed_at` 是否设置需确认（建议若 `status` 终态则设置完成时间；若保持 running 则不改）；`AITask.status` 是否同步更新（建议按执行结果更新任务状态但需确认；`AITask.status` 独立且不能与 invocation 混淆）；审计 `after_summary` 记录 evidenceSupportedStatus/ outcome C / statusBefore/After / ledger 无处理 / evidenceRef/reason；幂等重放按既有 audit outcome C 判定（同结果 replay；重复请求带不同 executionOutcome 应 409 或按冲突，需确认）。
  - 与 spec 一致性：直接对应“仅在执行结果有证据支持时更新执行状态”“否则保持 running”（db-design 9.4 表），不伪造用量，不释放预留；不用改 D-07 四态/DB 字段（API DTO/plan 修改；若 owner 认为需结构化证据类型/独立证据记录，可进一步定义，但不新增表/字段优先）。
- 影响：API/DTO 增加可选字段（向后兼容老客户端不带时保持 running）；plan 4.2/4.3/6.2/5.5.1、tasks T107/TC-Q04-04、前端核查表单（可选选择执行结果证据/展示）需更新；测试需覆盖 C 无结果证据/有结果证据成功/失败/冲突/幂等/审计/账本；DB 不需要新字段（状态已存在）。

#### 四、推荐方案

**推荐解释 C-2（受控执行结果证据字段；不带该字段时保持现状 C-1 行为）**。理由：最忠实于 `spec.md#8.12.3.1` 原文“仅在执行结果有证据支持时更新执行状态”及 `db-design.md` 9.4“有证据支持时才更新（否则保持 running）”；不改变 D-07 四态、不伪造用量、不释放预留；通过“可选证据结果字段”区分“执行结果未知”和“执行结果已确认”，并以 `evidenceRef`/`reason` 留存依据。仅当项目所有者明确认定 C 的业务事实只包含“已执行但结果未确认”、不接受新增可选字段时，才选 C-1；此时须同步修订 T107 判据/测试措辞并接受 spec 条款的限缩边界。

#### 五、业务影响

- C-2：Owner 在确认服务商执行但无用量时，如果已有控制台/账单/工单证据能明确执行成功或失败，可记录执行结果并更新调用状态，同时保持用量不可得与预留不释放；无结果证据时仍标记待后续核查（status 保持未终结），避免伪造成败或用量。C-1：所有 C 都仅记录已执行、状态不变，Owner 不能通过 C 关闭执行状态（后续需其他证据/账单流程）。

#### 六、技术影响

- **数据模型**：C-1/C-2 均无需新增数据库字段/表；`AIInvocation.status` 四态已存在，`usage_truth_status` 已有 unavailable，`AuditEvent` 使用既有字段/JSON summary；若引入独立证据表/结构化证据列则触发 DB Design/DDL，不推荐。
- **API/DTO**：C-2 修改 `VerificationRequest`（新增可选执行结果字段）和 `InvocationVerificationResultDTO`（复用 status 返回即可）及校验/错误码（非法取值 422；C 带 `actualTokens` 仍 422；无结果字段保持原状）；C-1 无需 API 变更但需文档明确语义。
- **后端模块**：`InvocationVerificationService` 的 C 分支、审计 after_summary、幂等/冲突检测（prior outcome C + 不同执行结果证据的冲突规则）、`AITask.status` 同步决策；`SettingsAiController` DTO；不改变 A/B/D 行为与配额结算逻辑。
- **前端交互**：Q-04 核查表单 C 选项下可选填写/选择“执行结果证据支持的结论（成功/失败/未确认）”，明确提示不会写 actual/不会释放预留；结果反馈展示 statusAfter/usageTruthStatus/ledger 无新增；C-1 仅提示保持待核查。
- **事务及幂等**：仍单事务行锁/审计/幂等；C 状态更新后重复核查：同 outcome C 但证据结果不同是否 409（建议作为结论冲突，避免改写终态/状态）；C 状态更新为终态后不再允许 D/A/B 改写（遵循既有“终态不可回退”）；账本与用量不变；审计保持前后状态/证据。
- **自动化测试**：C-1 补/保留现状测试并明确断言；C-2 新增 C 无执行结果字段→保持 running、C+success→succeeded+unavailable+无释放/无用量、C+failure→failed+unavailable+保留失败分类/证据、非法字段 422、重复幂等、冲突 409、审计字段、不释放预留、不写 usage；不把 C 混入 A/B 账本预期。

#### 七、文档修改影响

| 文档 | 是否需要修改 | 原因 |
|---|---|---|
| `spec.md` | C-1/C-2 业务语义若严格按原文可**不改**；若选 C-1 限缩需所有者确认是否补充边界说明；若选 C-2 只是实现请求字段，不改 Spec 业务规则（但需确认是否需要文字澄清） | 原文已明确“有证据支持时更新，否则保持 running” |
| `db-design.md` | C-1/C-2 **无需**结构/值域修改（不新增字段/表，status/usage_truth_status 已定义）；若新增证据字段到 DB/新 action 代码才需走 DDL/词表 | D-07 四态不变 |
| `plan.md` | **需要**：C-2 更新 `VerificationRequestDTO`/验证规则/事务处理/响应/幂等/测试说明（4.2/4.3/5.5.1/6.2）；C-1 需明确 C 的证据语义与“不更新 status”边界 | 当前 plan DTO 与 C 描述存在解释空间，实现前需落文 |
| `tasks.md` | **需要**：T107 完成判据/记录、TC-Q04-04 预期、T105/T109 测试要求按所选语义更新；若 C-2 需 T108 前端表单适配 | 任务状态/验收判据与实际一致 |

#### 八、任务影响

- C-2：T107（实现 C 受控证据更新/审计/幂等/冲突）、T108（前端 C 选项表单/提示）、T105/T109（契约/并发/对账测试补充 C 场景）；或新增测试/实现子任务；需更新 plan DTO；无新 DB 字段/DDL。
- C-1：T107 记录补充边界说明、T105/T109 测试措辞/验收判据更新，明确未覆盖“有结果证据更新”并记录为设计边界；不新增任务。
- D-07 相关 `AIInvocation.status` 四态断言保持；不得把 `pending_verification` 写入 status。

#### 九、风险

- C-2 若新增可选字段，客户端/旧测试兼容性需验证（缺省保持 running）；`evidenceRef` 是文本引用无法防伪，不能宣称系统自动验证外部真实性；Owner 证明责任需明确；若允许 C 更新 status 为 succeeded，可能下游把调用视为成功但用量 unavailable，需确保计划/配额/用量不误用；AITask 状态联动需避免与 invocation 状态混淆。
- C-1 若保留现状，T107 字面“有证据才更新”未实现可能被视为验收缺口；若后续追加证据流程会返工；不能借“保持 running”宣称 C 已完成所有语义。
- 两种方案均不得释放预留/伪造 actual；现有账本/用量不变约束必须测试锁定。

#### 十、待项目所有者确认的事项

1. 选择解释 C-1（C 永不改变 status，仅确认执行/用量不可得）还是 C-2（可选执行结果证据字段，支持时更新 succeeded/failed，否则保持 running）？
2. 若选 C-2：新增请求字段名称/取值（建议仅在 C 允许 `succeeded|failed`，缺省保持原状态）、是否允许同时/仅允许 C 使用、是否校验 `evidenceRef` 类型/格式、是否允许 C 将状态更新为终态后禁止后续 A/B/D（建议禁止）？
3. C 更新 status 后 `AITask.status` 是否同步更新（succeeded/failed/保持 running）？`completed_at` 是否设置？
4. 重复 C 核查时，若携带不同执行结果证据/结果，按 idempotentReplay 还是 409 结论冲突处理（建议按既有“同结论 replay、异结论冲突”或新增明确）？
5. 若选 C-1：是否正式修改 T107 判据/TC-Q04-04 文案以明确“无执行结果证据时保持 running”，并承认“有证据更新”作为设计边界/后续能力？
6. 是否需要同步更新前端核查表单展示 C 语义/可选执行结果字段（T108）？

---

### 决策 D-M1-06：T109 并发核查验证

#### 一、当前事实

- `tasks.md:263` T109：“审计与账本对账验证：同一 requestId 重复核查不重复 settle/release；账本事件 invocation_id 正确；AuditEvent 含核查人/时间/结论/证据/原因/前后状态且不含秘密与正文。验证：重复提交与并发提交测试、审计抽样检查。完成判据：7.6.2 的 TC-Q04-02～06、12、13 通过，重复核查下账本事件数不变，审计字段齐全。”
- `tasks.md:266-284` TC-Q04 表（TC-Q04-06 同结论重复核查幂等；TC-Q04-07 结论冲突 409；TC-Q04-12 审计；TC-Q04-13 账本关联/幂等键）。
- 当前测试 `InvocationVerificationApiTest`（6 个 `@Test`，`InvocationVerificationApiTest.java:108/209/253/314/352/383`）只做顺序重复核查；无 `ExecutorService`/`CyclicBarrier`/多线程，不存在并发验证。
- 实现并发基础：`InvocationVerificationService.verify` `@Transactional`（`:124`），首步 `mapper.findInvocationByRequestIdForUpdate(requestId)`（`:129`，`AiMapper` SQL `WHERE request_id = #{requestId} FOR UPDATE`）对单行加排他锁；`findLatestAuditEvent` 为普通 SELECT；`ai_quota_ledger.idempotency_key` UNIQUE、`ai_usage_record.invocation_id` UNIQUE；`audit_event` 无业务唯一键（仅 event_id unique）；`ModelGateway` prepare 使用 READ_COMMITTED TransactionTemplate，但 `InvocationVerificationService` 未显式设置隔离级别（Spring/MySQL 默认 REPEATABLE READ）。

#### 二、当前缺口

- 缺并发测试证据；需要明确：同 `requestId` 同结论并发提交、同 `requestId` 不同结论并发提交、仅允许一笔有效核查/一份审计/每个策略一次 settle 或 release/一份用量记录（A）/C 不写用量不释放/D 不改状态/200 replay vs 409 冲突契约；MySQL 行锁/隔离级别/普通 SELECT 快照对 prior audit 可见性的影响；并发请求中谁成功/谁重放或冲突；`requestId` 不存在/已终态等边界。
- 测试隔离与真实 MySQL 8.0.43；不能使用 H2（现有基座已使用真实 MySQL 8.0.43 断言 `assertRealMySql8043`）。
- 任务当前完成判据与 T109 的“并发提交测试”缺口必须闭合；并发测试不只测顺序重复。

#### 三、可选方案

**方案 A（最低必要并发集成测试，推荐先做）**：在真实 MySQL 8.0.43 + Spring 完整上下文中，新增 `InvocationVerificationConcurrencyTest`（或向现有测试类补方法），使用 `ExecutorService`/`CountDownLatch`/`CyclicBarrier` 并发调用核查服务/API：

- 准备：
  - 每个测试用 `@BeforeEach` 的 `resetAllTables()`（或独立清理 SQL，注意多线程不共享未提交事务；测试方法**不加 `@Transactional`**，避免线程看不到数据/回滚语义错误）；`FakeOpenAiServer` 创建 TIMEOUT 未知调用（`ModelGatewayQuotaTest`/`InvocationVerificationApiTest` 已有助手可复用或抽到测试辅助）；配置 global/request 两策略以便验证 2 条 ledger（或至少 1 策略，测试断言按策略数一致）。
  - 并发调用方式：优先通过 Spring 代理注入 `InvocationVerificationService`，使用 `AuthModels.AuthenticatedSession(sessionId, ownerId, "owner", false)` 直接调用 `verify(requestId, command, session)`；每个线程独立事务由 `@Transactional` 代理开启；因为真实 MySQL 行锁/事务/账本/审计均经过，避免 MockMvc 线程安全性争议；若需验证 HTTP 状态契约（409/200 JSON），另行在顺序契约测试中已验证，或用线程安全方式调用 MockMvc 仅作补充（最低必要可服务级 + 现有顺序 API 契约测试；建议同时增加 API 级 2 线程测试如果 MockMvc 并发稳定）。
  - 同步：`CountDownLatch start` 让 N=2（或 4）线程同时 release；`ExecutorService` 固定线程池；`Future.get(10s)`；`finally shutdownNow`；断言线程异常无漏。
- 场景与关键断言（最低必要）：
  1. **A/B 同结论并发（建议分别 A、B 或参数化）**：2 线程同时提交同一 requestId + 相同 outcome A（`actualTokens` 150）或 B；预期最终：
     - `ai_invocation`: status/usage_truth_status 为对应结果（A succeeded/actual；B failed/unavailable）；
     - `ai_usage_record`: A 恰好 1 条（`invocation_id` UNIQUE 兜底）；B 0 条；
     - `audit_event`: `action_type='manual_verification'` 且 object 为该 invocation 恰好 **1 条**（不能两个审计，否则锁/幂等一致性失败）；
     - `ai_quota_ledger`: 每个 reserve policy 恰好 1 条 settle（A）或 1 条 release（B），无重复；总事件数不变；幂等键符合 `mv:{requestId}:{outcome}:{policyId}`；
     - 服务返回值：至少一个 `idempotentReplay=false`，另一个为 `true`（或全部成功返回且仅一个实际写入；按契约同结论重复应 200+replay，不应 409）；若用 API 调用断言状态码 200/200（或 1 个 200 非 replay + 其余 200 replay）；**不得出现两个非 replay 或两个 settle/audit**。
  2. **同 requestId 不同结论并发（A vs B 或 C/D）**：2 线程 barrier 后同时提交不同 outcome；预期 MySQL 行锁串行化：
     - 恰好一个 outcome 成功应用（`idempotentReplay=false`，返回 200/服务成功）；
     - 另一个返回 409 冲突（`ConflictException`）且不写任何账本/用量/审计；
     - 最终 invocation 状态/用量/账本/审计与 winner outcome 完全一致；`audit_event` 仅 1 条、ledger 仅 winner 类型（不出现 A settle + B release 混合）；不得死锁/超时/重复审计；
     - 可在测试重复若干轮（如 5～10 轮，每轮新 businessId/requestId + reset/clean）以降低偶发；若一次性测试避免过多时间可 N=2 重复 3～5 轮。
  3. **C/D 并发最小场景**：至少验证 C 与 D 或 D 同结论并发：同 outcome D 并发 → 最终 0 份 ledger、0 用量、仅 1 条审计、状态保持 running/pending_verification（若实现 C-2 则 C 并发无结果证据保持原状态/不写用量/不释放/1 审计）；同 requestId C vs D 并发→一个成功另一个 409，最终状态与 audit 唯一。此场景验证没有账本保护时的行锁/审计幂等确实有效（关键风险点）。
  4. **重复执行验证**：对同 requestId 在第一个事务已提交后，再提交 N 次相同/不同结论（顺序循环），断言始终 replay/409、账本/审计/用量不变；可每轮转换并发线程数 2/4。
- 断言使用 SQL 直查（`countRows`/`querySingle`）和 service 返回值；不得只断言 HTTP 200；`await` 所有 future；线程内捕获异常返回结构化结果。
- 失败注入/回滚已由 T110 另有测试，不重复；但可断言并发冲突不留半状态。
- 测试数据隔离：每个测试/每轮使用唯一 `requestId`/businessObjectId；`resetAllTables()` 清理共享表（含 planning/ai 等已包含）；`FakeOpenAiServer` 每个测试新启动/关闭或 `reset`；不要让多个测试并行共享同一 MySQL 测试库（Surefire 默认顺序；如开启并行需独立库/schema 隔离）。测试环境必须 `MySqlTestSupport.assertRealMySql8043(connection)`，不得 H2。

**方案 B（加强/后续压力测试，非 T109 最低必须）**：在方案 A 基础上增加多轮高并发压力（如 8～20 线程、100+ 次混合 outcome A/B/C/D、并发不同 requestId），测量无死锁/锁等待超时/账本不一致/审计重复；可使用 `T061`（M5 压测）后续补充；不替代 T109 最低真实 MySQL 并发集成测试，不建议为 T109 追求压测复杂度而延迟。

#### 四、推荐方案

**推荐先实施方案 A（最低必要真实 MySQL 8.0.43 并发集成测试）闭合 T109；方案 B 作为 M5/后续增强，不作为 M1 阻塞前置。** 原因：T109 完成判据明确“重复提交与并发提交测试”，方案 A 直接覆盖同/异 outcome、审计/账本/用量唯一、行锁/事务隔离；不需改业务代码（除非测试暴露锁/隔离 bug，需另行授权修复）；方案 B 高并发压力属性能/稳定性验证，T061/M5 范围更合适。

#### 五、业务影响

- 并发测试保障 Owner 在并发/重复点击核查时不会出现重复结算/重复释放/重复审计/错误覆盖结论，避免账本和审计失真；用户可见行为契约保持（同结论幂等重放，异结论 409）。

#### 六、技术影响

- **数据模型**：无结构修改；利用现有行锁、`ai_quota_ledger.idempotency_key` UNIQUE、`ai_usage_record.invocation_id` UNIQUE、审计查询；不新增字段。
- **API/DTO**：无需改契约；测试可验证现有 200/409；若并发测试发现 C-2 等语义需按 D-M1-05 调整。
- **后端模块**：测试新增 `ai` 模块集成测试（可能复用 `AuthenticatedApiTestBase`/`MySqlTestSupport`/`FakeOpenAiServer`）；若发现 `findLatestAuditEvent` 在 REPEATABLE READ 下未看到先提交审计等实际 bug，需另立修复任务（不在本轮修改）；可考虑验证隔离级别/锁定读；不改变生产代码除非所有者批准修复。
- **前端交互**：无变化；并发双重点击 UI 可后续防抖，但服务端幂等/409 是权威。
- **事务及幂等**：明确测试不加 `@Transactional`；每个线程通过 Spring proxy 进入独立事务；验证 MySQL REPEATABLE READ 快照、`FOR UPDATE` 行锁等待、`findLatestAuditEvent` 可见性；若需要可在实现层将 prior audit 查询改为锁定读/读已提交（仅在设计确认后）；测试断言不依赖内存同步。
- **自动化测试**：新增测试类/方法（建议 `InvocationVerificationConcurrencyTest`），真实 MySQL 8.0.43；复用现有 `InvocationVerificationApiTest` 的 unknown invocation 构造；记录 Surefire/日志/线程结果证据；`M1-full-backend-tests.log` 更新（未来授权执行后）。

#### 七、文档修改影响

| 文档 | 是否需要修改 | 原因 |
|---|---|---|
| `spec.md` | 否 | 8.12.3.1/AC-81 规则已明确 |
| `db-design.md` | 否 | 不加表/字段；并发依赖现有索引/锁/唯一约束 |
| `plan.md` | 如仅测试补充则**可选**（可在 6.1/6.2 补并发测试方法说明）；若确认 C 语义/DTO 修改则按 D-M1-05 更新 | 测试验证策略可补充；不改变核心方案 |
| `tasks.md` | **需要**：T109 记录补并发测试证据、完成判据与测试方法；若新增测试类/命令写入验证字段；不改变父任务范围（若 C-2 修改则同步 T105/T109/T108） | 闭合当前 T109 验证缺口 |

#### 八、任务影响

- T109：增加并发集成测试（最低必要 A 方案）并留存证据；可新增测试任务/扩展 T109 的验证范围；不需要新增业务任务（除非发现实现缺陷，另立修复任务）；若 C 语义按 D-M1-05 变更，则并发测对齐新 DTO/预期。
- T110：已有权限/事务回滚测试；可复用其 reset/故障注入基线；不重复。
- 后续 T061（M5）承接高强度并发/连接池压测，不把方案 B 列为 M1 门槛。
- 证据：测试必须使用真实 MySQL 8.0.43（非 H2）；记录线程数/重复轮数/断言结果/日志；与 T109 TC-Q04 用例映射对应。

#### 九、风险

- MockMvc 并发调用可能受测试框架/线程安全影响；推荐以 service 代理事务级并发为主 + 顺序 API 契约测试；若用 MockMvc 并发需验证稳定并记录；避免测试自身线程共享可变状态造成假失败。
- 并发测试受时序影响可能偶发；用 barrier/CountDownLatch、重复轮次、足够超时、每轮唯一 ID、收集所有异常避免假绿；不要让测试 `@Transactional` 包裹。
- 若现有实现存在 MySQL 隔离级别快照问题，测试可能暴露缺陷；本轮不修复，需记录并另立缺陷修复/评审（若属于已批准行为，修复可能需要设计确认）。
- 并发测试运行时间增加但可控；不能用 H2 或纯 mock 替代真实 MySQL。

#### 十、待项目所有者确认的事项

1. 是否按方案 A 作为 T109 最低必要并发测试？是否接受 service 代理事务级并发为主 + 顺序 API 契约测试，或要求必须 MockMvc/HTTP 并发（可能需额外稳定性处理）？
2. 并发断言口径：同结论并发是否要求所有请求 200（其中 1 个 `idempotentReplay=false`，其余 true）还是允许部分请求因锁等待返回 409？不同结论并发是否必须恰好 1 个成功 + 1 个 409？重复轮数/线程数（最低建议 2 线程 × 3～5 轮 A/B/C/D 关键组合）？
3. D-M1-05 的 C 语义确认结果如何影响并发测试（C 是否保持 running / 可更新 status；若 C-2 是否补并发 C 成功/失败证据串行化场景）？
4. 是否将高强度并发压力（方案 B）安排到 M5 T061，而非 M1 阻塞？是否接受不新增 schema/仅测试补充？
5. 若并发测试发现生产代码缺陷，是否授权按缺陷流程先记录/评审再修复（本轮不直接改）？

---

## 4. P2 问题处理建议

### 4.1 Owner 身份判定（ISS-07）

**当前事实**：`AuthService.authenticate` 每次取唯一 `owner_account` 构造 `AuthenticatedSession(sessionId, ownerId, username, totpEnabled)`（`AuthService.java:196-203`）；`InvocationVerificationService.requireOwner` 用 `session.username().equalsIgnoreCase(ownerUsername)`，`ownerUsername` 默认 `owner`（`:51-58/328-334`），`application.yml` 未配置 `trellis.auth.owner-username`；审计 actor 固定 `"owner"`（`:42/263`）；`AuthService.initialize` 允许任意用户名（`:60-84`）；`db-design.md` 单 Owner 账户（13.1）；测试用 SQL 把 owner 改名模拟非 Owner 403。

**比较方案：**

| 方案 | 说明 | 优点 | 缺点/影响 |
|---|---|---|---|
| O-1 固定用户名 | 继续要求 `username == 'owner'` | 简单、当前测试可通过 | 若初始化用其他用户名，合法 Owner 被 403；审计 actor 与实际用户名不一致；与单 Owner 账户模型耦合于硬编码字符串 |
| O-2 配置化 Owner 用户名 | 在 `application.yml` 增加 `trellis.auth.owner-username`（默认 `owner` 或由部署初始化配置），权限比较配置值；初始化时校验/同步 | 保留用户名区分、可配置 | 部署必须正确配置；仍以用户名而非账户/角色判断；多用户扩展不适用；需文档/配置变更与测试 |
| O-3 明确 Owner 身份/角色（推荐） | 依据单 Owner 模型，Owner 身份由已认证会话所属 Owner 账户（`session.ownerId()` / 唯一 Owner 账户存在且有效）或显式角色判定，不使用自由 username 字符串；审计 actor 记录实际 `session.username()`（同时保留 owner 身份） | 与单 Owner 架构一致；初始化任意用户名也能工作；审计与权限一致；不新增表/字段（若仅 Owner 账户/会话已有字段）；为未来角色扩展留边界（不擅自加 RBAC） | 现有“非 Owner 403”测试需调整：当前模型无第二个非 Owner 主体，需将 403 分支定义为防御性（构造无效/不存在所有者/未来角色不匹配的会话），或若必须测试 403 需明确如何模拟（不能靠改用户名）；需更新 `AuthService`/`AuthModels` 或 controller 使用 ownerId 校验（仅代码/plan，无 DDL） |

**推荐**：**O-3（明确 Owner 身份/角色）**。在单 Owner 模型下，认证成功的会话即唯一 Owner 账户的会话；Q-04 权限校验应以会话所属 Owner 账户/身份为准（例如校验 `session.ownerId()` 等于当前唯一 Owner 账户 ID 或 session 具有 owner 角色，具体实现字段可复用 `AuthenticatedSession.ownerId()`；初始化任意用户名不失败），审计 actor 使用 `session.username()` 并保留 owner 语义。不得为此擅自引入多用户/RBAC 或新数据库表；若保留“非 Owner 403”契约测试，应作为防御性路径测试（通过构造无 Owner/非法身份会话或服务层单元测试），并记录当前单 Owner 模型本身不创建非 Owner 会话的事实。**不推荐 O-1**；O-2 可作为过渡但仍有硬编码/配置依赖。需所有者确认是否接受调整 403 测试语义与 plan/任务描述；如坚持配置化用户名则选 O-2 并要求部署文档/初始化约束。

**文档/任务影响**：`plan.md` 认证/权限说明（Q-04 owner 判定）、`tasks.md` T105/T106/T110 测试/记录（403 模拟方式）；`application.yml` 若选 O-2 需加配置（本轮不改）；`spec.md` 单 Owner 模型不变；无 DDL。**阻塞性**：非 M1 验收硬阻塞（测试配置下通过），但影响部署可用性/审计一致性，应在 M1 重验收前或 Q-04 边界确认时裁决。

### 4.2 AC-21 自动提议触发（ISS-09）

**与 D-M1-04 的关系**：D-M1-04 A 类为依赖变化触发；本节 B 类为今日学习记录/任务完成情况触发；两者共享 `AdaptationProposal` 实体/确认流程但触发条件、输入、算法不同。**建议**：M1 明确保留现有显式/按需重排提议（`PlanningService.createReorderProposal`）并验证其 accept/reject/defer 与手动调整保护；AC-21 的“系统基于今日学习记录提出剩余计划重排提议”完整自动触发/优先级/耗时/掌握度驱动归 **M3 T040/T041**（完整规划引擎）；若所有者要求 M1 自动触发，则需在 M1 增加最小确定性触发器（保存每日学习记录/任务状态后调用重排算法），但不得扩展到 M3 的完整自适应规划（优先级/耗时/掌握度/临时通道）。需同步 `plan.md`/`tasks.md` 阶段边界与 AC-21 验收证据说明；若仅改 `tasks.md` 而不修改 plan/tasks 门禁文字，仍会被审查视为 M1 缺口。**不阻塞 M1→M2**（在方案 B1 且文档同步前提下），但当前未同步前为未闭合事项。

### 4.3 AC-20 完成矛盾检测（ISS-10）

- 当前仅作为提示信号：`PlanningService.recordDailyStudy` 检测未勾选且内容含关键词时返回 `requiresDecision=true/awaitingDecision=true`、`recorded=false`，**明确不改任务状态/不写任务状态历史**（`PlanningApiTest:362-410` 验证调用后 status 仍待开始且历史条数不变）；用户通过 `contradictionDecision=mark_completed` 或 `keep_uncompleted` 显式裁决后才处理。该安全边界符合 spec“提示并等待裁决；裁决前不修改任何状态”。
- 评估：关键词启发式是未文档化实现假设，存在误报/漏报；无需它直接改变状态，因此不构成数据安全阻塞；但若未来要求语义级检测/更准确判断，需单独设计，不在 M1 假装精确。
- 建议：保持“仅提示、不改状态、必须用户裁决”的当前机制；由所有者确认是否将关键词规则写入 `plan.md` 作为首期显式限制/可配置关键词（不改 spec 业务规则，或仅在 spec 里明确“检测规则首期不限定算法”），并补边界测试（空白、否定句、不同关键词、大小写/标点、recorded=false/true、已完成任务、待开始/已跳过终态冲突等）；不得让启发式自动改状态。**不阻塞门禁**。

### 4.4 测试先行与证据（ISS-11）

- 不重写已通过历史测试；在 `tasks.md` 如实保留同批交付偏差说明。后续新增/修复任务统一执行：①先提交失败测试 + 留存 red 命令/失败输出/Task ID/AC 引用（只读/不改历史）；②实现；③运行 green 并保存原始日志/退出码/测试方法名/环境（JDK/MySQL version）；④将测试方法名替换 AC 矩阵中的占位 `TC-AC-xxx-1` 并记录证据路径。禁止将 `@Disabled`/跳过测试计入通过；`@Disabled` 仅允许有明确阻塞任务/原因/红测日志且需审批。该方案属执行规范与证据模板，不改变业务规则；不阻塞门禁，但后续验收需执行。

### 4.5 E2E 可复现性（ISS-12）

建议方案（非本轮实施，仅为后续准备）：
- 专用数据库 `trellislearn_m1_e2e`：通过脚本/测试前置执行 `DROP DATABASE IF EXISTS` + `CREATE DATABASE ... utf8mb4_0900_ai_ci`（使用部署/CI 提供的 MySQL 管理员凭据，凭据只经环境变量，不写入仓库/日志），Flyway 由后端启动迁移；测试结束清理/重建；保证每次测试数据隔离。不得在测试脚本中写明文口令。
- 启动：使用 Playwright `webServer` 或仓储脚本启动后端（测试数据库 URL/user/password/credential-key 环境变量、`--trellis.ai.allow-insecure-local=true`、Worker enabled）与前端 dev server，等待后端健康（如 `/api/v1/auth/me` 401 表示就绪）和前端 200；端口固定/可配置；测试结束回收进程。
- 假模型配置：测试内启动 `FakeOpenAiServer`/Node 回环假服务（固定/随机端口；只监听 127.0.0.1），通过测试 API/UI 配置模型、`knowledge_extraction`、`image_parse`（与当前 E2E 一致）；不要使用真实密钥/外网。仅验证协议适配与 M1 链路，不宣称真实模型能力。
- 数据隔离：每次运行使用全新库/清空数据库；测试内使用唯一分支/标题/业务 ID（或一次性 DB），避免非空库重跑断言数量失败；E2E 仅定向跑受影响测试，不作为 M1 业务验收的唯一证据。
- 建议不把 E2E CI 化列为 M1 重新验收前置（与业务缺陷区分）；可作为后续测试工程任务（T032 扩展/CI 脚本），不改变现有任务状态/文档除非所有者批准。

### 4.6 Lint 与历史证据（ISS-13/14）

- **ISS-13 Lint**：不阻塞 M1 重新验收；保留 0 errors 门禁；建议在独立低风险任务中运行格式修复/调整 ESLint 风格规则（当前 438 warnings 全部 `vue/max-attributes-per-line`、`vue/singleline-html-element-content-newline`、`vue/html-self-closing`）；不把 lint 格式修复与 M1 缺口修复混在同一变更/验收中。
- **ISS-14 历史证据**：无需重写历史测试/伪造红测；后续证据模板保留原始命令+退出码+日志+Surefire/JUnit XML+方法名；前端 typecheck/build 日志应输出 `$LASTEXITCODE` 以消除“日志无退出码”歧义；若正式验收要求前序批次可复核，可在授权后重跑并保存一份新的结果（不替代历史记录，标注重跑日期/环境）；本轮只读不执行。

---

## 5. 决策依赖关系与冲突检查

### 5.1 决策依赖图

```mermaid
flowchart TD
  D03["D-M1-03 生命周期阶段归属"]
  D01["D-M1-01 AC-25 重上传设计"]
  D02["D-M1-02 AC-04 重复裁决设计"]
  D04["D-M1-04 依赖变更/学习记录→计划提议"]
  D05["D-M1-05 Q-04 C 语义"]
  D06["D-M1-06 T109 并发测试"]
  P07["ISS-07 Owner 身份判定"]
  P09["ISS-09 AC-21 自动触发边界"]
  P10["ISS-10 AC-20 启发式规则"]
  P11["ISS-11/12/13/14 测试与治理"]

  D03 --> D01
  D03 --> D02
  D03 --> D04
  D01 --> D04
  D02 --> D01
  D05 --> D06
  P07 --> D06
  D06 --> P11
  D03 --> P11
  D01 --> P11
  D02 --> P11
  D04 --> P11
  P09 --> D04
  D02 --> D03
```

**关键依赖说明：**
- AC-25（D-M1-01）与依赖变更→计划提议（D-M1-04）共享 `AdaptationProposal`/受影响计划识别/提议接受流程；AC-25 的重新分析新增依赖/计划提议不能另造流程，需先定 D-M1-04 的提议接口/事务边界（或同步确定）。
- AC-04（D-M1-02）的“合并”会影响 `KnowledgeVersion`/知识内容/历史/依赖/可能有旧评估，必须与 D-M1-01 的版本映射/来源/依赖规则一致；合并目标是否允许已归档/已废弃依赖 D-M1-03；AC-04 也会触发知识内容变化，若涉及计划需按 D-M1-04 只生成提议。
- AC-172～177（D-M1-03）范围裁决影响依赖治理/计划生成（归档/废弃对计划排除、依赖待复核、归档废弃触发的计划提议依赖 D-M1-04），也影响 AC-25/AC-04 的目标可用性/归档条目处理；应先定 D-M1-03 或至少与其同步裁决。
- Q-04 C（D-M1-05）若采用 C-2 需改 API DTO/plan/tasks 与前端 T108；并发测试（D-M1-06）的 C 场景预期依赖 C 语义；不改 D-07 四态/DB 字段（不触发 DDL）。
- Owner 身份（ISS-07）影响 Q-04 权限测试（T105/T106/T110）和并发测试（D-M1-06 的 403/身份构造；虽然并发主要用 owner 会话）。
- AC-21 自动触发（ISS-09/P2）与 D-M1-04 B 类同源；M3 T040/T041 完整自动规划与 M1 基础提议职责必须一致，避免双实现/门禁冲突。
- 修改任务分配（T026/T027/T045/T046、T030/T031/T040/T041、T107/T109 等）会影响 M1/M3/M4 门禁说明，必须在 `tasks.md` 与 `plan.md` 同步，否则文档自相矛盾。

### 5.2 决策先后顺序（建议）

1. **D-M1-03（生命周期阶段归属）**：先定 M1/M4 范围，决定 T026/T027/T045/T046 与 AC 矩阵/门禁；否则后续 AC-25/AC-04/依赖提议中的归档/废弃/依赖复核边界无法确定。
2. **D-M1-01（AC-25 设计）与 D-M1-02（AC-04 设计）**：可并行进行部分设计（匹配检测/持久化/目标选择/合并规则），但两者涉及知识更新/版本/历史/来源/依赖/计划提议的共享规则应联合评审；D-M1-01 的持久化列/DDL 方案若触发 DDL 门禁需先走审批。
3. **D-M1-04（依赖变化→计划提议；同时定 AC-21 B 类边界 ISS-09）**：依赖 D-M1-03（归档/废弃触发依赖变化/复核）与 D-M1-01/D-M1-02（重上传/合并后的知识变化→提议）；确定 A 类同事务/pending 提议/受影响计划/幂等、B 类 M1/M3 分工。
4. **D-M1-05（Q-04 C 语义）→ D-M1-06（T109 并发测试）**：C 语义决定 DTO/测试断言和并发 C 场景；并发可先做 A/B/D 通用场景但最终需覆盖 C。
5. **P2 决策（ISS-07 Owner 身份、ISS-10 AC-20、ISS-11/12/13/14 工程治理）**：可在上述设计同步评审；Owner 身份影响 Q-04 权限测试，建议与 D-M1-05/D-M1-06 同批决定；测试治理/E2E/Lint 不必先于 M1 业务设计但需单独批准执行计划。

### 5.3 必须共同裁决的组合 / 可独立裁决的组合

- **必须共同裁决（建议打包一次确认）**：`D-M1-01 + D-M1-02 + D-M1-04`（知识更新/合并/重新分析/依赖变化→计划提议共享 `KnowledgeVersion`/来源/计划提议语义，且都与 D-M1-03 归档目标/依赖复核互锁）；`D-M1-03 与 T026/T027/T045/T046 任务重划`；`D-M1-05 + D-M1-06 C 场景 + T107/T108/T109 判据`。
- **可独立裁决**：ISS-10 AC-20 启发式规则（若仅保持提示不改状态）；ISS-13 lint；ISS-14 证据模板/重跑安排；ISS-12 E2E 工程化（可与业务决策分开推进，但不要当业务门禁通过依据）；D-M1-06 的 A/B/D 并发测试方案可在 D-M1-05 前先启动（需不依赖 C 语义）。

### 5.4 需要修改权威文档的决策 / 可能触发 DDL 门禁的决策

| 决策 | `spec.md` | `db-design.md` | `plan.md` | `tasks.md` | 触发 DDL/迁移门禁？ |
|---|---|---|---|---|---|
| D-M1-01 AC-25 | 通常不改（除非业务解释改变） | 若选方案 A 加可空列/C 或新表/新 action_type 需改并核验签核 | 需要（4.2/4.3/4.6.2/5.5/6.2/7.1） | 需要（T116/T117/矩阵/证据/新任务） | **可能**（仅若新增列/表/action_type/CHECK；方案 B 零 DDL 则否） |
| D-M1-02 AC-04 | 通常不改（三选项不变） | 若新增裁决表/字段/action_type 需改；方案 A 可无需 | 需要（检测/API/DTO/流程/边界） | 需要（T022/T023 修正/新任务/矩阵） | **可能**（若新增表/字段/action_type；方案 A 可避免） |
| D-M1-03 AC-172～177 | 通常不改（审核/替代规则若澄清另议） | 若新增替代关系/生命周期历史/扩展 CHECK/值域需改；方案 1 复用现有字段/表可否 | **需要**（M1/M4 范围、API/DTO/流程） | **需要**（T026/T027/T045/T046、矩阵、门禁） | **可能/条件**（若 `dependency_review_status`/action_type 值域或新增字段/表；仅现有表/字段复用则否） |
| D-M1-04 依赖→提议 | 通常不改（8.1.3/AC-21/22 已有） | 复用现有表/JSON 则否；若新增重试/幂等字段需改 | **需要**（API/DTO/事务/流程/范围） | **需要**（T027/T031 或新任务、T040/T041 边界、AC-21/22 证据） | **条件**（A1/B1 否；A2 新增字段/表是） |
| D-M1-05 Q-04 C | 通常不改（按原文 C-2 或明确 C-1 边界） | 否（status/usage 已定义；不新增字段） | **需要**（DTO/校验/事务/测试） | **需要**（T107/T108/T105/T109 判据/记录） | 否（API DTO 变更不触发 DB DDL） |
| D-M1-06 并发测试 | 否 | 否 | 可选（测试策略说明） | **需要**（T109 验证/证据；C 相关 T107/T105） | 否 |
| ISS-07 Owner 身份 | 否（单一 Owner 不变） | 否（若新增角色表则可能，但不建议） | **需要**（权限/审计说明/测试） | **需要**（T105/T106/T110/记录） | 否（推荐 O-3 复用现有 session owner 信息） |
| ISS-08/11/12/13/14 | 否 | 否 | 可能（证据模板/测试策略） | **需要**（tasks 状态/矩阵/记录、E2E/测试治理） | 否 |

---

## 6. 推荐决策顺序（含审批批次建议）

1. **批次 0（治理事实同步，可先由所有者确认）**：确认本决策包事实/范围差异；确认是否先修正 `tasks.md` 状态与矩阵（仅文档治理，不改变代码/不解除禁用/不改验收结论）。
2. **批次 1（范围/阶段裁决）**：`D-M1-03`（AC-172～177 阶段归属及 T026/T027/T045/T046 重划）→ 同步 `D-M1-04 B 类/ISS-09`（AC-21 M1/M3 边界）→ 批准 S1（Owner 身份方案 ISS-07）。
3. **批次 2（知识域联合设计）**：`D-M1-01`（AC-25）+ `D-M1-02`（AC-04）+ `D-M1-04 A 类`（依赖变更→计划提议）联合确认共享知识更新/版本/来源/依赖/计划提议规则；若涉及新字段/表，先完成 `db-design.md` 修订+DDL 门禁审批计划；确认月 clean 的 API/DTO/异常/幂等。
4. **批次 3（Q-04 闭环）**：`D-M1-05`（C 语义）→ 同步 `D-M1-06`（T109 并发测试方案、C-2 时的 DTO/测试/前端）；确认 ISS-07 对 Q-04 权限测试的影响。
5. **批次 4（非阻塞工程事项）**：ISS-10（AC-20 规则文案/测试）、ISS-11（TDD/证据模板）、ISS-12（E2E 工程化）、ISS-13/14（lint/历史证据）；批准后独立实施，不与 M1 业务缺口修复混批。
6. **每批次完成后**：按批准结果受控修订 `spec.md`/`db-design.md`/`plan.md`/`tasks.md`（先治理流程，后实现），再按 TDD 实施和补证据，最后重新执行 M1 门禁审查；**本轮不执行任何一步，等待所有者逐项确认**。

---

## 7. 四份核心文档修改影响清单（汇总）

| 文档 | 需修改的决策/问题 | 具体章节/内容（建议，未执行） |
|---|---|---|
| `spec.md` | 原则上保持 v0.9.8 不变；只有在所有者改变业务语义（例如 C-1 限缩需文字澄清、AC-172～177 审核/替代关系业务补齐）时才修改，需重新签核 | `8.1.6`/AC-25（一般不改；实现设计落 plan/db-design）；`8.12.3.1`/AC-81 C 语义（若需文字澄清）；`8.8`/AC-172～177（若需审核/替代关系补充）；**不得用 plan/tasks 反向改写 spec** |
| `db-design.md` | D-M1-01 若选需要字段/表/action_type/CHECK；D-M1-02 若新增待裁决表/字段/action_type；D-M1-03 若新增替代关系/生命周期历史/扩展 `dependency_review_status` 值域/action_type CHECK；其余通常无需 | 4.2/4.3/4.8/4.11/4.13/9.4/11.1/15.x/21.4；按 D-01 逐字段确认、21.4 词表、必要时 19.4 DDL 门禁/迁移、重新定稿签核 |
| `plan.md` | **全部六项决策及 P2 范围**大多需要：4.2/4.3 API/DTO、4.6.2 AC-25 设计细节、5.5 事务边界/5.5.1 Q-04、6.2 测试表、7.1 M1/M3/M4 里程碑范围与门禁；AC-04 检测/API 路径修正、AC-172～177 基础生命周期/删除边界、依赖→计划提议接口/幂等、AC-21 自动触发边界、Owner 身份/审计说明 | 4.2/4.3/4.6/5.5/5.5.1/6.1/6.2/6.3/7.1/7.5（按审批结果）；不新增未批准字段/规则 |
| `tasks.md` | **必须同步**：修正文首状态/历史表述、AC 矩阵（AC-04/24/25/172～177 等）、各任务行执行记录/完成状态；按决策重划 T026/T027/T045/T046、T030/T031/T040/T041、T105～T110、T116/T117；新增/拆分/开启被批准任务（先红→实现→证据），记录设计确认前置；不删除既有任务 ID、不把未完成标记完成 | 文首 `:9`、M1 任务行 `:126-136/259-264/290/298-301`、7.6/7.7、8.1 门禁 `:318`、AC 矩阵 `:345-...`（含 AC-04/24/25/172～177 行）及第 12 章变更记录；由授权人员在所有者批准后执行 |

**注意**：`tasks.md` 当前文首与逐行/矩阵不同步（ISS-08）属于文档治理缺陷；即使所有者暂未做业务决策，也应先确定由谁在何时同步修正，不能继续让门禁审查依赖矛盾状态。

---

## 8. M1 遗留任务建议分配表

> **说明**：下表“建议新任务”仅为决策准备建议，不创建正式任务 ID；所有正式新增/拆分/重划须在所有者批准后按治理流程写入 `tasks.md`（遵循“不删除既有 ID/不擅自变更任务状态/不降低验收标准”）。T116/T117 保持现状等待设计确认，不解除 `@Disabled`。

| 问题/决策 | 建议任务归属/调整（待批准） | 阶段 | 依赖 | 验证/证据要求 |
|---|---|---|---|---|
| D-M1-01 AC-25 | 保留 T116（测试先红/复核对齐设计，当前 `@Disabled` 不解除直到 D-M1-01 确认）；T117 在 D-M1-01 设计确认并落文后启动实现；如方案 A 新增持久化字段/表，增加经审批的 DDL/迁移前置任务（正式任务分配待所有者）；前端重新上传/目标选择纳入 T117 或新前端子任务 | M1（设计确认后） | D-M1-01、T116、T019/T025/T023/T027、D-M1-04（提议联动）；若 DDL 则 T008/T011/T012 类门禁/迁移审批 | 恢复 T116 全绿 + 失败/冲突/幂等/目标异常/旧评估保留/计划仅提议/E2E/真实 MySQL；不得把禁用测试计入通过 |
| D-M1-02 AC-04 | 建议新增/重开 M1 测试任务（先红）与实现任务（检测/待裁决/三选项 API/合并/新建/取消/前端），或明确扩展并重开 T022/T023 完成判据；T022/T023 修正 `[x]`/记录/矩阵 | M1 | D-M1-02、T022/T023、T019、D-M1-01（合并更新规则）、D-M1-03（目标状态限制） | 三选项断言、选择前无知识变更、并发/幂等/合并历史/版本/来源/依赖/目标异常；真实 MySQL；前端组件 |
| D-M1-03 AC-172～177 | 方案 1（推荐）：新增/重开 M1 基础生命周期测试任务与实现任务（状态流转/恢复审核/依赖复核/历史保留/计划过滤测试），调整 T026/T027 与 T045/T046 职责标签/AC 矩阵；方案 2（若批准）：修改 T026/T027 标签/描述及 plan 7.1 M1 范围，T045/T046 保留完整 AC-172～177+AC-211～214；任何方案均先做文档治理与门禁更新 | M1（基础部分）或 M4（若选方案 2） | D-M1-03、T026/T027、T045/T046、D-M1-04（依赖变化→提议）、D-M1-01/02（目标归档限制） | 方案 1：AC-172～177 逐条测试（归档/废弃计划排除、恢复审核、历史保留、依赖待复核/不静默解除）、真实 MySQL/审计/并发/回滚；若需 D-01 词表/DDL 先走审批 |
| D-M1-04 + ISS-09 | A 类：新增/扩展 M1 依赖变更→pending 提议实现/测试任务（可挂 T027/T031 但需重开判据/新增集成任务）；B 类：按 B1 明确归 M3 T040/T041（同步 plan/tasks 范围），或 B2 新增 M1 今日记录触发最小任务（不替代 T040/T041） | A 类 M1；B 类 M3（推荐）或 M1（若批准） | D-M1-03、D-M1-01/02（知识变化触发）、T027/T031、T040/T041（B 类完整） | A：依赖新增/修改/替换/撤销等生成 pending proposal、受影响计划/planProposalRef、diff/reason/basis、事务失败回滚、幂等/并发、拒绝/接受不改 active/手动保护；B 按范围补测 |
| D-M1-05 + D-M1-06 | T107 实现/记录按 C 语义（C-2 需改 API DTO/测试/前端；C-1 明确边界）；T109 新增真实 MySQL 8.0.43 并发集成测试；T105/T108/T110 按 C 语义/Owner 身份调整；无需新增 DB 字段/DDL（若仅 API DTO） | M1 | D-M1-05、ISS-07、T105～T110、真实 MySQL 测试基座 | C 无/有结果证据场景、不释放/不写用量/审计/幂等/409；并发同/异 outcome 唯一审计/账本/用量；T107/T109 判据与证据更新 |
| ISS-07 Owner 身份 | 可在 Q-04 任务内调整 `requireOwner`/审计 actor/测试（建议 Owner 身份/会话 ownerId 校验；不新增表/字段）；更新 `plan.md` 权限/测试说明、`tasks.md` T105/T106/T110 记录 | M1 | 所有者确认方案；无 DDL（推荐 O-3） | 自定义 Owner 用户名可用、非 Owner 403 防御性测试（按确认的模拟方式）、审计 actor 与 session 一致；回归认证测试 |
| ISS-08 tasks.md 同步 | 文档治理任务/授权修订：修正文首、逐行状态/记录、AC 矩阵（含待执行→实际证据）、门禁；不改变代码/不伪造状态；随各决策落文分批同步 | 立即准备（授权后） | 所有者批准、各决策结论 | 任务状态与证据匹配，不把未闭合标 `[x]`，不删任务 ID，记录偏差/阻塞 |
| ISS-10 AC-20 规则 | 可在 plan 记录已知启发式限制/是否需要规则明确；补边界测试（可选后续）；保留仅提示不改状态 | M1 补充/文档或后续 | 所有者确认；无代码大改 | 负向/边界测试、确认状态不变、无自动完成 |
| ISS-11/12/13/14 工程治理 | 独立后续测试工程/治理任务（可并入 T032 扩展/新建非 M1 业务任务）：TDD 证据模板；E2E 脚本/专用库/假模型/CI 化；Lint 格式清理；历史证据重跑/保存退出码 | 后续/非业务门禁 | 所有者批准；不阻塞 M1 业务验收（但 T116/并发等业务测试证据按对应任务执行） | 原始 red/green 日志、退出码、真实 MySQL 版本、测试方法名；E2E 可重复；lint 0 errors；不伪造历史 |

---

## 9. 尚待项目所有者确认的问题汇总

> 以下为需要**具体决策答案**的问题（不是“请确认是否合理”的笼统询问）。按决策项归类；请逐项给出选择/参数/范围，未确认项保持未决、不得开发或修订权威文档。

### A. 范围与阶段
1. **D-M1-03**：选方案 1（M1 补齐基础生命周期 AC-172～177，M4 聚焦回收站/彻底删除/墓碑/JSON 导入）还是方案 2（AC-172～177 整体延期 M4，并批准修改 `plan.md` 7.1 与 `tasks.md` 标签/门禁）？若选 1，是否重开/新增 T026/T027 或新任务，是否包含前端？
2. **D-M1-04/ISS-09**：A 类依赖变化→计划提议是否按 A1 同事务实现（失败回滚依赖变更）？B 类今日学习记录自动触发是归 M3 T040/T041（M1 仅保留显式/按需提议，方案 B1），还是要求在 M1 实现最小自动触发（B2）？
3. **ISS-12/13/14**：是否确认 E2E 工程化、Lint 格式化、历史证据重跑均不作为 M1 业务重新验收先决条件（另立任务后续处理）？

### B. 设计/技术参数
4. **D-M1-01 AC-25**：选方案 A（最小可空绑定列）、方案 B（零 DDL 全 JSON/历史）还是方案 C（独立表/多列）？匹配依据/算法/阈值/候选上限/排序规则具体值？`sourceFileId` 语义？
5. **D-M1-01**：匹配不确定时是否暂停入库等待 `POST /target`？等待状态用何种现有任务状态/`processing_stage`？`reuploadId` 与 `analysisTaskRef` 关系？新/旧知识点映射规则、实质变化判定标准、旧评估/掌握度版本指针处理、目标归档/废弃/删除/并发更新策略、依赖重分析/计划提议联动？
6. **D-M1-02 AC-04**：是否接受方案 A（入库前拦截、无新表）？重复检测范围（同分支/全局、是否含归档废弃/缓冲）、算法/阈值/候选数量排序、待裁决任务状态/API 路径修正/DTO？选择前是否仅禁止知识数据变更而保留原件/任务/解析产物？“合并”规则是否与 D-M1-01 一致，取消/新建/重复裁决/目标异常的响应？
7. **D-M1-04**：受影响计划是否仅 active？proposal 生成算法是否复用 `PlanScheduler` 重新生成并 diff、如何保留用户手动调整？同一 active 版本多次依赖变更的 pending 提议幂等/共存/锁顺序？是否接受 `basis_snapshot` JSON `triggerSource` 不新增字段？
8. **D-M1-05 Q-04 C**：选 C-1（C 永不改 status，仅确认执行/用量不可得，需修订 T107 判据）还是 C-2（增加可选“执行结果证据”字段，支持时更新 succeeded/failed，否则保持 running）？C-2 字段名/取值/校验/终态冲突/AITask 状态/完成时间/幂等规则？
9. **D-M1-06 T109**：是否接受方案 A 并发测试（service 事务级并发为主 + 顺序 API 契约；2 线程 × 3～5 轮；同结论全部 200 其中 1 非 replay，不同结论 1 成功 + 1 409）？或要求 HTTP/MockMvc 并发/更高线程轮数？方案 B 压力归 M5 T061 是否同意？
10. **D-M1-03 细节**：`dependency_review_status` 与 `AuditEvent.action_type` 值域/代码如何确认（复用现有还是新增需 D-01/DDL）？AC-173 替代知识点关系是否需要字段/表（首期是否明确不提供）？生命周期审核确认交互/接口范围（是否含前端）？`dependency_review` 触发/解除/局部阻塞规则？

### C. P2 治理/规范
11. **ISS-07 Owner 身份**：选 O-1 固定用户名、O-2 配置化用户名、还是 O-3 基于 Owner 账户/身份（推荐）？若选 O-3，是否接受调整“非 Owner 403”测试为防御性测试并更新 T105/T110 说明？审计 actor 用实际 session username 还是固定 owner？
12. **ISS-10 AC-20**：是否将当前关键词检测作为首期显式限制记录/确认关键词集，还是要求另行设计更明确规则？是否仅保留提示+用户裁决（推荐）？
13. **ISS-08 tasks.md**：授权由谁在何时统一修正文首/任务状态/AC 矩阵/门禁（仅在所有者批准相应决策后），并确保不虚报完成？
14. **ISS-11/12/13/14**：TDD 证据模板/严格先红适用范围；E2E 专用数据库/清理/启动/假模型脚本方案是否批准；Lint 修复是否允许独立批量/规则调整；前序批次历史证据是否需要补一次可复现执行记录？

---

## 10. 本轮最终结论

### 10.1 已确认的事实摘要

- **明确权威规则、只需按规则实施的问题**：AC-04 的三选项业务含义（REQ-03/AC-04）已确认；AC-25 的 8.1.6 四条业务规则已确认；Q-04 A/B/D 规则、D-07 四态、异步任务/幂等/账本/审计安全底线多数已确认；AC-20 的“提示并等待裁决、裁决前不改状态”边界在 spec 已明确；AC-24 展示需求已明确且 M1 已实现；AC-193～201 导航/工作台规则已明确并已实现。上述规则不需要重新创造业务解释，缺的是设计细化/实现/测试。
- **需要补充技术设计的问题**：D-M1-01（AC-25 匹配/持久化/映射/版本/失败契约）、D-M1-02（AC-04 检测/待裁决/API 修正/合并实现）、D-M1-04（依赖→计划提议事务/接口/幂等/差异）、D-M1-06（并发测试实现方案）、ISS-07（Owner 身份实现方式）、ISS-10（检测规则文档化/测试）、ISS-12（E2E 工程化设计）。
- **需要修改业务需求的问题**：目前六项主要决策均可在 `spec.md` 业务规则不变的前提下通过 `plan.md`/`db-design.md`/`tasks.md` 技术设计与范围落文解决；**不建议修改 `spec.md` 业务规则**。仅当所有者选择改变/限缩 AC-25 或 Q-04 C 的 spec 语义（如选 C-1 并需要文字澄清）或补充 AC-172～177 审核/替代关系业务规则时，才需先修订 `spec.md` 并重新签核；不得以实现/设计反向改写 spec。
- **需要调整阶段范围的问题**：D-M1-03 AC-172～177 的 M1/M4 归属（推荐方案 1：M1 基础生命周期，M4 删除/回收站/墓碑；或方案 2：正式延期 M4，需修改 plan 7.1 与 tasks 映射）；AC-21 B 类自动触发（推荐 B1 归 M3 T040/T041，M1 保留基础/显式提议）；AC-04/AC-25 仍留在 M1 并需补任务/设计，不通过“挪阶段”掩盖未完成（除非所有者正式裁决并同步文档）。
- **只需要补充测试或证据的问题**：D-M1-06/T109 并发测试（除 C 语义确认外）、ISS-11 TDD 证据规范、ISS-12 E2E 可复现性/测试数据隔离、ISS-13 lint warnings（非阻塞）、ISS-14 历史证据退出码/原始日志补强；这些不单独改变业务规则，但 T109 并发测试是 T109 完成判据之一，需在 M1 重验收前完成。
- **可能触发数据库结构修改和 DDL 门禁的问题**：
  1. D-M1-01 若选择方案 A 新增可空绑定列/方案 C 独立表/字段，或扩展 `AuditEvent.action_type` 代码/CHECK；
  2. D-M1-02 若新增重复裁决表/字段/状态字段/新 action_type 值域；
  3. D-M1-03 若新增替代知识点关系/生命周期历史表/扩展 `dependency_review_status` 或 `AuditEvent.action_type` 的 CHECK/值域；
  4. D-M1-04 若为实现失败重试/幂等新增字段或表（推荐 A1/B1 复现有 JSON/表避免）；
  5. D-M1-05/D-M1-06 推荐方案**不改结构性表/字段**（API DTO 变更不触发 DB DDL）；ISS-07 推荐 O-3 不新增表/字段。
  - 任何新字段/表/枚举/CHECK 必须先按 D-01/DB Design 流程确认、更新 `db-design.md`、核验/签核并走 DDL-01～05 门禁，不得由实现/测试自行加列加表。

### 10.2 最终停止声明

- 本轮仅生成本决策准备报告；未修改 `spec.md`、`db-design.md`、`plan.md`、`tasks.md`、源码、测试、配置、数据库，未解除 `@Disabled`，未启动 T117/M2，未执行 Git 操作。
- M1 遗留问题均有事实依据与明确决策边界；在项目所有者逐项确认上述第 9 节问题并按治理流程完成文档受控修订/任务重划/设计确认前，**不得恢复 T116、不得启动 T117、不得开始 M2 或任何未获批准的实施**。
- **等待项目所有者逐项审阅并明确批准/选择；确认后再按第 6 节顺序推进受控文档修订与 M1 遗留任务实施。**
