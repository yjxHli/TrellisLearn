# TrellisLearn M1 剩余设计决策闭环报告（2026-12-18）

> **依据：** 已批准 D-M1-03（方案 1）、D-M1-04 B 类（方案 B1）、ISS-07（O-3）；本报告记录本轮根据 `spec.md` v0.9.8、`db-design.md`（2026-12-16 定稿签核版）、`plan.md`、既有代码与实际测试完成的 D-M1-01 / D-M1-02 / D-M1-04 A 类 / D-M1-05 / D-M1-06 联合设计。  
> **约束：** 未修改 `spec.md` 与 `db-design.md`；未新增数据库字段、表、枚举/CHECK 或 DDL 迁移；未新增受控词表值。

## 决策状态总览

| 决策 | 状态 | 落文/实现 | 证据 |
|---|---|---|---|
| D-M1-01 AC-25 重新上传修正 | 已确定并落实 | `plan.md` 4.6.2、T116/T117、`MaterialService`/`KnowledgeIngestionService` | `ReuploadCorrectionTest` 4/4、`material-views.spec.ts`、E2E |
| D-M1-02 AC-04 重复上传三选项 | 已确定并落实 | `plan.md` 4.6.6、T128/T129、`AnalysisTaskWorker`/`MaterialService`/`KnowledgeIngestionService` | `DuplicateDecisionApiTest`、`material-views.spec.ts`、E2E |
| D-M1-03 AC-172～177 生命周期 | 已确定并落实 | `plan.md` 2.3.1/4.6.6、T122/T123、`KnowledgeService`/`KnowledgeController` | `KnowledgeLifecycleApiTest`、`lifecycle.spec.ts`、E2E |
| D-M1-04 A 类 依赖变化→计划提议 | 已确定并落实 | `plan.md` 2.3.2/4.6.6、T124/T125、`DependencyService`/`PlanningService` | `DependencyPlanProposalApiTest`、E2E |
| D-M1-04 B 类 AC-21 阶段归属 | 已按方案 B1 保留边界 | AC-21 M1 仅基础/显式提议；M3 T040/T041 未启动 | `PlanningApiTest`、矩阵 AC-21 部分完成 |
| D-M1-05 Q-04 C 分支语义 | 已确定并落实（C-2） | `plan.md` 4.5/4.6.6、T107、`InvocationVerificationService`/DTO/前端表单 | `InvocationVerificationApiTest`、`verification.spec.ts`、E2E |
| D-M1-06 T109 并发核查 | 已确定并落实（方案 A） | `plan.md` 4.6.6、T109、`findLatestAuditEvent` 锁定读 | `InvocationVerificationConcurrencyTest` 3/3 |
| ISS-07 Owner O-3 | 已确定并落实 | `plan.md` 4.2/5.1/4.6.6、T126/T127、`OwnerIdentityService`/前端 auth store | `OwnerIdentityO3ApiTest` 3/3、`auth.spec.ts` 1/1 |
| AC-49 / AC-200 | 仍未设计（属 M3/M4） | T118～T121 保持 `[ ]`；本轮不启动 | 未开始，不宣称完成 |

## D-M1-01：AC-25 重新上传修正

