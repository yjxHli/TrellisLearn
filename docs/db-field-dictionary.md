# TrellisLearn 数据库字段物理字典（T008 / DDL-02）

> **基线：** `db-design.md`（2026-12-16 定稿签核版）  
> **生成日期：** 2026-12-17  
> **对应迁移：** `V1__baseline_schema.sql`（T012 首批基础迁移）+ `V2__q06_dependency_history_fk.sql`（T111 Q-06 独立迁移）  
> **验证环境：** 真实 MySQL 8.0.43（`SELECT VERSION()` = 8.0.43），字符集 utf8mb4，默认排序规则 utf8mb4_0900_ai_ci。  
> **说明：** 第 9～11 章由真实数据库 `information_schema` 自省生成，确保字典与迁移结构逐字段一致；第 1～8 章为物理规则、确认依据、排序规则例外、迁移策略与 Q-06 例外外键登记。

## 1. 通用物理规则

- 引擎：InnoDB；字符集：utf8mb4；默认排序规则：`utf8mb4_0900_ai_ci`。
- 主键：内部 `id BIGINT UNSIGNED AUTO_INCREMENT`；业务主表 `public_id BINARY(16) NOT NULL` + `UNIQUE`，按 `docs/uuid-binary16-convention.md` 使用 UUID v7 大端字节序。
- 时间：`DATETIME(6)`，统一存 UTC；不使用 `TIMESTAMP` 自动时区转换。
- 布尔标记：`TINYINT(1)`；生成列按 DB Design：`LearningPlanVersion.active_flag`、`KeyVersion.active_flag`、`ConfigRule.scope_key`、`ContentAccessList.has_threshold_snapshot`。
- 外键：默认 RESTRICT / NO ACTION；全库无 `ON DELETE CASCADE`；唯一例外为 T111 追加的 `DependencyHistory.dependency_id -> KnowledgeDependency.id ON DELETE SET NULL`（见第 7 章）。
- CHECK 约束名按 `chk_<表名>_<语义>` 命名，外键名按 `fk_<表名>_<语义>` 命名，避免 MySQL 8 schema 级命名冲突。
- 快照/历史类 `before_snapshot` / `after_snapshot` / `result_snapshot` / `summary_snapshot` 允许 NULL 以表达「无前态/无后态/未产出」；需要参与判定或成对校验的 `access_basis`、`dependency_resolution_snapshot` 等保持 NOT NULL。

## 2. 字段类型与长度规则

| 业务语义 | 物理类型 | 依据 |
|---|---|---|
| 名称/标题 | `VARCHAR(255)` | DB Design 3.2；文件名 `VARCHAR(512)`，路径/URL/密钥引用 `VARCHAR(2048)` 或 `VARCHAR(512)` |
| 说明/理由/正文摘要 | `TEXT` | DB Design 3.2 |
| 结构化内容/快照 | `JSON` | DB Design 3.2/3.3，需记录 schema/rule version |
| SHA-256 | `BINARY(32)` | DB Design 3.2；`checksum_sha256`、`checksum`、`content_checksum` |
| UUID | `BINARY(16)` | DB Design 3.1/3.2；见 UUID 规范 |
| 比率/评分/掌握度/置信度/权重 | `DECIMAL(5,2)` | DB Design 3.2；附加 0～100 范围 CHECK（掌握度/置信度） |
| 金额/单价 | `DECIMAL(20,8)` | DB Design 3.2；配合币种字段，不用浮点 |
| Token/计数 | `BIGINT UNSIGNED` | DB Design 3.2；`delta_tokens` 可为负使用有符号 `BIGINT` |
| 时长 | `INT UNSIGNED`（分钟/秒）/ `BIGINT UNSIGNED`（毫秒/秒策略值） | 字段名明确单位 |
| 状态/代码串 | `VARCHAR(16/24/32/64)` | 与 DB Design 21.4 及序列号字段语义匹配；不使用 ENUM，避免隐式改表 |
| `KnowledgeSourceLink.locator_value` | `VARCHAR(512) NULL` | DB Design 4.13 长度待 DDL-02 核定，取 512 以容纳页码/章节/段落定位表达式 |
| `KnowledgeSourceLink.public_id` | `BINARY(16) NOT NULL UNIQUE` | DB Design 4.13「待 DDL-02 核定」；按 3.1 与其它业务主表一致核定 |

## 3. 排序规则例外清单（默认 utf8mb4_0900_ai_ci）

| 字段 | 排序规则 | 例外理由（DB Design 19.3：需要区分的字段单独设置） |
|---|---|---|
| `key_group.group_code` | `utf8mb4_bin` | 密钥组标识需精确匹配，避免 `Model_Credential`/`model_credential` 混同 |
| `config_rule.rule_code` | `utf8mb4_bin` | 规则代码精确匹配（`mastery_threshold` 等 CHECK 依赖精确值） |
| `wrong_cause_tag.tag_code` | `utf8mb4_bin` | 错因代码精确匹配 |
| `ai_model_purpose_mapping.purpose_code`、`ai_task.purpose_code`、`ai_invocation.purpose_code` | `utf8mb4_bin` | 模型用途代码精确匹配 |
| `analysis_task.idempotency_key`、`ai_task.idempotency_key`、`ai_invocation.idempotency_key`、`ai_quota_ledger.idempotency_key`、`backup_record.idempotency_key`、`cleanup_task.idempotency_key`、`data_import_job.idempotency_key`、`notification.deduplication_key`、`notification_deduplication.deduplication_key` | `utf8mb4_bin` | 幂等键/去重键必须按原字节精确比较，避免大小写折叠导致误判重复 |
| `ai_invocation.request_id`、`retry_of_request_id`、`provider_request_id` | `utf8mb4_bin` | 调用请求标识精确匹配与自引用外键 |
| `system_config.config_key`、`system_config_version.config_key`、`system_config_change.config_key` | `utf8mb4_bin` | 配置键精确匹配 |
| `owner_account.password_hash`、`auth_session.session_token_hash`、`auth_session.client_fingerprint_hash`、`recovery_code.code_hash` | `ascii_bin` | 密码/令牌/指纹/恢复码哈希按原字节精确比较，且限定 ASCII |

## 4. 枚举/受控词表对齐与确认依据

- DB Design 21.4 已确认字段的列定义与 CHECK 逐项对齐记录见 `docs/controlled-vocabulary-alignment.md`。
- 21.4 明确确认为「M4/T121 前待确认」的两字段：`KnowledgePoint.source_verification_status`、`KnowledgeSourceLink.verification_status`，首批 DDL 仅建立无 CHECK 的 `VARCHAR(32)`（均允许 NULL 以表达未知），不得擅自补枚举。
- DB Design 正文明确列举的有限值域（如 `learning_plan_version.status`、`learning_task.primary_mode`、`content_unit.candidate_status`、`dependency_history.event_type`、`ai_invocation_metric.measurement_status` 等）同样落 CHECK，来源与依据逐项记录在对齐文档中；未在 DB Design 中给出明确取值集合的字段不设 CHECK、不编造枚举。
- `LearningReportMetric.metric_code` 六项代码来自 T010 / DDL-04 关闭交付，见 `docs/metric-code-mapping.md`。
- `AuditEvent.action_type` 采用 21.4 确认的 17 个动作（含 `manual_verification`）；`result_status` 为 `succeeded`/`failed`。

## 5. 索引字段顺序（与 db-design 第 14 章对照）

| 查询场景 / 来源 | 索引与字段顺序 | 实际表索引名 |
|---|---|---|
| 学习工作台（14.1） | `LearningTask(plan_version_id, task_date, task_order, id)` | `idx_learning_task_plan_date_order` |
| 学习工作台（14.1） | `LearningTask(task_status, task_date, id)` | `idx_learning_task_status_date` |
| 知识检索（14.1） | `KnowledgeEntry(branch_id, updated_at, id)` | `idx_knowledge_entry_branch_updated` |
| 知识检索（14.1） | `KnowledgePoint(entry_id, lifecycle_status, updated_at)` | `idx_knowledge_point_entry_lifecycle` |
| 依赖查询（14.1） | `KnowledgeDependency(prerequisite_knowledge_point_id, status, created_at, id)` | `idx_knowledge_dependency_prereq_status` |
| 依赖查询（14.1） | `KnowledgeDependency(dependent_knowledge_point_id, status, created_at, id)` | `idx_knowledge_dependency_dependent_status` |
| 评估历史（14.1） | `AssessmentRecord(knowledge_point_id, assessed_at, id)` | `idx_assessment_record_point_assessed` |
| 评估历史（14.1） | `AssessmentEvidence(knowledge_point_id, evidence_type, evidence_time, id)` | `idx_assessment_evidence_point_type_time` |
| 资料中心（14.1） | `OriginalFile(uploaded_at, id)`、`AnalysisTask(task_status, created_at, id)` | `idx_original_file_uploaded`、`idx_analysis_task_status_created` |
| 模型用量（14.1） | `AIInvocation(model_config_id, created_at, id)`、`AIInvocation(purpose_code, created_at, id)` | `idx_ai_invocation_model_created`、`idx_ai_invocation_purpose_created` |
| 14.2 其他索引 | `AIQuotaLedger(policy_id, period_start, occurred_at)`、`AIInvocationMetric(invocation_id, stage_code)`、`LearningTimeRecord(learning_task_id, recorded_at)`、`LearningReport(period_start, period_end, report_type, generated_at)`、`QualityIssue(status, severity, last_detected_at)`、`NotificationUserState(read_status, handled_status, updated_at)`、`AuditEvent(object_type, object_public_id, occurred_at)`、`SystemLog(log_type, severity, occurred_at)`、`DeletionTombstone(purge_status, purge_due_at)`、`DataImportItem(import_job_id, item_status)`、`KnowledgeSourceLink(knowledge_point_id, verification_status)`、`KnowledgeSourceLink(original_file_id, parsing_artifact_id)` 等 | 见第 10 章索引清单 |
| 组合外键目标唯一键（15.5） | 各 `UNIQUE(id, 一致性列)` 随表定义；见第 11 章约束清单与迁移 SQL | 见表定义 |

## 6. 迁移策略（书面结论，T012 交付）

1. **唯一迁移入口：Flyway**，迁移脚本目录 `backend/src/main/resources/db/migration/`，通过 Spring Boot `spring.flyway` 与独立持久化测试基座执行；不另建一套手工初始化 SQL 脚本。
2. **版本命名**：`V<序号>__<语义>.sql`；`V1__baseline_schema.sql` 为首批基础 DDL（T012），`V2__q06_dependency_history_fk.sql` 为 Q-06 独立后续迁移（T111）。后续任何结构变更必须以新增版本迁移实现，禁止修改已发布迁移文件。
3. **执行原则**：生产环境不在启动时自动改表（`flyway.enabled` 与生产策略由部署阶段配置决定）；应用启动仅校验迁移状态；迁移必须可重复执行（Flyway 幂等校验 + 重复 migrate 为空操作）。
4. **空库建库**：以 `V1` 从空 schema 建 90 张业务表 + `flyway_schema_history`；`V2` 仅追加 Q-06 索引与外键，不重建任何表/列/约束。
5. **验证**：`PersistenceMigrationTest`（真实 MySQL 8.0.43）覆盖空库迁移、重复迁移、迁移历史与表数量；`PersistenceConstraintRegressionTest`、`MySqlConstraintCapabilityTest`、`Q06ForeignKeyBehaviorTest` 覆盖约束与 Q-06 行为。

## 7. Q-06 例外外键设计定义与例外外键清单

- **依据**：`db-design.md` 4.10、15.1（2026-12-14 已裁决）；T111 在 T012 基础迁移之后以 V2 追加；T112 在真实 MySQL 8.0.43 实测通过。
- **约束**：不引入任何 `ON DELETE CASCADE`；其他所有外键保持默认 `RESTRICT / NO ACTION`。应用层不得额外执行 `UPDATE dependency_history SET dependency_id = NULL`。

### 7.1 例外外键清单（全库唯一）

| 子表.字段 | 父表.字段 | 列可空 | DELETE 行为 | 迁移版本 | 例外依据 |
|---|---|:--:|---|---|---|
| `dependency_history.dependency_id` | `knowledge_dependency.id` | 是（NULL 允许） | `ON DELETE SET NULL` | `V2__q06_dependency_history_fk.sql`（T111） | `db-design.md` 4.10、15.1 唯一例外裁决 |

- **实测证据**：`docs/evidence/m0/T111-show-create-table.txt`、`docs/evidence/m0/T112-mysql-fk-behavior.md`、`docs/evidence/m0/T112-mysql-fk-behavior-metadata.txt`。

## 8. 物理细化说明与保留边界

