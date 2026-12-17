# TrellisLearn 受控词表列定义与 CHECK 对齐记录（T011 / DDL-05）

> **状态：** M0 已落表并完成正向/反向数据验证  \n> **基线：** `db-design.md` 21.4（2026-12-16 词表固化）、19.4.1 DDL-05  \n> **落表迁移：** `V1__baseline_schema.sql`  \n> **验证环境：** 真实 MySQL 8.0.43  \n> **验证证据：** `docs/evidence/m0/T011-vocabulary-validation.txt`（`ControlledVocabularyAlignmentTest` 执行输出）

## 1. 21.4 已确认词表 → 列定义 / CHECK 对照

| 实体.字段 | 列类型 | 允许值（与 21.4 一致） | CHECK 约束名 | 确认依据 |
|---|---|---|---|---|
| `KeyVersion.status` | `VARCHAR(24) NOT NULL` | active / rotating / retired / destroy_pending / destroyed | `chk_key_version_status` | 21.4；11.4.1 |
| `KeyGroup.rotation_status` | `VARCHAR(24) NOT NULL` | none / rotating / completed / failed | `chk_key_group_rotation_status` | 21.4；11.4 |
| `KeyVersion.migration_status` | `VARCHAR(24) NOT NULL` | none / pending / in_progress / completed / failed | `chk_key_version_migration_status` | 21.4；11.4 |
| `KeyGroup.migration_status` | `VARCHAR(24) NOT NULL` | none / pending / in_progress / completed / failed | `chk_key_group_migration_status` | 21.4；11.4 |
| `KeyGroup.deletion_domain` | `VARCHAR(32) NOT NULL` | backup / model_credential / owner_credential | `chk_key_group_deletion_domain` | 21.4；11.4（扩展需新迁移） |
| `DeletionTombstone.deletion_scope` | `VARCHAR(32) NOT NULL` | 与 `deletion_domain` 同一词表 | `chk_deletion_tombstone_deletion_scope` | 21.4；11.5 |
| `DeletionTombstone.purge_status` | `VARCHAR(24) NOT NULL DEFAULT 'pending'` | pending / in_progress / completed / failed | `chk_deletion_tombstone_purge_status` | 2026-12-15 D-02；21.4；11.5 |
| `DeletionTombstone.key_destruction_status` | `VARCHAR(24) NULL` | not_started / in_progress / completed / failed；NULL=不涉及密钥 | `chk_deletion_tombstone_key_destruction_status` | 2026-12-15 D-03；21.4；11.5 |
| `DeletionTombstone.backup_cleanup_status` | `VARCHAR(24) NOT NULL DEFAULT 'pending'` | pending / in_progress / completed / failed | `chk_deletion_tombstone_backup_cleanup_status` | 2026-12-16 固化；21.4；11.5 |
| `ContentAccessList.access_mode` | `VARCHAR(24) NOT NULL` | normal / temporary_channel | `chk_content_access_list_access_mode` | spec 8.3.3；21.4 |
| `ContentAccessList.access_status` | `VARCHAR(24) NOT NULL` | open / blocked | `chk_content_access_list_access_status` | 2026-12-15 D-04；21.4 |
| `ContentAccessList.access_basis.threshold_decision` | JSON 内键 | applied / not_applicable_no_prerequisite / not_applicable_content_independence | 不建列级 CHECK（4.7 事务化校验） | 21.4；4.7 |
| `ContentAccessList.access_basis.content_independence.result` | JSON 内键 | independent / dependent / undetermined | 不建列级 CHECK（4.7 事务化校验） | 21.4；4.7；spec 8.3.7 |
| `CleanupTask.cleanup_type` | `VARCHAR(32) NOT NULL` | backup / primary_storage / derived_artifact / key_destruction / log_retention | `chk_cleanup_task_cleanup_type` | 21.4；11.6 |
| `CleanupTask.status` | `VARCHAR(24) NOT NULL` | 待执行 / 执行中 / 已完成 / 部分完成 / 失败 / 已取消 | `chk_cleanup_task_status` | 21.4；spec TBD-43；11.6 |
| `AnalysisTask.task_status` | `VARCHAR(24) NOT NULL` | 待执行 / 执行中 / 已完成 / 部分完成 / 失败 / 已取消 | `chk_analysis_task_task_status` | 21.4；spec TBD-43、7.2.10 |
| `DataImportJob.execution_status` | `VARCHAR(24) NOT NULL` | pending / in_progress / completed / partially_completed / failed | `chk_data_import_job_execution_status` | 2026-12-15 D-05；21.4 |
| `DataImportItem.item_status` | `VARCHAR(24) NOT NULL` | pending / succeeded / failed | `chk_data_import_item_item_status` | 2026-12-15 D-05；21.4 |
| `KnowledgeEntry.buffer_status` | `VARCHAR(32) NOT NULL` | in_buffer / assigned（并配 `branch_id` 成对 CHECK） | `chk_knowledge_entry_buffer_status` + `chk_knowledge_entry_buffer_branch` | 2026-12-15 D-06；21.4；4.2 |
| `BackupRecord.backup_type` | `VARCHAR(16) NOT NULL` | daily / weekly / monthly / protection / manual | `chk_backup_record_backup_type` | spec 8.10.3；21.4 |
| `LearningTask.task_status` | `VARCHAR(24) NOT NULL` | 待开始 / 进行中 / 已完成 / 已延期 / 已跳过 / 已取消 | `chk_learning_task_task_status` | spec 8.4.1；21.4 |
| `LearningTask.execution_marker` | `VARCHAR(24) NULL` | 受限执行 / 阶段性完成（NULL=无标记） | `chk_learning_task_execution_marker` | spec 8.3.8、8.4.1；21.4 |
| `KnowledgeDependency.dependency_kind` | `VARCHAR(16) NOT NULL` | hard / non_hard | `chk_knowledge_dependency_kind` | spec 8.1；21.4 |
| `KnowledgeDependency.status` | `VARCHAR(16) NOT NULL` | pending / active | `chk_knowledge_dependency_status` | spec 8.1；21.4 |
| `KnowledgeDependency.source_layer` | `CHAR(2) NOT NULL` | L0 / L1 / L2 / L3 | `chk_knowledge_dependency_source_layer` | spec 术语；21.4 |
| `AIInvocation.usage_truth_status` | `VARCHAR(24) NOT NULL` | actual / estimated / pending_verification / unavailable | `chk_ai_invocation_usage_truth_status` | spec 7.2.4、8.12.3.1；21.4 |
| `AIInvocation.status` | `VARCHAR(16) NOT NULL` | pending / running / succeeded / failed | `chk_ai_invocation_status` | 2026-12-15 D-07；21.4（`pending_verification` 不属于本字段） |
| `AuditEvent.action_type` | `VARCHAR(64) NOT NULL` | create / update / delete / archive / recycle / restore / purge / confirm / reject / revoke / replace / plan_activate / config_change / backup / key_rotate / key_destroy / manual_verification | `chk_audit_event_action_type` | 2026-12-16 固化；21.4；11.1 |
| `AuditEvent.result_status` | `VARCHAR(16) NOT NULL` | succeeded / failed | `chk_audit_event_result_status` | 2026-12-16 固化；21.4 |
| `KnowledgeSourceLink.locator_type` | `VARCHAR(24) NOT NULL` | page / section / paragraph / unspecified | `chk_knowledge_source_link_locator_type` | 2026-12-16 固化；21.4；4.13 |
| `EvidenceValidityPolicy.policy_status` | `VARCHAR(24) NOT NULL` | undetermined / proposed / validated / active | `chk_evidence_validity_policy_policy_status` | spec REQ-155；21.4 |
| `ClusterRecord.result_status` | `VARCHAR(24) NOT NULL` | completed / unable_to_determine / failed | `chk_cluster_record_result_status` | spec 8.7；21.4 |
| `KnowledgeEntry.branch_assignment_source` | `VARCHAR(24) NULL` | cluster_auto / user_manual / cluster_accepted / cluster_adjusted；历史未知可 NULL 或 `unknown` | `chk_knowledge_entry_branch_assignment_source` | 2026-12-14 Q-10；21.4；4.2 |
| `KnowledgeEntry.branch_assigned_at` | `DATETIME(6) NULL` | —（时间字段，与来源成对使用） | — | 2026-12-14 Q-10；21.4 |