1. **快照只读**：导出文件仅为快照，无回写接口；外部修改只能经 `POST /api/v1/material/reuploads` 进入系统（普通上传输入，不自动生效）。
2. **匹配优先级（确定性、可复现）**：① 请求显式 `targetEntryId`；② 导出文件内嵌 `条目标识：<entryPublicId>`；③ `sourceFileId` 经 `KnowledgeEntry.source_analysis_task_id → AnalysisTask.original_file_id` 的可靠来源关联；④ 候选列表（保守阈值 `0.92`，基于既有 `TextFeatureExtractor` 字符二元组余弦；按标题线索/相似度降序/entryRef 升序排序，最多 5 条）。不将聚类阈值 `0.82` 当作重上传阈值；不因文件名相同直接覆盖。
3. **匹配不确定**：返回 `matchStatus=ambiguous/unmatched`、`requiresTargetSelection=true`，任务停在 `部分完成/reupload_awaiting_target`，不触发模型分析；用户 `POST /api/v1/material/reuploads/{reuploadId}/target` 选择目标并校验目标条目可用（全部知识点归档/废弃返回 409）；同目标重复选择 200 幂等，异目标 409。
4. **持久化关联（不新增 DDL）**：`reuploadId = AnalysisTask.public_id`；`Idempotency-Key` 映射 `AnalysisTask.idempotency_key = "reupload:" + key`，重复提交返回同一任务；匹配/候选/目标绑定/原因追加到 `analysis_task_history.detail`（append-only，任务行 `FOR UPDATE` 锁，不覆盖历史），通过任务 public_id 与既有实体关联；不依赖临时内存或不可校验 JSON。
5. **版本与评估**：更新命中既有标题的知识点内容并追加新 `KnowledgeVersion`（`version_number = max + 1`，旧版本保留）；追加 `KnowledgeSourceLink`；旧 `AssessmentRecord` 保留且不复制到新版本（旧掌握度不自动沿用）。
6. **依赖与计划**：抽取产生的新依赖仍为 `pending`（L1，不自动生效）；若存在 active 计划且包含受影响知识点，仅生成 pending `AdaptationProposal`（`triggerSource=dependency_change`），不修改 active 计划版本与 TodoList。
7. **失败与边界**：模型超时/失败保留任务失败记录且不覆盖知识；`无法提取有效特征` 的任务失败且知识不变；目标冲突 409；导出文件本身被外部修改不会自动生效。
8. **API/DTO**：`POST /api/v1/material/reuploads`（multipart `files`，可选 `instruction`/`sourceFileId`/`targetEntryId`，`Idempotency-Key`）、`POST /api/v1/material/reuploads/{reuploadId}/target`、`GET /api/v1/material/tasks/{taskId}` 返回任务状态与重上传绑定结果；响应 `ReuploadResponse` 字段与 `plan.md` 4.3 一致。

## D-M1-02：AC-04 重复上传三选项裁决

1. **检测时机**：分析成功、产物落盘后、知识正式入库前执行 `ExtractionIngestion.checkDuplicate`；不提前创建正式 `KnowledgeEntry/KnowledgePoint/KnowledgeVersion/依赖`。
2. **保守规则**：精确标准化条目标题匹配优先；标题相似度 ≥0.92 且内容相似度 ≥0.92 才作为相似重复候选；模糊匹配只提供候选、不自动合并；不复用聚类阈值 0.82。用户最终裁决权保留。
3. **待裁决承载**：命中重复时任务置 `部分完成 / duplicate_decision_pending`，候选（entryRef/entryTitle/matchedPointTitle/similarity/matchReason）、artifactRef、entryTitle 追加到 `analysis_task_history.detail`；Worker 不再领取 `部分完成` 任务；不新增重复裁决表。
4. **三选项**：`POST /api/v1/material/tasks/{taskId}/duplicate-decision`，`decision` 仅 `merge` / `new` / `cancel`：
   - `merge`：必须指定目标条目；校验目标可用；复用 `KnowledgeIngestionService.merge` 更新既有标题知识点并追加版本/来源，新增知识点挂在目标条目下（待整理），新抽取依赖为 pending；旧版本/旧评估保留；
   - `new`：调用正常 `ingest` 创建新条目进入缓冲区；
   - `cancel`：任务 `已取消`，无任何知识数据变更。
5. **并发/幂等**：任务行 `FOR UPDATE`；同裁决同目标（merge）幂等重放 200 `idempotentReplay=true`，不重复产生知识变更；不同裁决 409；选择前知识/版本计数不变（测试断言）。
6. **边界**：目标条目全部知识点归档/废弃 → 409；`targetEntryId`/`targetEntryRef` 均兼容；任务详情在待裁决阶段返回候选。

## D-M1-04 A 类：依赖变化触发计划调整提议