- `db-design.md` 10.5 的 `AIAdapterCapability` 为「可选独立表」：首批基线以 `AIModelConfig.capability_snapshot` / `capability_validation_status` 为能力权威快照，不物化该可选表，避免维护两套能力状态；如需按适配器版本统一管理，须另行确认后新增迁移。
- `RecoveryCode`（13.4、IMP-01）首批仅建立骨架表（`id`、`owner_account_id`、`code_hash`、`used_at`、`created_at`），恢复流程与字段细化由 T016 安全评审确认；不含明文恢复码。
- `KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 允许 NULL 且无 CHECK，值域/聚合规则留待 M4（`T121` 开工前）确认。
- 未在 DB Design 21.4 固化取值集合的状态字段（如 `KnowledgeBranch.status`、`OriginalFile.upload_status`、`Review.status` 等）不设 CHECK，避免实施阶段自造枚举；对应功能任务确认后再以新迁移补充。
- `ai_invocation.input_tokens` / `output_tokens` 按 DB Design 9.4 为 `NOT NULL`（初始 0，未知用量由 `usage_truth_status` 显式表达）；`total_tokens` 允许 NULL。

## 9. 完整字段物理字典（information_schema 自省，按表名排序）

列说明：`空` = YES/NO；`默认` = 数据库默认值（`<NULL>` 表示无默认）；`Extra` 标注自增/生成列；`生成表达式` 为 STORED generated column 表达式。

### adaptation_proposal

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `current_plan_version_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `proposed_plan_snapshot` | `json` | NO | <NULL> |  | - | - |
| 5 | `diff_snapshot` | `json` | NO | <NULL> |  | - | - |
| 6 | `reason_snapshot` | `json` | NO | <NULL> |  | - | - |
| 7 | `basis_snapshot` | `json` | NO | <NULL> |  | - | - |
| 8 | `status` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `decision_reason` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 11 | `decided_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### ai_benchmark_record

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `model_config_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `model_version` | `varchar(128)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `adapter_version` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `prompt_template_version` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `environment_snapshot` | `json` | NO | <NULL> |  | - | - |
| 7 | `input_size_snapshot` | `json` | NO | <NULL> |  | - | - |
| 8 | `parameters_snapshot` | `json` | NO | <NULL> |  | - | - |
| 9 | `quality_result` | `json` | NO | <NULL> |  | - | - |
| 10 | `latency_result` | `json` | NO | <NULL> |  | - | - |
| 11 | `token_cost_result` | `json` | NO | <NULL> |  | - | - |
| 12 | `sample_count` | `int unsigned` | NO | <NULL> |  | - | - |
| 13 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### ai_invocation

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `ai_task_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `request_id` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 5 | `retry_of_request_id` | `varchar(128)` | YES | <NULL> |  | utf8mb4_bin | - |
| 6 | `idempotency_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 7 | `model_config_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 8 | `price_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 9 | `purpose_code` | `varchar(64)` | NO | <NULL> |  | utf8mb4_bin | - |
| 10 | `status` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 11 | `failure_category` | `varchar(64)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 12 | `provider_request_id` | `varchar(255)` | YES | <NULL> |  | utf8mb4_bin | - |
| 13 | `input_tokens` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 14 | `output_tokens` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 15 | `total_tokens` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 16 | `usage_truth_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 17 | `estimated_cost` | `decimal(20,8)` | YES | <NULL> |  | - | - |
| 18 | `currency_code` | `varchar(8)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 19 | `started_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 20 | `completed_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 21 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### ai_invocation_metric

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `invocation_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `stage_code` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `started_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 5 | `ended_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 6 | `duration_ms` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 7 | `measurement_status` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### ai_model_config

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `display_name` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `provider_name` | `varchar(128)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `protocol_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `api_base_url` | `varchar(2048)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `api_key_ciphertext` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `api_key_key_group_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 9 | `api_key_key_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 10 | `model_id` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 11 | `enabled` | `tinyint(1)` | NO | <NULL> |  | - | - |
| 12 | `connection_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 13 | `context_length` | `int unsigned` | YES | <NULL> |  | - | - |
| 14 | `capability_snapshot` | `json` | NO | <NULL> |  | - | - |
| 15 | `capability_validation_status` | `json` | NO | <NULL> |  | - | - |
| 16 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 17 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### ai_model_price_version

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `model_config_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `input_price_per_million` | `decimal(20,8)` | YES | <NULL> |  | - | - |
| 4 | `output_price_per_million` | `decimal(20,8)` | YES | <NULL> |  | - | - |
| 5 | `currency_code` | `varchar(8)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `effective_from` | `datetime(6)` | NO | <NULL> |  | - | - |
| 7 | `effective_to` | `datetime(6)` | YES | <NULL> |  | - | - |
| 8 | `source_note` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### ai_model_purpose_mapping

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `purpose_code` | `varchar(64)` | NO | <NULL> |  | utf8mb4_bin | - |
| 3 | `model_config_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `priority_order` | `int unsigned` | NO | <NULL> |  | - | - |
| 5 | `enabled` | `tinyint(1)` | NO | <NULL> |  | - | - |
| 6 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 7 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### ai_quota_ledger

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `invocation_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `policy_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `event_type` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `reserved_tokens` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 6 | `actual_tokens` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 7 | `delta_tokens` | `bigint` | YES | <NULL> |  | - | - |
| 8 | `period_start` | `datetime(6)` | NO | <NULL> |  | - | - |
| 9 | `period_end` | `datetime(6)` | NO | <NULL> |  | - | - |
| 10 | `timezone_name` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 11 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 12 | `idempotency_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |

### ai_quota_policy

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `scope_type` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `model_config_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 4 | `period_type` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `token_limit` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 6 | `enabled` | `tinyint(1)` | NO | <NULL> |  | - | - |
| 7 | `effective_from` | `datetime(6)` | NO | <NULL> |  | - | - |
| 8 | `effective_to` | `datetime(6)` | YES | <NULL> |  | - | - |

### ai_task

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `task_type` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `purpose_code` | `varchar(64)` | NO | <NULL> |  | utf8mb4_bin | - |
| 5 | `business_object_type` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `business_object_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 7 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `idempotency_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 9 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 10 | `completed_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### ai_usage_record

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `invocation_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `input_tokens` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `output_tokens` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 5 | `total_tokens` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 6 | `usage_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `recorded_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### analysis_task

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `original_file_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `user_instruction` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `effective_instruction_snapshot` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `task_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `processing_stage` | `varchar(32)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `failure_category` | `varchar(64)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `failure_reason` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `retry_of_task_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 11 | `idempotency_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 12 | `started_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 13 | `completed_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 14 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### analysis_task_history

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `analysis_task_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `from_status` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `to_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `stage` | `varchar(32)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `detail` | `json` | YES | <NULL> |  | - | - |
| 7 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### assessment_attempt

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `question_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `question_version_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 5 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 6 | `answer_snapshot` | `json` | NO | <NULL> |  | - | - |
| 7 | `score` | `decimal(5,2)` | YES | <NULL> |  | - | - |
| 8 | `scoring_basis` | `json` | YES | <NULL> |  | - | - |
| 9 | `attempt_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `submitted_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 11 | `reviewed_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### assessment_evidence

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `assessment_record_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 5 | `evidence_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `evidence_value` | `json` | NO | <NULL> |  | - | - |
| 7 | `evidence_weight` | `decimal(5,2)` | YES | <NULL> |  | - | - |
| 8 | `validity_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `evidence_time` | `datetime(6)` | NO | <NULL> |  | - | - |
| 10 | `collected_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 11 | `last_verified_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 12 | `knowledge_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 13 | `source_attempt_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 14 | `source_ref` | `json` | YES | <NULL> |  | - | - |
| 15 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### assessment_question

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `knowledge_version_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 5 | `question_type` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `stem` | `json` | NO | <NULL> |  | - | - |
| 7 | `answer_snapshot` | `json` | NO | <NULL> |  | - | - |
| 8 | `scoring_rule` | `json` | NO | <NULL> |  | - | - |
| 9 | `difficulty` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `source_type` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 11 | `validity_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 12 | `current_version` | `int unsigned` | NO | <NULL> |  | - | - |
| 13 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 14 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### assessment_question_version

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `question_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `version_number` | `int unsigned` | NO | <NULL> |  | - | - |
| 4 | `question_snapshot` | `json` | NO | <NULL> |  | - | - |
| 5 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### assessment_record

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `knowledge_version_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 5 | `mastery_value` | `decimal(5,2)` | YES | <NULL> |  | - | - |
| 6 | `assessment_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `confidence_value` | `decimal(5,2)` | YES | <NULL> |  | - | - |
| 8 | `confidence_status` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `evidence_coverage` | `json` | NO | <NULL> |  | - | - |
| 10 | `calculation_basis` | `json` | NO | <NULL> |  | - | - |
| 11 | `algorithm_version` | `varchar(64)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 12 | `rule_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 13 | `assessed_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 14 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### audit_event

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `event_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `actor` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `object_type` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `object_public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 6 | `action_type` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 8 | `before_summary` | `json` | YES | <NULL> |  | - | - |
| 9 | `after_summary` | `json` | YES | <NULL> |  | - | - |
| 10 | `result_status` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 11 | `failure_reason` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 12 | `operation_id` | `varchar(64)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |

### auth_event

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `event_type` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `result_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `failure_category` | `varchar(64)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 6 | `session_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 7 | `metadata_redacted` | `json` | YES | <NULL> |  | - | - |

### auth_session

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `session_token_hash` | `varchar(255)` | NO | <NULL> |  | ascii_bin | - |
| 4 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 5 | `last_seen_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 6 | `expires_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 7 | `revoked_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 8 | `revocation_reason` | `varchar(255)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `client_fingerprint_hash` | `varchar(255)` | YES | <NULL> |  | ascii_bin | - |
| 10 | `ip_metadata_redacted` | `json` | YES | <NULL> |  | - | - |

### backup_manifest

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `backup_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `object_type` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `object_public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 5 | `content_checksum` | `binary(32)` | NO | <NULL> |  | - | - |
| 6 | `included_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 7 | `manifest_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |

### backup_record

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `backup_type` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `storage_location` | `varchar(2048)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `encryption_key_group_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 6 | `encryption_key_version_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 7 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `idempotency_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 9 | `started_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 10 | `completed_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 11 | `checksum` | `binary(32)` | YES | <NULL> |  | - | - |
| 12 | `expires_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### branch_proposal

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `cluster_record_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 4 | `proposed_name` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `proposed_description` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `rationale` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `proposal_source` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `status` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `decision_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 10 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### cleanup_task

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `cleanup_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `tombstone_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 4 | `target_snapshot` | `json` | NO | <NULL> |  | - | - |
| 5 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `attempt_count` | `int unsigned` | NO | <NULL> |  | - | - |
| 7 | `next_retry_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 8 | `last_error` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `idempotency_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 10 | `started_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 11 | `completed_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### cluster_member

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `cluster_record_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 2 | `cluster_key` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `entry_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `similarity_min` | `decimal(5,2)` | NO | <NULL> |  | - | - |
| 5 | `feature_version` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |

### cluster_record

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `algorithm_name` | `varchar(100)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `algorithm_version` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `parameter_version` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `threshold` | `decimal(5,2)` | NO | <NULL> |  | - | - |
| 7 | `result_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `input_snapshot` | `json` | NO | <NULL> |  | - | - |
| 9 | `result_snapshot` | `json` | YES | <NULL> |  | - | - |
| 10 | `started_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 11 | `completed_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### config_rule

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `rule_code` | `varchar(64)` | NO | <NULL> |  | utf8mb4_bin | - |
| 3 | `scope_type` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `scope_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 5 | `scope_key` | `bigint unsigned` | YES | <NULL> | STORED GENERATED | - | ifnull(`scope_id`,0) |
| 6 | `priority_level` | `int` | NO | <NULL> |  | - | - |
| 7 | `source_type` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `enabled` | `tinyint(1)` | NO | <NULL> |  | - | - |
| 9 | `current_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 10 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 11 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### config_rule_version

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `rule_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `version_number` | `int unsigned` | NO | <NULL> |  | - | - |
| 4 | `rule_value` | `json` | NO | <NULL> |  | - | - |
| 5 | `validation_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `change_reason` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `impact_snapshot` | `json` | YES | <NULL> |  | - | - |
| 8 | `effective_from` | `datetime(6)` | NO | <NULL> |  | - | - |
| 9 | `effective_to` | `datetime(6)` | YES | <NULL> |  | - | - |
| 10 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### content_access_list

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `learning_task_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `content_unit_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 5 | `access_mode` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `access_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `access_basis` | `json` | NO | <NULL> |  | - | - |
| 8 | `has_threshold_snapshot` | `tinyint(1)` | YES | <NULL> | STORED GENERATED | - | json_contains_path(`access_basis`,_utf8mb4\\'one\\',_utf8mb4\\'$.threshold_percent_snapshot\\') |
| 9 | `rule_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 10 | `opened_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 11 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### content_unit

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `title` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `body` | `json` | NO | <NULL> |  | - | - |
| 6 | `unit_order` | `int unsigned` | NO | <NULL> |  | - | - |
| 7 | `candidate_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `prerequisite_spec` | `json` | NO | <NULL> |  | - | - |
| 9 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 10 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### content_unit_history

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `content_unit_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `action` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `before_snapshot` | `json` | YES | <NULL> |  | - | - |
| 6 | `after_snapshot` | `json` | YES | <NULL> |  | - | - |
| 7 | `actor` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `reason` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### daily_task_group

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `plan_version_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `task_date` | `date` | NO | <NULL> |  | - | - |
| 4 | `group_order` | `int unsigned` | NO | <NULL> |  | - | - |
| 5 | `daily_budget_minutes` | `int unsigned` | NO | <NULL> |  | - | - |
| 6 | `allocated_minutes` | `int unsigned` | NO | <NULL> |  | - | - |
| 7 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### dashboard_preference

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `module_code` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `visible` | `tinyint(1)` | NO | <NULL> |  | - | - |
| 4 | `display_order` | `int unsigned` | NO | <NULL> |  | - | - |
| 5 | `layout_config` | `json` | NO | <NULL> |  | - | - |
| 6 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### data_export_job

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `export_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `scope_snapshot` | `json` | NO | <NULL> |  | - | - |
| 5 | `format` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `storage_path` | `varchar(2048)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `checksum` | `binary(32)` | YES | <NULL> |  | - | - |
| 9 | `requested_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 10 | `completed_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 11 | `failure_reason` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |

### data_import_item

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `import_job_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `source_item_key` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `target_object_type` | `varchar(64)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `target_public_id` | `binary(16)` | YES | <NULL> |  | - | - |
| 6 | `item_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `validation_errors` | `json` | YES | <NULL> |  | - | - |
| 8 | `conflict_snapshot` | `json` | YES | <NULL> |  | - | - |
| 9 | `failure_reason` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### data_import_job

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `import_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `original_file_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 5 | `source_format` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `validation_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `preview_snapshot` | `json` | NO | <NULL> |  | - | - |
| 8 | `user_confirmed_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 9 | `execution_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `idempotency_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 11 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 12 | `completed_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### deletion_tombstone

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `object_type` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `object_public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 4 | `deletion_scope` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `requested_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 6 | `recycle_started_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 7 | `purge_due_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 8 | `purge_status` | `varchar(24)` | NO | pending |  | utf8mb4_0900_ai_ci | - |
| 9 | `dependency_resolution_snapshot` | `json` | NO | <NULL> |  | - | - |
| 10 | `backup_cleanup_status` | `varchar(24)` | NO | pending |  | utf8mb4_0900_ai_ci | - |
| 11 | `key_destruction_status` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 12 | `verified_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### dependency_history

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `dependency_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 3 | `prerequisite_public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 4 | `dependent_public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 5 | `event_type` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `before_snapshot` | `json` | YES | <NULL> |  | - | - |
| 7 | `after_snapshot` | `json` | YES | <NULL> |  | - | - |
| 8 | `decision_reason` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `actor` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### dependency_review

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `dependency_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 4 | `trigger_reason` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `impact_snapshot` | `json` | NO | <NULL> |  | - | - |
| 6 | `status` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `resolution` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 9 | `resolved_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### entry_tag_link

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `entry_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 2 | `tag_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `linked_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 4 | `linked_by` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |

### evidence_review

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `evidence_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `trigger_reason` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `impact_snapshot` | `json` | NO | <NULL> |  | - | - |
| 6 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `resolution` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 9 | `resolved_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### evidence_review_history

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `review_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `action` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `before_snapshot` | `json` | YES | <NULL> |  | - | - |
| 5 | `after_snapshot` | `json` | YES | <NULL> |  | - | - |
| 6 | `rationale` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `actor` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### evidence_validity_policy

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `evidence_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `validity_duration_seconds` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 4 | `policy_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `start_basis` | `varchar(64)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `policy_version` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `effective_from` | `datetime(6)` | NO | <NULL> |  | - | - |
| 8 | `effective_to` | `datetime(6)` | YES | <NULL> |  | - | - |
| 9 | `rationale` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |

### flyway_schema_history

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `installed_rank` | `int` | NO | <NULL> |  | - | - |
| 2 | `version` | `varchar(50)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `description` | `varchar(200)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `type` | `varchar(20)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `script` | `varchar(1000)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `checksum` | `int` | YES | <NULL> |  | - | - |
| 7 | `installed_by` | `varchar(100)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `installed_on` | `timestamp` | NO | CURRENT_TIMESTAMP | DEFAULT_GENERATED | - | - |
| 9 | `execution_time` | `int` | NO | <NULL> |  | - | - |
| 10 | `success` | `tinyint(1)` | NO | <NULL> |  | - | - |