### 1.1 M0/M4 分期边界（两项来源核实字段）

| 字段 | 列定义 | CHECK | 说明 |
|---|---|---|---|
| `KnowledgePoint.source_verification_status` | `VARCHAR(32) NULL` | **无** | 值域、是否 NOT NULL、聚合规则与一致性规则留待 M4（`T121` 开工前）确认；不得擅自补枚举 |
| `KnowledgeSourceLink.verification_status` | `VARCHAR(32) NULL` | **无** | 同上；两项职责边界按 4.13 D-12 保留，不得互相覆盖 |

验证：`ControlledVocabularyAlignmentTest` 已断言上述两列不存在任何 CHECK 引用，且任意值可写入（暂不约束）。

## 2. DB Design 正文明确列举的有限值域（补充 CHECK，来源逐项可追溯）

以下字段不在 21.4 表格行中，但 DB Design 正文明确列出有限取值集合；按「不得编造枚举」原则仅使用文档已列值：

| 实体.字段 | 允许值 | CHECK 约束名 | 来源 |
|---|---|---|---|
| `LearningTask.primary_mode` | 新知识学习 / 薄弱巩固 / 周期复习 | `chk_learning_task_primary_mode` | spec 8.4.5；db-design 7.4 |
| `KnowledgePoint.knowledge_type` | 事实记忆型 / 概念理解型 / 操作技能型 / 应用实践型 / 综合知识型 | `chk_knowledge_point_knowledge_type` | db-design 4.3 |
| `KnowledgePoint.lifecycle_status` | 待整理 / 待确认 / 有效 / 待复核 / 已归档 / 已废弃 | `chk_knowledge_point_lifecycle_status` | db-design 1.4、4.3 |
| `ContentUnit.candidate_status` | candidate / confirmed / rejected | `chk_content_unit_candidate_status` | db-design 4.5 |
| `ContentUnitHistory.action` | create / edit / reorder / merge / delete / confirm / reject | `chk_content_unit_history_action` | db-design 4.6 |
| `DependencyHistory.event_type` | proposed / confirmed / rejected / changed / revoked / archived | `chk_dependency_history_event_type` | db-design 4.10 |
| `DependencyReview.status` | pending / resolved / dismissed | `chk_dependency_review_status` | db-design 4.11 |
| `BranchProposal.status` | pending / accepted / rejected / revoked | `chk_branch_proposal_status` | db-design 4.12 |
| `AssessmentEvidence.evidence_type` | test / self_assessment / understanding / application | `chk_assessment_evidence_evidence_type` | db-design 6.3 |
| `EvidenceValidityPolicy.evidence_type` | test / self_assessment / understanding / application | `chk_evidence_validity_policy_evidence_type` | db-design 6.4 |
| `EvidenceReviewHistory.action` | confirm_valid / confirm_invalid / supplement / replace / comment | `chk_evidence_review_history_action` | db-design 6.5 |
| `AssessmentQuestion.source_type` | user_created / example | `chk_assessment_question_source_type` | db-design 6.6 |
| `LearningGoalLink.target_level` | 了解 / 理解 / 掌握 / 熟练应用 | `chk_learning_goal_link_target_level` | db-design 7.1 |
| `LearningPlanVersion.status` | draft / active / superseded / failed | `chk_learning_plan_version_status` | db-design 7.3 |
| `AdaptationProposal.status` | pending / accepted / rejected / deferred | `chk_adaptation_proposal_status` | db-design 7.10 |
| `LearningTimeEstimate.estimate_status` | complete / incomplete / unable_to_estimate / conservative | `chk_learning_time_estimate_status` | db-design 7.7 |
| `LearningReport.status` | succeeded / failed / insufficient_data | `chk_learning_report_status` | db-design 8.1 |
| `LearningReportMetric.result_status` | valid / no_data / insufficient_sample / abnormal / calculation_failed | `chk_learning_report_metric_result_status` | db-design 8.1 |
| `QualityIssueHistory.action` | ignore / handle / correct / rescan / reopen | `chk_quality_issue_history_action` | db-design 8.2 |
| `AIQuotaPolicy.scope_type` | global / model / request | `chk_ai_quota_policy_scope_type` | db-design 9.6 |
| `AIQuotaPolicy.period_type` | daily / monthly / per_request | `chk_ai_quota_policy_period_type` | db-design 9.6 |
| `AIQuotaLedger.event_type` | reserve / settle / release / adjust | `chk_ai_quota_ledger_event_type` | db-design 9.6 |
| `AIInvocationMetric.measurement_status` | measured / unavailable / failed | `chk_ai_invocation_metric_measurement_status` | db-design 9.7 |
| `SystemConfig.source_type`、`SystemConfigVersion.source_type` | default / user / experimental | `chk_system_config_source_type` / `chk_system_config_version_source_type` | db-design 10.1 |
| `ConfigRule.scope_type` | core / global / branch / user | `chk_config_rule_scope_type` | db-design 10.2 |
| `ConfigRule.rule_code = mastery_threshold` 时作用域限制 | global / branch | `chk_config_rule_mastery_threshold_scope` | db-design 10.2.1 |
| `LearningReportMetric.metric_code` | 六项成功指标代码 | `chk_learning_report_metric_metric_code` | T010 / DDL-04；`docs/metric-code-mapping.md` |