1. **触发操作**：依赖创建（active）、实质修改（active→pending）、端点替换、撤销、pending 确认生效（其他不改变 active 依赖的操作不触发）。
2. **分析内容**：受影响知识点（含两端点与影响分析结果）、学习顺序与当前 active 计划交集；若 active 计划包含受影响知识点，则在同一事务中调用 `PlanningService.createDependencyImpactProposal`。
3. **返回与持久化**：依赖响应/决定响应/撤销响应 `impact.affectedPlanVersionRefs` 返回真实 active 计划版本引用，`impact.planProposalRef` 返回 pending 提议引用；复用 `AdaptationProposal` 既有字段（`proposed_plan_snapshot`/`diff_snapshot`/`reason_snapshot`/`basis_snapshot`，`triggerSource=dependency_change`），不新增字段/表/受控值。
4. **不静默修改**：仅生成 pending 提议；不修改 active 计划版本及 TodoList；拒绝/暂缓保持原计划；接受才通过既有流程创建新版本（旧版 superseded）；提议失败在调用事务中整体回滚并显式报错。
5. **幂等/共存**：同一 active 计划版本仅保留一个 pending `dependency_change` 提议；后续依赖变化刷新既有 pending 提议的快照与依据（`updateProposalSnapshots`）；已拒绝/已接受后新的依赖变化创建新提议。
6. **锁与回滚**：依赖行锁后调用 `lockActivePlan`；与既有计划事务锁顺序一致；失败回滚依赖变更与提议。

## D-M1-05：Q-04 C 分支语义（C-2 受控执行结果证据方案）

1. `VerificationRequest` 新增可选 `executionOutcome`，仅 C 允许且只接受 `succeeded`/`failed`（其他结论携带或非法值 → 422）。
2. C + `executionOutcome`：按证据更新 `AIInvocation.status`（succeeded/failed）与 `completed_at`；`usage_truth_status = unavailable`；不伪造 actual Token/费用；不创建 `AIUsageRecord`；不 settle/release；不因核查改变 `AITask.status`（保持状态分离）。
3. C 未携带 `executionOutcome`：保持原执行状态与原 `completed_at`；`usage_truth_status = unavailable`。
4. 审计：`after_summary` 记录 `outcome`、`executionOutcome`、`statusAfter`、`usageTruthStatusAfter`、证据引用、原因、`verifier`（实际会话 Owner 主体）；`result_status` 在 C 携带证据时取证据结果，否则取动作成功 `succeeded`。
5. 幂等/冲突：同 `outcome` 且同 `executionOutcome` 重放 200 `idempotentReplay=true`；同 C 但 `executionOutcome` 不同、或任意异结论 → 409，不改写既有核查结论；审计仅 1 条。
6. `evidenceRef` 存在本身不推定成功/失败，必须显式结构化 `executionOutcome`。
7. `AIInvocation.status` 仍仅 `pending/running/succeeded/failed`，无第五态、不将 `pending_verification` 写入 `status`。

## D-M1-06：T109 真实 MySQL 并发核查测试（方案 A）

1. 新增 `InvocationVerificationConcurrencyTest`，真实 MySQL 8.0.43（非 H2），Spring Service 代理 + 独立线程事务（测试不加 `@Transactional`）+ `ExecutorService`/`CountDownLatch` + `Future.get(20s)` 超时收集。
2. 覆盖：同 `requestId` 同结论 A（3 轮）→ 仅 1 次真实执行，其余幂等重放；审计 1 条；`ai_usage_record` 1 条；每个配额策略 settle 各 1 次；异结论 A/B（3 轮）→ 1 成功 1 409，审计 1 条，账本/用量与胜者一致；D 同结论并发 → 无用量/账本写入、running+pending_verification、审计 1 条；C（failed 证据）与 D 并发 → 一胜一 409、无用量/账本写入、审计 1 条。
3. 并发验证发现并修复生产缺陷：`AiMapper.findLatestAuditEvent` 在 REPEATABLE READ 下普通一致性读看不到先提交事务的审计，导致并发重放误判“不处于待核查状态”或重复审计；改为锁定读 `FOR UPDATE` 后，与调用行锁串行化，重放/冲突判定正确。
4. 不纳入 M1 高并发压力测试（按方案 A 留给 M5 T061 增强）。

## 落文与门禁影响

- `plan.md` v0.15 已同步 4.5、4.6.2、4.6.6；`tasks.md` v0.5 已同步 T116/T117/T122～T129、AC 矩阵、8.1 门禁、11.x 与变更记录。
- 本报告涉及的决策均已落实并通过实际测试；AC-49（T118/T119）与 AC-200（T120/T121）仍属 M3/M4，保持 `[ ]` 未开始，本轮不启动。