### initialization_progress

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `flow_version` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `current_step` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `completed_steps` | `json` | NO | <NULL> |  | - | - |
| 5 | `skipped_steps` | `json` | NO | <NULL> |  | - | - |
| 6 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `last_checkpoint_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 8 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### key_group

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `group_code` | `varchar(64)` | NO | <NULL> |  | utf8mb4_bin | - |
| 3 | `deletion_domain` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `key_version` | `int unsigned` | NO | <NULL> |  | - | - |
| 5 | `key_reference` | `varchar(512)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `rotation_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `migration_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 9 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### key_version

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `key_group_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `key_version` | `int unsigned` | NO | <NULL> |  | - | - |
| 4 | `key_reference` | `varchar(512)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `migration_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `migration_verified_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 8 | `migration_verified_basis` | `varchar(255)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `active_flag` | `tinyint` | YES | <NULL> | STORED GENERATED | - | if((`status` = _utf8mb4\\'active\\'),1,NULL) |
| 10 | `destruction_task_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 11 | `activated_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 12 | `retired_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 13 | `destroyed_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### knowledge_branch

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `parent_branch_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 4 | `branch_name` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `description` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `depth` | `tinyint unsigned` | NO | <NULL> |  | - | - |
| 7 | `sibling_order` | `int unsigned` | NO | <NULL> |  | - | - |
| 8 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 10 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### knowledge_dependency

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `prerequisite_knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `dependent_knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 5 | `source_layer` | `char(2)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `dependency_kind` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `status` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `confidence` | `decimal(5,2)` | YES | <NULL> |  | - | - |
| 9 | `rationale` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `evidence_snapshot` | `json` | YES | <NULL> |  | - | - |
| 11 | `confirmed_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 12 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 13 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### knowledge_entry

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `branch_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 4 | `branch_assignment_source` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `branch_assigned_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 6 | `title` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `buffer_status` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `buffer_entered_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 9 | `organization_note` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `source_analysis_task_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 11 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 12 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### knowledge_mastery

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `current_mastery` | `decimal(5,2)` | YES | <NULL> |  | - | - |
| 4 | `assessment_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `confidence_value` | `decimal(5,2)` | YES | <NULL> |  | - | - |
| 6 | `confidence_status` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `latest_assessment_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 8 | `latest_assessed_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 9 | `current_knowledge_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 10 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### knowledge_point

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `entry_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `title` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `content` | `json` | NO | <NULL> |  | - | - |
| 6 | `knowledge_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `lifecycle_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `dependency_review_status` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `source_verification_status` | `varchar(32)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 11 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### knowledge_source_link

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `original_file_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 5 | `parsing_artifact_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 6 | `locator_type` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `locator_value` | `varchar(512)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `verification_status` | `varchar(32)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `source_snapshot` | `json` | NO | <NULL> |  | - | - |
| 10 | `linked_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### knowledge_tag

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `parent_tag_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 4 | `tag_name` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `enabled` | `tinyint(1)` | NO | <NULL> |  | - | - |
| 6 | `sibling_order` | `int unsigned` | NO | <NULL> |  | - | - |
| 7 | `merged_into_tag_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 8 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 9 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### knowledge_version

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `version_number` | `int unsigned` | NO | <NULL> |  | - | - |
| 5 | `content_snapshot` | `json` | NO | <NULL> |  | - | - |
| 6 | `change_summary` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `source_analysis_task_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 8 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_goal

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `goal_name` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `goal_description` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `goal_type` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `user_priority` | `int` | NO | <NULL> |  | - | - |
| 7 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `start_time` | `datetime(6)` | NO | <NULL> |  | - | - |
| 9 | `end_time` | `datetime(6)` | YES | <NULL> |  | - | - |
| 10 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 11 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_goal_history

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `goal_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `event_type` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `before_snapshot` | `json` | YES | <NULL> |  | - | - |
| 5 | `after_snapshot` | `json` | YES | <NULL> |  | - | - |
| 6 | `reason` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_goal_link

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `goal_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `link_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `relevance_level` | `decimal(5,2)` | YES | <NULL> |  | - | - |
| 6 | `target_level` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 8 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_plan_version

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `version_number` | `int unsigned` | NO | <NULL> |  | - | - |
| 4 | `parent_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 5 | `status` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `active_flag` | `tinyint` | YES | <NULL> | STORED GENERATED | - | if((`status` = _utf8mb4\\'active\\'),1,NULL) |
| 7 | `plan_snapshot` | `json` | NO | <NULL> |  | - | - |
| 8 | `goal_snapshot` | `json` | NO | <NULL> |  | - | - |
| 9 | `dependency_snapshot` | `json` | NO | <NULL> |  | - | - |
| 10 | `estimate_snapshot` | `json` | NO | <NULL> |  | - | - |
| 11 | `daily_budget_snapshot` | `json` | NO | <NULL> |  | - | - |
| 12 | `generation_basis` | `json` | NO | <NULL> |  | - | - |
| 13 | `adaptation_proposal_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 14 | `effective_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 15 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_priority

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `plan_version_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `rank_order` | `int unsigned` | NO | <NULL> |  | - | - |
| 5 | `factor_scores` | `json` | NO | <NULL> |  | - | - |
| 6 | `explanation` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `calculated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_readiness

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `plan_version_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `readiness_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `reason_snapshot` | `json` | NO | <NULL> |  | - | - |
| 6 | `dependency_snapshot` | `json` | NO | <NULL> |  | - | - |
| 7 | `mastery_snapshot` | `json` | NO | <NULL> |  | - | - |
| 8 | `confidence_snapshot` | `json` | NO | <NULL> |  | - | - |
| 9 | `calculated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_report

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `report_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `period_start` | `date` | NO | <NULL> |  | - | - |
| 5 | `period_end` | `date` | NO | <NULL> |  | - | - |
| 6 | `data_cutoff_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 7 | `generated_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 8 | `calculation_version` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `scope_snapshot` | `json` | NO | <NULL> |  | - | - |
| 10 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 11 | `failure_reason` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |

### learning_report_metric

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `report_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `metric_code` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `metric_name_snapshot` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `metric_value` | `decimal(5,2)` | YES | <NULL> |  | - | - |
| 6 | `numerator` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 7 | `denominator` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 8 | `unit` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `sample_count` | `int unsigned` | NO | <NULL> |  | - | - |
| 10 | `data_scope_snapshot` | `json` | NO | <NULL> |  | - | - |
| 11 | `source_reference_snapshot` | `json` | NO | <NULL> |  | - | - |
| 12 | `result_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 13 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_task

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `plan_version_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `daily_task_group_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 5 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 6 | `task_date` | `date` | NO | <NULL> |  | - | - |
| 7 | `task_order` | `int unsigned` | NO | <NULL> |  | - | - |
| 8 | `allocated_minutes` | `int unsigned` | NO | <NULL> |  | - | - |
| 9 | `estimated_minutes_snapshot` | `int unsigned` | YES | <NULL> |  | - | - |
| 10 | `primary_mode` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 11 | `task_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 12 | `execution_marker` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 13 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 14 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_time_calibration

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `knowledge_point_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 3 | `learning_mode` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `sample_count` | `int unsigned` | NO | <NULL> |  | - | - |
| 5 | `sample_range_start` | `datetime(6)` | NO | <NULL> |  | - | - |
| 6 | `sample_range_end` | `datetime(6)` | NO | <NULL> |  | - | - |
| 7 | `median_minutes` | `int unsigned` | NO | <NULL> |  | - | - |
| 8 | `outlier_record_ids` | `json` | NO | <NULL> |  | - | - |
| 9 | `proposal_minutes` | `int unsigned` | NO | <NULL> |  | - | - |
| 10 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 11 | `user_decision_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 12 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_time_estimate

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `system_estimated_minutes` | `int unsigned` | YES | <NULL> |  | - | - |
| 4 | `user_override_minutes` | `int unsigned` | YES | <NULL> |  | - | - |
| 5 | `adopted_minutes` | `int unsigned` | YES | <NULL> |  | - | - |
| 6 | `estimate_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `basis_snapshot` | `json` | NO | <NULL> |  | - | - |
| 8 | `estimate_version` | `int unsigned` | NO | <NULL> |  | - | - |
| 9 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_time_estimate_history

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `estimate_version` | `int unsigned` | NO | <NULL> |  | - | - |
| 4 | `system_estimated_minutes` | `int unsigned` | YES | <NULL> |  | - | - |
| 5 | `user_override_minutes` | `int unsigned` | YES | <NULL> |  | - | - |
| 6 | `adopted_minutes` | `int unsigned` | YES | <NULL> |  | - | - |
| 7 | `basis_snapshot` | `json` | NO | <NULL> |  | - | - |
| 8 | `change_reason` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### learning_time_record

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `learning_task_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `plan_version_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 5 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 6 | `started_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 7 | `ended_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 8 | `actual_duration_seconds` | `int unsigned` | NO | <NULL> |  | - | - |
| 9 | `record_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `correction_of_record_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 11 | `note` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 12 | `recorded_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### notification

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `notification_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `title` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `content` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `importance` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `object_type` | `varchar(64)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `object_public_id` | `binary(16)` | YES | <NULL> |  | - | - |
| 9 | `deduplication_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 10 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### notification_deduplication

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `deduplication_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 3 | `notification_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `first_seen_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 5 | `last_seen_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 6 | `occurrence_count` | `int unsigned` | NO | <NULL> |  | - | - |

### notification_user_state

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `notification_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 2 | `read_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `handled_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `ignored_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 5 | `handled_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 6 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### original_file

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `original_name` | `varchar(512)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `storage_path` | `varchar(2048)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `mime_type` | `varchar(127)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `file_size_bytes` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 7 | `checksum_sha256` | `binary(32)` | NO | <NULL> |  | - | - |
| 8 | `upload_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `uploaded_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 10 | `deleted_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### owner_account

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `username` | `varchar(128)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `password_hash` | `varchar(255)` | NO | <NULL> |  | ascii_bin | - |
| 4 | `password_changed_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 5 | `totp_enabled` | `tinyint(1)` | NO | <NULL> |  | - | - |
| 6 | `totp_secret_ciphertext` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `totp_secret_key_group_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 8 | `totp_secret_key_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 9 | `totp_confirmed_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 10 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 11 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### parsing_artifact

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `original_file_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `analysis_task_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 5 | `version_number` | `int unsigned` | NO | <NULL> |  | - | - |
| 6 | `storage_path` | `varchar(2048)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `artifact_format` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `processing_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `quality_status` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 10 | `failure_reason` | `text` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 11 | `checksum_sha256` | `binary(32)` | NO | <NULL> |  | - | - |
| 12 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### quality_issue

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 3 | `scan_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `issue_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `object_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `object_public_id` | `binary(16)` | NO | <NULL> |  | - | - |
| 7 | `severity` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `evidence_location` | `json` | YES | <NULL> |  | - | - |
| 9 | `detection_basis` | `json` | NO | <NULL> |  | - | - |
| 10 | `confidence` | `decimal(5,2)` | YES | <NULL> |  | - | - |
| 11 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 12 | `first_detected_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 13 | `last_detected_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 14 | `related_issue_id` | `bigint unsigned` | YES | <NULL> |  | - | - |

### quality_issue_history

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `quality_issue_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `action` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `before_snapshot` | `json` | YES | <NULL> |  | - | - |
| 5 | `after_snapshot` | `json` | YES | <NULL> |  | - | - |
| 6 | `rationale` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `actor` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### quality_scan

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `scan_scope` | `json` | NO | <NULL> |  | - | - |
| 3 | `rule_version` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `started_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 5 | `completed_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 6 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `summary_snapshot` | `json` | YES | <NULL> |  | - | - |

### recovery_code

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `owner_account_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `code_hash` | `varchar(255)` | NO | <NULL> |  | ascii_bin | - |
| 4 | `used_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 5 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### restore_record

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `backup_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `protection_snapshot_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 4 | `deletion_manifest_applied_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 5 | `integrity_check_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `user_confirmed_at` | `datetime(6)` | YES | <NULL> |  | - | - |
| 7 | `status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `started_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 9 | `completed_at` | `datetime(6)` | YES | <NULL> |  | - | - |