### 2.1 未定义值域、因此不设 CHECK 的字段

以下字段在 DB Design 中未给出明确有限取值集合，按「不得擅自编造枚举」不设 CHECK；待相应功能任务确认后以新迁移补充，当前仅保证列类型与非空/可空边界：

- `KnowledgeBranch.status`、`KnowledgeEntry.organization_note`（非枚举）、`KnowledgePoint.dependency_review_status`、`KnowledgeSourceLink.verification_status`、`KnowledgePoint.source_verification_status`
- `OriginalFile.upload_status`、`AnalysisTask.processing_stage` / `failure_category`、`ParsingArtifact.artifact_format` / `processing_status` / `quality_status`
- `AssessmentRecord.assessment_status` / `confidence_status`、`KnowledgeMastery.assessment_status` / `confidence_status`、`AssessmentEvidence.validity_status`、`AssessmentAttempt.attempt_status`、`WrongAnswerRecord.handling_status`
- `KnowledgeTier` 相关：`LearningGoal.status` / `goal_type`、`LearningGoalLink.link_status`、`LearningTask` 以外状态、`LearningTimeRecord.record_status`、`LearningTimeCalibration.status` / `learning_mode`、`LearningReadiness.readiness_status`
- `LearningReport.report_type`、`LearningReportMetric.unit`、`QualityScan.status`、`QualityIssue` 的各分类字段
- `AIModelConfig.protocol_type` / `connection_status`、`AITask.status` / `task_type`、`AIInvocation.failure_category`、`AIUsageRecord.usage_status`、`AIInvocationMetric.stage_code`
- `SystemConfig.value_type` / `sensitivity_level`、`ConfigRule.source_type`、`ConfigRuleVersion.validation_status`、`InitializationProgress.status`、`Notification.notification_type` / `importance`、`NotificationUserState.read_status` / `handled_status`
- `SystemLog.log_type` / `severity`、`BackupRecord.status`、`BackupManifest.manifest_status`、`RestoreRecord.integrity_check_status` / `status`
- `DataImportJob.import_type` / `source_format` / `validation_status`、`DataImportItem.target_object_type`、`DataExportJob.export_type` / `format` / `status`、`AuthEvent.event_type` / `result_status` / `failure_category`

## 3. 确认与排除核对清单

- [x] 21.4「2026-12-16 固化」的 `AuditEvent.action_type`（含 `manual_verification`）、`AuditEvent.result_status`、`DeletionTombstone.backup_cleanup_status`、`KnowledgeSourceLink.locator_type` 已落列定义与 CHECK。
- [x] D-02～D-07 七字段（`purge_status`、`key_destruction_status`、`access_status`、`execution_status`/`item_status`、`buffer_status`、`AIInvocation.status`）已落列定义与 CHECK。
- [x] 两项来源核实字段仅建无 CHECK 的 `VARCHAR(32)` 列，未编造状态值。
- [x] 未新增 Spec 未定义状态；CHECK 全部使用 21.4 或 DB Design 正文明确列出的取值。
- [x] 各实体状态边界独立，未建立跨域通用状态字段。
- [x] 正向/反向数据验证：`ControlledVocabularyAlignmentTest` 对 21.4 词表逐项核对 CHECK 存在且包含允许值，并对 `AuditEvent`、`DeletionTombstone`、`KeyGroup`/`KeyVersion`、`KnowledgeEntry`、`KnowledgePoint`/`KnowledgeSourceLink` 执行正向与反向写入测试（详见证据文件）。
