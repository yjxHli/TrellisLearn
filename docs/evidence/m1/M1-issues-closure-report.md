# TrellisLearn M1 遗留问题关闭报告（ISS-01～ISS-14，2026-12-18）

> 依据本轮实际代码、真实 MySQL 8.0.43 后端测试、前端 Vitest/typecheck/lint/build 与 E2E 结果逐项判定；保留原 `M1-final-gate-review-report.md` 历史记录不覆盖。

| 编号 | 问题 | 关闭状态 | 处理与证据 |
|---|---|---|---|
| ISS-01 | AC-25 重新上传修正未实现（T116/T117 阻塞） | **已关闭** | 落文 D-M1-01；T116 解除 `@Disabled` 并补齐匹配/目标选择/版本/评估保留/依赖/提议/幂等/冲突/失败用例；T117 实现重上传 API、确定性匹配（嵌入条目标识/来源文件/候选）、用户目标选择、版本追加、旧评估保留、pending 依赖与计划提议；`ReuploadCorrectionTest` 4/4、`material-views.spec.ts`、E2E 重上传通过；证据 `docs/evidence/m1/T116-T117-reupload-extended-tests.log`、`M1-final-backend-tests.log`（139/139）、`T032-e2e-run.log` |
| ISS-02 | AC-04 重复上传三选项裁决未实现 | **已关闭** | 落文 D-M1-02；新增 T128/T129；分析后入库前保守重复检测，命中后任务 `部分完成/duplicate_decision_pending`，选择前零知识变更；`POST /material/tasks/{id}/duplicate-decision` 支持 merge/new/cancel、同裁决幂等、异裁决 409、任务行锁与目标可用性校验；前端三选项交互；`DuplicateDecisionApiTest`、`material-views.spec.ts`、E2E 合并通过；证据 `T116-T117-AC04-backend-tests.log`、`M1-final-backend-tests.log`、`M1-final-frontend-tests.log`、`T032-e2e-run.log` |
| ISS-03 | AC-172～177 基础生命周期治理未实现 | **已关闭** | 按 D-M1-03 方案 1 实现 confirm/archive/deprecate/restore、审核恢复与废弃重新审核、审计/历史、依赖待复核 `dependency_review`、计划过滤（已归档/已废弃/pending 复核）；保留全部历史版本/评估/学习记录，不静默解除/转移/虚构替代；`KnowledgeLifecycleApiTest`、`lifecycle.spec.ts`、E2E 生命周期通过；证据 `T122-T125-backend-tests.log`、`M1-final-backend-tests.log`、`M1-final-frontend-tests.log`、`T032-e2e-run.log` |
| ISS-04 | 依赖变化未触发计划调整提议 | **已关闭** | 落文 D-M1-04 A 类；T124/T125 在依赖创建/实质修订/替换/撤销/确认事务内生成 pending `AdaptationProposal`，返回真实 `affectedPlanVersionRefs`/`planProposalRef`，同一 active 版本复用刷新 pending 提议，不修改 active 计划/TodoList，接受走既有流程、拒绝保持原计划；`DependencyPlanProposalApiTest`、E2E 依赖撤销提议通过；证据 `T122-T125-backend-tests.log`、`M1-final-backend-tests.log`、`T032-e2e-run.log` |
| ISS-05 | T109 缺少真实 MySQL 并发核查测试 | **已关闭** | 落文 D-M1-06 方案 A；新增 `InvocationVerificationConcurrencyTest` 3/3（真实 MySQL 8.0.43 独立线程事务、同结论并发、异结论并发、D/C 并发）；修复 `findLatestAuditEvent` 锁定读并发重复审计缺陷；证据 `docs/evidence/m1/T109-concurrency-backend-tests.log`、`M1-final-backend-tests.log` |
| ISS-06 | Q-04 C 分支语义未闭合 | **已关闭** | 落文 D-M1-05 C-2：C 可选 `executionOutcome=succeeded/failed`，依证据更新执行状态，无证据保持原状态，usage_truth_status=unavailable，不写用量/不 settle/release/不改 AITask.status；同 C 异证据 409；DTO/服务/审计/前端表单与测试完成；证据 `InvocationVerificationApiTest` 8/8、`T109-O3-C2-backend-tests.log`、`verification.spec.ts` 6/6 |
| ISS-07 | Owner 身份判定依赖固定用户名、审计 actor 写死 | **已关闭** | 按 O-3 落文并实现：`OwnerIdentityService.requireCurrentOwner` 基于已认证会话与当前唯一 Owner 账户身份关联；默认/自定义合法用户名唯一 Owner 均可用；未认证 401；会话 ownerId 不匹配/非法身份 403 不泄露不写入；审计 actor 记录实际会话主体；前端 `auth.isOwner` 不再比较固定用户名；不新增多用户/RBAC/表/字段；证据 `OwnerIdentityO3ApiTest` 3/3、`auth.spec.ts`、`T109-O3-C2-backend-tests.log` |
| ISS-08 | tasks.md 状态、AC 矩阵、门禁与证据不一致 | **已关闭** | `tasks.md` v0.5 更新头部真实状态；T116/T117/T122～T129 `[x]` 附证据；T022/T023 历史成果保留且 AC-04 由 T128/T129 独立承接；T105～T110 收尾记录；AC 矩阵 M1 范围逐条更新；8.1/8.2 门禁与 11.x/12 同步；证据 `M1-ac-traceability-matrix.md` |
| ISS-09 | AC-21 自动触发阶段归属 | **按已批准 M3 范围关闭（M1 边界明确）** | 按 D-M1-04 B1：M1 仅基础/显式提议（T030/T031 完成验证），今日学习记录自动触发归 M3 T040/T041 且保持 `[ ]` 未开始；AC-21 矩阵保持“部分完成，整体不得标记完成”；不提前实现 M3 自动规划；证据 `PlanningApiTest`、`tasks.md` AC-21 行 |
| ISS-10 | AC-20 关键词启发式边界与测试 | **已关闭（非 M1 硬门禁）** | 核对为仅提示等待用户裁决、裁决前不改状态；新增 `DailyStudyContradictionBoundaryTest` 覆盖正向提示、负向/空白不误判、勾选完成、keep_uncompleted / mark_completed；仅作为有限启发式边界测试，不宣称语义理解能力；证据 `ISS10-AC20-boundary-tests.log`、`M1-final-backend-tests.log` |
| ISS-11 | TDD 先红后绿执行偏差 | **如实保留（非阻塞）** | 不补造历史 red 日志；保留历史偏差记录。本轮 T109 并发测试真实暴露并发审计缺陷并修复（先失败后通过）；AC-25 解除禁用后原有失败基线保留；AC-04、生命周期、A 类提议、O-3、C-2 等新增测试为测试先行编写并与实现同批验证通过，**未保留独立先红日志，未补造**；最终命令/退出码/通过结果见各日志与 `M1-final-backend-tests.log`。 |
| ISS-12 | E2E 可重复性与 Fake Model 表述 | **已改进并明确边界（非阻塞）** | 扩展 E2E 覆盖生命周期、AC-04 三选项、AC-25 重上传、依赖变化提议、Q-04 C-2 与 401；使用本机回环 Fake Model（2s 超时触发未知结果），明确不代表真实服务商能力验证；E2E 重置专用 `trellislearn_m1_e2e` 库并启动独立后端；证据 `T032-e2e-run.log`、`T032-e2e-main-flow.png` |
| ISS-13 | 前端 lint warnings | **已记录（非 M1 硬门禁）** | 保持 lint 0 errors；本轮新增组件产生警告，最终 484 warnings / 0 errors（原 438 条，未大范围格式化无关文件）；typecheck 0 错误、生产构建成功；证据 `M1-final-frontend-lint.log`、`T029-frontend-typecheck.log`、`M1-final-frontend-build.log` |
| ISS-14 | 正式验收证据不完整 | **已关闭** | 保存本轮命令原始日志、退出码、测试摘要、30 份 Surefire JUnit XML、前端 Vitest JUnit XML、E2E 日志与截图；不覆盖历史证据；Skipped/Disabled 计为未通过规则遵守（本轮后端 Skipped=0，AC-25 的 `@Disabled` 已解除并转绿）；证据目录 `docs/evidence/m1/` 与 `surefire-reports-20261218/` |

## 结论

ISS-01～ISS-08 已关闭；ISS-09 按已批准 M3 范围形成明确边界（M1 范围通过，整体未提前完成）；ISS-10～ISS-13 作为非阻塞事项完成核查、补充测试或登记；ISS-14 证据补齐。无未关闭的 M1 硬阻塞。