### system_config

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `config_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 3 | `config_group` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `value_json` | `json` | NO | <NULL> |  | - | - |
| 5 | `value_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `source_type` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `sensitivity_level` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### system_config_change

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `config_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 3 | `before_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 4 | `after_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 5 | `change_reason` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `impact_scope` | `json` | NO | <NULL> |  | - | - |
| 7 | `confirmation_info` | `json` | YES | <NULL> |  | - | - |
| 8 | `actor` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### system_config_version

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `config_key` | `varchar(128)` | NO | <NULL> |  | utf8mb4_bin | - |
| 3 | `version_number` | `int unsigned` | NO | <NULL> |  | - | - |
| 4 | `value_snapshot` | `json` | NO | <NULL> |  | - | - |
| 5 | `source_type` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### system_log

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `log_type` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `severity` | `varchar(16)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `component` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `error_code` | `varchar(64)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `message_redacted` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `diagnostic_path` | `varchar(2048)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `correlation_id` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 10 | `expires_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### task_status_history

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `learning_task_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `from_status` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `to_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `execution_marker_before` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `execution_marker_after` | `varchar(24)` | YES | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `reason` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `actor` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 9 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### upload_resource_policy

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `policy_version` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `allowed_format` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `max_file_size_bytes` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 5 | `max_batch_count` | `int unsigned` | YES | <NULL> |  | - | - |
| 6 | `max_concurrent_tasks` | `int unsigned` | YES | <NULL> |  | - | - |
| 7 | `queue_capacity` | `int unsigned` | YES | <NULL> |  | - | - |
| 8 | `enabled` | `tinyint(1)` | NO | <NULL> |  | - | - |
| 9 | `effective_from` | `datetime(6)` | NO | <NULL> |  | - | - |
| 10 | `effective_to` | `datetime(6)` | YES | <NULL> |  | - | - |

### user_preference

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `business_timezone` | `varchar(64)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 3 | `daily_available_minutes` | `int unsigned` | NO | <NULL> |  | - | - |
| 4 | `preference_json` | `json` | NO | <NULL> |  | - | - |
| 5 | `updated_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### wrong_answer_cause_link

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `wrong_answer_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 2 | `cause_tag_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `is_primary` | `tinyint(1)` | NO | <NULL> |  | - | - |
| 4 | `attribution_source` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 5 | `confirmation_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `linked_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### wrong_answer_record

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `assessment_attempt_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `knowledge_point_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 4 | `knowledge_version_id` | `bigint unsigned` | YES | <NULL> |  | - | - |
| 5 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |
| 6 | `handling_status` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `created_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### wrong_cause_history

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `wrong_answer_id` | `bigint unsigned` | NO | <NULL> |  | - | - |
| 3 | `before_snapshot` | `json` | YES | <NULL> |  | - | - |
| 4 | `after_snapshot` | `json` | YES | <NULL> |  | - | - |
| 5 | `action` | `varchar(24)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 6 | `rationale` | `text` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 7 | `actor` | `varchar(32)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 8 | `occurred_at` | `datetime(6)` | NO | <NULL> |  | - | - |

### wrong_cause_tag

| # | 字段 | 物理类型 | 允许NULL | 默认 | Extra | 排序规则 | 生成表达式 |
|--:|---|---|---|---|---|---|---|
| 1 | `id` | `bigint unsigned` | NO | <NULL> | auto_increment | - | - |
| 2 | `tag_code` | `varchar(64)` | NO | <NULL> |  | utf8mb4_bin | - |
| 3 | `tag_name` | `varchar(255)` | NO | <NULL> |  | utf8mb4_0900_ai_ci | - |
| 4 | `enabled` | `tinyint(1)` | NO | <NULL> |  | - | - |
| 5 | `sort_order` | `int unsigned` | NO | <NULL> |  | - | - |

## 10. 索引清单（information_schema.statistics）

| 表 | 索引 | 唯一 | 字段顺序 |
|---|---|---:|---|
| `adaptation_proposal` | `idx_adaptation_proposal_plan` | 否 | `current_plan_version_id` |
| `adaptation_proposal` | `PRIMARY` | 是 | `id` |
| `adaptation_proposal` | `uk_adaptation_proposal_public_id` | 是 | `public_id` |
| `ai_benchmark_record` | `idx_ai_benchmark_record_model` | 否 | `model_config_id` |
| `ai_benchmark_record` | `PRIMARY` | 是 | `id` |
| `ai_invocation` | `idx_ai_invocation_model_created` | 否 | `model_config_id,created_at,id` |
| `ai_invocation` | `idx_ai_invocation_price_model` | 否 | `price_version_id,model_config_id` |
| `ai_invocation` | `idx_ai_invocation_purpose_created` | 否 | `purpose_code,created_at,id` |
| `ai_invocation` | `idx_ai_invocation_retry_of` | 否 | `retry_of_request_id` |
| `ai_invocation` | `idx_ai_invocation_task_idempotency` | 否 | `ai_task_id,idempotency_key` |
| `ai_invocation` | `PRIMARY` | 是 | `id` |
| `ai_invocation` | `uk_ai_invocation_public_id` | 是 | `public_id` |
| `ai_invocation` | `uk_ai_invocation_request_id` | 是 | `request_id` |
| `ai_invocation_metric` | `idx_ai_invocation_metric_invocation_stage` | 否 | `invocation_id,stage_code` |
| `ai_invocation_metric` | `PRIMARY` | 是 | `id` |
| `ai_model_config` | `idx_ai_model_config_key_group` | 否 | `api_key_key_group_id` |
| `ai_model_config` | `idx_ai_model_config_key_version` | 否 | `api_key_key_version_id` |
| `ai_model_config` | `idx_ai_model_config_key_version_group` | 否 | `api_key_key_version_id,api_key_key_group_id` |
| `ai_model_config` | `PRIMARY` | 是 | `id` |
| `ai_model_config` | `uk_ai_model_config_public_id` | 是 | `public_id` |
| `ai_model_price_version` | `idx_ai_model_price_version_model` | 否 | `model_config_id,effective_from` |
| `ai_model_price_version` | `PRIMARY` | 是 | `id` |
| `ai_model_price_version` | `uk_ai_model_price_version_id_model` | 是 | `id,model_config_id` |
| `ai_model_purpose_mapping` | `idx_ai_model_purpose_mapping_model` | 否 | `model_config_id` |
| `ai_model_purpose_mapping` | `idx_ai_model_purpose_mapping_purpose` | 否 | `purpose_code,priority_order` |
| `ai_model_purpose_mapping` | `PRIMARY` | 是 | `id` |
| `ai_quota_ledger` | `idx_ai_quota_ledger_invocation` | 否 | `invocation_id` |
| `ai_quota_ledger` | `idx_ai_quota_ledger_policy_period` | 否 | `policy_id,period_start,occurred_at` |
| `ai_quota_ledger` | `PRIMARY` | 是 | `id` |
| `ai_quota_ledger` | `uk_ai_quota_ledger_idempotency_key` | 是 | `idempotency_key` |
| `ai_quota_policy` | `idx_ai_quota_policy_model` | 否 | `model_config_id` |
| `ai_quota_policy` | `PRIMARY` | 是 | `id` |
| `ai_task` | `idx_ai_task_business_object` | 否 | `business_object_type,business_object_id` |
| `ai_task` | `PRIMARY` | 是 | `id` |
| `ai_task` | `uk_ai_task_idempotency_key` | 是 | `idempotency_key` |
| `ai_task` | `uk_ai_task_public_id` | 是 | `public_id` |
| `ai_usage_record` | `PRIMARY` | 是 | `id` |
| `ai_usage_record` | `uk_ai_usage_record_invocation` | 是 | `invocation_id` |
| `analysis_task` | `idx_analysis_task_original_file` | 否 | `original_file_id` |
| `analysis_task` | `idx_analysis_task_retry_of` | 否 | `retry_of_task_id` |
| `analysis_task` | `idx_analysis_task_status_created` | 否 | `task_status,created_at,id` |
| `analysis_task` | `PRIMARY` | 是 | `id` |
| `analysis_task` | `uk_analysis_task_id_file` | 是 | `id,original_file_id` |
| `analysis_task` | `uk_analysis_task_idempotency_key` | 是 | `idempotency_key` |
| `analysis_task` | `uk_analysis_task_public_id` | 是 | `public_id` |
| `analysis_task_history` | `idx_analysis_task_history_task` | 否 | `analysis_task_id,occurred_at` |
| `analysis_task_history` | `PRIMARY` | 是 | `id` |
| `assessment_attempt` | `idx_assessment_attempt_point_submitted` | 否 | `knowledge_point_id,submitted_at,id` |
| `assessment_attempt` | `idx_assessment_attempt_question_point` | 否 | `question_id,knowledge_point_id` |
| `assessment_attempt` | `idx_assessment_attempt_question_submitted` | 否 | `question_id,submitted_at` |
| `assessment_attempt` | `idx_assessment_attempt_version_question` | 否 | `question_version_id,question_id` |
| `assessment_attempt` | `PRIMARY` | 是 | `id` |
| `assessment_attempt` | `uk_assessment_attempt_id_point` | 是 | `id,knowledge_point_id` |
| `assessment_attempt` | `uk_assessment_attempt_public_id` | 是 | `public_id` |
| `assessment_evidence` | `idx_assessment_evidence_point_type_time` | 否 | `knowledge_point_id,evidence_type,evidence_time,id` |
| `assessment_evidence` | `idx_assessment_evidence_record_point` | 否 | `assessment_record_id,knowledge_point_id` |
| `assessment_evidence` | `idx_assessment_evidence_version` | 否 | `knowledge_version_id` |
| `assessment_evidence` | `PRIMARY` | 是 | `id` |
| `assessment_evidence` | `uk_assessment_evidence_public_id` | 是 | `public_id` |
| `assessment_evidence` | `uk_assessment_evidence_source_attempt` | 是 | `source_attempt_id` |
| `assessment_question` | `idx_assessment_question_point` | 否 | `knowledge_point_id` |
| `assessment_question` | `idx_assessment_question_version` | 否 | `knowledge_version_id` |
| `assessment_question` | `PRIMARY` | 是 | `id` |
| `assessment_question` | `uk_assessment_question_id_point` | 是 | `id,knowledge_point_id` |
| `assessment_question` | `uk_assessment_question_public_id` | 是 | `public_id` |
| `assessment_question_version` | `PRIMARY` | 是 | `id` |
| `assessment_question_version` | `uk_assessment_question_version_id_question` | 是 | `id,question_id` |
| `assessment_question_version` | `uk_assessment_question_version_number` | 是 | `question_id,version_number` |
| `assessment_record` | `fk_assessment_record_version` | 否 | `knowledge_version_id` |
| `assessment_record` | `idx_assessment_record_point_assessed` | 否 | `knowledge_point_id,assessed_at,id` |
| `assessment_record` | `idx_assessment_record_rule_version` | 否 | `rule_version_id` |
| `assessment_record` | `idx_assessment_record_status_assessed` | 否 | `assessment_status,assessed_at` |
| `assessment_record` | `PRIMARY` | 是 | `id` |
| `assessment_record` | `uk_assessment_record_id_point` | 是 | `id,knowledge_point_id` |
| `assessment_record` | `uk_assessment_record_public_id` | 是 | `public_id` |
| `audit_event` | `idx_audit_event_object` | 否 | `object_type,object_public_id,occurred_at` |
| `audit_event` | `PRIMARY` | 是 | `id` |
| `audit_event` | `uk_audit_event_event_id` | 是 | `event_id` |
| `auth_event` | `idx_auth_event_occurred` | 否 | `occurred_at` |
| `auth_event` | `idx_auth_event_session` | 否 | `session_id` |
| `auth_event` | `PRIMARY` | 是 | `id` |
| `auth_session` | `PRIMARY` | 是 | `id` |
| `auth_session` | `uk_auth_session_public_id` | 是 | `public_id` |
| `auth_session` | `uk_auth_session_token_hash` | 是 | `session_token_hash` |
| `backup_manifest` | `idx_backup_manifest_backup` | 否 | `backup_id` |
| `backup_manifest` | `PRIMARY` | 是 | `id` |
| `backup_record` | `idx_backup_record_key_group` | 否 | `encryption_key_group_id` |
| `backup_record` | `idx_backup_record_key_version` | 否 | `encryption_key_version_id` |
| `backup_record` | `idx_backup_record_key_version_group` | 否 | `encryption_key_version_id,encryption_key_group_id` |
| `backup_record` | `PRIMARY` | 是 | `id` |
| `backup_record` | `uk_backup_record_idempotency_key` | 是 | `idempotency_key` |
| `backup_record` | `uk_backup_record_public_id` | 是 | `public_id` |
| `branch_proposal` | `idx_branch_proposal_cluster` | 否 | `cluster_record_id` |
| `branch_proposal` | `PRIMARY` | 是 | `id` |
| `branch_proposal` | `uk_branch_proposal_public_id` | 是 | `public_id` |
| `cleanup_task` | `fk_cleanup_task_tombstone` | 否 | `tombstone_id` |
| `cleanup_task` | `idx_cleanup_task_status_retry` | 否 | `status,next_retry_at` |
| `cleanup_task` | `PRIMARY` | 是 | `id` |
| `cleanup_task` | `uk_cleanup_task_idempotency_key` | 是 | `idempotency_key` |
| `cluster_member` | `idx_cluster_member_entry` | 否 | `entry_id` |
| `cluster_member` | `PRIMARY` | 是 | `cluster_record_id,cluster_key,entry_id` |
| `cluster_record` | `PRIMARY` | 是 | `id` |
| `cluster_record` | `uk_cluster_record_public_id` | 是 | `public_id` |
| `config_rule` | `fk_config_rule_current_version` | 否 | `current_version_id,id` |
| `config_rule` | `PRIMARY` | 是 | `id` |
| `config_rule` | `uk_config_rule_scope` | 是 | `rule_code,scope_type,scope_key` |
| `config_rule_version` | `idx_config_rule_version_rule` | 否 | `rule_id` |
| `config_rule_version` | `PRIMARY` | 是 | `id` |
| `config_rule_version` | `uk_config_rule_version_id_rule` | 是 | `id,rule_id` |
| `config_rule_version` | `uk_config_rule_version_number` | 是 | `rule_id,version_number` |
| `content_access_list` | `idx_content_access_list_rule_version` | 否 | `rule_version_id` |
| `content_access_list` | `idx_content_access_list_task_point` | 否 | `learning_task_id,knowledge_point_id` |
| `content_access_list` | `idx_content_access_list_unit_point` | 否 | `content_unit_id,knowledge_point_id` |
| `content_access_list` | `PRIMARY` | 是 | `id` |
| `content_access_list` | `uk_content_access_list_task_unit` | 是 | `learning_task_id,content_unit_id` |
| `content_unit` | `PRIMARY` | 是 | `id` |
| `content_unit` | `uk_content_unit_id_point` | 是 | `id,knowledge_point_id` |
| `content_unit` | `uk_content_unit_point_order` | 是 | `knowledge_point_id,unit_order` |
| `content_unit` | `uk_content_unit_public_id` | 是 | `public_id` |
| `content_unit_history` | `idx_content_unit_history_point` | 否 | `knowledge_point_id,occurred_at` |
| `content_unit_history` | `idx_content_unit_history_unit` | 否 | `content_unit_id,occurred_at` |
| `content_unit_history` | `PRIMARY` | 是 | `id` |
| `daily_task_group` | `PRIMARY` | 是 | `id` |
| `daily_task_group` | `uk_daily_task_group_id_plan_date` | 是 | `id,plan_version_id,task_date` |
| `daily_task_group` | `uk_daily_task_group_order` | 是 | `plan_version_id,task_date,group_order` |
| `dashboard_preference` | `PRIMARY` | 是 | `id` |
| `data_export_job` | `PRIMARY` | 是 | `id` |
| `data_export_job` | `uk_data_export_job_public_id` | 是 | `public_id` |
| `data_import_item` | `idx_data_import_item_job_status` | 否 | `import_job_id,item_status` |
| `data_import_item` | `PRIMARY` | 是 | `id` |
| `data_import_item` | `uk_data_import_item_source` | 是 | `import_job_id,source_item_key` |
| `data_import_job` | `idx_data_import_job_file` | 否 | `original_file_id` |
| `data_import_job` | `PRIMARY` | 是 | `id` |
| `data_import_job` | `uk_data_import_job_idempotency_key` | 是 | `idempotency_key` |
| `data_import_job` | `uk_data_import_job_public_id` | 是 | `public_id` |
| `deletion_tombstone` | `idx_deletion_tombstone_object` | 否 | `object_type,object_public_id` |
| `deletion_tombstone` | `idx_deletion_tombstone_purge_queue` | 否 | `purge_status,purge_due_at` |
| `deletion_tombstone` | `PRIMARY` | 是 | `id` |
| `dependency_history` | `idx_dependency_history_dependency_id` | 否 | `dependency_id` |
| `dependency_history` | `idx_dependency_history_occurred` | 否 | `occurred_at,id` |
| `dependency_history` | `PRIMARY` | 是 | `id` |
| `dependency_review` | `idx_dependency_review_dependency` | 否 | `dependency_id` |
| `dependency_review` | `idx_dependency_review_point` | 否 | `knowledge_point_id,status` |
| `dependency_review` | `PRIMARY` | 是 | `id` |
| `entry_tag_link` | `idx_entry_tag_link_tag` | 否 | `tag_id` |
| `entry_tag_link` | `PRIMARY` | 是 | `entry_id,tag_id` |
| `evidence_review` | `idx_evidence_review_evidence` | 否 | `evidence_id` |
| `evidence_review` | `idx_evidence_review_point` | 否 | `knowledge_point_id,status` |
| `evidence_review` | `PRIMARY` | 是 | `id` |
| `evidence_review_history` | `idx_evidence_review_history_review` | 否 | `review_id,occurred_at` |
| `evidence_review_history` | `PRIMARY` | 是 | `id` |
| `evidence_validity_policy` | `PRIMARY` | 是 | `id` |
| `evidence_validity_policy` | `uk_evidence_validity_policy_type_version` | 是 | `evidence_type,policy_version` |
| `flyway_schema_history` | `flyway_schema_history_s_idx` | 否 | `success` |
| `flyway_schema_history` | `PRIMARY` | 是 | `installed_rank` |
| `initialization_progress` | `PRIMARY` | 是 | `id` |
| `key_group` | `PRIMARY` | 是 | `id` |
| `key_group` | `uk_key_group_group_code` | 是 | `group_code` |
| `key_version` | `PRIMARY` | 是 | `id` |
| `key_version` | `uk_key_version_destruction_task` | 是 | `destruction_task_id` |
| `key_version` | `uk_key_version_group_active` | 是 | `key_group_id,active_flag` |
| `key_version` | `uk_key_version_group_version` | 是 | `key_group_id,key_version` |
| `key_version` | `uk_key_version_id_group` | 是 | `id,key_group_id` |
| `knowledge_branch` | `idx_knowledge_branch_parent_order` | 否 | `parent_branch_id,sibling_order,id` |
| `knowledge_branch` | `idx_knowledge_branch_status_updated` | 否 | `status,updated_at` |
| `knowledge_branch` | `PRIMARY` | 是 | `id` |
| `knowledge_branch` | `uk_knowledge_branch_parent_name` | 是 | `parent_branch_id,branch_name` |
| `knowledge_branch` | `uk_knowledge_branch_public_id` | 是 | `public_id` |
| `knowledge_dependency` | `idx_knowledge_dependency_dependent_status` | 否 | `dependent_knowledge_point_id,status,created_at,id` |
| `knowledge_dependency` | `idx_knowledge_dependency_prereq_status` | 否 | `prerequisite_knowledge_point_id,status,created_at,id` |
| `knowledge_dependency` | `PRIMARY` | 是 | `id` |
| `knowledge_dependency` | `uk_knowledge_dependency_endpoints` | 是 | `prerequisite_knowledge_point_id,dependent_knowledge_point_id` |
| `knowledge_dependency` | `uk_knowledge_dependency_public_id` | 是 | `public_id` |
| `knowledge_entry` | `idx_knowledge_entry_assignment` | 否 | `branch_assignment_source,branch_assigned_at,id` |
| `knowledge_entry` | `idx_knowledge_entry_branch_updated` | 否 | `branch_id,updated_at,id` |
| `knowledge_entry` | `idx_knowledge_entry_buffer` | 否 | `buffer_status,buffer_entered_at,id` |
| `knowledge_entry` | `idx_knowledge_entry_source_task` | 否 | `source_analysis_task_id` |
| `knowledge_entry` | `PRIMARY` | 是 | `id` |
| `knowledge_entry` | `uk_knowledge_entry_public_id` | 是 | `public_id` |
| `knowledge_mastery` | `idx_knowledge_mastery_latest_assessment` | 否 | `latest_assessment_id` |
| `knowledge_mastery` | `idx_knowledge_mastery_version` | 否 | `current_knowledge_version_id` |
| `knowledge_mastery` | `PRIMARY` | 是 | `id` |
| `knowledge_mastery` | `uk_knowledge_mastery_point` | 是 | `knowledge_point_id` |
| `knowledge_point` | `idx_knowledge_point_entry_lifecycle` | 否 | `entry_id,lifecycle_status,updated_at` |
| `knowledge_point` | `idx_knowledge_point_lifecycle_type` | 否 | `lifecycle_status,knowledge_type,updated_at` |
| `knowledge_point` | `PRIMARY` | 是 | `id` |
| `knowledge_point` | `uk_knowledge_point_public_id` | 是 | `public_id` |
| `knowledge_source_link` | `idx_knowledge_source_link_artifact_file` | 否 | `parsing_artifact_id,original_file_id` |
| `knowledge_source_link` | `idx_knowledge_source_link_file_artifact` | 否 | `original_file_id,parsing_artifact_id` |
| `knowledge_source_link` | `idx_knowledge_source_link_point_status` | 否 | `knowledge_point_id,verification_status` |
| `knowledge_source_link` | `PRIMARY` | 是 | `id` |
| `knowledge_source_link` | `uk_knowledge_source_link_public_id` | 是 | `public_id` |
| `knowledge_tag` | `idx_knowledge_tag_merged` | 否 | `merged_into_tag_id` |
| `knowledge_tag` | `idx_knowledge_tag_parent` | 否 | `parent_tag_id` |
| `knowledge_tag` | `PRIMARY` | 是 | `id` |
| `knowledge_tag` | `uk_knowledge_tag_public_id` | 是 | `public_id` |
| `knowledge_version` | `idx_knowledge_version_source_task` | 否 | `source_analysis_task_id` |
| `knowledge_version` | `PRIMARY` | 是 | `id` |
| `knowledge_version` | `uk_knowledge_version_point_version` | 是 | `knowledge_point_id,version_number` |
| `knowledge_version` | `uk_knowledge_version_public_id` | 是 | `public_id` |
| `learning_goal` | `PRIMARY` | 是 | `id` |
| `learning_goal` | `uk_learning_goal_public_id` | 是 | `public_id` |
| `learning_goal_history` | `idx_learning_goal_history_goal` | 否 | `goal_id,occurred_at` |
| `learning_goal_history` | `PRIMARY` | 是 | `id` |
| `learning_goal_link` | `idx_learning_goal_link_point` | 否 | `knowledge_point_id` |
| `learning_goal_link` | `PRIMARY` | 是 | `id` |
| `learning_goal_link` | `uk_learning_goal_link_goal_point` | 是 | `goal_id,knowledge_point_id` |
| `learning_plan_version` | `idx_learning_plan_version_parent` | 否 | `parent_version_id` |
| `learning_plan_version` | `idx_learning_plan_version_proposal` | 否 | `adaptation_proposal_id` |
| `learning_plan_version` | `PRIMARY` | 是 | `id` |
| `learning_plan_version` | `uk_learning_plan_version_active_flag` | 是 | `active_flag` |
| `learning_plan_version` | `uk_learning_plan_version_public_id` | 是 | `public_id` |
| `learning_priority` | `idx_learning_priority_plan_rank` | 否 | `plan_version_id,rank_order` |
| `learning_priority` | `idx_learning_priority_point` | 否 | `knowledge_point_id` |
| `learning_priority` | `PRIMARY` | 是 | `id` |
| `learning_readiness` | `idx_learning_readiness_plan_point` | 否 | `plan_version_id,knowledge_point_id` |
| `learning_readiness` | `idx_learning_readiness_point` | 否 | `knowledge_point_id` |
| `learning_readiness` | `PRIMARY` | 是 | `id` |
| `learning_report` | `idx_learning_report_period` | 否 | `period_start,period_end,report_type,generated_at` |
| `learning_report` | `PRIMARY` | 是 | `id` |
| `learning_report` | `uk_learning_report_public_id` | 是 | `public_id` |
| `learning_report_metric` | `idx_learning_report_metric_report` | 否 | `report_id` |
| `learning_report_metric` | `PRIMARY` | 是 | `id` |
| `learning_task` | `idx_learning_task_group_plan_date` | 否 | `daily_task_group_id,plan_version_id,task_date` |
| `learning_task` | `idx_learning_task_plan_date_order` | 否 | `plan_version_id,task_date,task_order,id` |
| `learning_task` | `idx_learning_task_point_date` | 否 | `knowledge_point_id,task_date,id` |
| `learning_task` | `idx_learning_task_status_date` | 否 | `task_status,task_date,id` |
| `learning_task` | `PRIMARY` | 是 | `id` |
| `learning_task` | `uk_learning_task_id_plan_point` | 是 | `id,plan_version_id,knowledge_point_id` |
| `learning_task` | `uk_learning_task_id_point` | 是 | `id,knowledge_point_id` |
| `learning_task` | `uk_learning_task_public_id` | 是 | `public_id` |
| `learning_time_calibration` | `idx_learning_time_calibration_point` | 否 | `knowledge_point_id` |
| `learning_time_calibration` | `PRIMARY` | 是 | `id` |
| `learning_time_estimate` | `PRIMARY` | 是 | `id` |
| `learning_time_estimate` | `uk_learning_time_estimate_point` | 是 | `knowledge_point_id` |
| `learning_time_estimate_history` | `idx_learning_time_estimate_history_point` | 否 | `knowledge_point_id,created_at` |
| `learning_time_estimate_history` | `PRIMARY` | 是 | `id` |
| `learning_time_record` | `idx_learning_time_record_correction` | 否 | `correction_of_record_id` |
| `learning_time_record` | `idx_learning_time_record_task_composite` | 否 | `learning_task_id,plan_version_id,knowledge_point_id` |
| `learning_time_record` | `idx_learning_time_record_task_recorded` | 否 | `learning_task_id,recorded_at` |
| `learning_time_record` | `PRIMARY` | 是 | `id` |
| `learning_time_record` | `uk_learning_time_record_public_id` | 是 | `public_id` |
| `notification` | `PRIMARY` | 是 | `id` |
| `notification` | `uk_notification_deduplication_key` | 是 | `deduplication_key` |
| `notification` | `uk_notification_public_id` | 是 | `public_id` |
| `notification_deduplication` | `idx_notification_deduplication_notification` | 否 | `notification_id` |
| `notification_deduplication` | `PRIMARY` | 是 | `id` |
| `notification_deduplication` | `uk_notification_deduplication_key` | 是 | `deduplication_key` |
| `notification_user_state` | `idx_notification_user_state_filter` | 否 | `read_status,handled_status,updated_at` |
| `notification_user_state` | `PRIMARY` | 是 | `notification_id` |
| `original_file` | `idx_original_file_checksum` | 否 | `checksum_sha256` |
| `original_file` | `idx_original_file_upload_status` | 否 | `upload_status,uploaded_at` |
| `original_file` | `idx_original_file_uploaded` | 否 | `uploaded_at,id` |
| `original_file` | `PRIMARY` | 是 | `id` |
| `original_file` | `uk_original_file_public_id` | 是 | `public_id` |
| `owner_account` | `idx_owner_account_key_group` | 否 | `totp_secret_key_group_id` |
| `owner_account` | `idx_owner_account_key_version` | 否 | `totp_secret_key_version_id` |
| `owner_account` | `idx_owner_account_key_version_group` | 否 | `totp_secret_key_version_id,totp_secret_key_group_id` |
| `owner_account` | `PRIMARY` | 是 | `id` |
| `owner_account` | `uk_owner_account_username` | 是 | `username` |
| `parsing_artifact` | `idx_parsing_artifact_task` | 否 | `analysis_task_id,original_file_id` |
| `parsing_artifact` | `PRIMARY` | 是 | `id` |
| `parsing_artifact` | `uk_parsing_artifact_file_version` | 是 | `original_file_id,version_number` |
| `parsing_artifact` | `uk_parsing_artifact_id_file` | 是 | `id,original_file_id` |
| `parsing_artifact` | `uk_parsing_artifact_public_id` | 是 | `public_id` |
| `quality_issue` | `idx_quality_issue_related` | 否 | `related_issue_id` |
| `quality_issue` | `idx_quality_issue_scan` | 否 | `scan_id` |
| `quality_issue` | `idx_quality_issue_status_severity` | 否 | `status,severity,last_detected_at` |
| `quality_issue` | `PRIMARY` | 是 | `id` |
| `quality_issue` | `uk_quality_issue_public_id` | 是 | `public_id` |
| `quality_issue_history` | `idx_quality_issue_history_issue` | 否 | `quality_issue_id,occurred_at` |
| `quality_issue_history` | `PRIMARY` | 是 | `id` |
| `quality_scan` | `PRIMARY` | 是 | `id` |
| `recovery_code` | `idx_recovery_code_owner` | 否 | `owner_account_id` |
| `recovery_code` | `PRIMARY` | 是 | `id` |
| `restore_record` | `idx_restore_record_backup` | 否 | `backup_id` |
| `restore_record` | `idx_restore_record_protection_snapshot` | 否 | `protection_snapshot_id` |
| `restore_record` | `PRIMARY` | 是 | `id` |
| `system_config` | `PRIMARY` | 是 | `id` |
| `system_config` | `uk_system_config_key` | 是 | `config_key` |
| `system_config_change` | `idx_system_config_change_after` | 否 | `after_version_id` |
| `system_config_change` | `idx_system_config_change_before` | 否 | `before_version_id` |
| `system_config_change` | `idx_system_config_change_key` | 否 | `config_key,occurred_at` |
| `system_config_change` | `PRIMARY` | 是 | `id` |
| `system_config_version` | `idx_system_config_version_key` | 否 | `config_key,version_number` |
| `system_config_version` | `PRIMARY` | 是 | `id` |
| `system_log` | `idx_system_log_query` | 否 | `log_type,severity,occurred_at` |
| `system_log` | `PRIMARY` | 是 | `id` |
| `task_status_history` | `idx_task_status_history_task` | 否 | `learning_task_id,occurred_at` |
| `task_status_history` | `PRIMARY` | 是 | `id` |
| `upload_resource_policy` | `PRIMARY` | 是 | `id` |
| `user_preference` | `PRIMARY` | 是 | `id` |
| `wrong_answer_cause_link` | `idx_wrong_answer_cause_tag` | 否 | `cause_tag_id` |
| `wrong_answer_cause_link` | `PRIMARY` | 是 | `wrong_answer_id,cause_tag_id` |
| `wrong_answer_record` | `idx_wrong_answer_record_attempt_point` | 否 | `assessment_attempt_id,knowledge_point_id` |
| `wrong_answer_record` | `idx_wrong_answer_record_point` | 否 | `knowledge_point_id` |
| `wrong_answer_record` | `idx_wrong_answer_record_version` | 否 | `knowledge_version_id` |
| `wrong_answer_record` | `PRIMARY` | 是 | `id` |
| `wrong_answer_record` | `uk_wrong_answer_record_attempt` | 是 | `assessment_attempt_id` |
| `wrong_cause_history` | `idx_wrong_cause_history_answer` | 否 | `wrong_answer_id,occurred_at` |
| `wrong_cause_history` | `PRIMARY` | 是 | `id` |
| `wrong_cause_tag` | `PRIMARY` | 是 | `id` |
| `wrong_cause_tag` | `uk_wrong_cause_tag_code` | 是 | `tag_code` |

## 11. 约束清单（UNIQUE / FOREIGN KEY / CHECK）

### 11.1 外键清单

| 表 | 外键名 | 字段 | 引用表.字段 | DELETE 规则 |
|---|---|---|---|---|
| `adaptation_proposal` | `fk_adaptation_proposal_plan` | `current_plan_version_id` | `learning_plan_version.id` | NO ACTION |
| `ai_benchmark_record` | `fk_ai_benchmark_record_model` | `model_config_id` | `ai_model_config.id` | NO ACTION |
| `ai_invocation` | `fk_ai_invocation_model` | `model_config_id` | `ai_model_config.id` | NO ACTION |
| `ai_invocation` | `fk_ai_invocation_price_model` | `price_version_id,model_config_id` | `ai_model_price_version.id,model_config_id` | NO ACTION |
| `ai_invocation` | `fk_ai_invocation_retry_of` | `retry_of_request_id` | `ai_invocation.request_id` | NO ACTION |
| `ai_invocation` | `fk_ai_invocation_task` | `ai_task_id` | `ai_task.id` | NO ACTION |
| `ai_invocation_metric` | `fk_ai_invocation_metric_invocation` | `invocation_id` | `ai_invocation.id` | NO ACTION |
| `ai_model_config` | `fk_ai_model_config_key_group` | `api_key_key_group_id` | `key_group.id` | NO ACTION |
| `ai_model_config` | `fk_ai_model_config_key_version` | `api_key_key_version_id` | `key_version.id` | NO ACTION |
| `ai_model_config` | `fk_ai_model_config_key_version_group` | `api_key_key_version_id,api_key_key_group_id` | `key_version.id,key_group_id` | NO ACTION |
| `ai_model_price_version` | `fk_ai_model_price_version_model` | `model_config_id` | `ai_model_config.id` | NO ACTION |
| `ai_model_purpose_mapping` | `fk_ai_model_purpose_mapping_model` | `model_config_id` | `ai_model_config.id` | NO ACTION |
| `ai_quota_ledger` | `fk_ai_quota_ledger_invocation` | `invocation_id` | `ai_invocation.id` | NO ACTION |
| `ai_quota_ledger` | `fk_ai_quota_ledger_policy` | `policy_id` | `ai_quota_policy.id` | NO ACTION |
| `ai_quota_policy` | `fk_ai_quota_policy_model` | `model_config_id` | `ai_model_config.id` | NO ACTION |
| `ai_usage_record` | `fk_ai_usage_record_invocation` | `invocation_id` | `ai_invocation.id` | NO ACTION |
| `analysis_task` | `fk_analysis_task_original_file` | `original_file_id` | `original_file.id` | NO ACTION |
| `analysis_task` | `fk_analysis_task_retry_of` | `retry_of_task_id` | `analysis_task.id` | NO ACTION |
| `analysis_task_history` | `fk_analysis_task_history_task` | `analysis_task_id` | `analysis_task.id` | NO ACTION |
| `assessment_attempt` | `fk_assessment_attempt_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `assessment_attempt` | `fk_assessment_attempt_question_point` | `question_id,knowledge_point_id` | `assessment_question.id,knowledge_point_id` | NO ACTION |
| `assessment_attempt` | `fk_assessment_attempt_version_question` | `question_version_id,question_id` | `assessment_question_version.id,question_id` | NO ACTION |
| `assessment_evidence` | `fk_assessment_evidence_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `assessment_evidence` | `fk_assessment_evidence_record_point` | `assessment_record_id,knowledge_point_id` | `assessment_record.id,knowledge_point_id` | NO ACTION |
| `assessment_evidence` | `fk_assessment_evidence_source_attempt` | `source_attempt_id` | `assessment_attempt.id` | NO ACTION |
| `assessment_evidence` | `fk_assessment_evidence_version` | `knowledge_version_id` | `knowledge_version.id` | NO ACTION |
| `assessment_question` | `fk_assessment_question_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `assessment_question` | `fk_assessment_question_version` | `knowledge_version_id` | `knowledge_version.id` | NO ACTION |
| `assessment_question_version` | `fk_assessment_question_version_question` | `question_id` | `assessment_question.id` | NO ACTION |
| `assessment_record` | `fk_assessment_record_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `assessment_record` | `fk_assessment_record_rule_version` | `rule_version_id` | `config_rule_version.id` | NO ACTION |
| `assessment_record` | `fk_assessment_record_version` | `knowledge_version_id` | `knowledge_version.id` | NO ACTION |
| `auth_event` | `fk_auth_event_session` | `session_id` | `auth_session.id` | NO ACTION |
| `backup_manifest` | `fk_backup_manifest_backup` | `backup_id` | `backup_record.id` | NO ACTION |
| `backup_record` | `fk_backup_record_key_group` | `encryption_key_group_id` | `key_group.id` | NO ACTION |
| `backup_record` | `fk_backup_record_key_version` | `encryption_key_version_id` | `key_version.id` | NO ACTION |
| `backup_record` | `fk_backup_record_key_version_group` | `encryption_key_version_id,encryption_key_group_id` | `key_version.id,key_group_id` | NO ACTION |
| `branch_proposal` | `fk_branch_proposal_cluster` | `cluster_record_id` | `cluster_record.id` | NO ACTION |
| `cleanup_task` | `fk_cleanup_task_tombstone` | `tombstone_id` | `deletion_tombstone.id` | NO ACTION |
| `cluster_member` | `fk_cluster_member_entry` | `entry_id` | `knowledge_entry.id` | NO ACTION |
| `cluster_member` | `fk_cluster_member_record` | `cluster_record_id` | `cluster_record.id` | NO ACTION |
| `config_rule` | `fk_config_rule_current_version` | `current_version_id,id` | `config_rule_version.id,rule_id` | NO ACTION |
| `config_rule_version` | `fk_config_rule_version_rule` | `rule_id` | `config_rule.id` | NO ACTION |
| `content_access_list` | `fk_content_access_list_rule_version` | `rule_version_id` | `config_rule_version.id` | NO ACTION |
| `content_access_list` | `fk_content_access_list_task_point` | `learning_task_id,knowledge_point_id` | `learning_task.id,knowledge_point_id` | NO ACTION |
| `content_access_list` | `fk_content_access_list_unit_point` | `content_unit_id,knowledge_point_id` | `content_unit.id,knowledge_point_id` | NO ACTION |
| `content_unit` | `fk_content_unit_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `content_unit_history` | `fk_content_unit_history_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `content_unit_history` | `fk_content_unit_history_unit` | `content_unit_id` | `content_unit.id` | NO ACTION |
| `daily_task_group` | `fk_daily_task_group_plan` | `plan_version_id` | `learning_plan_version.id` | NO ACTION |
| `data_import_item` | `fk_data_import_item_job` | `import_job_id` | `data_import_job.id` | NO ACTION |
| `data_import_job` | `fk_data_import_job_file` | `original_file_id` | `original_file.id` | NO ACTION |
| `dependency_history` | `fk_dependency_history_dependency` | `dependency_id` | `knowledge_dependency.id` | SET NULL |
| `dependency_review` | `fk_dependency_review_dependency` | `dependency_id` | `knowledge_dependency.id` | NO ACTION |
| `dependency_review` | `fk_dependency_review_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `entry_tag_link` | `fk_entry_tag_link_entry` | `entry_id` | `knowledge_entry.id` | NO ACTION |
| `entry_tag_link` | `fk_entry_tag_link_tag` | `tag_id` | `knowledge_tag.id` | NO ACTION |
| `evidence_review` | `fk_evidence_review_evidence` | `evidence_id` | `assessment_evidence.id` | NO ACTION |
| `evidence_review` | `fk_evidence_review_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `evidence_review_history` | `fk_evidence_review_history_review` | `review_id` | `evidence_review.id` | NO ACTION |
| `key_version` | `fk_key_version_destruction_task` | `destruction_task_id` | `cleanup_task.id` | NO ACTION |
| `key_version` | `fk_key_version_group` | `key_group_id` | `key_group.id` | NO ACTION |
| `knowledge_branch` | `fk_knowledge_branch_parent` | `parent_branch_id` | `knowledge_branch.id` | NO ACTION |
| `knowledge_dependency` | `fk_knowledge_dependency_dependent` | `dependent_knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `knowledge_dependency` | `fk_knowledge_dependency_prereq` | `prerequisite_knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `knowledge_entry` | `fk_knowledge_entry_branch` | `branch_id` | `knowledge_branch.id` | NO ACTION |
| `knowledge_entry` | `fk_knowledge_entry_source_task` | `source_analysis_task_id` | `analysis_task.id` | NO ACTION |
| `knowledge_mastery` | `fk_knowledge_mastery_latest_assessment` | `latest_assessment_id` | `assessment_record.id` | NO ACTION |
| `knowledge_mastery` | `fk_knowledge_mastery_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `knowledge_mastery` | `fk_knowledge_mastery_version` | `current_knowledge_version_id` | `knowledge_version.id` | NO ACTION |
| `knowledge_point` | `fk_knowledge_point_entry` | `entry_id` | `knowledge_entry.id` | NO ACTION |
| `knowledge_source_link` | `fk_knowledge_source_link_artifact_file` | `parsing_artifact_id,original_file_id` | `parsing_artifact.id,original_file_id` | NO ACTION |
| `knowledge_source_link` | `fk_knowledge_source_link_file` | `original_file_id` | `original_file.id` | NO ACTION |
| `knowledge_source_link` | `fk_knowledge_source_link_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `knowledge_tag` | `fk_knowledge_tag_merged` | `merged_into_tag_id` | `knowledge_tag.id` | NO ACTION |
| `knowledge_tag` | `fk_knowledge_tag_parent` | `parent_tag_id` | `knowledge_tag.id` | NO ACTION |
| `knowledge_version` | `fk_knowledge_version_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `knowledge_version` | `fk_knowledge_version_source_task` | `source_analysis_task_id` | `analysis_task.id` | NO ACTION |
| `learning_goal_history` | `fk_learning_goal_history_goal` | `goal_id` | `learning_goal.id` | NO ACTION |
| `learning_goal_link` | `fk_learning_goal_link_goal` | `goal_id` | `learning_goal.id` | NO ACTION |
| `learning_goal_link` | `fk_learning_goal_link_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `learning_plan_version` | `fk_learning_plan_version_parent` | `parent_version_id` | `learning_plan_version.id` | NO ACTION |
| `learning_plan_version` | `fk_learning_plan_version_proposal` | `adaptation_proposal_id` | `adaptation_proposal.id` | NO ACTION |
| `learning_priority` | `fk_learning_priority_plan` | `plan_version_id` | `learning_plan_version.id` | NO ACTION |
| `learning_priority` | `fk_learning_priority_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `learning_readiness` | `fk_learning_readiness_plan` | `plan_version_id` | `learning_plan_version.id` | NO ACTION |
| `learning_readiness` | `fk_learning_readiness_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `learning_report_metric` | `fk_learning_report_metric_report` | `report_id` | `learning_report.id` | NO ACTION |
| `learning_task` | `fk_learning_task_group_plan_date` | `daily_task_group_id,plan_version_id,task_date` | `daily_task_group.id,plan_version_id,task_date` | NO ACTION |
| `learning_task` | `fk_learning_task_plan` | `plan_version_id` | `learning_plan_version.id` | NO ACTION |
| `learning_task` | `fk_learning_task_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `learning_time_calibration` | `fk_learning_time_calibration_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `learning_time_estimate` | `fk_learning_time_estimate_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `learning_time_estimate_history` | `fk_learning_time_estimate_history_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `learning_time_record` | `fk_learning_time_record_correction` | `correction_of_record_id` | `learning_time_record.id` | NO ACTION |
| `learning_time_record` | `fk_learning_time_record_task_composite` | `learning_task_id,plan_version_id,knowledge_point_id` | `learning_task.id,plan_version_id,knowledge_point_id` | NO ACTION |
| `notification_deduplication` | `fk_notification_deduplication_notification` | `notification_id` | `notification.id` | NO ACTION |
| `notification_user_state` | `fk_notification_user_state_notification` | `notification_id` | `notification.id` | NO ACTION |
| `owner_account` | `fk_owner_account_key_group` | `totp_secret_key_group_id` | `key_group.id` | NO ACTION |
| `owner_account` | `fk_owner_account_key_version` | `totp_secret_key_version_id` | `key_version.id` | NO ACTION |
| `owner_account` | `fk_owner_account_key_version_group` | `totp_secret_key_version_id,totp_secret_key_group_id` | `key_version.id,key_group_id` | NO ACTION |
| `parsing_artifact` | `fk_parsing_artifact_original_file` | `original_file_id` | `original_file.id` | NO ACTION |
| `parsing_artifact` | `fk_parsing_artifact_task_file` | `analysis_task_id,original_file_id` | `analysis_task.id,original_file_id` | NO ACTION |
| `quality_issue` | `fk_quality_issue_related` | `related_issue_id` | `quality_issue.id` | NO ACTION |
| `quality_issue` | `fk_quality_issue_scan` | `scan_id` | `quality_scan.id` | NO ACTION |
| `quality_issue_history` | `fk_quality_issue_history_issue` | `quality_issue_id` | `quality_issue.id` | NO ACTION |
| `recovery_code` | `fk_recovery_code_owner` | `owner_account_id` | `owner_account.id` | NO ACTION |
| `restore_record` | `fk_restore_record_backup` | `backup_id` | `backup_record.id` | NO ACTION |
| `restore_record` | `fk_restore_record_protection_snapshot` | `protection_snapshot_id` | `backup_record.id` | NO ACTION |
| `system_config_change` | `fk_system_config_change_after` | `after_version_id` | `system_config_version.id` | NO ACTION |
| `system_config_change` | `fk_system_config_change_before` | `before_version_id` | `system_config_version.id` | NO ACTION |
| `task_status_history` | `fk_task_status_history_task` | `learning_task_id` | `learning_task.id` | NO ACTION |
| `wrong_answer_cause_link` | `fk_wrong_answer_cause_link_answer` | `wrong_answer_id` | `wrong_answer_record.id` | NO ACTION |
| `wrong_answer_cause_link` | `fk_wrong_answer_cause_link_tag` | `cause_tag_id` | `wrong_cause_tag.id` | NO ACTION |
| `wrong_answer_record` | `fk_wrong_answer_record_attempt_point` | `assessment_attempt_id,knowledge_point_id` | `assessment_attempt.id,knowledge_point_id` | NO ACTION |
| `wrong_answer_record` | `fk_wrong_answer_record_point` | `knowledge_point_id` | `knowledge_point.id` | NO ACTION |
| `wrong_answer_record` | `fk_wrong_answer_record_version` | `knowledge_version_id` | `knowledge_version.id` | NO ACTION |
| `wrong_cause_history` | `fk_wrong_cause_history_answer` | `wrong_answer_id` | `wrong_answer_record.id` | NO ACTION |

### 11.2 CHECK 约束清单

| 表 | 约束名 | 表达式 |
|---|---|---|
| `adaptation_proposal` | `chk_adaptation_proposal_status` | `(`status` in (_utf8mb4\\'pending\\',_utf8mb4\\'accepted\\',_utf8mb4\\'rejected\\',_utf8mb4\\'deferred\\'))` |
| `ai_invocation` | `chk_ai_invocation_retry_not_self` | `((`retry_of_request_id` is null) or (`retry_of_request_id` <> `request_id`))` |
| `ai_invocation` | `chk_ai_invocation_status` | `(`status` in (_utf8mb4\\'pending\\',_utf8mb4\\'running\\',_utf8mb4\\'succeeded\\',_utf8mb4\\'failed\\'))` |
| `ai_invocation` | `chk_ai_invocation_usage_truth_status` | `(`usage_truth_status` in (_utf8mb4\\'actual\\',_utf8mb4\\'estimated\\',_utf8mb4\\'pending_verification\\',_utf8mb4\\'unavailable\\'))` |
| `ai_invocation_metric` | `chk_ai_invocation_metric_measurement_status` | `(`measurement_status` in (_utf8mb4\\'measured\\',_utf8mb4\\'unavailable\\',_utf8mb4\\'failed\\'))` |
| `ai_model_config` | `chk_ai_model_config_api_key_version` | `((`api_key_ciphertext` is null) or (`api_key_key_version_id` is not null))` |
| `ai_model_price_version` | `chk_ai_model_price_version_window` | `((`effective_to` is null) or (`effective_to` > `effective_from`))` |
| `ai_quota_ledger` | `chk_ai_quota_ledger_event_type` | `(`event_type` in (_utf8mb4\\'reserve\\',_utf8mb4\\'settle\\',_utf8mb4\\'release\\',_utf8mb4\\'adjust\\'))` |
| `ai_quota_policy` | `chk_ai_quota_policy_period_type` | `(`period_type` in (_utf8mb4\\'daily\\',_utf8mb4\\'monthly\\',_utf8mb4\\'per_request\\'))` |
| `ai_quota_policy` | `chk_ai_quota_policy_scope_type` | `(`scope_type` in (_utf8mb4\\'global\\',_utf8mb4\\'model\\',_utf8mb4\\'request\\'))` |
| `ai_quota_policy` | `chk_ai_quota_policy_window` | `((`effective_to` is null) or (`effective_to` > `effective_from`))` |
| `analysis_task` | `chk_analysis_task_task_status` | `(`task_status` in (_utf8mb4\\'å¾æ§è¡\\',_utf8mb4\\'æ§è¡ä¸­\\',_utf8mb4\\'å·²å®æ\\',_utf8mb4\\'é¨åå®æ\\',_utf8mb4\\'å¤±è´¥\\',_utf8mb4\\'å·²åæ¶\\'))` |
| `assessment_evidence` | `chk_assessment_evidence_evidence_type` | `(`evidence_type` in (_utf8mb4\\'test\\',_utf8mb4\\'self_assessment\\',_utf8mb4\\'understanding\\',_utf8mb4\\'application\\'))` |
| `assessment_evidence` | `chk_assessment_evidence_test_attempt` | `((`evidence_type` <> _utf8mb4\\'test\\') or (`source_attempt_id` is not null))` |
| `assessment_question` | `chk_assessment_question_source_type` | `(`source_type` in (_utf8mb4\\'user_created\\',_utf8mb4\\'example\\'))` |
| `assessment_record` | `chk_assessment_record_confidence_range` | `((`confidence_value` is null) or ((`confidence_value` >= 0) and (`confidence_value` <= 100)))` |
| `assessment_record` | `chk_assessment_record_mastery_range` | `((`mastery_value` is null) or ((`mastery_value` >= 0) and (`mastery_value` <= 100)))` |
| `audit_event` | `chk_audit_event_action_type` | `(`action_type` in (_utf8mb4\\'create\\',_utf8mb4\\'update\\',_utf8mb4\\'delete\\',_utf8mb4\\'archive\\',_utf8mb4\\'recycle\\',_utf8mb4\\'restore\\',_utf8mb4\\'purge\\',_utf8mb4\\'confirm\\',_utf8mb4\\'reject\\',_utf8mb4\\'revoke\\',_utf8mb4\\'replace\\',_utf8mb4\\'plan_activate\\',_utf8mb4\\'config_change\\',_utf8mb4\\'backup\\',_utf8mb4\\'key_rotate\\',_utf8mb4\\'key_destroy\\',_utf8mb4\\'manual_verification\\'))` |
| `audit_event` | `chk_audit_event_result_status` | `(`result_status` in (_utf8mb4\\'succeeded\\',_utf8mb4\\'failed\\'))` |
| `backup_record` | `chk_backup_record_backup_type` | `(`backup_type` in (_utf8mb4\\'daily\\',_utf8mb4\\'weekly\\',_utf8mb4\\'monthly\\',_utf8mb4\\'protection\\',_utf8mb4\\'manual\\'))` |
| `branch_proposal` | `chk_branch_proposal_status` | `(`status` in (_utf8mb4\\'pending\\',_utf8mb4\\'accepted\\',_utf8mb4\\'rejected\\',_utf8mb4\\'revoked\\'))` |
| `cleanup_task` | `chk_cleanup_task_cleanup_type` | `(`cleanup_type` in (_utf8mb4\\'backup\\',_utf8mb4\\'primary_storage\\',_utf8mb4\\'derived_artifact\\',_utf8mb4\\'key_destruction\\',_utf8mb4\\'log_retention\\'))` |
| `cleanup_task` | `chk_cleanup_task_status` | `(`status` in (_utf8mb4\\'å¾æ§è¡\\',_utf8mb4\\'æ§è¡ä¸­\\',_utf8mb4\\'å·²å®æ\\',_utf8mb4\\'é¨åå®æ\\',_utf8mb4\\'å¤±è´¥\\',_utf8mb4\\'å·²åæ¶\\'))` |
| `cluster_record` | `chk_cluster_record_result_status` | `(`result_status` in (_utf8mb4\\'completed\\',_utf8mb4\\'unable_to_determine\\',_utf8mb4\\'failed\\'))` |
| `config_rule` | `chk_config_rule_mastery_threshold_scope` | `((`rule_code` <> _utf8mb4\\'mastery_threshold\\') or (`scope_type` in (_utf8mb4\\'global\\',_utf8mb4\\'branch\\')))` |
| `config_rule` | `chk_config_rule_scope_type` | `(`scope_type` in (_utf8mb4\\'core\\',_utf8mb4\\'global\\',_utf8mb4\\'branch\\',_utf8mb4\\'user\\'))` |
| `config_rule_version` | `chk_config_rule_version_window` | `((`effective_to` is null) or (`effective_to` > `effective_from`))` |
| `content_access_list` | `chk_content_access_list_access_mode` | `(`access_mode` in (_utf8mb4\\'normal\\',_utf8mb4\\'temporary_channel\\'))` |
| `content_access_list` | `chk_content_access_list_access_status` | `(`access_status` in (_utf8mb4\\'open\\',_utf8mb4\\'blocked\\'))` |
| `content_access_list` | `chk_content_access_list_threshold_pair` | `(((`rule_version_id` is not null) and (`has_threshold_snapshot` = 1)) or ((`rule_version_id` is null) and (`has_threshold_snapshot` = 0)))` |
| `content_unit` | `chk_content_unit_candidate_status` | `(`candidate_status` in (_utf8mb4\\'candidate\\',_utf8mb4\\'confirmed\\',_utf8mb4\\'rejected\\'))` |
| `content_unit_history` | `chk_content_unit_history_action` | `(`action` in (_utf8mb4\\'create\\',_utf8mb4\\'edit\\',_utf8mb4\\'reorder\\',_utf8mb4\\'merge\\',_utf8mb4\\'delete\\',_utf8mb4\\'confirm\\',_utf8mb4\\'reject\\'))` |
| `data_import_item` | `chk_data_import_item_item_status` | `(`item_status` in (_utf8mb4\\'pending\\',_utf8mb4\\'succeeded\\',_utf8mb4\\'failed\\'))` |
| `data_import_job` | `chk_data_import_job_execution_status` | `(`execution_status` in (_utf8mb4\\'pending\\',_utf8mb4\\'in_progress\\',_utf8mb4\\'completed\\',_utf8mb4\\'partially_completed\\',_utf8mb4\\'failed\\'))` |
| `deletion_tombstone` | `chk_deletion_tombstone_backup_cleanup_status` | `(`backup_cleanup_status` in (_utf8mb4\\'pending\\',_utf8mb4\\'in_progress\\',_utf8mb4\\'completed\\',_utf8mb4\\'failed\\'))` |
| `deletion_tombstone` | `chk_deletion_tombstone_deletion_scope` | `(`deletion_scope` in (_utf8mb4\\'backup\\',_utf8mb4\\'model_credential\\',_utf8mb4\\'owner_credential\\'))` |
| `deletion_tombstone` | `chk_deletion_tombstone_key_destruction_status` | `((`key_destruction_status` is null) or (`key_destruction_status` in (_utf8mb4\\'not_started\\',_utf8mb4\\'in_progress\\',_utf8mb4\\'completed\\',_utf8mb4\\'failed\\')))` |
| `deletion_tombstone` | `chk_deletion_tombstone_purge_status` | `(`purge_status` in (_utf8mb4\\'pending\\',_utf8mb4\\'in_progress\\',_utf8mb4\\'completed\\',_utf8mb4\\'failed\\'))` |
| `dependency_history` | `chk_dependency_history_event_type` | `(`event_type` in (_utf8mb4\\'proposed\\',_utf8mb4\\'confirmed\\',_utf8mb4\\'rejected\\',_utf8mb4\\'changed\\',_utf8mb4\\'revoked\\',_utf8mb4\\'archived\\'))` |
| `dependency_review` | `chk_dependency_review_status` | `(`status` in (_utf8mb4\\'pending\\',_utf8mb4\\'resolved\\',_utf8mb4\\'dismissed\\'))` |
| `evidence_review_history` | `chk_evidence_review_history_action` | `(`action` in (_utf8mb4\\'confirm_valid\\',_utf8mb4\\'confirm_invalid\\',_utf8mb4\\'supplement\\',_utf8mb4\\'replace\\',_utf8mb4\\'comment\\'))` |
| `evidence_validity_policy` | `chk_evidence_validity_policy_evidence_type` | `(`evidence_type` in (_utf8mb4\\'test\\',_utf8mb4\\'self_assessment\\',_utf8mb4\\'understanding\\',_utf8mb4\\'application\\'))` |
| `evidence_validity_policy` | `chk_evidence_validity_policy_policy_status` | `(`policy_status` in (_utf8mb4\\'undetermined\\',_utf8mb4\\'proposed\\',_utf8mb4\\'validated\\',_utf8mb4\\'active\\'))` |
| `evidence_validity_policy` | `chk_evidence_validity_policy_window` | `((`effective_to` is null) or (`effective_to` > `effective_from`))` |
| `key_group` | `chk_key_group_deletion_domain` | `(`deletion_domain` in (_utf8mb4\\'backup\\',_utf8mb4\\'model_credential\\',_utf8mb4\\'owner_credential\\'))` |
| `key_group` | `chk_key_group_migration_status` | `(`migration_status` in (_utf8mb4\\'none\\',_utf8mb4\\'pending\\',_utf8mb4\\'in_progress\\',_utf8mb4\\'completed\\',_utf8mb4\\'failed\\'))` |
| `key_group` | `chk_key_group_rotation_status` | `(`rotation_status` in (_utf8mb4\\'none\\',_utf8mb4\\'rotating\\',_utf8mb4\\'completed\\',_utf8mb4\\'failed\\'))` |
| `key_version` | `chk_key_version_destroy_fields` | `(((`status` <> _utf8mb4\\'destroyed\\') or (`destroyed_at` is not null)) and ((`status` not in (_utf8mb4\\'destroy_pending\\',_utf8mb4\\'destroyed\\')) or (`destruction_task_id` is not null)) and ((`destroyed_at` is null) or (`status` not in (_utf8mb4\\'active\\',_utf8mb4\\'rotating\\'))))` |
| `key_version` | `chk_key_version_destroy_migration` | `((`status` not in (_utf8mb4\\'destroy_pending\\',_utf8mb4\\'destroyed\\')) or (`migration_status` = _utf8mb4\\'completed\\') or ((`migration_status` = _utf8mb4\\'none\\') and (`migration_verified_at` is not null)))` |
| `key_version` | `chk_key_version_destroy_retired` | `((`status` <> _utf8mb4\\'destroyed\\') or (`retired_at` is not null))` |
| `key_version` | `chk_key_version_migration_status` | `(`migration_status` in (_utf8mb4\\'none\\',_utf8mb4\\'pending\\',_utf8mb4\\'in_progress\\',_utf8mb4\\'completed\\',_utf8mb4\\'failed\\'))` |
| `key_version` | `chk_key_version_status` | `(`status` in (_utf8mb4\\'active\\',_utf8mb4\\'rotating\\',_utf8mb4\\'retired\\',_utf8mb4\\'destroy_pending\\',_utf8mb4\\'destroyed\\'))` |
| `key_version` | `chk_key_version_verification_completed_pair` | `((`migration_status` not in (_utf8mb4\\'completed\\',_utf8mb4\\'none\\')) or ((`migration_verified_at` is not null) and (`migration_verified_basis` is not null) and (trim(`migration_verified_basis`) <> _utf8mb4\\'\\')))` |
| `key_version` | `chk_key_version_verification_pending_null` | `((`migration_status` not in (_utf8mb4\\'pending\\',_utf8mb4\\'in_progress\\',_utf8mb4\\'failed\\')) or ((`migration_verified_at` is null) and (`migration_verified_basis` is null)))` |
| `knowledge_branch` | `chk_knowledge_branch_depth` | `(`depth` between 1 and 5)` |
| `knowledge_dependency` | `chk_knowledge_dependency_kind` | `(`dependency_kind` in (_utf8mb4\\'hard\\',_utf8mb4\\'non_hard\\'))` |
| `knowledge_dependency` | `chk_knowledge_dependency_no_self` | `(`prerequisite_knowledge_point_id` <> `dependent_knowledge_point_id`)` |
| `knowledge_dependency` | `chk_knowledge_dependency_source_layer` | `(`source_layer` in (_utf8mb4\\'L0\\',_utf8mb4\\'L1\\',_utf8mb4\\'L2\\',_utf8mb4\\'L3\\'))` |
| `knowledge_dependency` | `chk_knowledge_dependency_status` | `(`status` in (_utf8mb4\\'pending\\',_utf8mb4\\'active\\'))` |
| `knowledge_entry` | `chk_knowledge_entry_branch_assignment_source` | `((`branch_assignment_source` is null) or (`branch_assignment_source` in (_utf8mb4\\'cluster_auto\\',_utf8mb4\\'user_manual\\',_utf8mb4\\'cluster_accepted\\',_utf8mb4\\'cluster_adjusted\\',_utf8mb4\\'unknown\\')))` |
| `knowledge_entry` | `chk_knowledge_entry_buffer_branch` | `(((`buffer_status` = _utf8mb4\\'in_buffer\\') and (`branch_id` is null)) or ((`buffer_status` = _utf8mb4\\'assigned\\') and (`branch_id` is not null)))` |
| `knowledge_entry` | `chk_knowledge_entry_buffer_status` | `(`buffer_status` in (_utf8mb4\\'in_buffer\\',_utf8mb4\\'assigned\\'))` |
| `knowledge_mastery` | `chk_knowledge_mastery_confidence_range` | `((`confidence_value` is null) or ((`confidence_value` >= 0) and (`confidence_value` <= 100)))` |
| `knowledge_mastery` | `chk_knowledge_mastery_mastery_range` | `((`current_mastery` is null) or ((`current_mastery` >= 0) and (`current_mastery` <= 100)))` |
| `knowledge_point` | `chk_knowledge_point_knowledge_type` | `(`knowledge_type` in (_utf8mb4\\'äºå®è®°å¿å\\',_utf8mb4\\'æ¦å¿µçè§£å\\',_utf8mb4\\'æä½æè½å\\',_utf8mb4\\'åºç¨å®è·µå\\',_utf8mb4\\'ç»¼åç¥è¯å\\'))` |
| `knowledge_point` | `chk_knowledge_point_lifecycle_status` | `(`lifecycle_status` in (_utf8mb4\\'å¾æ´ç\\',_utf8mb4\\'å¾ç¡®è®¤\\',_utf8mb4\\'ææ\\',_utf8mb4\\'å¾å¤æ ¸\\',_utf8mb4\\'å·²å½æ¡£\\',_utf8mb4\\'å·²åºå¼\\'))` |
| `knowledge_source_link` | `chk_knowledge_source_link_locator_type` | `(`locator_type` in (_utf8mb4\\'page\\',_utf8mb4\\'section\\',_utf8mb4\\'paragraph\\',_utf8mb4\\'unspecified\\'))` |
| `learning_goal` | `chk_learning_goal_time_window` | `((`end_time` is null) or (`end_time` >= `start_time`))` |
| `learning_goal_link` | `chk_learning_goal_link_target_level` | `(`target_level` in (_utf8mb4\\'äºè§£\\',_utf8mb4\\'çè§£\\',_utf8mb4\\'ææ¡\\',_utf8mb4\\'çç»åºç¨\\'))` |
| `learning_plan_version` | `chk_learning_plan_version_status` | `(`status` in (_utf8mb4\\'draft\\',_utf8mb4\\'active\\',_utf8mb4\\'superseded\\',_utf8mb4\\'failed\\'))` |
| `learning_report` | `chk_learning_report_period` | `(`period_end` >= `period_start`)` |
| `learning_report` | `chk_learning_report_status` | `(`status` in (_utf8mb4\\'succeeded\\',_utf8mb4\\'failed\\',_utf8mb4\\'insufficient_data\\'))` |
| `learning_report_metric` | `chk_learning_report_metric_metric_code` | `(`metric_code` in (_utf8mb4\\'parse_success_rate\\',_utf8mb4\\'point_extraction_usability_rate\\',_utf8mb4\\'auto_classification_accuracy\\',_utf8mb4\\'knowledge_entry_time_saving_rate\\',_utf8mb4\\'effective_plan_completion_rate\\',_utf8mb4\\'mastery_effective_improvement_rate\\'))` |
| `learning_report_metric` | `chk_learning_report_metric_result_status` | `(`result_status` in (_utf8mb4\\'valid\\',_utf8mb4\\'no_data\\',_utf8mb4\\'insufficient_sample\\',_utf8mb4\\'abnormal\\',_utf8mb4\\'calculation_failed\\'))` |
| `learning_task` | `chk_learning_task_execution_marker` | `((`execution_marker` is null) or (`execution_marker` in (_utf8mb4\\'åéæ§è¡\\',_utf8mb4\\'é¶æ®µæ§å®æ\\')))` |
| `learning_task` | `chk_learning_task_primary_mode` | `(`primary_mode` in (_utf8mb4\\'æ°ç¥è¯å­¦ä¹ \\',_utf8mb4\\'èå¼±å·©åº\\',_utf8mb4\\'å¨æå¤ä¹ \\'))` |
| `learning_task` | `chk_learning_task_task_status` | `(`task_status` in (_utf8mb4\\'å¾å¼å§\\',_utf8mb4\\'è¿è¡ä¸­\\',_utf8mb4\\'å·²å®æ\\',_utf8mb4\\'å·²å»¶æ\\',_utf8mb4\\'å·²è·³è¿\\',_utf8mb4\\'å·²åæ¶\\'))` |
| `learning_time_estimate` | `chk_learning_time_estimate_status` | `(`estimate_status` in (_utf8mb4\\'complete\\',_utf8mb4\\'incomplete\\',_utf8mb4\\'unable_to_estimate\\',_utf8mb4\\'conservative\\'))` |
| `learning_time_record` | `chk_learning_time_record_window` | `(`ended_at` >= `started_at`)` |
| `owner_account` | `chk_owner_account_totp_version` | `((`totp_secret_ciphertext` is null) or (`totp_secret_key_version_id` is not null))` |
| `quality_issue_history` | `chk_quality_issue_history_action` | `(`action` in (_utf8mb4\\'ignore\\',_utf8mb4\\'handle\\',_utf8mb4\\'correct\\',_utf8mb4\\'rescan\\',_utf8mb4\\'reopen\\'))` |
| `system_config` | `chk_system_config_source_type` | `(`source_type` in (_utf8mb4\\'default\\',_utf8mb4\\'user\\',_utf8mb4\\'experimental\\'))` |
| `system_config_version` | `chk_system_config_version_source_type` | `(`source_type` in (_utf8mb4\\'default\\',_utf8mb4\\'user\\',_utf8mb4\\'experimental\\'))` |
| `upload_resource_policy` | `chk_upload_resource_policy_window` | `((`effective_to` is null) or (`effective_to` > `effective_from`))` |

### 11.3 UNIQUE 约束清单

| 表 | 约束名 |
|---|---|
| `adaptation_proposal` | `uk_adaptation_proposal_public_id` |
| `ai_invocation` | `uk_ai_invocation_public_id` |
| `ai_invocation` | `uk_ai_invocation_request_id` |
| `ai_model_config` | `uk_ai_model_config_public_id` |
| `ai_model_price_version` | `uk_ai_model_price_version_id_model` |
| `ai_quota_ledger` | `uk_ai_quota_ledger_idempotency_key` |
| `ai_task` | `uk_ai_task_idempotency_key` |
| `ai_task` | `uk_ai_task_public_id` |
| `ai_usage_record` | `uk_ai_usage_record_invocation` |
| `analysis_task` | `uk_analysis_task_id_file` |
| `analysis_task` | `uk_analysis_task_idempotency_key` |
| `analysis_task` | `uk_analysis_task_public_id` |
| `assessment_attempt` | `uk_assessment_attempt_id_point` |
| `assessment_attempt` | `uk_assessment_attempt_public_id` |
| `assessment_evidence` | `uk_assessment_evidence_public_id` |
| `assessment_evidence` | `uk_assessment_evidence_source_attempt` |
| `assessment_question` | `uk_assessment_question_id_point` |
| `assessment_question` | `uk_assessment_question_public_id` |
| `assessment_question_version` | `uk_assessment_question_version_id_question` |
| `assessment_question_version` | `uk_assessment_question_version_number` |
| `assessment_record` | `uk_assessment_record_id_point` |
| `assessment_record` | `uk_assessment_record_public_id` |
| `audit_event` | `uk_audit_event_event_id` |
| `auth_session` | `uk_auth_session_public_id` |
| `auth_session` | `uk_auth_session_token_hash` |
| `backup_record` | `uk_backup_record_idempotency_key` |
| `backup_record` | `uk_backup_record_public_id` |
| `branch_proposal` | `uk_branch_proposal_public_id` |
| `cleanup_task` | `uk_cleanup_task_idempotency_key` |
| `cluster_record` | `uk_cluster_record_public_id` |
| `config_rule` | `uk_config_rule_scope` |
| `config_rule_version` | `uk_config_rule_version_id_rule` |
| `config_rule_version` | `uk_config_rule_version_number` |
| `content_access_list` | `uk_content_access_list_task_unit` |
| `content_unit` | `uk_content_unit_id_point` |
| `content_unit` | `uk_content_unit_point_order` |
| `content_unit` | `uk_content_unit_public_id` |
| `daily_task_group` | `uk_daily_task_group_id_plan_date` |
| `daily_task_group` | `uk_daily_task_group_order` |
| `data_export_job` | `uk_data_export_job_public_id` |
| `data_import_item` | `uk_data_import_item_source` |
| `data_import_job` | `uk_data_import_job_idempotency_key` |
| `data_import_job` | `uk_data_import_job_public_id` |
| `evidence_validity_policy` | `uk_evidence_validity_policy_type_version` |
| `key_group` | `uk_key_group_group_code` |
| `key_version` | `uk_key_version_destruction_task` |
| `key_version` | `uk_key_version_group_active` |
| `key_version` | `uk_key_version_group_version` |
| `key_version` | `uk_key_version_id_group` |
| `knowledge_branch` | `uk_knowledge_branch_parent_name` |
| `knowledge_branch` | `uk_knowledge_branch_public_id` |
| `knowledge_dependency` | `uk_knowledge_dependency_endpoints` |
| `knowledge_dependency` | `uk_knowledge_dependency_public_id` |
| `knowledge_entry` | `uk_knowledge_entry_public_id` |
| `knowledge_mastery` | `uk_knowledge_mastery_point` |
| `knowledge_point` | `uk_knowledge_point_public_id` |
| `knowledge_source_link` | `uk_knowledge_source_link_public_id` |
| `knowledge_tag` | `uk_knowledge_tag_public_id` |
| `knowledge_version` | `uk_knowledge_version_point_version` |
| `knowledge_version` | `uk_knowledge_version_public_id` |
| `learning_goal` | `uk_learning_goal_public_id` |
| `learning_goal_link` | `uk_learning_goal_link_goal_point` |
| `learning_plan_version` | `uk_learning_plan_version_active_flag` |
| `learning_plan_version` | `uk_learning_plan_version_public_id` |
| `learning_report` | `uk_learning_report_public_id` |
| `learning_task` | `uk_learning_task_id_plan_point` |
| `learning_task` | `uk_learning_task_id_point` |
| `learning_task` | `uk_learning_task_public_id` |
| `learning_time_estimate` | `uk_learning_time_estimate_point` |
| `learning_time_record` | `uk_learning_time_record_public_id` |
| `notification` | `uk_notification_deduplication_key` |
| `notification` | `uk_notification_public_id` |
| `notification_deduplication` | `uk_notification_deduplication_key` |
| `original_file` | `uk_original_file_public_id` |
| `owner_account` | `uk_owner_account_username` |
| `parsing_artifact` | `uk_parsing_artifact_file_version` |
| `parsing_artifact` | `uk_parsing_artifact_id_file` |
| `parsing_artifact` | `uk_parsing_artifact_public_id` |
| `quality_issue` | `uk_quality_issue_public_id` |
| `system_config` | `uk_system_config_key` |
| `wrong_answer_record` | `uk_wrong_answer_record_attempt` |
| `wrong_cause_tag` | `uk_wrong_cause_tag_code` |
