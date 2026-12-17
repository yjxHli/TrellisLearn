# TrellisLearn 数据库设计说明书（db-design.md）

> **设计基线**：依据现行权威文件 `spec.md`（v0.9.8 已冻结签核，2026-12-16）及项目所有者在数据库设计讨论中逐项确认的裁决编制。
>
> **本文状态**：**2026-12-16 定稿签核版（基于第十轮裁决落文 + D-02～D-14 批准 + 2026-12-16 词表补全与一致性清扫）**——第十轮落实三项所有者裁决（4.10 例外外键、9.4～9.6 未知结果调用与账本边界、11.1 人工核查审计、15.1 例外条款、15.3 两条事务、19.4 证据要求）；2026-12-15 按项目所有者批准的 D-02～D-14 修订枚举/状态/聚合/权威关系及 19.4/21.4；2026-12-16 完成 A 类文档一致性清扫、21.4 词表补全（`AuditEvent.action_type`/`result_status`、`DeletionTombstone.backup_cleanup_status`、`KnowledgeSourceLink.locator_type`）与来源核实字段 M0/M4 分期边界确认，并经项目所有者确认完成定稿签核。**DDL-01～DDL-05 仍须在 M0 阶段按 19.4 台账执行脚本与 MySQL 8.0.43 实测关闭；数据库定稿不构成 M1+ 业务开发、部署或上线授权（当前仅授权启动 M0 阶段）**。
>
> - **权威文件名（2026-12-13 第三轮实测核实，历史核验快照）**：以项目根目录实际文件为准，根目录仅存在 `spec.md` 一个规格文件（401,593 字节，SHA-256 `b97e47d12da3a1edec09e864ecc7f9e0c7484c90f5eb9bfd5dafa66621d50881`）；全项目检索无 `spec-v0.9.7.md` 文件。该文件第 1 章元信息表载明「版本 0.9.7」「状态：v0.9.7 已冻结」「唯一权威来源：本文件」「文件路径：`spec.md`（唯一权威文件名，不含版本号）」；第 1.1 节声明「本文件是唯一事实来源」；第 1.2 节载明「于 2026-12-12 冻结（版本 0.9.7）」。因此本文全部规格引用统一为 `spec.md`，`spec-v0.9.7.md` 仅作为修订记录 0.9.7-m7 记载的更名前历史名出现在说明性文字中。**上述核验信息为 2026-12-13 对当时 `spec.md` v0.9.7 的历史核验快照，仅用于历史追溯；当前有效 Spec 基线为 `spec.md` v0.9.8（2026-12-16 已完成第 15 章重新冻结签核），与文首「设计基线」一致。**
>
> - **本文版本基线**：本轮修订基于工作区当前唯一的设计文件 `db-design.md`（修订前 120,165 字节，SHA-256 `dfd5724253a0a1cea89923f3420eed05bea7439549186170f2f6b666f8a6f25e`）；根目录不存在 `db-design(3).md`，故以该文件为基线，交付后字节数与校验值随修订变化。
>
> - 数据库：MySQL 8.0.43
> - 存储引擎：InnoDB
> - 字符集：utf8mb4
> - 默认排序规则：utf8mb4_0900_ai_ci（字段语义需要时单独覆盖）
> - 主键：内部 `BIGINT UNSIGNED AUTO_INCREMENT` + 外部稳定 UUID
> - 大文件：独立存储于文件系统；MySQL 仅保存元数据、路径、校验值、处理状态及关联信息
> - 本文范围：逻辑数据模型、物理字段、主外键、约束、索引、事务边界、历史和删除一致性。
> - 本文不包含：应用实现代码、ORM、接口、部署拓扑和运维脚本。
>
> **重要边界**：spec 是业务规则唯一事实来源。本文区分 spec 明确事实与物理建模建议；所有未确定的算法、阈值、有效期、公式和资源限制均保留为待确定，不擅自补值。数据库设计完成不代表开发、部署或上线获得授权。

---

## 1. 设计依据与总体原则

### 1.1 权威依据

1. 现行权威文件：`spec.md`（**v0.9.8，2026-12-16 已冻结签核**）；历史核验引文（仅用于历史追溯）：版本 0.9.7（冻结日期 2026-12-12，根目录实测 SHA-256 `b97e47d1…`；`spec-v0.9.7.md` 仅为 0.9.7-m7 更名前历史文件名，全项目无该文件，不得作为现行文件名引用）。该文件是业务行为、范围边界和验收标准的唯一事实来源；本次基线对齐不改变本文已确认的设计裁决。核实依据见文首说明与 21.3 Q-1。
2. 用户在数据库设计讨论中确认的实体关系及物理建模选择，是本文件的补充裁决依据。
3. 历史版本、旧裁决草案和早期助手建议不覆盖现行 spec。
4. 业务规则变化时先修订 spec，再同步数据库设计；不得由数据库结构反向定义业务规则。

### 1.2 已确认的物理选择

| 项目 | 决定 |
|---|---|
| 数据库平台 | MySQL 8.0.43 |
| 存储引擎 | InnoDB |
| 字符集 | utf8mb4 |
| 默认排序规则 | utf8mb4_0900_ai_ci |
| 主键策略 | 内部自增 BIGINT + 外部稳定 UUID |
| JSON | 使用 MySQL 原生 JSON，仅存结构化快照/参数，不替代关系表 |
| 时间 | 时间戳统一 UTC；业务日期按部署时区；Token 周期按 Asia/Shanghai |
| 删除 | 禁止业务数据自动级联删除；归档、回收站、彻底删除分阶段管理 |
| 文件 | 二进制文件在文件系统，MySQL 存元数据和引用 |

### 1.3 设计原则

- **单一权威数据归属**：同一业务事实只由一个业务域维护，其他模块读取或引用。
- **事实与计算分离**：知识内容、学习者掌握状态、计划排序、统计报告分别建模。
- **当前态与历史态分离**：当前状态便于查询；追加式历史保存状态变化和裁决。
- **结构化优先**：需要筛选、关联、约束或索引的数据使用列和关系表；JSON 不替代关系建模。
- **快照不可变**：评估、计划、报告、题目作答、规则配置保留当时版本/快照。
- **软删除不等于销毁**：归档、回收站和彻底删除是不同阶段。
- **约束优先**：使用 PK、FK、UNIQUE、CHECK 和事务化业务校验保证一致性。
- **未知显式化**：未确定的值使用 NULL + 状态字段表达，不以 0、空字符串或默认值伪装。

### 1.4 状态边界

不得建立跨业务域通用状态字段。至少区分：

- 知识点生命周期六态：待整理、待确认、有效、待复核、已归档、已废弃。
- 缓冲区整理状态：属于 KnowledgeEntry，不是 KnowledgePoint 生命周期。
- 依赖关系两态：待确认、已生效；「依赖待复核」是受影响知识点的独立复核标记，不是依赖边第三态。
- 学习任务六态：待开始、进行中、已完成、已延期、已跳过、已取消。
- 受限执行、阶段性完成：任务执行期标记，不是任务第七/第八种状态。
- 来源核实、证据有效性、上传分析任务、聚类判定、质量问题处理状态分别管理。

## 2. 数据域与主要实体

| 数据域 | 权威数据 | 主要实体 |
|---|---|---|
| 资料中心 | 原始资料、上传与解析历史 | OriginalFile、AnalysisTask、AnalysisTaskHistory、ParsingArtifact |
| 知识库管理 | 条目、知识点、内容、分支、标签、依赖、聚类 | KnowledgeBranch、KnowledgeEntry、KnowledgePoint、ContentUnit、KnowledgeDependency、ClusterRecord |
| 知识评估中心 | 题目、作答、证据、掌握度、复核 | AssessmentQuestion、AssessmentAttempt、AssessmentEvidence、AssessmentRecord、KnowledgeMastery、EvidenceReview |
| 学习计划中心 | 目标、计划、任务、实际学习记录、校准 | LearningGoal、LearningPlanVersion、LearningTask、LearningTimeRecord、AdaptationProposal |
| 学习分析中心 | 指标、报告、质量检测结果 | LearningReport、LearningReportMetric、QualityScan、QualityIssue |
| 系统配置中心 | 模型配置、配额、规则、备份、安全配置 | AIModelConfig、AIInvocation、AIQuotaLedger、ConfigRule、SystemConfig、BackupRecord |
| 横向治理 | 审计、运行日志、删除墓碑、清理、通知、导入导出 | AuditEvent、SystemLog、DeletionTombstone、CleanupTask、Notification |

### 2.1 主要关系

```mermaid
erDiagram
  KnowledgeBranch ||--o{ KnowledgeEntry : owns
  KnowledgeEntry ||--|{ KnowledgePoint : contains
  KnowledgePoint ||--o{ ContentUnit : organizes
  KnowledgeEntry }o--o{ KnowledgeTag : tagged_by
  KnowledgePoint ||--o| KnowledgeMastery : current_mastery
  KnowledgePoint ||--o{ KnowledgeVersion : versions
  KnowledgePoint ||--o{ AssessmentRecord : assessed
  AssessmentRecord ||--o{ AssessmentEvidence : uses
  KnowledgePoint ||--o{ KnowledgeDependency : prerequisite_or_dependent
  LearningGoal ||--o{ LearningGoalLink : maps
  KnowledgePoint ||--o{ LearningGoalLink : targeted
  LearningPlanVersion ||--o{ DailyTaskGroup : groups
  DailyTaskGroup ||--o{ LearningTask : contains
  LearningTask ||--o{ LearningTimeRecord : records
  OriginalFile ||--o{ AnalysisTask : analyzed_by
  OriginalFile ||--o{ ParsingArtifact : produces
  ParsingArtifact ||--o{ KnowledgeSourceLink : cited_by
  KnowledgePoint ||--o{ KnowledgeSourceLink : sourced_by
  AITask ||--o{ AIInvocation : invokes
  AIModelConfig ||--o{ AIInvocation : serves
  LearningReport ||--o{ LearningReportMetric : contains
  QualityScan ||--o{ QualityIssue : detects
```

图示仅为主要关系。依赖关系为有向边，只保存前置与后续，不重复存反向边。

## 3. 通用主键、字段和类型规范

### 3.1 通用字段

| 字段 | 类型 | 规则 |
|---|---|---|
| id | BIGINT UNSIGNED | 内部主键，自增 |
| public_id | BINARY(16) | 外部 UUID，唯一且不可变；业务主表使用 |
| created_at | DATETIME(6) | UTC 创建时间 |
| updated_at | DATETIME(6) | UTC 更新时间；仅可变主表 |
| created_by | VARCHAR(32) | user / system；不引入复杂角色模型 |
| row_version | BIGINT UNSIGNED | 可变主表按需使用的乐观并发版本 |

### 3.2 类型约定

| 业务含义 | 推荐类型 | 说明 |
|---|---|---|
| 名称 | VARCHAR(255) | 普通名称/标题 |
| 长说明 | TEXT | 描述、理由、说明 |
| 大段正文 | LONGTEXT 或 JSON | 依据结构选择 |
| 结构化内容/快照 | JSON | 应记录 schema/rule version |
| SHA-256 | BINARY(32) | 文件完整性校验 |
| UUID | BINARY(16) | 应用层负责规范编码/解码 |
| 路径 | VARCHAR(2048) | 受控相对路径或存储标识 |
| Token | BIGINT UNSIGNED | 真实/估算标记分开保存 |
| 金额 | DECIMAL(20,8) | 配合币种，不用浮点数 |
| 比率/评分 | DECIMAL(5,2) | 依据具体语义加 CHECK |
| 时长 | INT/BIGINT UNSIGNED | 字段名明确 minutes/seconds |

### 3.3 JSON 规则

允许用于知识正文、知识版本快照、计划快照、评估计算依据、报告统计口径、模型能力、规则参数、导入校验报告和脱敏审计摘要。

不得用 JSON 替代知识点与来源/标签/依赖、目标与知识点、计划与任务、评估与证据、模型与用途映射、通知状态、删除对象与墓碑等关系表。高频筛选 JSON 路径只有在确有查询需求时才建立生成列/函数索引；不得在 JSON 与普通列中维护两个可独立修改的权威值。允许为**单行可判的配对/存在性约束**建立生成列（如 4.7 的 `has_threshold_snapshot`），但该生成列只服务 CHECK，不得演变为业务筛选或第二个权威值。

---

## 4. 知识库管理数据域

### 4.1 KnowledgeBranch（知识分支）

| 字段 | 类型 | 约束/说明 |
|---|---|---|
| id / public_id | BIGINT UNSIGNED / BINARY(16) | PK / UNIQUE |
| parent_branch_id | BIGINT UNSIGNED NULL | FK → KnowledgeBranch.id；根节点为空 |
| branch_name | VARCHAR(255) | NOT NULL |
| description | TEXT NULL | 分支说明 |
| depth | TINYINT UNSIGNED | 1～5；父级深度由事务校验 |
| sibling_order | INT UNSIGNED | 同级排序 |
| status | VARCHAR(24) | 分支状态 |
| created_at / updated_at | DATETIME(6) | UTC |

约束：同级名称唯一；树不得成环且最多五层；非空分支删除前必须处理全部条目；排序不改变学习顺序。索引：`(parent_branch_id, sibling_order, id)`、`(status, updated_at)`。

### 4.2 KnowledgeEntry（知识条目）

| 字段 | 类型 | 约束/说明 |
|---|---|---|
| id / public_id | BIGINT UNSIGNED / BINARY(16) | PK / UNIQUE |
| branch_id | BIGINT UNSIGNED NULL | FK → KnowledgeBranch.id；缓冲区条目可空 |
| branch_assignment_source | VARCHAR(24) NULL | **已裁决（2026-12-14）**：`cluster_auto`（系统自动归类）/ `user_manual`（用户手动指定）/ `cluster_accepted`（用户确认自动结论、未改动）/ `cluster_adjusted`（用户在自动结论上调整）；缓冲区条目与历史未知来源可为 NULL |
| branch_assigned_at | DATETIME(6) NULL | 当前归类结果**形成或最后变更**的时间；首次归类写入，后续每次调整覆盖为新时间（历史变更由 `AuditEvent` 保留） |
| title | VARCHAR(255) | NOT NULL |
| buffer_status | VARCHAR(32) NOT NULL | **2026-12-15 D-06 确认**：条目级缓冲区状态投影，取值 `in_buffer`（在缓冲区，`branch_id` 必须为 NULL）/ `assigned`（已归类，`branch_id` 必须为有效分支）；`branch_id` 为结构性权威、`buffer_status` 由应用服务与 `branch_id` 在同一事务中维护并校验/对账；独立于知识点生命周期 |
| buffer_entered_at | DATETIME(6) NULL | 进入缓冲区时间 |
| organization_note | TEXT NULL | 整理说明 |
| source_analysis_task_id | BIGINT UNSIGNED NULL | 首次生成来源任务 |
| created_at / updated_at | DATETIME(6) | UTC |

一个条目包含一个或多个 KnowledgePoint；分支归属只在条目层。缓冲区条目不进入正式主图谱、分支统计、计划或依赖引用。索引：`(branch_id, updated_at, id)`、`(buffer_status, buffer_entered_at, id)`、`(branch_assignment_source, branch_assigned_at, id)`（`branch_assignment_source` 与 `branch_assigned_at` 已按 2026-12-14 Q-10 裁决落地，相关索引生效；见 21.3 Q-10 与 14.2）。

**`buffer_status` 状态定义与一致性（2026-12-15 D-06 确认）**

- 取值与语义：`in_buffer` = 分析成功产生的条目初始状态，尚未获得分支归属；`assigned` = 用户确认分支、手动归类或自动创建分支后已归类。
- 一致性约束：`CHECK ((buffer_status = 'in_buffer' AND branch_id IS NULL) OR (buffer_status = 'assigned' AND branch_id IS NOT NULL))`；外键仍保证 `branch_id` 指向有效分支。`branch_id` 为分支归属的结构性权威，`buffer_status` 为查询投影，应用服务必须在同一事务中同步维护 `branch_id`、`branch_assignment_source`、`branch_assigned_at` 与 `buffer_status`（**不得双写漂移**；提供定期对账/一致性校验，发现不一致显式报错/修复，不得静默忽略）。
- 允许转换：条目分析成功创建 → `in_buffer`；确认/手动归类/自动创建分支 → `assigned`（同事务写 `branch_id` 及来源/时间）。不得从 `assigned` 未定义地回退为 `in_buffer`（如需回退须另行确认规则，不得擅自实现）。
- 禁止混入：知识点生命周期六态（待整理/待确认/有效/待复核/已归档/已废弃）与上传/分析任务状态的「无法判定」不得写入本字段；本字段不表达分析失败/无法判定（失败不生成条目、不进入缓冲区）。

**指标 3 的归类来源口径（不改变 spec 指标公式）**

- 自动归类统计的分母 = `branch_assignment_source = 'cluster_auto'` 且 `branch_id` 非空且归类条件明确的条目；`user_manual` 与 `cluster_adjusted` **不得计入自动归类的分母或分子**；`cluster_accepted` 表示用户未改变系统结论，**可计入自动归类正确**但须单独可查。
- 「无法判定 / 未形成有效归类」的条目（`branch_id` 为空或聚类结果为 `unable_to_determine`）不计入分母。
- **历史数据处理**：`branch_assignment_source` 上线前已存在的条目，来源无法还原时**必须置 NULL 或标记 `unknown`，不得伪造来源**；统计时按“来源未知”单独计数并从自动归类分母中排除，报告中须显式标注该口径。
- **记录规则**：初次归类与每次后续调整都必须写入 `branch_assignment_source` 与 `branch_assigned_at`（覆盖为最新），历史类别变更由 `AuditEvent` 保留；**不得只更新 `branch_id` 而不更新来源/时间**。

### 4.3 KnowledgePoint（知识点）

| 字段 | 类型 | 约束/说明 |
|---|---|---|
| id / public_id | BIGINT UNSIGNED / BINARY(16) | PK / UNIQUE |
| entry_id | BIGINT UNSIGNED | FK → KnowledgeEntry.id |
| title | VARCHAR(255) | NOT NULL |
| content | JSON | 结构化正文，含 schema 版本 |
| knowledge_type | VARCHAR(32) | 五类知识类型：事实记忆型/概念理解型/操作技能型/应用实践型/综合知识型 |
| lifecycle_status | VARCHAR(24) | 待整理/待确认/有效/待复核/已归档/已废弃 |
| dependency_review_status | VARCHAR(24) NULL | 依赖待复核独立标记 |
| source_verification_status | VARCHAR(32) | 知识点整体来源核实情况（示例语义：已核实/待核实/来源信息不完整等）；与 `KnowledgeSourceLink.verification_status` 两层职责分离（D-12）；具体值域待正式设计确认，不得与单条来源状态互相覆盖 |
| created_at / updated_at | DATETIME(6) | UTC |

不设置 branch_id；通过 `entry_id → KnowledgeEntry.branch_id` 获得分支。掌握度不存本表。来源核实状态不代表内容正确性或生命周期。实质性语义修改生成完整知识快照；格式/标点调整不生成语义版本。索引：`(entry_id, lifecycle_status, updated_at)`、`(lifecycle_status, knowledge_type, updated_at)`。

### 4.4 KnowledgeTag 与 EntryTagLink

**KnowledgeTag**：`id`、`public_id`、`parent_tag_id` FK 自关联、`tag_name`、`enabled`、`sibling_order`、`merged_into_tag_id` FK 自关联、`created_at`、`updated_at`。

**EntryTagLink**：`entry_id` FK、`tag_id` FK、`linked_at`、`linked_by`；组合主键 `(entry_id, tag_id)`。

标签可多维分类，支持父子层级、启用状态、排序和合并映射；停用不删除历史引用；标签不得替代分支。

### 4.5 ContentUnit（内容单元）

| 字段 | 类型 | 约束/说明 |
|---|---|---|
| id / public_id | BIGINT UNSIGNED / BINARY(16) | PK / UNIQUE |
| knowledge_point_id | BIGINT UNSIGNED | FK → KnowledgePoint.id |
| title | VARCHAR(255) | NOT NULL |
| body | JSON | 结构化内容 |
| unit_order | INT UNSIGNED | 知识点内顺序 |
| candidate_status | VARCHAR(24) | candidate / confirmed / rejected |
| prerequisite_spec | JSON | 内容单元前置知识要求 |
| created_at / updated_at | DATETIME(6) | UTC |

`UNIQUE(knowledge_point_id, unit_order)`；另设 `UNIQUE(id, knowledge_point_id)` 作为 4.7 组合外键的目标键（见 15.5）。L1 抽取内容先为候选，用户确认后才纳入正式结构。用户可新增、编辑、调整、合并、删除；已确认结构不得被系统擅自修改。内容单元不独立创建任务、掌握度、题库或知识版本。

### 4.6 ContentUnitHistory（内容单元结构历史）

字段：`id`、`content_unit_id`、`knowledge_point_id` FK、`action`（create/edit/reorder/merge/delete/confirm/reject）、`before_snapshot` JSON、`after_snapshot` JSON、`actor`、`reason`、`occurred_at`。追加式记录用户确认和结构变更。彻底删除时不得以历史快照保留应销毁的知识正文。

### 4.7 ContentAccessList（内容访问清单）

| 字段 | 类型 | 约束/说明 |
|---|---|---|
| id | BIGINT UNSIGNED | PK |
| learning_task_id | BIGINT UNSIGNED | NOT NULL；FK → LearningTask.id |
| content_unit_id | BIGINT UNSIGNED | NOT NULL；FK → ContentUnit.id |
| knowledge_point_id | BIGINT UNSIGNED | NOT NULL；一致性列，仅用于组合外键强制归属一致，不构成第三份业务归属 |
| access_mode | VARCHAR(24) | NOT NULL；`normal`（正常开放）/ `temporary_channel`（临时学习通道开放） |
| access_status | VARCHAR(24) | NOT NULL；**2026-12-15 D-04 确认**：`open`（开放）/ `blocked`（阻塞）；不引入「临时解锁/正式解锁」等 spec 未定义状态 |
| access_basis | JSON | NOT NULL；访问判定依据快照 |
| has_threshold_snapshot | TINYINT(1) | 生成列，`JSON_CONTAINS_PATH(access_basis,'one','$.threshold_percent_snapshot')` STORED；仅用于与 `rule_version_id` 做配对校验 |
| rule_version_id | BIGINT UNSIGNED NULL | FK → ConfigRuleVersion.id；**条件必填**：实际做过掌握度阈值比较时必填，未做阈值比较时为空（配对规则见下） |
| opened_at | DATETIME(6) NULL | 首次开放时间（UTC） |
| updated_at | DATETIME(6) | UTC |

**唯一与关联约束**

- `UNIQUE(learning_task_id, content_unit_id)`：同一任务对同一内容单元只有一条开放记录。
- `FK (learning_task_id, knowledge_point_id) → LearningTask(id, knowledge_point_id)`。
- `FK (content_unit_id, knowledge_point_id) → ContentUnit(id, knowledge_point_id)`。
- 上述两个组合外键在数据库层强制「任务所属知识点 = 内容单元所属知识点」，**不允许一个任务访问其他知识点所属的内容单元**；组合外键无法覆盖的情形列入下方事务校验。
- `FK (rule_version_id) → ConfigRuleVersion.id`：仅当 `rule_version_id` 非空时校验，引用已存在的阈值规则版本；规则版本按 10.2.1 追加式保存，不被原位改写。配对约束见下方「阈值版本与阈值快照的配对不变式」。
- `CHECK ((rule_version_id IS NOT NULL AND has_threshold_snapshot = 1) OR (rule_version_id IS NULL AND has_threshold_snapshot = 0))`：阈值版本与阈值快照必须成对出现，禁止单边存在。

**`access_basis` 结构（判定依据可追溯，最小键集）**

| 键 | 含义 | 缺失处理 |
|---|---|---|
| `evaluated_prerequisites` | 参与判定的前置知识点数组：`{knowledge_point_public_id, mastery_value, mastery_status, confidence_status, matched_effective_hard_dependency_ids}` | 无前置时为空数组 |
| `effective_hard_dependencies` | 参与判定的已生效硬依赖数组：`{dependency_public_id, prerequisite_public_id, dependent_public_id, satisfied}` | 无已生效硬依赖时为空数组 |
| `content_independence` | 内容独立学习判定：`{result: independent／dependent／undetermined, basis, method_version}` | 无法判定时 `result=undetermined`，**不得视为 independent** |
| `threshold_decision` | 本次判定是否实际使用掌握度阈值：`applied`／`not_applicable_no_prerequisite`（无有效前置或硬依赖）／`not_applicable_content_independence`（仅按内容独立性判定） | 必填；不得留空，也不得用「空值」暗示未使用 |
| `threshold_percent_snapshot` | 判定当时实际使用的掌握度阈值数值（快照） | **仅当 `threshold_decision = applied` 时必填**；非 applied 时必须不存在该键 |
| `evaluated_at` | 判定时刻（UTC） | 必填 |
| `blocking_reasons` | 阻塞原因数组（未满足的硬依赖、直接依赖待评估前置知识等） | 无阻塞时为空数组 |

**阈值版本与阈值快照的配对不变式（本次明确）**

| 判定情形 | `threshold_decision` | `rule_version_id` | `threshold_percent_snapshot` |
|---|---|---|---|
| 正常开放且存在有效前置／硬依赖，做过掌握度阈值比较 | `applied` | **必填** | **必填** |
| 正常开放但无任何有效前置或硬依赖（无需阈值比较） | `not_applicable_no_prerequisite` | 空 | 不存在 |
| 临时学习通道，仅按内容独立学习判定开放（不以阈值比较为前提） | `not_applicable_content_independence` | 空 | 不存在 |

- **双向配对（数据库强制）**：同上「唯一与关联约束」中的 CHECK —— 既不允许「有快照但无规则版本」，也不允许「有规则版本但无快照」。
- **`rule_version_id` 保持可空、不改为 NOT NULL**：临时学习通道的开放条件是「内容单元可独立学习且不依赖待评估前置知识的掌握结论」（spec 8.3.3），该类判定并不以阈值比较为前提；若无有效前置，正常开放同样不涉及阈值。把该列改为 NOT NULL 会迫使系统为一个并未使用的规则写入版本号，形成**虚假追溯**，因此按业务语义保留可空，而用 `threshold_decision` + 上述 CHECK 消除「空值含义不明」的歧义。
- **首期说明**：首期不启用正式自动解锁（BI-96），`access_mode = 'normal'` 的记录预期不产生；此时不影响本配对规则的成立性，也不得因「暂无该类型」而放宽约束。

`access_basis` **不得重复保存** `access_mode`、`access_status`、`rule_version_id` 等已有列的权威值；仅在需要保留判定当时数值时记录快照，并明确标注为快照。

**事务化业务校验（数据库约束无法表达的部分，同步列入 15.2）**

1. **配对完整性**：`threshold_decision = applied` 时 `rule_version_id` 与 `threshold_percent_snapshot` 必须同时存在；非 applied 时两者必须同时为空；`threshold_decision` 缺失视为判定记录不完整，拒绝写入。
2. **不得规避阈值判定**：`access_mode = 'normal'` 且存在任一已生效硬依赖或有效前置时，必须为 `applied`，不得以 `not_applicable_*` 绕过阈值比较。
3. **规则类型可追溯**：`rule_version_id` 所引用的 `ConfigRuleVersion.rule_id` 必须属于 `rule_code` 为掌握度阈值规则的 `ConfigRule`（外键只能保证版本存在，无法保证规则类型），否则拒绝写入。
4. **快照即当时值**：`threshold_percent_snapshot` 必须等于该 `rule_version_id` 中 `mastery_threshold_percent` 的取值，不得写入当前配置值或另一近似值。
5. `access_mode = 'temporary_channel'` 仅当 `content_independence.result = 'independent'` 且该内容单元不直接依赖待评估前置知识时允许写入；`undetermined` 不得开放。
6. 临时学习通道**不得绕过任何已生效硬依赖**：对具体内容单元，若其 `prerequisite_spec` 声明需要某前置知识（含已生效硬依赖的前置），或该单元内容本身直接使用该待评估前置知识，则只能置为阻塞；未满足项必须在 `effective_hard_dependencies` 中显式记录 `satisfied = false` 并写入 `blocking_reasons`，该单元不得写入开放态。任务整体不得因部分内容临时开放而获得正式解锁或正式完成。
7. **不得开放直接依赖待评估前置知识的内容单元或学习活动**（spec 8.3.3 第 3 条）。
8. 写入本表必须与任务侧 `execution_marker`（受限执行）在同一事务内完成；**不得**因此写入 `task_status = 已完成`，也不得写入或更新 `KnowledgeMastery`。
9. 内容访问记录是「内容开放事实」，**不是评估证据**：不得作为 `AssessmentEvidence` 来源，不得推导知识点掌握度，不得推导正式任务完成状态。

**边界**：开放状态属于具体任务上下文，不在 ContentUnit 保存全局开放字段。部分开放时任务执行期标记为受限执行；阶段性完成不计正式完成率（spec 8.3.8、8.4.3）。`temporary_channel` 只表示创建时使用的访问通道，**不表示正式解锁，也不改变依赖关系或正式解锁标准**（BI-89）。

**`access_status` 状态定义与转换（2026-12-15 D-04 确认）**

- 取值：`open`（内容单元开放，任务上下文允许执行）；`blocked`（阻塞，不满足开放条件，不得开放）。`access_mode` 独立表达访问通道，二者不得混用。
- 初始状态/创建时机：创建学习任务时预先建立该任务涉及的内容访问清单，所有记录初始状态为 `blocked`；记录创建与任务同事务（`UNIQUE(learning_task_id, content_unit_id)`）。
- 允许转换：`blocked → open`（满足全部开放条件：内容单元独立学习判定 `independent`、不直接依赖待评估前置知识、未绕过任何已生效硬依赖、阈值判定/配对约束满足等，按 4.7 事务化校验）；`open → blocked`（硬依赖、前置资格、内容独立性等条件发生变化且不再满足时，允许回退并重新校验）。不得引入 `pending`/`closed`/`temporary_unlocked`/`formal_unlocked` 状态。
- 禁止/边界：`undetermined` 不得视为可开放；开放不代表掌握度提升或正式学习完成；状态更新与对应 `execution_marker`（受限执行）必须在同一事务中维护；`open`/`blocked` 不得用于推导掌握度或任务完成。

### 4.8 KnowledgeVersion（知识版本）

字段：`id`、`public_id`、`knowledge_point_id` FK、`version_number`、`content_snapshot` JSON、`change_summary`、`source_analysis_task_id` NULL、`created_at`。`UNIQUE(knowledge_point_id, version_number)`。历史版本永久保留；评估、题目和来源尽可能关联当时版本；不对历史快照原位更新。

### 4.9 KnowledgeDependency（当前依赖关系）

| 字段 | 类型 | 约束/说明 |
|---|---|---|
| id / public_id | BIGINT UNSIGNED / BINARY(16) | PK / UNIQUE |
| prerequisite_knowledge_point_id | BIGINT UNSIGNED | FK → KnowledgePoint.id |
| dependent_knowledge_point_id | BIGINT UNSIGNED | FK → KnowledgePoint.id |
| source_layer | CHAR(2) | L0/L1/L2/L3 |
| dependency_kind | VARCHAR(16) | hard/non_hard |
| status | VARCHAR(16) | pending/active |
| confidence | DECIMAL(5,2) NULL | 可空；不代表用户授权 |
| rationale | TEXT | 判定依据 |
| evidence_snapshot | JSON NULL | 结构信号/抽取依据 |
| confirmed_at | DATETIME(6) NULL | UTC |
| created_at / updated_at | DATETIME(6) | UTC |

`UNIQUE(prerequisite_knowledge_point_id, dependent_knowledge_point_id)`；禁止自依赖。两端知识点必须属于同一分支，由事务校验。只有已生效硬依赖约束顺序；待确认候选不得参与前置判断、解锁或计划强制约束。循环检测须在事务内执行图遍历；外键不能保证全图无环。拒绝候选保留裁决历史，不自动重新生效。禁止级联删除。

### 4.10 DependencyHistory（依赖历史）

字段：`id`、`dependency_id` NULL、`prerequisite_public_id`、`dependent_public_id`、`event_type`（proposed/confirmed/rejected/changed/revoked/archived）、`before_snapshot` JSON、`after_snapshot` JSON、`decision_reason`、`actor`、`occurred_at`。追加式；依赖变化后的候选重新进入待确认。

**`dependency_id` 可空与外键删除行为（2026-12-14 已裁决）**：

- `dependency_id` 为 `BIGINT UNSIGNED NULL`，`FK → KnowledgeDependency.id`，**`ON DELETE SET NULL`**。
- 该行为是**本外键的明确例外**，不改变 15.1「外键默认 `RESTRICT` / `NO ACTION`」的既有策略；**不得借此引入任何业务数据 `ON DELETE CASCADE`**。
- 语义：撤销（删除当前 `KnowledgeDependency` 行）时，相关历史行的 `dependency_id` 由数据库自动置为 NULL，**历史行本身保留**，并以 `prerequisite_public_id` / `dependent_public_id` + 快照继续可追溯。
- **应用层不得**额外执行 `UPDATE DependencyHistory SET dependency_id = NULL`：若应用层代为置空，将无法验证数据库外键本身是否生效。
- 该规则同时是「撤销后以相同端点重建」判定（spec 8.1.2）的数据基础：`revoked` 历史的端点对不因当前行删除而丢失。

### 4.11 DependencyReview（依赖复核事项）

字段：`id`、`knowledge_point_id` FK、`dependency_id` NULL FK、`trigger_reason`、`impact_snapshot` JSON、`status`（pending/resolved/dismissed）、`resolution`、`created_at`、`resolved_at`。

这是把依赖待复核事项落地为可追溯待办的物理建模建议；受影响知识点仍有独立复核标记，依赖边仍只有待确认/已生效两态。复核不自动修改计划。

### 4.12 ClusterRecord、ClusterMember、BranchProposal

**ClusterRecord**：`id`、`public_id`、`algorithm_name`、`algorithm_version`、`parameter_version`、`threshold`、`result_status`（completed/unable_to_determine/failed）、`input_snapshot` JSON、`result_snapshot` JSON、`started_at`、`completed_at`。

**ClusterMember**：`cluster_record_id` FK、`cluster_key`、`entry_id` FK、`similarity_min`、`feature_version`。主键可用 `(cluster_record_id, cluster_key, entry_id)`。

**BranchProposal**：`id`、`public_id`、`cluster_record_id` NULL FK、`proposed_name`、`proposed_description`、`rationale`、`proposal_source`、`status`（pending/accepted/rejected/revoked）、`decision_at`、`created_at`。

首期 Complete-linkage；簇内任意两条目的相似度须达到初始阈值 0.82；自动创建分支至少 3 条条目。相同输入、算法版本和参数版本必须产生相同结果。LLM 仅在聚类通过后生成候选名称/说明，不改变成员或判定。「无法判定」属于原始上传/分析记录，不生成知识条目、不进入缓冲区。自动创建后的撤销和重命名留痕。

### 4.13 KnowledgeSourceLink（知识来源关联）

字段：`id`、`public_id`（待 DDL-02 核定，与其他业务主表一致）、`knowledge_point_id` FK、`original_file_id` FK、`parsing_artifact_id` NULL FK、`locator_type`（VARCHAR(24) NOT NULL；取值 `page` / `section` / `paragraph` / `unspecified`，2026-12-16 确认）、`locator_value`（VARCHAR，长度待 DDL-02 确认）、`verification_status`（VARCHAR(32) NULL；首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列，值域与聚合规则留待 M4/T121 开工前确认）、`source_snapshot` JSON、`linked_at`。一个知识点可有多个来源，一个来源可支撑多个知识点；关联尽可能指向具体解析产物版本并保存页码/章节/段落定位。来源更新触发待复核，不自动使知识失效。

`FK (parsing_artifact_id, original_file_id) → ParsingArtifact(id, original_file_id)`：引用的解析产物必须属于同一条原始文件，防止来源链接跨文件错配；`parsing_artifact_id` 为 NULL（仅定位到原始文件）时不参与校验。

**来源定位与核实字段边界（2026-12-15 D-12 批准；2026-12-16 确认 `locator_type` 及 M0/M4 分期边界）**

- **来源定位**：`locator_type`（`page`/`section`/`paragraph`/`unspecified`）、`locator_value` 保留；定位能力覆盖**页码、章节/小节、段落**；精确定位不可用时 `locator_type` 记 `unspecified` 并在 `locator_value`/`source_snapshot` 中如实表达定位不完整，**不得伪造页码/章节/段落**；手动创建知识点必须标记来源；来源数量不代表正确性。
- **两层核实职责必须区分**：
  - `KnowledgePoint.source_verification_status`（4.3 字段，现有 `VARCHAR(32)`，示例语义「已核实/待核实/来源信息不完整等」）：表达**知识点整体层面**的来源核实情况；
  - `KnowledgeSourceLink.verification_status`（本条字段）：若最终保留，表达**单条来源关联自身**的核实情况；
  - 两者不得被当作同一事实源互相覆盖；本轮决策确定两层职责，**不在此擅自创造具体状态值/聚合优先级/同步算法**。
- **以下 5 项须在 M4（`T121` 开工前）完成正式设计确认，不阻塞 M0 首批建表（首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列）**：① 两个字段是否都保留；② 单条来源关联状态与知识点整体状态的关系；③ 多条来源状态不一致时如何表达整体状态；④ 是否需要聚合规则及由应用服务、数据库还是人工裁决负责；⑤ 人工核查、来源新增、删除、失效时两字段如何保持一致及审计。
- `KnowledgeSourceLink.locator_type`（`page`/`section`/`paragraph`/`unspecified`）已确认可入 DDL-05；`KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 在值域/聚合规则确认前不得写入正式 CHECK 或 M4 业务逻辑实现。

---

## 5. 资料中心数据域

### 5.1 OriginalFile（原始文件）

字段：`id`、`public_id`、`original_name VARCHAR(512)`、`storage_path VARCHAR(2048)`、`mime_type`、`file_size_bytes BIGINT UNSIGNED`、`checksum_sha256 BINARY(32)`、`upload_status`、`uploaded_at`、`deleted_at` NULL。

文件二进制不存 MySQL。首期原始资料输入格式按 spec 为 PNG 图片和 Markdown 文档；知识 JSON 是独立导入路径，不扩大原始资料模型分析输入格式。上传必须先持久化接收，再异步处理。索引：`(uploaded_at, id)`、`(checksum_sha256)`、`(upload_status, uploaded_at)`。

### 5.2 AnalysisTask（上传分析任务）

字段：`id`、`public_id`、`original_file_id` FK、`user_instruction TEXT NULL`（允许为空）、`effective_instruction_snapshot`、`task_status`、`processing_stage`、`failure_category`、`failure_reason`、`retry_of_task_id` NULL FK 自关联、`idempotency_key` UNIQUE、`started_at`、`completed_at`、`created_at`。

「无法判定」和失败属于任务/原始上传记录，不是缓冲区状态。失败或无法判定不得生成条目。重试由用户触发或确认，不静默切换备用模型。空指令采用默认处理。另设 `UNIQUE(id, original_file_id)` 作为解析产物组合外键的目标键（见 5.4、15.5）；`idempotency_key` UNIQUE 落实上传/分析提交幂等。

### 5.3 AnalysisTaskHistory（分析任务状态历史）

字段：`id`、`analysis_task_id` FK、`from_status`、`to_status`、`stage`、`detail` JSON（脱敏）、`occurred_at`。追加式保存阶段变化、失败与重试历史。

### 5.4 ParsingArtifact（解析产物）

字段：`id`、`public_id`、`original_file_id` FK、`analysis_task_id` FK、`version_number`、`storage_path`、`artifact_format`、`processing_status`、`quality_status`、`failure_reason`、`checksum_sha256`、`created_at`。

`UNIQUE(original_file_id, version_number)`；另设 `UNIQUE(id, original_file_id)` 作为 4.13 组合外键的目标键。`FK (analysis_task_id, original_file_id) → AnalysisTask(id, original_file_id)` 保证解析产物与其分析任务指向同一原始文件，防止跨文件挂接。一个原始文件可有多个解析产物版本；失败记录保留，原始资料不覆盖。来源关联具体产物版本。

### 5.5 UploadResourcePolicy（上传资源策略）

字段：`id`、`policy_version`、`allowed_format`、`max_file_size_bytes` NULL、`max_batch_count` NULL、`max_concurrent_tasks` NULL、`queue_capacity` NULL、`enabled`、`effective_from`、`effective_to`。上传大小、并发和队列容量等具体数值按部署/实测确定；未知时不虚构默认值。后端强制执行。

---

## 6. 知识评估中心数据域

### 6.1 KnowledgeMastery（当前掌握度档案）

字段：`id`、`knowledge_point_id` UNIQUE FK、`current_mastery DECIMAL(5,2) NULL`、`assessment_status`、`confidence_value DECIMAL(5,2) NULL`、`confidence_status`、`latest_assessment_id` NULL FK、`latest_assessed_at`、`current_knowledge_version_id` NULL FK、`updated_at`。

掌握度与可信度分开。无有效证据时 mastery 必须 NULL、状态为待评估，不得显示为 0%。可信度算法和最低阈值未验证前可空/标未知；未知不视为合格。证据过期不自动降低掌握度。

### 6.2 AssessmentRecord（评估历史）

字段：`id`、`public_id`、`knowledge_point_id` FK、`knowledge_version_id` FK、`mastery_value` NULL、`assessment_status`、`confidence_value` NULL、`confidence_status`、`evidence_coverage` JSON、`calculation_basis` JSON、`algorithm_version` NULL、`rule_version_id` NULL FK → ConfigRuleVersion.id、`assessed_at`、`created_at`。

每次评估新增，不覆盖旧记录；必须关联当时知识版本。首期正式证据权重：测试 35%、自评 10%、理解 25%、应用 30%；缺失/不适用维度不按 0，按适用维度重新归一化。五类知识类型专属权重不参与首期计算。题目错误导致重算时新增记录，旧结果保留。索引：`(knowledge_point_id, assessed_at, id)`、`(assessment_status, assessed_at)`。另设 `UNIQUE(id, knowledge_point_id)` 作为 6.3 组合外键的目标键。

### 6.3 AssessmentEvidence（评估证据）

字段：`id`、`public_id`、`knowledge_point_id` FK、`assessment_record_id` NULL FK、`evidence_type`（test/self_assessment/understanding/application）、`evidence_value` JSON、`evidence_weight` NULL、`validity_status`、`evidence_time`、`collected_at`、`last_verified_at` NULL、`knowledge_version_id` NULL FK、`source_attempt_id` NULL FK、`source_ref` JSON NULL、`created_at`。

每条证据独立保存；重复作答不得虚增为多个独立证据。过期证据不直接降低掌握度，但不能单独满足前置条件。有效期数值未定时标记 `policy_undetermined`，不等于有效或过期。原始证据不得覆盖。

**唯一与关联约束**

- `UNIQUE(source_attempt_id)`（非空时生效）：同一次作答最多产生一条测试证据，**防止同一作答因重复提交或重试被计算成多条独立测试证据**；非测试类型证据该列为 NULL，不受影响（MySQL 唯一索引允许多个 NULL）。
- `CHECK (evidence_type <> 'test' OR source_attempt_id IS NOT NULL)`：测试证据必须可追溯到具体作答。
- `FK (assessment_record_id, knowledge_point_id) → AssessmentRecord(id, knowledge_point_id)`：证据知识点与所属评估记录一致；`assessment_record_id` 为 NULL 时不参与校验。目标键 `AssessmentRecord UNIQUE(id, knowledge_point_id)` 见 15.5。

### 6.4 EvidenceValidityPolicy（证据有效期策略）

字段：`id`、`evidence_type`、`validity_duration_seconds` NULL、`policy_status`（undetermined/proposed/validated/active）、`start_basis` NULL、`policy_version`、`effective_from`、`effective_to`、`rationale`。`UNIQUE(evidence_type, policy_version)`。不得因空期限推定永久有效或立即失效。

### 6.5 EvidenceReview 与 EvidenceReviewHistory

**EvidenceReview**：`id`、`evidence_id` FK、`knowledge_point_id` FK、`trigger_reason`、`impact_snapshot` JSON、`status`、`resolution`、`created_at`、`resolved_at`。

**EvidenceReviewHistory**：`id`、`review_id` FK、`action`（confirm_valid/confirm_invalid/supplement/replace/comment）、`before_snapshot` JSON、`after_snapshot` JSON、`rationale`、`actor`、`occurred_at`。

来源撤销/失效、证据实质修正、知识版本变化、证据替代、完整性/真实性/一致性问题触发复核。复核期间存在实质疑问的证据不得直接视为合格；用户确认有效/失效、补充或替代证据后追加处理历史。无统一强制复核期限；复核不自动修改计划。

### 6.6 AssessmentQuestion 与 AssessmentQuestionVersion

**AssessmentQuestion**：`id`、`public_id`、`knowledge_point_id` FK、`knowledge_version_id` FK、`question_type`、`stem` JSON、`answer_snapshot` JSON、`scoring_rule` JSON、`difficulty`、`source_type`（user_created/example）、`validity_status`、`current_version`、`created_at`、`updated_at`。

**AssessmentQuestionVersion**：`id`、`question_id` FK、`version_number`、`question_snapshot` JSON、`created_at`；`UNIQUE(question_id, version_number)`；另设 `UNIQUE(id, question_id)` 作为作答组合外键的目标键（见 6.7、15.5）。

**AssessmentQuestion** 另设 `UNIQUE(id, knowledge_point_id)`，作为作答组合外键的目标键（见 6.7、15.5）。

首期正式题由用户创建维护，每题关联知识点；不内置正式系统题库，不支持 AI 自动生成正式题。示例题不得参与正式测试。题型为单选、判断、填空、简答；默认每知识点每次 5 题，可在 5～10 题调整，只从该知识点有效题目中选取，不跨知识点凑题。作答指向作答时题目版本。

### 6.7 AssessmentAttempt（测试作答）

字段：`id`、`public_id`、`question_id` FK、`question_version_id` FK、`knowledge_point_id` FK、`answer_snapshot` JSON、`score` NULL、`scoring_basis` JSON NULL、`attempt_status`、`submitted_at`、`reviewed_at` NULL。

**关联一致性约束**

- `FK (question_version_id, question_id) → AssessmentQuestionVersion(id, question_id)`：`question_version_id` 必须属于当前 `question_id`，不允许作答指向其他题目的版本。
- `FK (question_id, knowledge_point_id) → AssessmentQuestion(id, knowledge_point_id)`：作答知识点必须与题目所属知识点一致。
- `UNIQUE(id, knowledge_point_id)`：作为错题记录、评估证据组合外键的目标键（见 6.8、6.3、15.5）。

索引：`(knowledge_point_id, submitted_at, id)`、`(question_id, submitted_at)`。单选、判断和有标准答案的填空可自动评分；简答评分建议须可由用户查看依据并修正，未经验证不得作为高可信客观证据。

### 6.8 WrongAnswerRecord、WrongCauseTag、WrongAnswerCauseLink、WrongCauseHistory

**WrongAnswerRecord**：`id`、`assessment_attempt_id` UNIQUE FK、`knowledge_point_id` FK、`knowledge_version_id` NULL FK、`occurred_at`、`handling_status`、`created_at`；`FK (assessment_attempt_id, knowledge_point_id) → AssessmentAttempt(id, knowledge_point_id)`，错题知识点必须与作答一致，不得另行填写不一致值。

**WrongCauseTag**：`id`、`tag_code` UNIQUE、`tag_name`、`enabled`、`sort_order`。首期九类：知识缺失、概念混淆、记忆错误、方法错误、应用迁移不足、审题理解错误、操作或计算错误、注意力失误、题目或评估问题。

**WrongAnswerCauseLink**：`wrong_answer_id` FK、`cause_tag_id` FK、`is_primary`、`attribution_source`、`confirmation_status`、`linked_at`；组合主键 `(wrong_answer_id, cause_tag_id)`。事务校验每道错题最多一个主要错因，允许多标签。

**WrongCauseHistory**：`id`、`wrong_answer_id` FK、`before_snapshot` JSON、`after_snapshot` JSON、`action`、`rationale`、`actor`、`occurred_at`。低可信自动归因待确认；保留原始建议、用户修正和历史。错因可影响后续优先级，不直接修改掌握度。

---

## 7. 学习计划中心数据域

### 7.1 LearningGoal 与 LearningGoalLink

**LearningGoal**：`id`、`public_id`、`goal_name`、`goal_description`、`goal_type`（首期用户自定义）、`user_priority`、`status`、`start_time`、`end_time` NULL、`created_at`、`updated_at`。

**LearningGoalLink**：`id`、`goal_id` FK、`knowledge_point_id` FK、`link_status`、`relevance_level` NULL、`target_level`（了解/理解/掌握/熟练应用）、`created_at`、`updated_at`；`UNIQUE(goal_id, knowledge_point_id)`。

用户优先级表示目标重要程度；相关程度表示知识点对目标的帮助程度，两者分开保存。多目标相关程度聚合公式待验证，不在数据库层固化未经确认的算法。

### 7.2 LearningGoalHistory

追加保存目标定义、优先级、生命周期和关联变化：`id`、`goal_id`、`event_type`、`before_snapshot` JSON、`after_snapshot` JSON、`reason`、`occurred_at`。历史计划保留当时目标及关联快照。

### 7.3 LearningPlanVersion（正式计划版本）

字段：`id`、`public_id`、`version_number`、`parent_version_id` NULL FK 自关联、`status`（draft/active/superseded/failed）、`active_flag`（TINYINT，生成列 `IF(status = 'active', 1, NULL)` STORED；非 active 时生成 NULL、允许 NULL，无普通默认值；首期单用户、单计划上下文下用于全表至多一条 active 的唯一约束）、`plan_snapshot` JSON、`goal_snapshot` JSON、`dependency_snapshot` JSON、`estimate_snapshot` JSON、`daily_budget_snapshot` JSON、`generation_basis` JSON、`adaptation_proposal_id` NULL FK、`effective_at`、`created_at`。

正式计划快照包含目标及层级、知识点及预计耗时、当时依赖和排序、每日任务安排及顺序、每日预算、生成/调整依据。计划结构变更经用户确认后创建新版本；执行状态变化不创建结构版本。失败/不完整版本不得成为当前有效版本；恢复历史版本须创建新版本。

**当前有效版本唯一性（2026-12-14 已裁决：受控 active 指针）**

- 首期采用**单用户、计划上下文唯一**设计：**不新增独立计划上下文实体（不引入 `LearningPlan`），不引入 `plan_id` 或 `plan_context_id`**，唯一性由本表的受控 active 指针表达；本设计仅覆盖首期单一计划上下文，不表示已支持多个独立 `LearningPlan`。
- 字段清单已新增生成列 `active_flag`（类型 `TINYINT`，`IF(status = 'active', 1, NULL) STORED`；非 active 时生成值为 `NULL`、允许 `NULL`，无普通默认值）与**全表唯一约束** `UNIQUE(active_flag)`：因首期计划上下文唯一，该唯一键**全表至多允许一条 `status = 'active'`（`active_flag = 1`）的记录**，多条 `active_flag IS NULL` 的记录不受唯一约束限制。该唯一约束保证的是“至多一条 active”，**不单独保证“恰好一条 active”**（系统尚未确认任何正式计划时允许 0 条 active）；切换事务/应用流程负责把新版本激活为 active，数据库唯一约束负责兜底防止同时出现两条 active。
- **未来多计划上下文边界**：本模型不包含按计划分组的上下文键，**不能支持不同计划各自拥有独立有效版本**；未来若需多计划上下文，必须重新裁决是否引入计划上下文实体/键并调整为按上下文唯一（例如按经裁决的计划键组合唯一），在此之前不得擅自新增 `LearningPlan`、`plan_id`、`plan_context_id` 或改变本唯一约束的语义（见 19.2 第 3 项、21.2 C）。
- **切换事务（必须原子）**：①`SELECT … FOR UPDATE` 锁定当前 active 行（无 active 时锁 `status='superseded'` 的最新行以串行化首次切换）→②校验新版本完整（非 `failed`、快照齐全、`version_number` 最大）→③旧 active `active → superseded`（**先降级**）→④新版本 `draft → active`→⑤提交。成功切换后全表 `active` 行数 = 1；系统尚未确认任何正式计划时允许全表 `active` 行数为 0，唯一约束不强制存在 active 行。
- **并发与失败**：两个并发确认只有一个能通过 `UNIQUE(active_flag)` 与条件更新（`WHERE status='draft'`）成功，另一个得到唯一键/条件更新失败并重试或放弃；事务失败整体回滚，**原 active 版本保持有效**，不得出现"旧版本已降级、新版本未激活"的中间态。
- 校验不得改动执行状态：单纯执行进度变化不切版本（8.4.2）。

### 7.4 DailyTaskGroup 与 LearningTask

**DailyTaskGroup**：`id`、`plan_version_id` FK、`task_date DATE`（部署时区业务日期）、`group_order`、`daily_budget_minutes`、`allocated_minutes`、`created_at`；唯一键 `(plan_version_id, task_date, group_order)`；另设 `UNIQUE(id, plan_version_id, task_date)` 作为任务组合外键的目标键。

**LearningTask**：`id`、`public_id`、`plan_version_id` FK、`daily_task_group_id` FK、`knowledge_point_id` FK、`task_date DATE`、`task_order`、`allocated_minutes`、`estimated_minutes_snapshot` NULL、`primary_mode`（新知识学习/薄弱巩固/周期复习）、`task_status`（六态）、`execution_marker` NULL（受限执行/阶段性完成）、`created_at`、`updated_at`。

**跨实体一致性（数据库级）**

- `FK (daily_task_group_id, plan_version_id, task_date) → DailyTaskGroup(id, plan_version_id, task_date)`：`LearningTask.plan_version_id` 必须与所属 `DailyTaskGroup.plan_version_id` 一致，`task_date` 必须与每日任务组日期一致；两个外键分别有效但组合不合法的情况被数据库直接拒绝。
- `UNIQUE(id, plan_version_id, knowledge_point_id)`：作为 LearningTimeRecord 组合外键的目标键（见 7.6、15.5）。
- `UNIQUE(id, knowledge_point_id)`：作为 ContentAccessList 组合外键的目标键（见 4.7、15.5）。

一个任务只关联一个知识点。同一计划版本内同一知识点可有多个任务以支持跨日拆分；任务独立 ID、日期、顺序和分配时长。每日分配不得超出用户可用时间；时间不足必须提示，不得静默压缩预计耗时。索引：`(plan_version_id, task_date, task_order, id)`、`(task_status, task_date, id)`、`(knowledge_point_id, task_date, id)`。

### 7.5 TaskStatusHistory

字段：`id`、`learning_task_id` FK、`from_status`、`to_status`、`execution_marker_before`、`execution_marker_after`、`reason`、`actor`、`occurred_at`。追加式。任务六态与执行期标记分离；终态默认保持；跳过不等于掌握。

### 7.6 LearningTimeRecord（实际学习时间）

字段：`id`、`public_id`、`learning_task_id` FK、`plan_version_id` FK、`knowledge_point_id` FK、`started_at`、`ended_at`、`actual_duration_seconds`、`record_status`、`correction_of_record_id` NULL FK 自关联、`note`、`recorded_at`。

关联每日任务和计划版本，不允许无法归属的汇总时长。多条有效记录可累计；暂停时间不计；重叠时间段不得重复累计。修正保留原值和修正轨迹。实际耗时、预计耗时、计划分配时长分开保存。

**跨实体一致性（数据库级）**：`FK (learning_task_id, plan_version_id, knowledge_point_id) → LearningTask(id, plan_version_id, knowledge_point_id)`。学习记录的 `learning_task_id`、`plan_version_id`、`knowledge_point_id` 必须与对应学习任务保持完全一致，**不允许记录关联到其他计划版本或其他知识点**；三条冗余列由该组合外键整体约束，不由应用分别写入。`correction_of_record_id` 自关联保持原样。

### 7.7 LearningTimeEstimate 与 LearningTimeEstimateHistory

**LearningTimeEstimate** 当前值：`id`、`knowledge_point_id` UNIQUE FK、`system_estimated_minutes` NULL、`user_override_minutes` NULL、`adopted_minutes` NULL、`estimate_status`、`basis_snapshot` JSON、`estimate_version`、`updated_at`。

**LearningTimeEstimateHistory**：`id`、`knowledge_point_id` FK、`estimate_version`、上述三类分钟数、`basis_snapshot` JSON、`change_reason`、`created_at`。

预计耗时依据 spec 第 8.6 节五因素公式 `T = B × Mc × Md × Mg + Tp`，四舍五入至整数分钟。本节只定义 `basis_snapshot` 的存储结构，**不改变 8.6 节已确认的公式、参数取值规则与校准规则**。

**`basis_snapshot` 结构（计算依据可完整追溯）**

`basis_snapshot` 为 JSON，应至少包含以下键；无法取得的键必须显式记录为缺失，不得省略，也不得用默认值填充：

| 键 | 含义 | 缺失处理 |
|---|---|---|
| `primary_learning_activity_type` | 主要学习活动类型（概念与理论理解／原理与逻辑分析／操作与技能学习／综合应用与问题解决） | 记录为空并置 `estimate_status` 为待确定 |
| `B_base_minutes` | 基础耗时 | 同上 |
| `Mc_content_scale` | 内容规模档位 | 同上 |
| `Mc_coefficient` | 内容规模乘数 | 同上 |
| `Md_complexity_level` | 复杂度等级 | 同上 |
| `Md_coefficient` | 复杂度乘数 | 同上 |
| `Mg_target_level` | 目标层级（了解／理解／掌握／熟练应用） | **不得默认取任一层级** |
| `Mg_source_goal_links` | 参与确定 Mg 的有效目标—知识点关联及其层级（多个有效目标时取最高适用层级） | 无有效目标关联时为空数组并置待确定 |
| `Mg_coefficient` | 目标层级乘数 | 同上 |
| `Tp_prerequisite_makeup_minutes` | 前置知识补学耗时 | 无补学需求记 0；有需求但数值未定记待确定 |
| `Tp_prerequisite_makeup_refs` | 补学任务引用清单（任务标识或知识点标识 + 各自分配分钟数） | 无补学需求时为空数组 |
| `formula_version` | 公式与参数版本 | 必填 |
| `missing_fields` | 缺失键清单（数组） | 无缺失时为空数组 |
| `estimate_status` | 估算状态（complete／incomplete／unable_to_estimate／conservative） | 必填 |

**约束**：

1. `Tp_prerequisite_makeup_minutes` 必须可追溯到具体补学任务：由 `Tp_prerequisite_makeup_refs` 记录补学任务引用清单（任务标识或知识点标识及各自分配分钟数），且其分钟数之和须与 `Tp_prerequisite_makeup_minutes` 一致；**不得只保存一个总量而无法回溯来源**。
2. **同一补学耗时不得重复计算**：若该补学内容已计入其他任务，须记录分配关系，`Tp` 取本知识点应承担部分的合计，不得整段重复计入。
3. 缺失必要信息时记录 `missing_fields` 与 `estimate_status`，**不得擅自套用简单复杂度或默认目标等级**。
4. 采用保守估算时，须额外记录估算值、估算依据与原因（如 `conservative_value`、`conservative_basis`、`conservative_reason`），并与正常估算值明确区分，不得伪装为完整估算。
5. `user_override_minutes` 一旦由用户设置，系统估算与校准**不得静默覆盖**；如需变更须记录原因并追加历史。
6. 每次估算变更必须在 `LearningTimeEstimateHistory` 追加一行并保存完整 `basis_snapshot`，历史不得原位更新，以支持后续审计与复核。

### 7.8 LearningTimeCalibration（耗时校准）

字段：`id`、`knowledge_point_id` NULL、`learning_mode`、`sample_count`、`sample_range_start`、`sample_range_end`、`median_minutes`、`outlier_record_ids` JSON、`proposal_minutes`、`status`、`user_decision_at`、`created_at`。

同类可比有效记录至少 3 条才生成校准建议；初始采用中位数；不同学习模式分别校准；异常记录保留但排除；用户确认后才更新后续估算。异常识别阈值仍待实测。

### 7.9 LearningReadiness 与 LearningPriority

**LearningReadiness**：`id`、`knowledge_point_id`、`plan_version_id`、`readiness_status`、`reason_snapshot` JSON、`dependency_snapshot` JSON、`mastery_snapshot` JSON、`confidence_snapshot` JSON、`calculated_at`。它是规划上下文中的判断，不是知识点永久属性；首期不驱动正式自动放行。计划上下文标识字段与 7.3 同步，随 19.2 第 3 条的物理方式确定后一并补充，当前不预置。

**LearningPriority**：`id`、`plan_version_id`、`knowledge_point_id`、`rank_order`、`factor_scores` JSON、`explanation`、`calculated_at`。保存当前规划排序结果和解释。普通优先级权重：目标相关程度 30%、掌握度不足 30%、复习紧迫度 20%、学习准备度 20%。硬依赖是准入条件，不能被分数抵消；预计耗时只用于日程分配。多目标聚合公式待验证。

**并列排序规则（确定性）**

优先级总分并列时，依次按以下规则确定先后，直至得到唯一顺序：

1. 复习更紧迫的任务优先；
2. 预计学习耗时更短的任务优先；
3. 仍然并列时，以稳定 ID 升序作为最终确定性依据（优先 `public_id`，无 `public_id` 时用内部 `id`）。

约束：

- 上述四项权重保持不变；**预计学习耗时只参与并列时的次序判定，不得回写或改变优先级评分，也不得作为排序主键**。
- **硬前置依赖仍是学习资格条件**，不能通过优先级分数或并列排序抵消；前置条件未满足的知识点不得因排序靠前而进入正式任务。
- 并列判定使用同一计算批次内已固化的分值快照，避免并发重算导致非确定性顺序。
- `rank_order`、`factor_scores`、`explanation` 与实际使用的排序规则版本一并保存，保证结果可复现、可解释。

### 7.10 AdaptationProposal（计划调整提议）

字段：`id`、`public_id`、`current_plan_version_id` FK、`proposed_plan_snapshot` JSON、`diff_snapshot` JSON、`reason_snapshot` JSON、`basis_snapshot` JSON、`status`（pending/accepted/rejected/deferred）、`decision_reason`、`created_at`、`decided_at`。

必须展示调整原因、任务新增/移除/移动、顺序变化和预计时间变化。用户确认后创建新计划版本；拒绝/暂不处理时当前有效计划不变。

---

## 8. 学习分析中心数据域

### 8.1 LearningReport 与 LearningReportMetric

**LearningReport**：`id`、`public_id`、`report_type`、`period_start DATE`、`period_end DATE`、`data_cutoff_at`、`generated_at`、`calculation_version`、`scope_snapshot` JSON、`status`（succeeded/failed/insufficient_data）、`failure_reason`。

**LearningReportMetric**：`id`、`report_id` FK、`metric_code`、`metric_name_snapshot`、`metric_value` NULL、`numerator` NULL、`denominator` NULL、`unit`、`sample_count`、`data_scope_snapshot` JSON、`source_reference_snapshot` JSON、`result_status`（valid/no_data/insufficient_sample/abnormal/calculation_failed）、`created_at`。

报告生成时间、数据截止时间、周期、计算口径和状态均保存。报告快照不随源数据后续变化静默改写；失败不得覆盖此前成功报告。无数据、样本不足、异常、计算失败分别表示。六项成功指标的定义、目标值与统计边界以 spec 第 2.4.1 节为唯一依据（最低样本量见 2.4.2、统计与评估约束见 2.4.3、独立质量红线见 2.4.4）；其中**指标 5「有效学习计划完成率」按「有效任务完成率」口径统计**，其任务状态计入规则以 spec 第 8.4.3 节为准；**指标 6「知识掌握度有效提升率」**只统计具备有效且可比较的前后测评证据、按五级掌握度区间判定、且后测较前测至少上升一级的知识点，**该指标只描述可测量的提升，不得将提升直接归因于系统单独导致**。

### 8.2 QualityScan、QualityIssue、QualityIssueHistory

**QualityScan**：`id`、`scan_scope` JSON、`rule_version`、`started_at`、`completed_at`、`status`、`summary_snapshot` JSON。

**QualityIssue**：`id`、`public_id`、`scan_id` FK、`issue_type`、`object_type`、`object_public_id`、`severity`、`evidence_location` JSON、`detection_basis` JSON、`confidence` NULL、`status`、`first_detected_at`、`last_detected_at`、`related_issue_id` NULL FK 自关联。

**QualityIssueHistory**：`id`、`quality_issue_id` FK、`action`（ignore/handle/correct/rescan/reopen）、`before_snapshot` JSON、`after_snapshot` JSON、`rationale`、`actor`、`occurred_at`。

五类检测：疑似重复知识点、孤立知识点、缺失依赖、可能过时内容、潜在矛盾内容。严重/一般/提示；证据不足待核实。各类使用独立规则，不强制统一相似度阈值。检测不得自动修改知识库或依赖；同一问题再次检测关联历史并保留用户裁决。

---

## 9. AI 模型、调用、用量与性能数据域

### 9.1 AIModelConfig（模型配置）

字段：`id`、`public_id`、`display_name`、`provider_name`、`protocol_type`、`api_base_url`、`api_key_ciphertext`、`api_key_key_group_id` NULL FK、`api_key_key_version_id` NULL FK、`model_id`、`enabled`、`connection_status`、`context_length`、`capability_snapshot` JSON、`capability_validation_status` JSON、`created_at`、`updated_at`。

API Key 加密保存，不向浏览器回显，不进入日志/审计/错误消息。API 地址默认 HTTPS；本机/局域网 HTTP 须用户显式授权并按安全策略校验。拒绝云元数据端点、未授权内部地址、危险协议、嵌入式凭据和不安全重定向；DNS、重定向和最终连接目标重新校验。连接状态与能力验证分离；首期优先 OpenAI 兼容 API，其他协议通过独立适配器扩展。

**密钥关联**：`api_key_key_group_id` → KeyGroup.id，`api_key_key_version_id` → KeyVersion.id；组合外键 `(api_key_key_version_id, api_key_key_group_id) → KeyVersion(id, key_group_id)` 保证密钥版本属于该密钥组。`CHECK (api_key_ciphertext IS NULL OR api_key_key_version_id IS NOT NULL)`：有密文必须有版本登记，不得只加密不登记。密钥组归属 AI 凭据域，与备份域、账户凭据域隔离（见 11.4）。

### 9.2 AIModelPurposeMapping

字段：`id`、`purpose_code`、`model_config_id` FK、`priority_order`、`enabled`、`created_at`、`updated_at`。一个模型可映射多个用途；删除被引用配置前须解除或替换映射。备用模型不得静默切换，必须展示原因、目标服务商、费用变化、数据发送边界和能力差异，并经用户确认。

### 9.3 AIModelPriceVersion

字段：`id`、`model_config_id` FK、`input_price_per_million DECIMAL(20,8)` NULL、`output_price_per_million DECIMAL(20,8)` NULL、`currency_code`、`effective_from`、`effective_to`、`source_note`、`created_at`；另设 `UNIQUE(id, model_config_id)` 作为 AIInvocation 组合外键的目标键（见 9.4）。调用关联当时价格版本；缺价时标记无法估算，不虚构金额。

### 9.4 AITask 与 AIInvocation

**AITask**：`id`、`public_id`、`task_type`、`purpose_code`、`business_object_type`、`business_object_id`、`status`、`idempotency_key`、`created_at`、`completed_at`。

`idempotency_key` **UNIQUE**（全表唯一）：防止同一业务任务因重复提交而重复创建。幂等键须按「业务类型 + 业务对象」命名空间生成（见 19.2 第 2 项代码规范），避免不同任务类型使用相同字面键而互相误判为重复。

**AIInvocation**：`id`、`public_id`、`ai_task_id` FK、`request_id` UNIQUE、`retry_of_request_id` NULL、`idempotency_key`、`model_config_id` FK、`price_version_id` NULL FK、`purpose_code`、`status`、`failure_category`、`provider_request_id` NULL、`input_tokens`、`output_tokens`、`total_tokens` NULL、`usage_truth_status`（actual/estimated/pending_verification/unavailable）、`estimated_cost` NULL、`currency_code` NULL、`started_at`、`completed_at`、`created_at`。

**幂等键作用域（明确区分两个标识）**

| 标识 | 作用域 | 唯一约束 | 说明 |
|---|---|---|---|
| `AITask.idempotency_key` | 业务任务创建 | UNIQUE | 重复提交同一业务任务时返回既有任务，不新建任务 |
| `AIInvocation.request_id` | 单次实际调用 | UNIQUE | 每次真正发出的请求唯一；重试必须生成新的 `request_id` |
| `AIInvocation.idempotency_key` | 业务幂等键快照 | **不建唯一约束** | 它是 `AITask` 幂等键的随行快照；若在此建 UNIQUE，同一幂等键的合法重试会被拒绝，与 spec 7.2.10 第 3 条「重试必须沿用幂等键」冲突 |
| `AIInvocation.retry_of_request_id` | 重试追溯 | 自引用 FK → `AIInvocation.request_id` | 重试必须创建新的实际调用记录，并通过该字段追溯被重试的原调用 |

- `CHECK (retry_of_request_id IS NULL OR retry_of_request_id <> request_id)`。
- `FK (price_version_id, model_config_id) → AIModelPriceVersion(id, model_config_id)`：价格版本必须属于该模型配置。
- 索引 `(ai_task_id, idempotency_key)`：同任务幂等键查找。
- 幂等校验只阻止「重复创建业务对象 / 重复计费」（BI-71），**不得阻止合法重试**；重试沿用幂等键但必须新增调用记录。

AITask 是业务任务；AIInvocation 是每次实际请求。一个任务可多次调用；重试通过原 request ID 关联。默认不持久化完整提示词、图片或原始资料正文。

**结果未知调用与 Owner 人工核查（2026-12-14 已裁决；对应 spec 8.12.3.1）**

- **执行状态与用量真实性是两个独立维度**：**2026-12-15 D-07 确认** `status` 取值 `pending`（创建，尚未发出请求）/ `running`（已实际发出，等待响应或未终结）/ `succeeded`（明确成功）/ `failed`（明确失败）；`usage_truth_status` 只表示用量真实性（`actual` / `estimated` / `pending_verification` / `unavailable`）。**`pending_verification` 不是 `status` 取值**；两者不得互相替代。
- **执行状态转换（2026-12-15 D-07 确认）**：创建 `AIInvocation` → `pending`；实际发出外部请求 → `running`；明确成功 → `succeeded`；明确失败 → `failed`；已发出但结果未知/超时/中断 → 保持 `running`，同时 `usage_truth_status = pending_verification`；不得自动重发；Owner 核查 A → `succeeded`、B → `failed`、C 仅在执行结果有证据支持时更新、D 保持未终结不改状态。`pending`/`running` 不得直接置为 `succeeded` 除非满足明确成功/核查 A 条件；`succeeded`/`failed` 为执行终态，不得回退；重试必须创建新 `AIInvocation`（新 `request_id`，`retry_of_request_id` 关联原调用），不得改写原调用状态。`AITask.status` 为任务级状态，不得与单次调用状态混用；API DTO 的 invocation `status` 与上述数据库代码值保持一致。
- **待核查列表由现有条件查询生成**：`usage_truth_status = 'pending_verification'`（可叠加 `status` 未终结、`failure_category` 为超时/连接中断/不可解析等条件），**不新增专门核查实体、字段或状态**。
- **调用结果未知时**：`status` 保持未终结（`running`，不得置 `succeeded`）；`usage_truth_status = pending_verification`；已预留额度保留、不得因"结果未知"自动释放或重复扣减。
- **Owner 核查后的四种落库结果**（仅允许这四类，核查必须写 `AuditEvent`）：

| 核查结论 | `status` | `usage_truth_status` | 用量记录 | 账本事件 |
|---|---|---|---|---|
| A 有证据确认成功且用量可核验 | `succeeded` | `actual` | 写入/更新对应 `AIUsageRecord`（真实 Token） | 幂等 `settle`，释放差额 |
| B 有证据确认未执行/失败且无费用 | `failed` | 保留原值或 `unavailable`（不得写 actual 假值） | **不得写入**用量记录 | 幂等 `release` |
| C 已确认执行但用量不可得 | 有证据支持时才更新（否则保持 `running`） | `unavailable` | **不得伪造** actual 用量 | **不得仅凭核查释放全部预留**；后续按可核验账单追加 `adjust` |
| D 仍无法确定 | 保持 `running`（不得置 `succeeded`） | 保持 `pending_verification` | 不写入 | 不释放、不重发；持续告警 |

- **禁止项**：不得自动把未知结果置为成功；不得自动重复发起可能产生重复费用的调用；不得伪造 Token 与费用；不得因 Owner 完成核查就默认"问题已关闭"。
- **不新增字段的边界**：核查人、核查时间、核查前后状态、核查结论、证据引用、操作原因、账本处理结果**全部写入既有 `AuditEvent`**（11.1），不新增核查表或核查列。

### 9.5 AIUsageRecord

字段：`id`、`invocation_id` UNIQUE FK、`input_tokens`、`output_tokens`、`total_tokens`、`usage_status`、`recorded_at`。作为规范化用量事实；与 AIInvocation 的用量快照通过同一事务/唯一来源策略防止重复计数。

**写入边界（2026-12-14 已裁决）**：**只有在真实用量可核验时**才写入 `actual` 用量记录（含 Owner 核查结论 A）；无法取得真实用量时**不得制造虚假记录**，只允许在 `AIInvocation.usage_truth_status` 上标记 `estimated` / `pending_verification` / `unavailable`。同一 `invocation_id` 已有用量记录时，核查不得重复插入——按 `UNIQUE(invocation_id)` 更新同一条并在 `AuditEvent` 记录变更。

### 9.6 AIQuotaPolicy 与 AIQuotaLedger

**AIQuotaPolicy**：`id`、`scope_type`（global/model/request）、`model_config_id` NULL FK、`period_type`（daily/monthly/per_request）、`token_limit`、`enabled`、`effective_from`、`effective_to`。

**AIQuotaLedger**：`id`、`invocation_id`、`policy_id`、`event_type`（reserve/settle/release/adjust）、`reserved_tokens`、`actual_tokens`、`delta_tokens`、`period_start`、`period_end`、`timezone_name`、`occurred_at`、`idempotency_key` UNIQUE。

全局、单模型、单次请求为多层硬约束，必须同时满足。并发请求前原子预留，结束后按服务商可核验真实用量结算并释放差额。真实用量不可得时标记估算/待核实。Token 每日按 Asia/Shanghai 00:00、每月按每月 1 日 00:00 重置。账本追加式。

**四类账本事件的使用边界（2026-12-14 已裁决；所有事件幂等键唯一）**

| 事件 | 允许的触发场景 | 禁止用法 |
|---|---|---|
| `reserve` | 调用前原子预留（三层配额同时满足） | 不得用于结果未知场景的重复预留 |
| `settle` | 真实用量可核验（含 Owner 核查结论 A）后结算并释放差额 | 不得以估算值冒充 `settle` 的 `actual_tokens` |
| `release` | 确认调用未执行/失败且无费用（核查结论 B） | 不得在"仍无法确定"（结论 D）时释放可能已被消耗的额度 |
| `adjust` | 依据可核验的服务商账单或其他可靠证据的后续调整（如核查结论 C 之后） | 不得作为"关闭待核查事项"的替代手段；不得跳过证据直接调整 |

- 同一 `invocation_id` + `event_type` 的合法重放必须命中既有幂等键并返回既有结果，**不得重复扣减或重复释放**。
- 核查结论 C **不得仅凭"已核查"就释放全部预留**：预留保持到出现可核验证据，再以 `adjust` 收敛。

### 9.7 AIInvocationMetric 与 AIBenchmarkRecord

**AIInvocationMetric**：`id`、`invocation_id` FK、`stage_code`、`started_at`、`ended_at`、`duration_ms`、`measurement_status`（measured/unavailable/failed）、`created_at`。阶段包括排队、预处理、服务商响应、首 Token、生成、后处理和端到端。TTFT 仅用于可可靠测量的流式请求；非流式记录首响应耗时；不可测不写 0。

**AIBenchmarkRecord**：`id`、`model_config_id` FK、`model_version`、`adapter_version`、`prompt_template_version`、`environment_snapshot` JSON、`input_size_snapshot` JSON、`parameters_snapshot` JSON、`quality_result` JSON、`latency_result` JSON、`token_cost_result` JSON、`sample_count`、`created_at`。

性能汇总支持平均值、P50/P95/P99、样本量、成功率、超时率和失败分类；样本不足不输出误导分位数；失败请求计入成功率分母；不预设统一模型 SLA。

---

## 10. 系统配置、规则、偏好与通知

### 10.1 SystemConfig、SystemConfigVersion、SystemConfigChange

**SystemConfig**：`id`、`config_key` UNIQUE、`config_group`、`value_json`、`value_type`、`source_type`（default/user/experimental）、`sensitivity_level`、`updated_at`。

**SystemConfigVersion**：`id`、`config_key`、`version_number`、`value_snapshot`（非敏感值或脱敏摘要）、`source_type`、`created_at`。

**SystemConfigChange**：`id`、`config_key`、`before_version_id`、`after_version_id`、`change_reason`、`impact_scope` JSON、`confirmation_info` JSON、`actor`、`occurred_at`。

配置恢复须用户确认；不得覆盖业务数据、历史评估或正式计划；恢复后重新执行必要连接/能力校验。API Key、密码、令牌不得写入配置历史。

### 10.2 ConfigRule 与 ConfigRuleVersion

**ConfigRule**：`id`、`rule_code`（`rule_code` 本身**不单独唯一**：同一规则允许「全局 + 多个分支」多行，唯一性由下方作用域唯一键承担）、`scope_type`（core/global/branch/user）、`scope_id` NULL、`scope_key`（生成列，`IFNULL(scope_id,0)`）、`priority_level`、`source_type`、`enabled`、`current_version_id`、`created_at`、`updated_at`。

**ConfigRuleVersion**：`id`、`rule_id` FK、`version_number`、`rule_value` JSON、`validation_status`、`change_reason` TEXT NULL、`impact_snapshot` JSON NULL、`effective_from`、`effective_to`、`created_at`。

优先级：核心安全与一致性约束 > 用户自定义 > 分支规则 > 全局规则。同层冲突按明确程度和更新时间处理；用户明确设置不能被系统自动修改。历史评估、计划和报告保存当时规则版本，不自动重算。

**版本唯一与归属**

- `UNIQUE(rule_id, version_number)`：同一规则的版本号唯一（原设计缺失，本次补齐）。
- `UNIQUE(id, rule_id)`：作为 `ConfigRule` 组合外键的目标键。
- `FK (current_version_id, id) → ConfigRuleVersion(id, rule_id)`：当前生效版本必须属于本规则，防止不同规则的版本被错挂。

#### 10.2.1 掌握度阈值规则（scope 仅限全局与分支）

> 本节只规定**存储方式**与**解析落地**，不改写业务规则。业务事实以 `spec.md` 7.3.2、REQ-31、NFR-08、BI-19、TBD-23、AC-33、AC-99 为准。`rule_code` 的具体代码串随 19.2 第 2 项枚举代码表固化，本节以 `mastery_threshold` 为占位标识。

**已确认业务事实（不在数据库层改写）**

1. 初始默认值 70%；全局默认 70%。
2. 支持分支级覆盖全局默认值；**不开放知识点级独立阈值**。
3. 分支未设置独立阈值时，继承全局默认值（是「回落到全局行」，不是「使用空值或 0」）。
4. 阈值变更只触发影响分析与计划调整提议，**不自动重算历史评估、不自动更改正式计划**（NFR-08、AC-99）。

**存储方式**

| 作用域 | ConfigRule 行 | rule_value 形态 | 说明 |
|---|---|---|---|
| 全局 | `scope_type='global'`、`scope_id=NULL`、`scope_key=0` | `{"mastery_threshold_percent": 70}` | 初始 70 由部署初始化写入该行；**不得在 DDL 默认值或应用常量中另存第二份阈值** |
| 分支 | `scope_type='branch'`、`scope_id=KnowledgeBranch.id` | `{"mastery_threshold_percent": <分支值>}` | 一个分支最多一行；`enabled=false` 视为该分支未设置独立阈值 |
| 知识点 | **禁止** | — | `CHECK (rule_code <> 'mastery_threshold' OR scope_type IN ('global','branch'))` |

- 作用域唯一：`scope_id` 为 NULL 时普通唯一约束不生效，故使用生成列 `scope_key BIGINT UNSIGNED AS (IFNULL(scope_id,0)) STORED` 与 `UNIQUE(rule_code, scope_type, scope_key)`，保证每条规则在每个作用域只有一行。
- 取值校验：`rule_value` 必须包含 `mastery_threshold_percent` 且为 0～100 的整数或一位小数；缺失或越界时该版本 `validation_status` 置为未通过，**不得作为生效版本**（CHECK 只做单行可判的范围约束，结构校验由事务完成）。

**解析顺序（前置判定唯一入口）**

1. 取知识点所属条目所属分支的 `mastery_threshold` 行；存在且 `enabled`、且当前版本生效 → 使用该版本值。
2. 否则取全局行当前生效版本值。
3. 解析结果必须以 `(threshold_value, rule_version_id)` 成对写入判定上下文：`AssessmentRecord.rule_version_id`、`ContentAccessList.rule_version_id` 等，供追溯当时采用的阈值。
4. 不得由应用层直接读取硬编码 70 或另建阈值表；`KnowledgeMastery.current_mastery` **是评估结果，不是阈值**，两者不得同表、不得互相推导。

**版本与历史**

- 每次阈值变更新增 `ConfigRuleVersion` 行（追加式，不原位更新），再更新 `ConfigRule.current_version_id`；`change_reason` 与 `impact_snapshot` 记录变更原因、受影响范围（REQ-147）。
- 历史评估、报告与计划保存当时 `rule_version_id`；阈值调整后**不回填历史、不静默重算**，需要调整计划时走 `AdaptationProposal`（用户确认后才创建新计划版本）。
- 分支删除或归档时，其阈值行不随分支级联删除（遵守 11.5「禁止自动级联删除」），由 15.2 的事务规则显式处理。

### 10.3 DashboardPreference、UserPreference、InitializationProgress

**DashboardPreference**：`id`、`module_code`、`visible`、`display_order`、`layout_config` JSON、`updated_at`。只保存工作台显示偏好，不重复保存任务、掌握度或学习进度。

**UserPreference**：`id`、`business_timezone`、`daily_available_minutes`、`preference_json` JSON、`updated_at`。单用户项目，不建立复杂角色模型。

**InitializationProgress**：`id`、`flow_version`、`current_step`、`completed_steps` JSON、`skipped_steps` JSON、`status`、`last_checkpoint_at`、`updated_at`。流程为基础设置→建立知识库→整理知识/确认候选依赖→设置目标→查看计划建议并确认创建；中断保留进度；不得自动确认依赖或计划。

### 10.4 Notification、NotificationUserState、NotificationDeduplication

**Notification**：`id`、`public_id`、`notification_type`、`title`、`content`、`importance`、`object_type`、`object_public_id`、`deduplication_key`、`created_at`。

**NotificationUserState**：`notification_id` PK/FK、`read_status`、`handled_status`、`ignored_at`、`handled_at`、`updated_at`。已读与已处理/已忽略分离；已读不等于已处理。

**NotificationDeduplication**：`id`、`deduplication_key` UNIQUE、`notification_id` FK、`first_seen_at`、`last_seen_at`、`occurrence_count`。

同事件去重/合并；重要异常和安全提醒不得被普通通知频率设置屏蔽。

### 10.5 AIAdapterCapability（适配器能力，可选独立表）

若能力状态需按适配器版本统一管理，使用 `adapter_code`、`adapter_version`、`capability_code`、`validation_status`、`tested_at`、`evidence_snapshot`；若能力仅针对单个模型实例，则以 AIModelConfig 能力快照为唯一权威，不得维护两套互相独立的能力状态。

---

## 11. 审计、日志、备份、密钥、删除与清理

### 11.1 AuditEvent（重要业务操作历史）

字段：`id`、`event_id` UNIQUE、`actor`（user/system）、`object_type`、`object_public_id`、`action_type`、`occurred_at`、`before_summary` JSON、`after_summary` JSON、`result_status`、`failure_reason`、`operation_id`。

重要业务操作永久追加；纠错新增更正事件，不修改原事件。不得记录密钥、密码、令牌、完整认证头；不得以审计为由永久保留已删除正文、图片、完整提示词或可还原敏感内容。

**人工核查审计（2026-12-14 已裁决；2026-12-15 D-08 确认动作口径；2026-12-16 固化代码值）**：Owner 对结果未知调用的人工核查必须写 `AuditEvent`，`action_type` 使用既有事件类型体系（**复用既有词表，不建立第二套审计词表；Q-04 采用统一的 `manual_verification` 动作类型，不按 A/B/C/D 拆成四个动作类型**；核心业务操作 `action_type` 与 `result_status = succeeded / failed` 代码清单见 21.4），`object_type` 指向 `AIInvocation`，`object_public_id` 为调用 `public_id`，`before_summary` / `after_summary` 记录核查前后的 `status` 与 `usage_truth_status`，`operation_id` 关联同一次核查内的账本事件与用量记录写入。**A/B/C/D 核查结论写入 `result_status`（`succeeded` / `failed`）与 `after_summary`；`action_type` 表示发生的业务动作，`result_status` 表示动作结果；纠错采用追加新事件，不修改历史审计记录**。核查结论、证据来源或引用、操作原因与账本处理结果写入 `after_summary`（结构化字段），**不新增核查专用实体或字段**。审计内容不得包含密钥、完整认证头或原始学习资料正文。

### 11.2 SystemLog（运行/安全日志）

字段：`id`、`log_type`、`severity`、`component`、`error_code`、`message_redacted`、`diagnostic_path` NULL、`correlation_id`、`occurred_at`、`expires_at`。

与业务审计分离；默认保留 180 天。大型日志正文/诊断附件可放文件存储，MySQL 保存可检索元数据。不得记录密钥、认证头、密码或不必要的学习资料正文。

### 11.3 BackupRecord、BackupManifest、RestoreRecord

**BackupRecord**：`id`、`public_id`、`backup_type`（daily/weekly/monthly/protection/manual）、`storage_location`、`encryption_key_group_id` FK、`encryption_key_version_id` FK、`status`、`idempotency_key` UNIQUE、`started_at`、`completed_at`、`checksum`、`expires_at`。

**BackupManifest**：`id`、`backup_id` FK、`object_type`、`object_public_id`、`content_checksum`、`included_at`、`manifest_status`。

**RestoreRecord**：`id`、`backup_id` FK、`protection_snapshot_id`、`deletion_manifest_applied_at`、`integrity_check_status`、`user_confirmed_at`、`status`、`started_at`、`completed_at`。

每日备份；保留每日 7 份、每周 4 份、每月 6 份；重要操作前保护快照。加密独立存储，密钥不得仅存于备份同一故障域。恢复前创建保护快照、用户确认、验证密钥与完整性；恢复前先应用删除墓碑。手动重要备份、保护快照和自动备份均受已删除数据最长 30 天清理约束。调度时刻按部署时区配置。

**密钥与幂等关联**：`encryption_key_group_id` → KeyGroup.id，`encryption_key_version_id` → KeyVersion.id，组合外键 `(encryption_key_version_id, encryption_key_group_id) → KeyVersion(id, key_group_id)`；二者 NOT NULL（备份必须加密）。`idempotency_key` UNIQUE 补齐 15.4「备份创建幂等」在实体层的缺口：同一调度窗口或同一次用户请求重复触发时返回既有备份记录，不重复创建备份任务。

### 11.4 KeyGroup、KeyVersion 与加密数据关联

分层密钥原则不变：业务数据（含备份）由组级 DEK 加密，DEK 由 KEK 保护，KEK 由 KMS 逻辑能力管理；**数据库只保存密钥组与密钥版本元数据、安全存储引用，不得保存 DEK/KEK 明文，也不得保存可直接解密全部业务密钥的主密钥**。

**KeyGroup（密钥组元数据）**

| 字段 | 类型 | 职责（唯一权威范围） |
|---|---|---|
| id | BIGINT UNSIGNED | PK |
| group_code | VARCHAR(64) | UNIQUE；组标识 |
| deletion_domain | VARCHAR(32) | NOT NULL；删除域标识，与 `DeletionTombstone.deletion_scope` 同一枚举词表；**同一密钥组只能属于一个删除域** |
| key_version | INT UNSIGNED | **现役版本指针（唯一权威）**：指向该组当前承担新数据加密的版本号；必须等于该组内某条 `KeyVersion` 且其 `status = 'active'`；不得指向 retired/destroy_pending/destroyed |
| key_reference | VARCHAR(512) | **组级 KEK 的安全存储引用/受保护别名**（保护本组 DEK 的 KEK），与版本级 DEK 引用不是同一事实；不得为密钥明文 |
| rotation_status | VARCHAR(24) | **组级轮换流程状态**（none/rotating/completed/failed）；表示本组是否正在执行轮换及上一轮结果，不表示任何单个版本的生命周期 |
| migration_status | VARCHAR(24) | **组级派生汇总**（none/pending/in_progress/completed/failed）；由组内版本级 `KeyVersion.migration_status` 按下方规则汇总，不单独承载批次事实 |
| created_at / updated_at | DATETIME(6) | UTC |

**KeyVersion（密钥版本，追踪每个版本的状态与迁移/销毁）**

| 字段 | 类型 | 约束/说明 |
|---|---|---|
| id | BIGINT UNSIGNED | PK |
| key_group_id | BIGINT UNSIGNED | NOT NULL；FK → KeyGroup.id |
| key_version | INT UNSIGNED | NOT NULL；版本号 |
| key_reference | VARCHAR(512) | 该版本 DEK 的安全存储引用，**不得为明文密钥** |
| status | VARCHAR(24) | 版本生命周期唯一权威：`active`（承担新数据加密）/ `rotating`（**双角色**：旧版本退出加密职责中，或新版本已就绪待激活；均不承担新加密）/ `retired`（停止新加密，仍可解密存量）/ `destroy_pending`（销毁条件已核验、任务已建、禁止新增引用）/ `destroyed`（材料已销毁且不可恢复）；流转 `active → rotating → retired → destroy_pending → destroyed`，**不得跳级、不得复用**（语义与角色区分见 11.4.1） |
| migration_status | VARCHAR(24) | none / pending / in_progress / completed / failed；`completed` 与 `none` 均须有核验时间与依据（见下），`none` 表示经核验确认无需迁移 |
| migration_verified_at | DATETIME(6) NULL | 迁移状态核验时间；仅 `completed` / `none` 允许非空 |
| migration_verified_basis | VARCHAR(255) NULL | 核验依据：`completed` 记完成依据（批次/对象计数来源），`none` 记「从未用于加密」或「清点为 0」；**不得为空白串** |
| active_flag | TINYINT | 生成列 `IF(status = 'active', 1, NULL)` STORED；仅用于「每组至多一个 active」的唯一约束 |
| destruction_task_id | BIGINT UNSIGNED NULL | FK → CleanupTask.id；该版本的密钥销毁任务（一个版本对应一个销毁任务） |
| activated_at | DATETIME(6) | 启用时间 |
| retired_at | DATETIME(6) NULL | 停止用于新数据加密的时间 |
| destroyed_at | DATETIME(6) NULL | 销毁完成时间；未通过不可恢复性验证时保持 NULL，且 `status` 不得为 destroyed |
| `UNIQUE(key_group_id, key_version)` | | 同组版本号唯一 |
| `UNIQUE(id, key_group_id)` | | 作为加密列组合外键的目标键 |
| `UNIQUE(destruction_task_id)` | | 一个密钥版本只对应一个销毁任务（非空时唯一） |

| `UNIQUE(key_group_id, active_flag)` | | **同组至多一个 active 版本**（`active_flag` 为 NULL 时不参与唯一判定），以数据库约束兜住并发轮换 |

单行 CHECK：

1. `status = 'destroyed'` 时 `destroyed_at` 必须非空；`status IN ('destroy_pending','destroyed')` 时 `destruction_task_id` 必须非空；`destroyed_at` 非空时 `status` 不得为 active/rotating。
2. `status IN ('destroy_pending','destroyed')` 时，`migration_status` 必须为 `completed`，或为 `none` 且 `migration_verified_at` 非空。**不满足该条件不得进入销毁流程**。
3. `status = 'destroyed'` 时 `retired_at` 必须非空（销毁前必须先停止承担新数据加密职责）。
4. **`migration_status IN ('completed','none')` 时**：`migration_verified_at` 必须非空，且 `migration_verified_basis` 必须非空并满足 `TRIM(migration_verified_basis) <> ''`（**禁止仅空白字符**）。`completed` 同样必须有可追溯核验依据，不得只写状态。
5. **`migration_status IN ('pending','in_progress','failed')` 时**：`migration_verified_at` 与 `migration_verified_basis` 必须**同时为空**，避免过期的「已核验」误导销毁判定；历史核验不靠本表保留，而由 `AuditEvent` 追加记录承担（见下）。

**核验依据的保留规则**

- 单行 CHECK 能保证的：非空、非空白、与 `migration_status` 的配对（上表第 4、5 条）。
- **必须由事务/应用层保证的**：① `completed` 的依据必须能指向本次迁移的实际清点结果（对象类型与计数）；② `none` 的依据必须能说明结论来源（从未用于加密、或清点为 0），**不得以「没有迁移记录」推导「无需迁移」**；③ 每次写入或清除 `migration_verified_*` 必须在同一事务内向 `AuditEvent` 追加「原值 + 新值 + 依据 + 操作者」的记录，因此状态变化**不会丢失历史核验**，但也不会在本表留下过期值。
- 若将来需要核验依据的**结构化、逐批次**追溯，属 Q-7 方案 B 的范围，本表不预置。

**字段职责与权威来源（消除组级/版本级重叠）**

| 业务事实 | 权威字段 | 派生或引用字段 | 一致性规则 |
|---|---|---|---|
| 当前用于新加密的版本 | `KeyGroup.key_version` | `KeyVersion.status`（active） | 指针必须指向组内存在且 `status = 'active'` 的版本；同一组同一时刻最多一个 active 版本；指针切换与版本状态变更必须同一事务 |
| 组级 KEK 引用 | `KeyGroup.key_reference` | — | 仅保护 DEK 的 KEK 引用；轮换 KEK 时更新此处，不改变版本级 DEK 引用 |
| 版本 DEK 引用 | `KeyVersion.key_reference` | — | 每版本独立保存；轮换时新版本另存新引用，旧版本引用保留至销毁完成，**不得共用同一引用** |
| 版本生命周期 | `KeyVersion.status` | — | 版本级唯一权威，组级不得保存第二份 |
| 组级轮换流程 | `KeyGroup.rotation_status` | — | 组级唯一权威；不表示单版本状态，不得与 `KeyVersion.status` 互相推导 |
| 版本迁移进展 | `KeyVersion.migration_status`（+ `migration_verified_at` / `migration_verified_basis`） | `KeyGroup.migration_status` | 组级为**派生汇总**，不得反向覆盖版本级 |
| 版本销毁任务 | `KeyVersion.destruction_task_id` | `CleanupTask.target_snapshot` | 1:1；任务结果不直接决定 `status`，须经 11.4.2 的外部结果分类与收敛流程 |

**组级 `migration_status` 汇总规则（派生，不得手工臆写）**

- `failed`：组内存在任一版本 `migration_status = 'failed'`。
- `in_progress`：无 failed，且存在 `in_progress`。
- `pending`：无 failed/in_progress，且存在 `pending`。
- `completed`：组内所有非 `destroyed` 版本均为 `completed`，或为 `none` 且 `migration_verified_at` 非空。
- `none`：组内所有版本均为已核验的 `none`（或组内尚无版本）。

**只要仍存在任一未完成的迁移，组级不得为 `completed`**；组级值由迁移事务或对账任务刷新，允许短暂滞后，但**不得长期与版本级矛盾**，也不得用于替代版本级判定。

**加密数据 → 密钥组 / 密钥版本关联矩阵**

| 加密数据 | 密钥组归属（删除域） | 版本追踪字段 | 说明 |
|---|---|---|---|
| `AIModelConfig.api_key_ciphertext` | AI 凭据域（`deletion_domain = model_credential`） | `api_key_key_group_id`、`api_key_key_version_id` | 密文与所用版本必须同时登记；轮换后逐条更新版本引用 |
| `OwnerAccount.totp_secret_ciphertext` | 账户凭据域（`deletion_domain = owner_credential`） | `totp_secret_key_group_id`、`totp_secret_key_version_id` | 与备份域、AI 凭据域分组隔离 |
| `BackupRecord` 备份数据 | 备份域（`deletion_domain = backup`） | `encryption_key_group_id`、`encryption_key_version_id` | 每条备份记录保存加密所用组与版本 |
| 后续新增的密文列 | 按 8.10.6「安全域→数据类别→生命周期批次→容量分组」划分 | 同上模式 | 新增密文列必须同时新增组/版本引用，**不得只加密不登记** |

**约束与事务**

1. 密文列非空时，对应组/版本引用必须非空（单行 CHECK）；组合外键 `(版本id, 组id) → KeyVersion(id, key_group_id)` 保证版本属于该组。API Key、TOTP 秘钥及其他敏感凭据**一律密文保存**，不向浏览器回显，不进入日志/审计/错误消息。
2. **轮换事务的固定顺序（同一事务，不得颠倒）**：

   | 步骤 | 动作 | 说明 |
   |--:|---|---|
   | 1 | 锁定 `KeyGroup` 行与旧 `KeyVersion` 行（`SELECT … FOR UPDATE`） | 同一密钥组的并发轮换在此串行化；锁顺序固定为「组→版本」，避免死锁 |
   | 2 | 校验新版本已存在且通过可用性检查（加解密自检/引用可解析） | 可用性检查未通过则整体失败，不得先降级旧版本 |
   | 3 | 旧版本 `active → rotating` | **必须先降级旧版本，再激活新版本**，否则 `UNIQUE(key_group_id, active_flag)` 会拒绝第二条 active |
   | 4 | 新版本 `rotating → active` | 新版本在切换前以 `rotating` 预置，尚未承担加密 |
   | 5 | `KeyGroup.key_version` 切换到新版本号 | 指针与版本状态在同一事务内变更 |
   | 6 | 旧版本按切换窗口结束置 `retired`（可在本事务末尾或紧随其后的事务） | `rotating` 与 `retired` 都是**提交后的真实状态**，不是事务内的临时态；两阶段均允许迁移 |
   | 7 | 提交 | 提交后校验：该组 `active` 版本数 = 1，指针指向该版本 |

   - **失败即整体回滚**：不允许出现「指针已切换但版本状态未同步」或「新版本已 active 但旧版本仍 active」的已提交状态。
   - **并发控制**：组合唯一约束 `UNIQUE(key_group_id, active_flag)` 兜底「一组一个 active」，事务内行锁 + 条件更新兜底「两组轮换不互相覆盖指针」；两者缺一不可。
   - **迁移与解密不受影响**：`rotating`/`retired` 期间旧版本**仍可解密存量数据**（DEK 未变、KEK 仍可解包），迁移只改对象的 `*_key_version_id` 指向，不改动已加密字节，因此不破坏 KEK/DEK 分层原则。
   - **`retired` 不要求迁移完成**；`migration_status` 在 `rotating`/`retired` 下允许为 `pending`/`in_progress`。**只有迁移完成（或经核验的 `none`）且八项前置全部满足，才允许进入 `destroy_pending` 或 `destroyed`**（对应 8.10.7「不得仅销毁组级 DEK 而不迁移同组仍需保留的数据」）。
3. 销毁关联：链式为「删除对象 → DeletionTombstone → CleanupTask(`cleanup_type = key_destruction`) → KeyVersion」；`CleanupTask.target_snapshot` 必须记录 `key_group_id` 与 `key_version`，`KeyVersion.destruction_task_id` 回指该任务，双向可核验。未通过不可恢复性验证时 `destroyed_at` 为空、`status` 不得为 destroyed。
4. 删除域隔离：`group_code` 唯一且只属于一个 `deletion_domain`；不同删除域不得共享同一密钥组，**避免因共享 KEK 导致某一删除域无法独立完成不可恢复性清除**（8.10.6 及第 6 章不变量第 13 条）。删除域标识须与 `DeletionTombstone.deletion_scope` 对得上，否则该墓碑关联的密钥销毁任务不得标记完成。
5. 数据库**不得保存可直接解密全部业务密钥的主密钥**；`key_reference` 只能是安全存储引用或受保护别名，KEK 不得通过普通业务接口导出明文。
6. 密钥丢失、解锁失败或解密失败必须显式报错，**不得静默回落明文备份或跳过加密**；密钥管理操作保留审计记录，但不得记录密钥明文或可直接恢复密钥的材料。
7. 备份密钥独立保护：密钥材料不得仅存于备份同一故障域；用户应安全保存恢复凭据。API Key 可选择密文备份；密钥不可恢复时要求重新录入，不得明文导出。
8. **进入销毁流程的前提**（详见 11.4.1）：该版本必须已停止承担新数据加密职责且状态为 `retired`，`KeyGroup.key_version` 已不指向该版本；自 `destroy_pending` 起**不得再被任何新加密对象引用**；`destroy_pending`/`destroyed` 的成立必须建立在完整引用清点与全部销毁前置条件通过的基础上，禁止仅凭状态字段推进。

#### 11.4.1 密钥版本的引用与销毁边界

**状态语义与允许动作（`KeyVersion.status`）**

| status | 含义 | 接受新数据加密 | 解密存量数据 | 允许迁移 | 可进入下一状态 |
|---|---|---|---|---|---|
| active | 当前承担新数据加密职责 | 是 | 是 | 不适用 | 进入 `rotating`（开始退出） |
| rotating | **同一取值承担两种角色**：① 旧版本＝正在退出加密职责（仍可解密存量、可迁移）；② 新版本＝已创建并通过可用性检查、等待激活（尚未承担新数据加密）。角色由轮换事务的操作对象与审计记录区分，**不新增状态** | 否 | 是（旧版本）；新版本尚未启用 | 旧版本：是；新版本：否 | `retired`（旧）／`active`（新） |
| retired | 已停止新数据加密，仍可解密存量数据 | 否 | 是 | 是（`pending`/`in_progress` 合法） | `destroy_pending`（须通过八项前置） |
| destroy_pending | 销毁条件已核验、销毁任务已建立、**禁止新增引用** | 否 | 否（仅销毁流程内的完整性核验可用，不得用于业务数据解密） | 否 | `destroyed`（外部销毁确认后，见 11.4.2） |
| destroyed | 密钥材料已实际销毁且不可恢复性验证通过 | 否 | 否 | 否 | 终态，**不得复用** |

**`rotating` 的两种角色（同一取值，按角色区分，不新增状态）**

| 角色 | 进入时机 | 含义 | 是否接受新加密 | 是否可解密存量 | 可进入 |
|---|---|---|---|---|---|
| 旧版本 `rotating` | 轮换事务步骤 3（`active → rotating`） | 正在退出加密职责 | 否 | **是** | `retired` |
| 新版本 `rotating` | 轮换准备阶段（创建后、切换前） | 已创建并通过可用性检查，**等待激活**，尚未承担新数据加密 | 否 | 是（可用于自身解密自检） | `active` |

1. 两种角色由**轮换事务中的操作对象**（旧版本被降级 / 新版本被激活）与 `AuditEvent` 的轮换记录区分；**不新增第三个状态，也不新增字段**。
2. 新版本激活（`rotating → active`）后，旧版本不再承担新数据加密职责；旧版本随后进入 `retired`。
3. 事务提交后，同一 `KeyGroup` 只能有一个 `active` 版本（`UNIQUE(key_group_id, active_flag)`）。
4. 切换瞬间两个版本可能同时处于 `rotating`，这是**允许且必要**的中间事实（仍只有一个 active）；**不得为此再引入新状态**，也不得把 `rotating` 当作可加密状态。
5. 七步流程与唯一约束保持不变（见 11.4 约束 2）。

**时序要点**

1. `retired` 与 `migration_status` **解耦**：进入 `retired` 不要求迁移完成；迁移失败也不回退 `status`（只把 `migration_status` 置 `failed` 并重试）。
2. **旧版本先退出再加锁销毁**：只有 `retired` 且 `KeyGroup.key_version` 已不指向该版本，才允许进入 `destroy_pending`。
3. `destroy_pending` 是**不可自由回退**的状态：仅在外部确认「密钥材料仍然存在且可安全使用」时，才允许按 11.4.2 的回退规则回到 `retired`；结果不确定时不得回退。
4. `destroyed` 为终态：如需重新加密该批数据，必须生成新版本，不得复用已销毁版本或恢复其引用。

**事实前提**：一个 `KeyVersion` 可被多个加密对象共享引用——`AIModelConfig`、`OwnerAccount`、`BackupRecord` 以及后续新增的密文列，都以 `*_key_version_id` 指向同一版本。因此**删除单个业务对象，不等于可以销毁其关联的共享密钥版本**。

**对象生命周期与密钥版本销毁是两个独立维度**

| 阶段 | 对象侧允许动作 | 密钥侧状态 | 禁止事项 |
|---|---|---|---|
| 普通归档 | 对象退出正常使用范围，仍保留数据与来源关联 | 密钥版本不变，仍可解密 | 归档**不等于彻底删除**；不得因此销毁密钥、清除恢复所需密文，或删除仍需保留的数据 |
| 移入回收站（30 天内） | 退出旧备份的恢复保护；**主存储保留完整恢复能力**，可恢复到原归档状态 | 密钥版本与对象密文引用保持不变 | 不得提前清除恢复所需的密文、`*_key_version_id` 引用或相关数据；不得因进回收站触发共享密钥版本销毁；恢复时必须取消未执行的清理任务并重新纳入正常备份 |
| 彻底删除（满 30 天、关闭恢复入口后） | 按既定规则清理对象自身密文、引用、衍生产物与备份副本 | 仅当该版本下**全部保留数据引用清零**时，该删除才可能成为版本销毁的条件之一 | 对象彻底删除仍**不等于**其共享密钥版本可立即销毁；不得以单个对象的墓碑作为版本销毁依据 |
| 密钥版本销毁 | 不在对象侧，属版本级密码学清除 | `retired → destroy_pending → destroyed`，需通过下方全部前置条件 | 不得在仍有保留引用时销毁；不得因「某对象已删除」推定「版本可销毁」 |

**版本销毁不等于对象删除的副作用**：对象删除由 `DeletionTombstone` 与 `CleanupTask` 驱动，密钥版本销毁由**版本整体引用状态、迁移状态与不可恢复性验证结果**决定。两者只在「该版本下已无保留数据」这一点汇合。

**四种操作各自的操作边界**

| 操作 | 允许动作 | 禁止动作 |
|---|---|---|
| 密钥轮换 | 按 11.4 约束 2 的七步顺序执行：锁定→校验新版本→旧版 `active→rotating`→新版 `rotating→active`→指针切换→旧版 `retired`→提交；`rotating`/`retired` 期间旧版本仍可解密存量数据 | 轮换不得同时销毁旧版本；不得先激活新版本再降级旧版本（与 `UNIQUE(key_group_id, active_flag)` 冲突）；不得跳过分批迁移直接销毁旧版本 |
| 数据迁移 | 逐批把仍需保留对象的 `*_key_version_id` 指向新版本，并更新 `KeyVersion.migration_status` 与核验依据（`migration_verified_at` / `migration_verified_basis`） | 不得为「让版本看起来已无引用」而删除仍被引用的对象密文；不得把未核验的 `none` 当作已完成 |
| 单个对象删除 | 归档→回收站→彻底删除按上表推进；彻底删除时清除该对象密文与引用，产生墓碑与清理任务 | **不得因单个对象删除就销毁其共享的密钥版本**；不得在回收站 30 天恢复期内清除恢复所需密文或密钥引用；不得把对象级墓碑直接当作版本销毁依据 |
| 密钥版本销毁 | 仅在下方八项前置条件全部满足后，由 `CleanupTask(cleanup_type = key_destruction)` 执行，并回写 `destroyed_at` 与 `status = destroyed` | 不得在 `retired` 之前或仍有保留引用时置为 `destroy_pending`/`destroyed`；不得以估算、历史核验或「无记录」代替本次引用清点 |

**销毁该版本的前置条件（八项全部满足，缺一不可）**

1. **版本指针已切换**：`KeyGroup.key_version` 不再指向该版本，系统已不再使用该版本加密新数据。
2. **状态为 `retired`**：该版本已停止承担新数据加密职责（`destroy_pending` 不得先于 `retired` 出现）。
3. **保留数据已迁移**：所有需保留对象均已迁至新版本，且 `migration_status = completed`（含 `migration_verified_at` 与 `migration_verified_basis`），或 `migration_status = none` 且两项核验齐备（`pending`/`in_progress`/`failed` 一律不得通过）。`none` 必须有可核验依据，**不得以「没有迁移记录」代替**。
4. **引用清点为零**：不存在任何仍需保留或仍需恢复的数据引用该版本（按对象类型逐类核对，不按总数估算）。
5. **备份与衍生数据已清理**：相关对象的备份副本、衍生产物在删除生效后 30 天内完成清理（spec 8.10.1、8.10.7）。
6. **回收站可恢复对象已排除**：仍在 30 天恢复期内的对象视为「仍需保留」，其恢复操作优先并阻断该版本销毁。
7. **不可恢复性验证通过**：目标数据无法通过旧备份、旧密钥或其他恢复路径重新获得。
8. **销毁前最终复核无新增引用**：在执行销毁的同一事务内重新清点，确认自上次清点后未产生新引用、未发生并发轮换。

**并发与提前销毁防护**

- 进入 `destroy_pending` 必须与「最终引用清点」在同一事务内完成：锁定该 `KeyVersion` 行与其 `KeyGroup` 行（`SELECT ... FOR UPDATE`），并阻断同组并发轮换；清点结果与状态推进不得跨越两个事务。
- 自 `destroy_pending` 起，任何密文写入该 `*_key_version_id` 的操作一律拒绝（应用层与事务校验双保险），避免「检查完成后又产生新依赖」。
- 若最终复核发现新增引用（**尚未调用外部销毁前**），必须**回退**：保持或恢复 `retired`（不写 `destroyed_at`），作废本次清点并重新走前置条件；不得先行置 `destroyed` 再补救。
- 已调用外部销毁后的回退与收敛规则见 11.4.2，**不得用本条的“回退”处理结果不确定的情形**。
- `destroyed` 之后不得再被任何对象引用；如需重新加密该批数据，必须生成新的密钥版本，不得复用已销毁版本的引用。

**清点证据（写入销毁任务，不新增实体）**

`CleanupTask(cleanup_type = key_destruction).target_snapshot` **必须**包含：`referenced_object_counts`（按对象类型计数）、`retained_object_count`（必须为 0）、`migration_evidence`（`completed` 或经核验 `none` 的依据快照：`migration_status`、`migration_verified_at`、`migration_verified_basis`）、`verification_result`、`verified_at`、`final_recheck_at`。

**首期不引入迁移批次实体（2026-12-14 裁决：Q-7 方案 A）**：`migration_batch_ids` **首期不存在、也不得引用**，销毁任务只保存版本级迁移核验（`migration_status`、`migration_verified_at`、`migration_verified_basis`）与引用清点证据，**不得要求任何不存在的批次 ID**。首期**不提供批次级追溯能力**，报告中不得声称具备；将来确需批次级审计时再单独评估方案 B（新增 `KeyMigrationBatch`）。销毁任务必须幂等；同一版本重复触发时复用同一任务（`UNIQUE(destruction_task_id)`），不得并行产生两个销毁任务。

**30 天不可达时**：按 spec 8.10.7「期限不可达时的处置」执行——提前告警登记、不得标记彻底删除完成、限制新增积压，并留痕作为 13.3.4 实测证据。

#### 11.4.2 外部密钥销毁（KMS）与失败恢复

**前提**：数据库事务与外部 KMS 的密钥销毁**不可能构成单一原子事务**，因此**数据库事务回滚不等于外部密钥未销毁**。本节只依赖两类外部能力：① 密钥销毁调用；② 销毁结果查询或操作审计核验。**不得虚构 KMS 未声明提供的接口**；若部署环境不具备结果查询能力，必须在 spec 8.10.10「部署能力声明」中登记为缺口，并按下文 `U`（不确定）分支长期停留与告警。

**外部结果三分类（必须由 KMS 返回或独立核验确认，不得臆测）**

| 分类 | 含义 |
|---|---|
| `D` | 已销毁：KMS 明确返回已销毁，或审计/存在性核验确认密钥材料不存在 |
| `P` | 仍存在：KMS 明确返回失败，且确认密钥材料仍存在、可安全使用 |
| `U` | 不确定：超时、不可达、结果缺失或相互矛盾，**无法确认密钥是否已销毁** |

**各情形的处理规则（数据库侧不新增状态，只使用 `destroy_pending` / `destroyed` 与 `CleanupTask` 现有字段）**

| 情形 | 外部结果 | `KeyVersion.status` | `CleanupTask` | 禁止 |
|---|---|---|---|---|
| DB 已 `destroy_pending`，外部尚未执行 | 无（未发起） | 保持 `destroy_pending` | 待执行；可安全重试 | 不得置 `destroyed`；不得写入 `destroyed_at` |
| 外部执行失败，材料确认仍在 | `P` | 允许**回退** `retired`（仅当引用清点仍为 0 且无新引用） | `failed` + `last_error` + 证据 | 不得置 `destroyed`；不得保留作废的“已核验”清点结果 |
| 外部超时/结果不确定 | `U` | **保持 `destroy_pending`**（禁止回退） | 状态保持 `running`（六态之一），并在快照标记 `review_status = pending`；记录 `external_request_id` 与 `attempt_no` | 不得回退 `retired`（可能已销毁）；不得凭猜测置 `destroyed`；不得自动重发销毁 |
| 外部已销毁，DB 未更新 | `D` | **必须收敛到 `destroyed`**：写入 `destroyed_at` 并记录外部结果引用 | `completed` + `target_snapshot.external_result_ref` | 不得回退 `retired`；不得恢复旧引用；不得因数据库回滚而假定未销毁；**不得新建 KeyVersion 记录代替原记录** |
| 重试时外部已执行过 | `D` | 同上一行（幂等收敛） | 同一任务复用，不新建并行任务 | 不得重复销毁其他版本；不得因“已执行过”报错而让状态悬空 |

**字段命名统一**：外部结果与证据统一使用 **`external_result_ref`**（外部操作结果或审计核验证据的引用）；**`external_request_id`** 是另一事实（请求标识），两者不得混用；原 `external_evidence_ref` 已废弃，全文统一为 `external_result_ref`。

**「待复核」的归属（不新增第七种任务状态）**

- 「待复核」**不是** `CleanupTask.status` 的新状态，而是销毁结果标记：`target_snapshot.review_status ∈ {pending, completed}`，并配合 `review_reason`、`review_due_at`。
- `CleanupTask.status` 仍只用 spec 后台任务六态：`U` 情况下保持 `running`（或 `failed` 且 `last_error` 指明结果不确定），**不得标 `completed` / `partially_completed`**。
- 复核结论（确认已销毁 / 确认仍存在）回写 `review_status = completed` 与 `review_conclusion`，再按 `D`/`P` 分支收敛；**不新增独立复核实体**，复核过程记入 `AuditEvent`。
- 密钥版本状态（`KeyVersion.status`）与清理任务状态是两条独立事实，**不得互相赋值**。

**幂等分层（应用层与外部服务是两个层次）**

| 层次 | 机制 | 说明 |
|---|---|---|
| 应用层去重 | `CleanupTask.idempotency_key` UNIQUE + `KeyVersion.destruction_task_id` UNIQUE | 同一版本重复触发销毁时复用同一任务，不产生并行任务 |
| 执行串行化 | 任务行锁（`status = running` 条件更新） | 防止同一任务被两个执行器同时调用外部 |
| 外部幂等 | **取决于部署环境的 KMS 能力，须在 8.10.10 部署能力声明中登记「支持 / 不支持 / 未知」** | 不得假设所有 KMS 都提供幂等语义 |
| 外部不支持幂等时 | 先查询后重试：仅在确认 `P`（仍存在）后才允许再次发起销毁；`U` 只重试“结果查询” | 避免重复销毁造成误判或额外风险 |
| 结果不确定时 | 保持 `running` + `review_status = pending`，靠审计核验或人工核验收敛 | 不得以“重试成功”掩盖未知 |

`target_snapshot` 必须记录：`external_request_id`、`result_class`（D/P/U）、`external_result_ref`、`attempt_no`、`final_recheck_at`、`review_status`、`review_conclusion`。**不得记录密钥材料本身**。

**最小可验证恢复流程**

1. **先落库后调用**：`destroy_pending` 与销毁任务（含幂等键）必须**先成功持久化并提交**，之后才调用外部；不得“先调外部再补记录”。
2. **即时落结果**：外部返回后立即写 `result_class` 与 `external_result_ref`，再按上表推进；失败或超时不得吞掉异常。
3. **`U` 分支不重发销毁**：只允许重试“结果查询/核验”，版本钉在 `destroy_pending`，持续告警并按 8.10.7 登记超期。
4. **`D` 分支补偿收敛**：无论前序事务是否回滚，都通过补偿事务或对账任务把**同一条 `KeyVersion` 记录**收敛为 `destroyed` 并写入 `destroyed_at` 与 `external_result_ref`。**不得新建 `KeyVersion` 代替原记录**，须保留原 `id`、`key_group_id`、`key_version`、`key_reference`、`destruction_task_id` 与外部执行证据。
5. **历史缺失/备份恢复场景**：若发生数据库备份恢复或 `KeyVersion` 记录缺失，进入**独立对账流程**——先核实真实密钥状态（外部核验），再据实补记；**不得直接重建记录并假定密钥仍存在**，也不得假定其已销毁。对账结论须写入 `AuditEvent` 与对账报告。
6. **`P` 分支才可回退**：回退 `retired` 须在同一事务内作废本次清点、保留失败任务与证据、刷新 `KeyGroup.migration_status`；再次销毁必须重走八项前置条件。
7. **对账**：定期扫描停留 `destroy_pending` 超阈值的版本，与外部核验比对并告警；对账只收敛状态，不重发销毁。

**审计**：销毁发起、结果分类、回退、收敛、超期告警均须写入 `AuditEvent`，但不得记录密钥明文或可直接恢复密钥的材料（spec 8.10.8）。

#### 11.4.3 KEK 轮换与历史引用

**职责边界（本次明确）**

- `KeyGroup.rotation_status` 只表示 **DEK 版本轮换**（`active → rotating → retired` 的组内进程）；**KEK 轮换不写入该字段**，避免两种轮换共用一个状态位而互相覆盖。
- `KeyVersion.status` 只表示**该版本 DEK 的生命周期**，不承担 KEK 状态，也不承担组级轮换状态。
- KEK 轮换是密钥管理操作，其发起、结果与核验记入 `AuditEvent`；数据库**不保存 KEK 明文，也不保存 KEK 的可导出副本**（spec 8.10.8）。

**事实前提**：DEK 由 KEK 包装（wrap）后存储。KEK 轮换不改动 DEK 字节，也不要求重新加密业务数据；但**旧 KEK 仍是解开“尚未重新包装”的旧 DEK 包所必需的**。因此更新 `KeyGroup.key_reference` 指向新 KEK 后，旧 KEK 不得立即销毁。

**两种实现方案（待所有者裁决，现设计不预置新字段）**

| 方案 | 做法 | 安全性 | 可追溯性 | 复杂度 | 供应商依赖 |
|---|---|---|---|---|---|
| **A：KMS 别名 + 多版本保留**（推荐） | `KeyGroup.key_reference` 保存**稳定别名**；实际 KEK 版本由 KMS 内部保留并在解包时自动选用历史版本；数据库只在 `AuditEvent` 记录「别名 → 实际版本」的轮换事实 | 高（版本由 KMS 托管，DB 不接触密钥材料） | 中（版本映射在 KMS 审计 + 本文审计记录，DB 侧不能按 KEK 版本直接查询） | 低（不要求应用层逐个重新包装） | 高（需 KMS 支持别名、旧版本保留与透明解包） |
| B：显式历史引用 + 重新包装 | DB 另存旧/新 KEK 引用，逐个 `KeyVersion` 追踪 DEK 重新包装进度与结果 | 中（DB 持有更多引用元数据，暴露面变大） | 高（逐版本可查） | 高（需新增引用/进度字段或记录，与 Q-7 同类问题） | 低 |

**方案 A 的执行差异（KMS 提供透明的历史版本解包能力时）**

采用 A 的**前提**是目标 KMS 同时具备 4 项能力，缺一项即不得按 A 实施：① 通过稳定别名管理 KEK；② 保留旧 KEK 版本；③ 能对旧版本包装的 DEK 继续执行解包；④ 提供可核验的版本轮换记录。

- 满足前提时，**不强制要求应用层逐个重新包装全部 DEK**：解包路径由 KMS 按包装时记录的版本自动选择，应用仍使用同一别名。
- **旧 KEK 不得提前销毁**：只要 KMS 中仍存在由旧版本包装的 DEK（即透明解包仍依赖旧版本），旧版本必须保留；"别名已指向新版本"**不构成**销毁理由。
- **A 的销毁前置**：只有在**确认旧 KEK 不再是任何历史 DEK 的必要解密依赖**（例如 KMS 已完成内部重新包装/升级，或应用层已按 B 的方式完成全部重新包装），**并且**满足 KMS 自身的安全销毁条件后，才允许销毁旧 KEK。若透明解包本身依赖旧版本长期保留，则必须继续保留，**不得以"密钥已轮换"为名销毁**。
- 数据库侧只需保证：别名稳定、轮换审计完整（别名、旧版本标识、新版本标识、时间、操作者、结果）、部署能力声明如实登记 KMS 能力。
- **能力缺口**：若 KMS 不支持透明历史解包，则 A 不成立，必须按 B 执行；不得假设所有供应商提供相同能力（spec 8.10.10、8.10.11）。

**方案 B 的执行差异（不具备透明历史解包能力时）**

- 必须显式追踪旧 KEK 与新 KEK 的引用，并逐个 `KeyVersion` 记录 DEK 包的重新包装进度与结果。
- 必须完成解包、重新包装与完整性核验，并确认**历史数据能用新 KEK 正常解密**后，才可停用旧 KEK。
- 重新包装未全部完成前不得停用旧 KEK；`KeyGroup.key_reference` 可先指向新 KEK，但旧 KEK 必须保持可用。
- 重新包装是"解包—再包装"的原子操作：任一时刻每个 DEK 包至少能被一个可用 KEK 解开；失败保留原包装，不得留半成品。
- 全部重新包装完成并通过核验后，才允许停用、再按 11.4.2 的 `D/P/U` 流程销毁旧 KEK。
- **进度承载**：当前基线**没有**逐 DEK 包装关系字段/实体，因此 B 的进度追溯能力不足；若采纳 B，需最小补充（`KeyVersion` 上的包装 KEK 引用 + 重新包装时间，或独立批次记录），该补充属 **Q-9 范围，未确认前不加入设计**。

**共同安全目标（A/B 都必须满足，但达成手段可以不同）**

共同目标是两条：**(T1) 任一历史 DEK 包在任何时刻都能被至少一个可用 KEK 解开；(T2) 旧 KEK 不存在任何未解除的必要解密依赖时，才允许销毁。** 方案 A 与 B 达成 T1/T2 的手段不同，**不得要求两者执行相同的重新包装操作**。

| 约束 | 方案 A 的达成方式 | 方案 B 的达成方式 |
|---|---|---|
| 旧 KEK 仍是历史 DEK 的必要解密依赖时不得销毁 | 由 KMS 判定：只要存在由旧版本包装的 DEK 且依赖旧版本解包，旧版本必须保留 | 由应用层判定：只要存在未重新包装的 DEK 包，旧 KEK 必须保留 |
| `KeyGroup.key_reference` 更新不等于旧 KEK 可删除 | 别名指向新版本后，旧版本仍由 KMS 保留 | 更新引用后，未 rewrap 的旧包仍依赖旧 KEK |
| 轮换期间历史数据始终可解密 | 别名更新与版本切换不得中断历史解密，须**上线前实测**验证（含旧版本解包路径） | 每个 DEK 包"解包—再包装"原子完成，失败保留原包装，不留半成品 |
| 轮换审计 | 记录别名、旧版本标识、新版本标识、时间、操作者、结果，以及 KMS 侧可核验的版本映射 | 记录逐 DEK 的重新包装批次、计数与核验结果 |
| KMS 能力前提 | **必须**具备：稳定别名、旧版本保留、透明历史解包、可核验轮换记录；缺一项即 A 不成立 | 不要求上述能力；若 KMS 无别名，则由应用层持有新旧 KEK 引用 |

**以下为与方案无关的硬性禁止项**

1. 不得因为更新 `KeyGroup.key_reference` 就认定旧 KEK 可以销毁。
2. 不得把 KEK 引用混入 `KeyVersion.key_reference`（后者是版本 DEK 引用）。
3. 不得把 KEK 轮换状态写入 `KeyGroup.rotation_status`（该字段只表示 DEK 版本轮换）。
4. 必须保留必要的轮换审计记录，且不得只记别名而丢失版本映射。
5. 不得在数据库中保存 KEK 或 DEK 明文，也不得保存可直接恢复密钥的材料。
6. 具体 KMS 能力必须通过 8.10.10 部署能力声明核实（支持 / 不支持 / 未知），**不得假设所有供应商支持相同能力**；A 的四项前提必须逐项核实并留痕。
7. **不得用「应用层已全部重新包装」作为 A 的销毁依据，也不得用「KMS 别名已切换」作为 B 的销毁依据**——两者判定依据不同，混用会把未解除的依赖当作已解除。

**已裁决（2026-12-14：采用方案 A，Q-9 关闭）**

- 首期采用**方案 A：KMS 多版本管理 + 透明历史解包**；**不强制应用层逐个重新包装 DEK**，也不新增 KEK 版本字段。
- **部署前置条件（四项，缺一不可）**：① KMS 支持稳定别名管理；② KMS 保留旧 KEK 版本；③ KMS 能继续解包由旧 KEK 保护的历史 DEK；④ KMS 提供可核验的版本映射与轮换审计记录。**能力须在 8.10.10 部署能力声明中逐项核实并留痕**，不得假设供应商具备。
- 若目标 KMS 不具备上述能力，**不得直接实施 A**，必须重新评估方案 B（应用层重新包装）并另行裁决。
- 方案 B 的描述在本节保留为对照方案，**当前不生效**；其进度承载缺口（无逐 DEK 包装字段）不进入首期设计。
- 无论实施哪一方案，前述共同安全目标 T1/T2 与硬性禁止项持续有效。

### 11.5 DeletionTombstone（删除墓碑/删除清单）

字段：`id`、`object_type`、`object_public_id`、`deletion_scope`、`requested_at`、`recycle_started_at` NULL、`purge_due_at` NULL、`purge_status`（VARCHAR(24) NOT NULL；取值 `pending`/`in_progress`/`completed`/`failed`，初值 `pending`）、`dependency_resolution_snapshot` JSON、`backup_cleanup_status`（VARCHAR(24) NOT NULL；取值 `pending`/`in_progress`/`completed`/`failed`，初值 `pending`；2026-12-16 确认：仅表示备份清理子项进度，不得覆盖 `purge_status`）、`key_destruction_status`（VARCHAR(24) NULL；取值 `not_started`/`in_progress`/`completed`/`failed`；NULL 表示对象不涉及密钥版本/不适用）、`verified_at` NULL。（字段长度最终以 DDL-02 字段字典核定）

- 普通删除默认归档，**归档不等于彻底删除**，不代表数据销毁；归档阶段不得销毁密钥、不得清除仍需保留的数据。
- 用户明确移入回收站后 30 天内可从主存储恢复，恢复后返回原归档状态；**主存储中恢复所需的密文、密钥版本引用及相关数据必须保留，不得提前清除**（备份副本仍按 8.10.1 自移入之日起 30 天内清理，二者是不同层次）。
- 移入回收站即退出旧备份的恢复保护，但主存储恢复能力保留至第 30 天。
- 恢复优先于尚未执行的备份清理/密钥销毁；恢复后取消未执行清理并重新纳入后续备份。
- 满 30 天关闭正常恢复入口并启动彻底删除；到期不等于清除完成。
- **进入回收站不触发共享密钥版本销毁**；对象彻底删除后，其共享密钥版本仍须按 11.4.1 的八项前置条件整体判定，版本销毁与对象删除相互独立。
- 彻底删除前展示关联知识点、依赖、衍生产物、备份影响和不可逆范围；阻断性依赖须逐条处理并二次确认。
- 禁止自动级联删除、自动解除依赖或自动替代前置知识。
- 对象彻底删除的整体完成（删除流程口径）需主存储、衍生产物、备份、密钥及恢复路径清理完成并通过不可恢复性验证；但 **`purge_status = completed` 仅表示对象级（主存储/衍生产物/备份）清理完成并通过不可恢复性验证**，不以 `key_destruction_status`/`KeyVersion.status` 为条件，也不代表密钥版本已销毁；密钥销毁进展由 `key_destruction_status` 与 `KeyVersion.status` 独立记录（2026-12-15 澄清文字矛盾）。
- **对象删除完成与密钥版本销毁完成分别记录**：`purge_status`（对象级：主存储/衍生/备份清理）与 `key_destruction_status`（该对象涉及的密钥版本销毁进展）、`KeyVersion.status` 三者独立；`purge_status = completed` **不得**被解释为该对象的密钥版本已销毁，反之亦然。对象级完成不阻塞版本级仍在 `destroy_pending` 的记账。
- 所有备份层级和手动快照中的已删除内容最多残留 30 天；失败须告警、留痕、重试和核验，不能静默延长。
- 期限不可达时提前告警登记、限制新增积压，不得标记彻底删除完成。

**`purge_status` 状态定义与转换（2026-12-15 D-02 确认）**

- 取值与语义：`pending`（墓碑创建后初始/等待清理，含回收站等待期与未到期，不代表已清理）；`in_progress`（对象级清理执行中、部分子项完成或暂时性失败仍在自动重试期间）；`completed`（主存储/衍生产物/备份对象级清理全部完成且通过不可恢复性验证，具备 `verified_at`/核验证据）；`failed`（永久失败、重试耗尽或需人工介入，当前不满足完成条件）。
- 初始值/NULL：`NOT NULL`，墓碑创建时初始为 `pending`；回收站等待期/未到期用 `pending` + `purge_due_at`；不允许 NULL，NULL 无独立业务语义。历史数据不得默认回填 `completed`，只有存在可核验证据时才可认定完成，否则保留待核查处理。
- 不新增状态：不增加 `overdue`、`blocked`、`partially_completed`、`cancelled`；`overdue` 通过 `purge_due_at`/告警/登记/限制积压表达，`blocked` 由依赖处理快照及删除前置校验表达，部分清理由 `CleanupTask` 明细表达；恢复优先取消未执行清理任务并重新纳入备份，**不得用 `completed` 表示恢复**；墓碑恢复后的最终表达现有资料无法确定，保留为设计限制（不擅自增状态）。
- 状态转换：

| 当前状态 | 触发事件 | 目标状态 | 条件/执行主体/失败与重试/人工干预 |
|---|---|---|---|
| （创建） | 删除流程产生墓碑 | `pending` | 删除确认、影响展示、阻断性依赖已按 8.1.5/8.8.6 处理；用户触发+系统创建；创建失败回滚；可重新发起；允许回收站期内恢复 |
| `pending` | 清理调度领取到期/可执行任务 | `in_progress` | `purge_due_at` 到期或直接彻底删除已确认；回收站期内仅允许 `backup`，不得执行 `primary_storage`/`key_destruction`；系统 Worker；任务创建/启动失败可转 `failed`；允许回收站期内用户恢复；人工触发/重试接口待确认 |
| `pending` | 无法启动/前置校验失败 | `failed` | 记录原因并告警；系统 Worker；允许 `failed→pending` 重试；允许 Owner 处理原因后重试（权限/接口待确认） |
| `in_progress` | 全部必需对象级子项完成且验证通过 | `completed` | 主存储/衍生产物/备份清理全部完成、`verified_at`/不可恢复性核验证据齐备；系统服务事务更新；任一子项未完成/验证未通过不得转换；终态；不允许人工直接置 completed（人工核验证据口径待确认） |
| `in_progress` | 永久失败/重试耗尽/需人工介入 | `failed` | 记录 `CleanupTask` 失败状态/证据，告警留痕；系统 Worker；允许经 `failed→pending` 重试；允许 Owner 介入（接口待确认） |
| `in_progress` | 暂时性失败仍在自动重试/部分子项完成 | `in_progress`（保持） | 整体不满足完成条件；子项失败按任务级记录并重试；不得提前标 `completed`；任务级有限重试（次数/间隔由配置/实现确定，不虚构数值） |
| `failed` | 所有者/系统决定重试且原因已处理 | `pending` | 记录重试请求/原因/操作者/时间，保留原失败记录/证据，幂等校验；Owner 触发或系统策略；**不采用直接 `failed→in_progress`** |
| `pending`/`in_progress` | 回收站期限内用户恢复 | **设计限制（未新增状态）** | 恢复优先，取消尚未执行的清理任务并重新纳入备份；不得转 `completed`；墓碑恢复后的最终表达（墓碑作废/保留等）现有资料无法确定，保留为设计限制，不得擅自新增状态 |

- 禁止转换：`pending→completed`（未清理/未验证）；`in_progress→pending`（造成进度/证据丢失；重试统一经 `failed→pending`）；`failed→completed`（跳过清理/验证）；`completed` 回退/覆盖原完成证据（正常终态不允许，重开规则未定义）；以 `purge_status` 表达密钥版本销毁；未经确认新增状态值。
- 权威关系与 `backup_cleanup_status`（方案 A）：`purge_status` 为对象级清理总状态；`CleanupTask` 为执行事实（按 `cleanup_type` 记录主存储/衍生产物/备份等任务状态/结果）、`verified_at` 为核验证据、`KeyVersion.status` 为密钥版本状态，四者分开；`backup_cleanup_status` 为备份清理子项进度，**不得覆盖 `purge_status`**；`purge_status=completed` 需在所有对象级子项（含备份子项）完成且整体验证通过后由服务层事务更新；其他字段/任务状态不得直接覆盖或绕过验证。

**`key_destruction_status` 状态定义与聚合（2026-12-15 D-03 确认）**

- 取值与语义：`not_started`（尚未开始销毁）/ `in_progress`（执行中或部分版本待处理）/ `completed`（全部必需密钥版本已确认销毁）/ `failed`（任一必需版本终局失败）；**不增加 `pending_review`**，待复核由 `CleanupTask.target_snapshot.review_status` 及相关审计记录表达。NULL 表示对象不涉及密钥版本/不适用，不新增 `not_applicable`。
- 权威关系：**`KeyVersion.status` 是密钥版本级唯一权威**；`key_destruction_status` 仅是墓碑对象视角汇总，**不得反向更新 `KeyVersion.status`**；外部 KMS 结果不确定时不得伪造成功，保持未终结并按既有 `D/P/U` 核查机制处理。
- 聚合规则：多个密钥版本关联同一对象时，**全部必需版本完成销毁后整体才可为 `completed`**；任一必需版本终局失败整体为 `failed`；存在执行中或待核查版本时不得标记完成；聚合结果由应用服务按此规则维护，保留版本级执行事实与汇总依据（具体对账/修复实现细节属实施设计）。
- 状态转换：

| 当前状态 | 触发事件 | 目标状态 | 条件/执行主体/失败与重试/人工干预 |
|---|---|---|---|
| 对象创建/确定关联密钥版本 | 对象删除流程初始化 | `not_started` | 对象涉及至少一个密钥版本；不涉及密钥版本时字段为 NULL，不进入状态机；系统创建/对象创建时初始化 |
| `not_started` | 开始处理该对象关联的密钥版本销毁 | `in_progress` | 存在待执行版本销毁（按版本级八项前置与 `CleanupTask(key_destruction)`）；系统/Worker；任务失败按任务级重试；外部 `P`/失败按既有机制 |
| `in_progress` | 全部必需版本销毁完成并经核验 | `completed` | 所有关联必需 `KeyVersion.status = destroyed` 且证据齐备；应用服务汇总更新；终态，不直接回退 |
| `in_progress` | 任一必需版本终局失败 | `failed` | 版本级终局失败（非临时重试中）；记录证据/告警；允许按版本级重试/核查机制恢复，应用服务重新评估汇总 |
| `in_progress` | 外部结果 `U` 待复核/部分版本未完成 | `in_progress`（保持） | 不得置 `completed`；待复核由 `target_snapshot.review_status` 及相关审计表达；应用服务持续跟踪 |
| `failed` | 失败原因排除并重新满足版本级前置 | `in_progress` | 由应用服务基于版本级事实重新汇总；保留失败/核查证据；具体重试由版本级任务执行 |

- 禁止：反向更新/覆盖 `KeyVersion.status`；在存在未完成/待核查/失败版本时置 `completed`；新增 `pending_review` 状态；以汇总状态代替版本级销毁证据；对象不涉及密钥时写入非 NULL 状态（除确认为不适用外，按已确认规则使用 NULL）。

### 11.6 CleanupTask（清理任务）

字段：`id`、`cleanup_type`（backup/primary_storage/derived_artifact/key_destruction/log_retention）、`tombstone_id` NULL FK、`target_snapshot` JSON、`status`、`attempt_count`、`next_retry_at`、`last_error`、`idempotency_key` UNIQUE、`started_at`、`completed_at`。

清理须幂等、失败可重试、结果可核验；恢复可取消尚未执行的对应清理任务。

**任务边界**

- `cleanup_type = key_destruction` 时 `target_snapshot` 必须包含 `key_group_id` 与 `key_version`，并由 `KeyVersion.destruction_task_id` 回指，保证「删除对象—墓碑—销毁任务—密钥版本」链路可双向核对。
- `backup`、`primary_storage`、`derived_artifact`、`log_retention` 属于**对象级**清理；`key_destruction` 属于**版本级**密码学清除。对象级清理任务不得改写 `KeyVersion.status`，版本级销毁任务不得代替对象级清理。
- 对象仍在回收站 30 天恢复期内时，只允许执行 `backup`（备份副本按 8.10.1 清理），**不得执行 `primary_storage` 或 `key_destruction`**；对象恢复时取消未执行的同类任务。
- `key_destruction` 任务启动前必须已通过 11.4.1 的八项前置条件；任务失败不得置 `KeyVersion.status = destroyed`，也不得填写 `destroyed_at`。
- `key_destruction` 任务的外部结果必须按 11.4.2 分为 `D`/`P`/`U` 并写入 `target_snapshot`（含 `external_request_id`、`result_class`、`external_result_ref`、`review_status`）：`D` 才允许收敛为 `destroyed`；`P` 允许回退 `retired` 并保留失败记录；`U` 保持 `destroy_pending`，任务状态保持 `running` 或 `failed`（**不得标 `completed`/`partially_completed`**），并以 `review_status = pending` 表示待复核。
- `CleanupTask.status` 只用 spec 后台任务六态（待执行/执行中/已完成/部分完成/失败/已取消），**不新增“待复核”第七态**；复核属于结果标记而非任务状态。
- 同一版本的销毁任务复用同一 `idempotency_key`，重试不得新建并行任务，也不得对其他版本生效；外部 KMS 是否支持幂等须在部署能力声明中登记，不支持时按 11.4.2“先查询后重试”。
- **对象级清理与墓碑状态映射（2026-12-15 D-02 确认）**：对象级任务（`backup`、`primary_storage`、`derived_artifact` 等）的 `CleanupTask.status` 是执行事实；暂时性失败仍在自动重试期间，`DeletionTombstone.purge_status` 整体保持 `in_progress`；永久失败、重试耗尽或需人工介入时转 `failed`，重试统一经 `failed → pending → in_progress`；全部对象级子项完成并通过不可恢复性验证才可 `completed`；部分成功/部分失败由各 `CleanupTask` 明细表达，不新增对象级部分完成状态；失败须告警、留痕（复用 `attempt_count`/`last_error`/`next_retry_at` 与 `AuditEvent`）、重试和核验，不静默覆盖历史失败事实；重复触发由 `idempotency_key UNIQUE` 与条件更新/锁防止重复清理。
- **密钥销毁任务与墓碑汇总（D-03 确认）**：`key_destruction` 任务只按 11.4.2 的 `D/P/U` 结果更新 `KeyVersion.status`（`D` 收敛 `destroyed`；`P` 可回退 `retired`；`U` 保持 `destroy_pending` 且任务保持 `running`/`failed`，`review_status = pending`）；`DeletionTombstone.key_destruction_status` 由应用服务依据关联的必需 `KeyVersion.status` 汇总，不得反向更新版本状态，不得写入 `pending_review`。

---

## 12. 数据导入导出

### 12.1 DataImportJob（导入任务）

字段：`id`、`public_id`、`import_type`、`original_file_id` NULL FK → OriginalFile.id、`source_format`、`validation_status`、`preview_snapshot` JSON、`user_confirmed_at` NULL、`execution_status`（VARCHAR(24) NOT NULL；取值 `pending`/`in_progress`/`completed`/`partially_completed`/`failed`）、`idempotency_key` UNIQUE、`created_at`、`completed_at`。（长度最终以 DDL-02 字段字典核定）

**`DataImportJob.execution_status` 状态定义与转换（2026-12-15 D-05 确认）**

- JSON 导入作为异步后台任务管理；`validation_status`、`preview_snapshot`、`user_confirmed_at` 独立表达校验、预览、用户确认；用户确认前不得实际导入知识条目。
- 初始状态：创建导入任务后 `pending`；用户确认导入后进入 `in_progress`；全部条目成功 → `completed`；部分条目成功、部分失败 → `partially_completed`；整体执行失败 → `failed`；**不增加 `cancelled`**（首期不承诺导入任务取消功能）。
- 禁止：确认前进入 `in_progress`/实际导入；以 Job 状态掩盖逐条失败；用 `validation_status` 代替 `execution_status`。

| 当前状态 | 触发事件 | 目标状态 | 条件/执行主体/失败处理/重试/人工干预 |
|---|---|---|---|
| （创建） | 上传/创建 JSON 导入任务 | `pending` | 待校验/预览/用户确认；系统创建；失败保持待处理；不适用；允许用户继续确认/放弃 |
| `pending` | 用户确认导入 | `in_progress` | `user_confirmed_at` 非空、校验预览完成；用户触发+系统执行；失败转 `failed`；校验失败不进入执行；人工确认后执行 |
| `in_progress` | 全部条目成功导入缓冲区 | `completed` | 所有合格条目 `succeeded`（冲突待裁决条目按规则处理，不视为成功导入）；系统；终态；不自动重试 |
| `in_progress` | 部分条目成功、部分失败 | `partially_completed` | 存在成功与失败条目，逐条结果可查询；系统；保留逐条失败原因；终态；不自动重试（可重新发起新导入任务） |
| `in_progress` | 整体执行失败 | `failed` | 无有效完成条目或整体执行异常；系统；保留失败记录/原 JSON；终态；不自动重试 |
| `pending` | 校验/确认前失败 | 保持 `pending` 或由 `validation_status` 表达，不进入执行 | 不得生成正式知识点；用户修改后重新校验；不适用 |

### 12.2 DataImportItem（逐条导入结果）

字段：`id`、`import_job_id` FK、`source_item_key`、`target_object_type`、`target_public_id` NULL、`item_status`（VARCHAR(24) NOT NULL；取值 `pending`/`succeeded`/`failed`）、`validation_errors` JSON、`conflict_snapshot` JSON、`failure_reason`、`created_at`。（长度最终以 DDL-02 字段字典核定）

**`DataImportItem.item_status` 状态定义与转换（2026-12-15 D-05 确认）**

- 取值：`pending`（创建后待处理，或重复/冲突尚未得到用户裁决）；`succeeded`（成功导入缓冲区）；`failed`（单条执行或校验失败）。
- **不采用 `skipped`**；重试遇到已成功条目保留 `succeeded`，不得改为 `skipped`；重复/冲突未裁决的条目保持 `pending`，由现有 `conflict_snapshot` 表达冲突及待处理信息；**不新增 `needs_user_decision` 等状态**。
- 逐条结果必须独立于 Job 级状态；部分失败展示逐条结果，不得将失败标记成功，不得生成虚假有效知识条目；重试幂等，不重复创建对象。

| 当前状态 | 触发事件 | 目标状态 | 条件/执行主体/失败处理/重试/人工干预 |
|---|---|---|---|
| （创建） | 导入任务创建条目记录 | `pending` | 尚未执行；系统创建；不适用；用户确认导入后处理 |
| `pending` | 创建后条目未得到裁决/等待处理 | 保持 `pending` | 重复/冲突见 `conflict_snapshot`；用户裁决后按结果处理 |
| `pending` | 导入执行成功进入缓冲区 | `succeeded` | 校验通过、目标对象创建/写入成功；系统执行；终态；重试遇到已成功保持 `succeeded` |
| `pending` | 单条执行或校验失败 | `failed` | 记录 `validation_errors`/`failure_reason`；系统执行；不得标成功；重试不重复创建对象 |
| `failed` | 修正后重试（如用户重新发起/修正） | `pending` 或按重新执行流程（具体重试流程随导入任务设计） | 原失败记录保留；系统/用户触发；不采用 `skipped`；具体重试范围待实现设计确认 |

`UNIQUE(import_job_id, source_item_key)`：防止同一导入任务中的同一来源条目重复处理并产生重复对象；同一来源条目在不同导入任务中仍可各自处理（重复/冲突交由用户裁决）。`import_job_id` 单列外键保持，组合唯一键不替代它。

知识 JSON 必须执行语法、结构、必需字段、关联和依赖引用校验；导入前展示结果和预览，用户确认后执行。合格条目进入缓冲区，不能直接成为有效知识点。依赖异常不得自动建立正式依赖；重复知识和冲突交用户裁决；不得自动覆盖、合并或删除已有知识。部分失败逐条展示，失败条目不得标成功。知识 JSON 可绕过大模型分析，但不能绕过结构校验、关联校验、用户确认和缓冲区管理。

### 12.3 DataExportJob（导出任务）

字段：`id`、`public_id`、`export_type`、`scope_snapshot` JSON、`format`、`status`、`storage_path`、`checksum`、`requested_at`、`completed_at`、`failure_reason`。

支持知识 JSON（知识点、依赖、来源及必要版本信息）、学习数据 CSV/JSON、配置 JSON、重要操作历史 CSV/JSON。普通导出是快照，不回写，也不等于完整备份；不支持格式不得静默转换或丢弃。

**重新上传修正边界（2026-12-15 D-10 批准）**：导出文件仅是快照、不构成回写通道；外部修改只能通过重新上传路径影响系统：优先匹配并更新原条目、匹配不确定时由用户选择目标条目、更新后重新分析受影响知识点和依赖（新增依赖仍须用户确认）、实质知识变化不得沿用旧掌握度且旧评估保留、学习计划只提出受影响范围调整建议并经用户确认才更新正式计划。**优先复用 `OriginalFile`、`AnalysisTask`、`ParsingArtifact`、`KnowledgeEntry`、`KnowledgePoint`、`KnowledgeVersion`、`KnowledgeSourceLink` 等既有实体；匹配算法与持久化关联细节现有资料不足以唯一确定，保留为设计细节，不在本轮编造算法参数或新增字段。**

---

## 13. 认证与会话数据域

> spec 定义单用户所有者账户、TOTP 双因素和会话管理。单用户不等于公网免认证；不建立复杂多角色/多租户授权体系。

### 13.1 OwnerAccount

字段：`id`、`username`、`password_hash`、`password_changed_at`、`totp_enabled`、`totp_secret_ciphertext`、`totp_secret_key_group_id` NULL FK、`totp_secret_key_version_id` NULL FK、`totp_confirmed_at`、`created_at`、`updated_at`。

单一所有者账户唯一。密码只存强哈希；TOTP 秘钥加密保存；密码、验证码和秘钥不得进入审计或普通日志。

**密钥关联**：`totp_secret_key_group_id` → KeyGroup.id，`totp_secret_key_version_id` → KeyVersion.id；组合外键 `(totp_secret_key_version_id, totp_secret_key_group_id) → KeyVersion(id, key_group_id)`；`CHECK (totp_secret_ciphertext IS NULL OR totp_secret_key_version_id IS NOT NULL)`。TOTP 秘钥必须归属账户凭据域密钥组，**不得与备份域或 AI 凭据域共用密钥组**，以便账户恢复/重置时可独立迁移或销毁（见 11.4）。

### 13.2 AuthSession

字段：`id`、`public_id`、`session_token_hash`、`created_at`、`last_seen_at`、`expires_at`、`revoked_at`、`revocation_reason`、`client_fingerprint_hash`、`ip_metadata_redacted`。

只存会话令牌哈希，不存可直接使用的明文 token。会话绝对有效期、空闲超时、并发会话限制和登录限速具体数值待安全验证，不在数据库设计中虚构。认证服务异常时拒绝未认证访问。

### 13.3 AuthEvent

字段：`id`、`event_type`、`result_status`、`failure_category`、`occurred_at`、`session_id` NULL FK、`metadata_redacted` JSON。只记录必要脱敏事实，不保存密码、验证码或完整认证头。

### 13.4 RecoveryCode

若认证恢复规范启用恢复码，保存单向哈希、使用状态和使用时间；恢复码明文只在生成时一次性展示，不回存。恢复流程、TOTP 失效/重置和恢复演练按 spec 第 4 章及 13.3.10 实测门槛执行。

---

## 14. 查询模式与索引

### 14.1 六类核心查询场景

| 场景 | 过滤条件 | 默认排序 | 关键索引 |
|---|---|---|---|
| 学习工作台 | 日期、任务状态、待复习/待处理 | 今日任务顺序 | LearningTask(plan_version_id, task_date, task_order, id)；待处理表(status, created_at) |
| 知识检索 | 分支、生命周期、类型、掌握度 | 更新时间倒序 | KnowledgeEntry(branch_id, updated_at, id)；KnowledgePoint(entry_id, lifecycle_status, updated_at) |
| 依赖查询 | 前置/后续 ID、状态、方向 | 创建时间倒序 | KnowledgeDependency(prerequisite_knowledge_point_id, status, created_at, id)；KnowledgeDependency(dependent_knowledge_point_id, status, created_at, id) |
| 评估历史 | 知识点、证据类型、时间 | 评估时间倒序 | AssessmentRecord(knowledge_point_id, assessed_at, id)；AssessmentEvidence(knowledge_point_id, evidence_type, evidence_time, id) |
| 资料中心 | 上传时间、处理状态、文件 | 上传时间倒序 | OriginalFile(uploaded_at, id)；AnalysisTask(task_status, created_at, id) |
| 模型用量 | 日期、模型、用途 | 调用时间倒序 | AIInvocation(model_config_id, created_at, id)；AIInvocation(purpose_code, created_at, id) |

### 14.2 其他索引

- 所有外键列建立可用索引；复合索引按左前缀原则设计。
- `AIQuotaLedger(policy_id, period_start, occurred_at)`：配额周期结算。
- `AIInvocationMetric(invocation_id, stage_code)`：调用阶段明细。
- `LearningTimeRecord(learning_task_id, recorded_at)`：实际耗时。
- `LearningReport(period_start, period_end, report_type, generated_at)`：报告查询。
- `QualityIssue(status, severity, last_detected_at)`：质量问题列表。
- `NotificationUserState(read_status, handled_status, updated_at)`：通知筛选。
- `AuditEvent(object_type, object_public_id, occurred_at)`：对象审计。
- `SystemLog(log_type, severity, occurred_at)`：运行日志。
- `DeletionTombstone(purge_status, purge_due_at)`：删除清理队列。
- `DataImportItem(import_job_id, item_status)`：逐条导入结果。
- `KnowledgeSourceLink(knowledge_point_id, verification_status)`、`(original_file_id, parsing_artifact_id)`。
- **组合外键目标唯一索引**：15.5 矩阵所列形如 `UNIQUE(id, 一致性列)` 的索引随各实体定义，是组合外键的必要条件（非额外查询优化），代价与容量复核见 15.5 说明。
- `ConfigRule UNIQUE(rule_code, scope_type, scope_key)`：规则作用域唯一，保证每条规则在每个作用域只有一行（含 `scope_id IS NULL` 的全局行）。
- `ConfigRuleVersion UNIQUE(rule_id, version_number)`：阈值等规则的版本号唯一。
- `KeyVersion(key_group_id, key_version)`、`KeyVersion(id, key_group_id)`：密钥版本唯一与组合外键目标。
- `KeyVersion(destruction_task_id)`：一个密钥版本只对应一个销毁任务（非空时唯一），同一版本重复触发销毁复用同一任务。
- `KeyVersion UNIQUE(key_group_id, active_flag)`：同组至多一个 `active` 版本（`active_flag` 生成列，非 active 时为 NULL 不参与唯一判定）。
- `KnowledgeEntry(branch_assignment_source, branch_assigned_at, id)`：按归类来源与时间筛选，用于指标 3 分母圈定（见 4.2）。
- `ContentAccessList(rule_version_id)`：按规则版本回查访问授权记录（含配对校验后的追溯）。
- `DataImportItem(import_job_id, source_item_key)`：导入逐条幂等。
- `AIInvocation(ai_task_id, idempotency_key)`：同任务幂等键查找（非唯一）。
- `AssessmentEvidence(source_attempt_id)`：测试证据防重复（非空时唯一）。
- `ContentAccessList(learning_task_id, content_unit_id)`：任务—内容单元访问记录唯一。

### 14.3 稳定分页与图查询

所有列表服务端分页。默认排序采用已确认规则；主排序不唯一时追加唯一主键 id。可评估游标分页以降低深分页开销。依赖图遍历须限制可配置深度、防环并去重节点。单次图谱渲染软上限 1,000 节点；超过时提示缩小范围/局部查看，不删除或静默截断数据库数据。

### 14.4 全文与 JSON 索引

标题、标签名等可评估 FULLTEXT；中文分词质量必须实测，不假定默认分词满足需求。JSON 不默认全量建索引，只为高频稳定路径建立生成列/函数索引。相似度聚类特征的存储介质与体量须单独验证，不将大型向量未经评估直接放入关系表。

---

## 15. 约束与事务边界

### 15.1 数据库约束

必须使用 PK、FK、UNIQUE、NOT NULL 和可由单行判定的 CHECK。CHECK 可约束数值范围、非负值和开始结束时间顺序。未确定参数不得设置臆造默认值。外键默认 RESTRICT/NO ACTION；禁止业务数据 ON DELETE CASCADE。

**唯一例外（2026-12-14 已裁决）**：`DependencyHistory.dependency_id → KnowledgeDependency.id` 使用 **`ON DELETE SET NULL`**（4.10）。理由：撤销依赖时当前行必须可删除，而历史必须独立存活；该列本身允许 NULL。此例外**仅限该外键**，不外推到任何其他外键，也不构成引入 `ON DELETE CASCADE` 的依据。新增任何 `SET NULL` 外键都必须单独裁决并在此登记，不得默认套用。

### 15.2 必须由事务化业务规则保证的约束

- 分支树最多五层且无父子循环；
- 依赖两端同分支、依赖图无环；
- 依赖确认/拒绝与当前关系及历史同步；
- 每道错题最多一个主要错因；
- **当前有效计划版本唯一（受控 active 指针，首期单用户、单计划上下文）**：`LearningPlanVersion` 全表至多一条 `status='active'`（`active_flag` 生成列 `TINYINT`，`IF(status='active',1,NULL)` STORED，非 active 为 NULL + 全表 `UNIQUE(active_flag)` 保证；不保证恰好存在一条，允许 0 条）；切换必须按 7.3 的顺序（锁行→校验→旧版 `active→superseded`→新版 `draft→active`），并发确认只允许一个成功，失败整体回滚并保持原有效版本；未来多计划上下文需重新裁决；
- 每日任务分配总时长不超过用户预算；
- 内容访问清单与具体任务一致（知识点一致由 4.7 组合外键保证，以下为数据库无法表达的部分）；
- **掌握度阈值解析唯一性**：同一知识点的阈值只能来自「其分支行当前生效版本」或「全局行当前生效版本」二者之一，继承关系明确，不得出现空值、0 或应用层硬编码回落；
- **同一规则同一时刻只有一个生效版本**：`ConfigRuleVersion` 的 `effective_from/effective_to` 区间不得重叠，切换 `current_version_id` 必须与新增版本同一事务；
- **临时学习通道开放条件**：仅当内容单元独立学习判定为 `independent`、且不直接依赖待评估前置知识、且未绕过任何已生效硬依赖时才允许写入开放态；
- **内容访问写入与受限执行标记同事务**：写入 ContentAccessList 与任务 `execution_marker` 必须原子完成，且不得同时写入 `task_status = 已完成` 或更新 `KnowledgeMastery`；
- **阈值版本与阈值快照配对**：`threshold_decision = applied` 时 `rule_version_id` 与 `threshold_percent_snapshot` 必须同时存在且快照等于该版本取值；非 applied 时两者必须同时为空；引用版本必须属于掌握度阈值规则（4.7 第 1～4 条）；
- **密钥版本销毁前置**：销毁前必须完成「指针已切换 + `retired` 状态 + 保留数据已迁移（`completed` 或经核验的 `none`）+ 引用清点为零 + 备份与衍生数据已清理 + 回收站可恢复对象已排除 + 不可恢复性验证通过 + 最终复核无新增引用」八项检查；**不得因单个对象删除或轮换完成即销毁共享密钥版本**（11.4.1）；
- **状态流转与迁移解耦**：`active → rotating → retired → destroy_pending → destroyed` 不得跳级；`retired` 允许迁移仍为 `pending`/`in_progress`；未完成迁移（`pending`/`in_progress`/`failed`）不得进入 `destroy_pending`/`destroyed`（11.4、11.4.1）；
- **迁移核验配对**：`migration_status ∈ {completed, none}` 时 `migration_verified_at` 与 `migration_verified_basis` 必须非空且依据非空白；其余状态两字段必须为空；历史核验由 `AuditEvent` 保留，不得依赖本表留下过期值；`none` 不得由「无迁移记录」推定（11.4）；
- **轮换顺序**：同一事务内按「锁组与旧版本→校验新版本→旧版 active→rotating→新版 rotating→active→指针切换→旧版 retired→提交」执行；**先降级旧版本再激活新版本**；`UNIQUE(key_group_id, active_flag)` 与行锁共同保证一组一 active；失败整体回滚；
- **组级状态为派生值**：`KeyGroup.migration_status` 必须按 11.4 汇总规则由版本级刷新，不得手工写入与版本级矛盾的 `completed`；`KeyGroup.key_version` 必须指向组内 `status = 'active'` 的版本，同组同一时刻最多一个 active；
- **销毁并发防护**：`destroy_pending` 的写入必须与最终引用清点同一事务并锁定版本行与组行；状态推进期间不得允许向该版本写入新的密文引用，发现新增引用须回退至 `retired`；
- **外部销毁结果收敛**：`destroy_pending` 之后的回退或收敛必须以 11.4.2 的 `D`/`P`/`U` 结果分类为依据；`U` 不得回退也不得置 `destroyed`；`D` 必须补偿收敛到 `destroyed`（即使原数据库事务已回滚），且**必须收敛同一条 `KeyVersion` 记录，不得新建记录代替**；记录缺失/备份恢复场景走独立对账，不得假定密钥存在或已销毁；
- **KEK 轮换的共同安全目标**：任一历史 DEK 包在任何时刻都必须能被至少一个可用 KEK 解开（T1）；旧 KEK 存在未解除的必要解密依赖时不得销毁（T2）。达成手段按方案区分——A 由 KMS 透明解包与旧版本保留承担，B 由应用层逐包重新包装承担；`KeyGroup.key_reference` 更新不等于旧 KEK 可删除（11.4.3）；
- **归档/回收站/彻底删除/版本销毁四阶段不得混淆**：归档与回收站期间不得清除恢复所需密文或密钥引用，版本销毁不得由对象级墓碑直接触发（11.4.1、11.5、11.6）；
- **密钥域隔离与销毁覆盖**：同一密钥组只属于一个删除域；删除墓碑对应删除域的全部密钥版本均须产生销毁任务，未通过不可恢复性验证不得标记完成；
- **重试不产生重复业务对象、重复证据或重复计费**：AI 调用重试、导入重试、备份与清理重试均须保持幂等，同时不阻止合法重试；
- 并发 Token 额度预留不穿透；
- 删除前依赖逐条处理；
- 回收站恢复与待执行清理互斥；
- 删除墓碑覆盖全部备份层级；
- 报告与指标行原子完成；
- 导入逐条结果与对象创建事务一致。

### 15.3 关键事务边界

| 操作 | 建议原子事务范围 |
|---|---|
| 创建知识点 | 条目/知识点、首个 KnowledgeVersion、来源链接、审计事件 |
| 确认依赖 | 同分支/无环校验→更新当前依赖→写 DependencyHistory→记录影响分析 |
| 提交评估 | 新增证据→新增 AssessmentRecord→更新 KnowledgeMastery→写审计/事件 |
| 题目作答 | 固化题目版本→新增 AssessmentAttempt→错题/错因→测试证据 |
| 确认计划调整 | 锁当前 active 行→校验新版本完整（非 failed、快照齐全）→旧版 `active→superseded`→新版 `draft→active`→写审计事件；提交后全表 `active` 行数 = 1，失败整体回滚（见 7.3） |
| 学习时间记录 | 新增记录→重叠检查→更新可用于校准的样本集 |
| 临时学习通道开放 | 解析阈值规则版本→校验已生效硬依赖与内容独立学习判定→写 ContentAccessList→任务置受限执行→审计事件 |
| 掌握度阈值变更 | 新增 ConfigRuleVersion→切换 current_version_id→记录 change_reason/impact_snapshot→提示受影响计划（不自动改计划、不重算历史） |
| 密钥轮换 | **严格按 11.4 约束 2 的七步执行，本节不另立顺序**：①锁 `KeyGroup` 与旧 `KeyVersion`→②校验新版本已创建且通过可用性检查（不通过则不降级旧版本）→③旧版 `active → rotating`（**先降级**）→④新版 `rotating → active`（**后激活**）→⑤`KeyGroup.key_version` 指向新版本→⑥旧版置 `retired`（切换窗口结束）→⑦提交。状态变更与指针切换在同一事务；提交后该组 `active` 版本数 = 1；失败整体回滚；旧版本在 `rotating`/`retired` 期间仍可解密存量数据，迁移可在两阶段分期进行、不阻塞轮换完成 |
| 密钥版本销毁（库内阶段） | 八项前置核验→锁 `KeyVersion` 与 `KeyGroup` 行做最终清点→置 `destroy_pending` 并创建 `CleanupTask(key_destruction)`（幂等键与证据字段）→提交后才调用外部销毁 |
| 外部销毁结果收敛（补偿阶段） | 依 11.4.2 分类：`D`→收敛 `destroyed` 并写外部证据（即使前序事务已回滚）；`P`→回退 `retired`、保留失败任务与证据、作废清点；`U`→保持 `destroy_pending`、登记复核与告警。对象删除不得直接触发版本销毁 |
| Token 请求 | 多层额度原子预留→创建调用→真实用量结算/释放差额→写账本 |
| 撤销依赖（2026-12-14 已裁决，**`plan.md` Q-06 候选 A**；与本文 21.3 Q-6 非同一编号体系） | ① 校验当前 `KnowledgeDependency` 存在且状态符合撤销要求 → ② 同一事务内追加 `revoked` 历史（两端 `public_id`、`before_snapshot`、`actor`、`decision_reason`、`occurred_at`）→ ③ 删除当前 `KnowledgeDependency` 行 → ④ 由外键 `ON DELETE SET NULL` **自动**将相关 `DependencyHistory.dependency_id` 置 NULL → ⑤ 提交。**应用层不得额外执行 `UPDATE DependencyHistory SET dependency_id = NULL`**（否则无法验证外键生效）；失败整体回滚，不得只写历史不删当前行、也不得只删当前行不写历史 |
| Owner 人工核查未知结果调用 | 校验 Owner 权限与调用处于待核查条件→按结论分支 A/B/C/D 更新 `AIInvocation.status` 与 `usage_truth_status`→（A）写/更新 `AIUsageRecord` 并幂等 `settle`；（B）幂等 `release`；（C）不释放、待证据后 `adjust`；（D）不改状态不释放→写 `AuditEvent`（核查前后状态、结论、证据引用、账本结果）→提交。**同一调用重复核查必须命中既有账本幂等键，不得重复结算或释放**；事务失败整体回滚，可幂等重放 |
| 报告生成 | 固定截止时间/口径→计算指标→写报告和指标→成功提交 |
| JSON 导入 | 先校验预览；用户确认后逐条事务写入缓冲区并保存逐条结果 |
| 回收站恢复 | 校验期限/依赖/关联→取消未执行清理→恢复原归档态→纳入后续备份 |
| 彻底删除 | 校验回收站期限已满且恢复入口已关闭→依赖逐条处理/二次确认→墓碑→清理主存储/衍生/备份→验证不可恢复后完成对象级删除；**不在此事务内销毁共享密钥版本** |

### 15.4 幂等要求

上传接收/分析提交、AI 调用及重试、Token 预留/结算/释放、导入逐条创建、备份创建/清理、删除墓碑/清理任务、通知去重、同周期同口径报告重试必须具备幂等键或唯一业务约束。

#### 15.4.1 幂等键与唯一约束落实矩阵

| 实体 | 幂等键 / 唯一约束 | 作用范围 | 说明 |
|---|---|---|---|
| AITask | `UNIQUE(idempotency_key)` | 全表 | 防止同一业务任务因重复提交而重复创建；键含业务类型与业务对象命名空间 |
| AIInvocation | `UNIQUE(request_id)`；`idempotency_key` **不建唯一** | 每次实际调用 | 幂等键为业务任务快照，去重由 AITask 承担；重试必须新建调用记录并用 `retry_of_request_id` 追溯 |
| AnalysisTask | `UNIQUE(idempotency_key)` | 全表 | 上传接收/分析提交防重复 |
| AIQuotaLedger | `UNIQUE(idempotency_key)` | 全表 | 预留/结算/释放/调整防重复记账 |
| BackupRecord | `UNIQUE(idempotency_key)` | 全表 | 同一调度窗口或同一用户请求重复触发时不重复创建备份 |
| CleanupTask | `UNIQUE(idempotency_key)` | 全表 | 清理与密钥销毁任务防重复 |
| DataImportJob | `UNIQUE(idempotency_key)` | 全表 | 用户重复确认导入时不重复创建任务 |
| DataImportItem | `UNIQUE(import_job_id, source_item_key)` | 单次导入任务内 | 同一来源条目在单任务内只处理一次 |
| AssessmentEvidence | `UNIQUE(source_attempt_id)` | 非空时 | 同一次作答最多一条测试证据；非测试证据不受影响 |
| Notification | `UNIQUE(deduplication_key)` | 全表 | 同事件通知去重（`NotificationDeduplication` 同步唯一） |
| ConfigRule | `UNIQUE(rule_code, scope_type, scope_key)` | 每规则每作用域 | 掌握度阈值等规则不重复定义 |
| ConfigRuleVersion | `UNIQUE(rule_id, version_number)` | 每规则 | 版本号唯一 |
| LearningPlanVersion | 当前有效版本唯一 | 单用户、单计划上下文（全表） | **已裁决（2026-12-14，19.2 第 3 项）**：受控 active 指针，`active_flag` 生成列（`TINYINT`，`IF(status='active',1,NULL)` STORED，非 active 时 NULL）+ **全表唯一** `UNIQUE(active_flag)` + 切换事务条件更新/行锁；保证全表至多一条 active（不单独保证恰好一条）；不预置 `plan_id`/`plan_context_id`；未来多计划上下文需重新裁决（见 7.3、15.2） |

使用原则：幂等约束只阻止「重复创建业务对象 / 重复计费 / 重复生成证据」，**不得因幂等校验拒绝合法重试**；重试必须产生新的可追溯记录（调用、尝试或清理批次），并在同一业务任务下保持上游幂等键。

### 15.5 跨实体关联一致性约束矩阵

本节处理「多个外键分别有效、但组合起来不符合业务关系」的情况。优先使用组合外键把不变量下推到数据库；组合外键无法表达的部分列在矩阵末列，并同步登记于 15.2。

| 关联 | 必须成立的不变量 | 实现方式 |
|---|---|---|
| LearningTask → DailyTaskGroup | `plan_version_id` 与所属每日任务组一致；`task_date` 与每日任务组日期一致 | `FK (daily_task_group_id, plan_version_id, task_date) → DailyTaskGroup(id, plan_version_id, task_date)`；目标键 `UNIQUE(id, plan_version_id, task_date)` |
| LearningTimeRecord → LearningTask | `learning_task_id`、`plan_version_id`、`knowledge_point_id` 与学习任务完全一致，不得跨计划版本或跨知识点 | `FK (learning_task_id, plan_version_id, knowledge_point_id) → LearningTask(id, plan_version_id, knowledge_point_id)`；目标键 `UNIQUE(id, plan_version_id, knowledge_point_id)` |
| AssessmentAttempt → AssessmentQuestionVersion | `question_version_id` 必须属于当前 `question_id` | `FK (question_version_id, question_id) → AssessmentQuestionVersion(id, question_id)`；目标键 `UNIQUE(id, question_id)` |
| AssessmentAttempt → AssessmentQuestion | `knowledge_point_id` 与题目所属知识点一致 | `FK (question_id, knowledge_point_id) → AssessmentQuestion(id, knowledge_point_id)`；目标键 `UNIQUE(id, knowledge_point_id)` |
| ContentAccessList → LearningTask / ContentUnit | 任务关联的知识点必须与内容单元所属知识点一致 | 两个组合外键（见 4.7）；目标键 `LearningTask UNIQUE(id, knowledge_point_id)`、`ContentUnit UNIQUE(id, knowledge_point_id)` |
| AssessmentEvidence → AssessmentRecord | 证据知识点与所属评估记录一致 | `FK (assessment_record_id, knowledge_point_id) → AssessmentRecord(id, knowledge_point_id)`；目标键 `AssessmentRecord UNIQUE(id, knowledge_point_id)`；`assessment_record_id` 为 NULL 时不校验 |
| WrongAnswerRecord → AssessmentAttempt | 错题知识点与作答一致 | `FK (assessment_attempt_id, knowledge_point_id) → AssessmentAttempt(id, knowledge_point_id)`；目标键 `AssessmentAttempt UNIQUE(id, knowledge_point_id)` |
| ParsingArtifact → AnalysisTask / OriginalFile | 解析产物与其分析任务指向同一原始文件 | `FK (analysis_task_id, original_file_id) → AnalysisTask(id, original_file_id)`；目标键 `UNIQUE(id, original_file_id)`；`UNIQUE(original_file_id, version_number)` 保持 |
| KnowledgeSourceLink → ParsingArtifact / OriginalFile | 引用的解析产物属于同一原始文件 | `FK (parsing_artifact_id, original_file_id) → ParsingArtifact(id, original_file_id)`；目标键 `UNIQUE(id, original_file_id)` |
| AIInvocation → AIModelPriceVersion | 价格版本属于该模型配置 | `FK (price_version_id, model_config_id) → AIModelPriceVersion(id, model_config_id)`；目标键 `UNIQUE(id, model_config_id)` |
| 加密列 → KeyVersion / KeyGroup | 密钥版本属于该密钥组 | 见 9.1、11.3、13.1；目标键 `KeyVersion UNIQUE(id, key_group_id)` |
| ConfigRule → ConfigRuleVersion | 当前生效版本属于该规则 | 见 10.2；目标键 `ConfigRuleVersion UNIQUE(id, rule_id)` |

**说明**

1. 组合外键要求父表存在与子表引用列顺序等价的唯一索引（形如 `(id, 一致性列)`）。这些索引是外键目标的必要条件，不是额外查询优化；其为二级索引，会带来写入放大与存储开销，须在 19.2 第 9 项容量评估中一并复核，**但不得因此取消一致性措施**：若实测认为成本不可接受，只能将该组合降级为 15.2 的显式事务校验，不能两者都不做。
2. 已由组合外键覆盖的不变量不在 15.2 重复登记；15.2 只保留数据库无法表达的规则（区间不重叠、跨行聚合、并发切换、图无环、条件组合判定等）。
3. 其余含多个关联字段的实体（如 LearningReadiness、LearningPriority、AssessmentRecord 的知识版本关联）只保存判定快照或结果，不回写其他实体的权威关联值，因此不复制此类组合约束。

---

## 16. 删除与保留策略矩阵

| 对象 | 普通删除 | 回收站 | 彻底删除/保留 |
|---|---|---|---|
| KnowledgeEntry/KnowledgePoint | 默认归档 | 用户明确移入后 30 天可恢复，恢复回归归档 | 依赖逐条处理；清理主存储、衍生、备份、密钥和恢复路径后才完成 |
| KnowledgeVersion | 随所属知识点治理，不因版本切换删除 | 遵循所属对象删除策略 | 用户彻底删除规则优先于一般历史保留 |
| AssessmentEvidence/Record | 新评估不得覆盖 | 随所属对象删除流程 | 清理正文；必要脱敏审计可保留 |
| OriginalFile/ParsingArtifact | 删除前展示衍生影响 | 按资料对象 30 天规则 | 清理解析产物、临时文件及明确属于该资料的衍生对象；保留其他来源关系 |
| AuditEvent | 不提供普通删除 | 不适用 | 永久保留必要脱敏事实，不保留应销毁正文 |
| SystemLog | 按日志保留期 | 不适用 | 默认 180 天清理 |
| Backup copy | 按轮转 | 墓碑标记待清理对象 | 删除数据在所有备份层级最多残留 30 天 |
| AIModelConfig | 禁用/解除映射后删除配置 | 不适用 | 不删除历史调用、Token、费用和知识；密钥独立治理 |
| KeyVersion（密钥版本） | 不适用“删除”，只有状态推进 | 不适用 | 仅按 11.4.1 八项前置进入 `destroy_pending`，按 11.4.2 收敛为 `destroyed`；对象删除不触发版本销毁，版本销毁完成不等同对象删除完成 |

**四阶段口径（与 11.4.1、11.5、11.6 一致）**：归档≠删除；回收站 30 天内主存储保留恢复能力、不得清除密文与密钥引用；彻底删除仅处理对象自身数据，且须满 30 天并关闭恢复入口；密钥版本销毁为版本级操作，以该版本整体引用清零为前提。对象级删除完成（`purge_status`）与版本级销毁完成（`KeyVersion.status = destroyed`）分别记录。

---

## 17. 数据规模、性能与实测边界

spec 已定义软上限：元数据层 50,000 条目；知识点检索层 50,000～100,000 知识点；图谱单次渲染 1,000 节点。超过软上限不得删除或静默截断；采用分页、分批、局部图谱并记录性能告警。软上限不等于已验证性能承诺。

不得在本设计中虚构：可信度算法/最低阈值、证据有效期、目标相关度聚合公式、质量检测阈值、耗时异常值阈值、上传大小/并发/队列容量、模型 SLA、数据库连接池/缓冲池/分区参数、中文全文检索效果及部署性能结果。相关数值须经配置、验证或实测确定。

---

## 18. 需求追溯矩阵

本表为**数据库实体域的需求追溯索引**，用于从实体出发定位其需求依据；**不替代** spec 第 14 章的完整 SCN/REQ/AC/BI/TBD 双向追溯矩阵，也不得被理解为对需求条文的重新解释或替代。

填写口径：

1. 只登记**可在 spec 中直接查证**的需求条文（REQ / AC / BI / TBD / NFR / SYS / SCN）；无法从 spec 确认的关联**不填写、不推断**，需要时标注「待确认」。
2. 同一实体可对应多个需求，本表列**主要依据**；逐条映射与覆盖统计一律以 spec 第 14 章为准。
3. 数据域与实体的划分属于物理建模，不改变 spec 的业务归属定义。

| 数据域/实体 | 主要追溯依据 |
|---|---|
| KnowledgeBranch、KnowledgeEntry、KnowledgePoint、KnowledgeTag、EntryTagLink | SCN-01～SCN-03；REQ-02、REQ-05、REQ-08～REQ-14、REQ-23～REQ-25、REQ-28、REQ-94、REQ-95；BI-01、BI-02、BI-05、BI-43 |
| ContentUnit、ContentAccessList、ContentUnitHistory | REQ-148、REQ-149、REQ-157；BI-89～BI-91；AC-203～AC-210、AC-223～AC-224 |
| KnowledgeDependency、DependencyHistory、DependencyReview | SCN-06；REQ-17、REQ-26、REQ-30、REQ-51～REQ-65、REQ-113、REQ-151；BI-03、BI-04、BI-10、BI-18、BI-20、BI-52、BI-62、BI-93、BI-94 |
| ClusterRecord、ClusterMember、BranchProposal | REQ-06～REQ-09、REQ-156；BI-06、BI-11、BI-12、BI-92、BI-99；AC-07～AC-10、AC-220～AC-222 |
| OriginalFile、AnalysisTask、ParsingArtifact、KnowledgeSourceLink | SCN-01；REQ-01～REQ-04、REQ-27、REQ-90、REQ-91、REQ-92、REQ-93、REQ-107、REQ-108、REQ-112、REQ-114、REQ-156；AC-01～AC-04、AC-200、AC-220～AC-222 |
| KnowledgeVersion、KnowledgeMastery、AssessmentRecord、AssessmentEvidence | REQ-42～REQ-50、REQ-60～REQ-62、REQ-83、REQ-84、REQ-109；BI-16、BI-17、BI-23、BI-55、BI-56、BI-59 |
| EvidenceValidityPolicy、EvidenceReview、EvidenceReviewHistory | REQ-61、REQ-155；BI-95；AC-225～AC-227 |
| AssessmentQuestion、AssessmentQuestionVersion、AssessmentAttempt、WrongAnswer* | REQ-36、REQ-43、REQ-69～REQ-72；BI-24；TBD-29、TBD-33 |
| LearningGoal、LearningGoalLink、LearningGoalHistory | SCN-11；REQ-15、REQ-67；AC-145～AC-148；TBD-32 |
| LearningPlanVersion、DailyTaskGroup、LearningTask、TaskStatusHistory | SCN-04、SCN-05；REQ-15～REQ-22、REQ-29～REQ-41、REQ-51～REQ-59、REQ-66、REQ-68、REQ-96、REQ-97、REQ-115、REQ-149～REQ-152；BI-08、BI-15、BI-22、BI-97、BI-98 |
| LearningTimeRecord、LearningTimeEstimate*、LearningTimeCalibration | REQ-33、REQ-35、REQ-79～REQ-82；TBD-35；AC-57～AC-58、AC-139～AC-144 |
| LearningReadiness、LearningPriority、AdaptationProposal | REQ-30～REQ-34、REQ-39～REQ-41、REQ-51～REQ-59；TBD-18、TBD-24、TBD-32 |
| LearningReport、LearningReportMetric | SCN-13；REQ-73～REQ-75、REQ-119、REQ-152；TBD-51；六项成功指标口径见 spec 2.4.1，指标 5 的状态计入规则另见 8.4.3 |
| QualityScan、QualityIssue、QualityIssueHistory | SCN-14；REQ-76～REQ-78；TBD-34 |
| AIModelConfig、AIInvocation、AIQuota*、AIModelPriceVersion、AIInvocationMetric、AIBenchmarkRecord | spec 7.2.4、7.2.8、7.2.10；REQ-98～REQ-106、REQ-127～REQ-134、REQ-136、REQ-138、REQ-140～REQ-143；BI-71（重试幂等）；NFR-13～NFR-25、NFR-34～NFR-35；SYS-01～SYS-04；TBD-48、TBD-59～TBD-64 |
| SystemConfig*、ConfigRule*、ConfigRuleVersion、DashboardPreference、UserPreference、InitializationProgress、Notification* | spec 7.2.7；**掌握度阈值规则另见 spec 7.3.2、REQ-31、REQ-52、NFR-08、BI-19、TBD-23、AC-33、AC-99**；REQ-115、REQ-120～REQ-122、REQ-125、REQ-147、REQ-154；SYS-08；TBD-52～TBD-58 |
| AuditEvent、SystemLog、Backup*、KeyGroup、KeyVersion、DeletionTombstone、CleanupTask | SCN-16；REQ-85～REQ-88、REQ-110、REQ-111、REQ-112、REQ-124、REQ-134、REQ-137、REQ-144～REQ-146、REQ-150；BI-86、BI-87；NFR-05、NFR-09、NFR-10、NFR-26、NFR-30、NFR-36～NFR-37；SYS-05～SYS-07 |
| DataImportJob、DataImportItem、DataExportJob | REQ-123；NFR-32；TBD-56；AC-158～AC-164 |
| OwnerAccount、AuthSession、AuthEvent、RecoveryCode | spec 第 4 章；REQ-126、REQ-135、REQ-153；NFR-28～NFR-29；AC-185～AC-192、AC-202 |

具体逐条映射以 spec 第 14 章为准；本表不自行更改需求追溯关系。

**不对应独立数据实体的 REQ（交付形态、性能或部署约束）**：REQ-89（以 Web 应用交付）、REQ-116～REQ-118（普通页面／检索／图谱渲染性能）、REQ-139（联网访问能力）属于交付与运行时约束，由 spec 第 9、13 章与部署实测门槛承载，**数据库不为其单独建表**；表中不虚列实体以追求覆盖率。REQ-111（后台任务不阻塞主界面、状态跟踪与失败/重试处理）由 AnalysisTask、BackupRecord、CleanupTask 的状态字段跨域共同承载。

**六项成功指标的承载与口径（与 spec 2.4.1、8.4.3 对齐）**

| 指标 | 分母（spec 2.4.1） | 数据库承载 | 口径约束 |
|--:|---|---|---|
| 1 有效内容解析成功率 | 成功进入分析队列的有效上传次数 | `AnalysisTask`（入队一条，`task_status`/`processing_stage` 记录阶段）+ `ParsingArtifact` 结构校验结果 + `OriginalFile`（原始上传记录） | **分母只在“通过服务端校验并成功进入分析队列”时计入**：未通过校验、格式不符、超限、校验失败而在入队前被拒绝或取消的**不计入**；**已进入队列后才取消的仍计入分母**（该次上传已是有效上传，取消不改写这一事实）。取消阶段通过 `AnalysisTask.task_status`（含已取消）与 `processing_stage`、`started_at`/`completed_at` 追溯；重试再次入队每次计入 |
| 2 知识点抽取可用率 | 抽查知识点数（等距抽样≤30，同一知识点最多 1 次） | `LearningReportMetric.data_scope_snapshot`（抽样清单、抽取时间、原始标识）+ `sample_count` | 抽样清单须在核验前写入且不可变，**不得观察结果后重抽或替换**（见 21.3 Q-8 限制） |
| 3 自动归类正确率 | 具备明确归类条件的**自动归类**条目数 | `KnowledgeEntry.branch_id` + `branch_assignment_source` + `branch_assigned_at`（已裁决 2026-12-14）+ `ClusterRecord`/`ClusterMember`（判定来源）+ 报告快照逐条核验结论 | 仅 `cluster_auto`（及未改动结论的 `cluster_accepted`）进入统计；`user_manual`/`cluster_adjusted` 不计入；来源为 NULL/`unknown` 的历史条目单列并从自动归类分母排除；「无法判定」条目不计入分母；纳入后无论对错均须计入 |
| 4 知识录入时间节省率 | 人工基准耗时（同一执行者、同范围、同边界） | 系统侧 `AnalysisTask.started_at/completed_at`；人工基准为外部计时记录 | 人工计时无实体承载，属外部证据；指标值只存 `LearningReportMetric` |
| 5 有效学习计划完成率 | 原计划任务总数 − 取消 − 跳过 | `LearningTask.task_status`（六态）+ `TaskStatusHistory` | **以 8.4.3 状态统计表为唯一权威**；受限执行/阶段性完成/延期/跳过/取消/到期未完成不计入分子 |
| 6 知识掌握度有效提升率 | 具备有效且可比较的前后测评证据的知识点数 | `AssessmentRecord`（前后测）+ `KnowledgeMastery` + `EvidenceValidityPolicy` | 按 8.2.3 五级区间比较，后测较前测至少升一级；**只描述可测量的提升，不得归因于系统单独导致**（2.4.3 第 4 条） |

**本次修订说明（2026-12-12，定向修正，未改动物理设计）**

| 实体域 | 修正内容 |
|---|---|
| LearningGoal / LearningGoalLink / LearningGoalHistory | 原「REQ-145～REQ-148」实为密钥保护、30 天清理、配置版本与临时学习通道需求，属**错误映射**；已更正为 **REQ-15、REQ-67**。AC-145～AC-148 与 TBD-32 经核对正确，保留 |
| AI 模型域 | 原「REQ-89～REQ-107」混入上传、标签、Todo 与知识治理需求；已收窄为 **REQ-98～REQ-106、REQ-127～REQ-134、REQ-136、REQ-138、REQ-140～REQ-143** |
| 质量检测 | 原「TBD-52」（规则优先级）属**错误引用**；更正为 **TBD-34**（五类质量检测） |
| 配置与通知域 | 原「REQ-135～REQ-147、REQ-153」混入部署、密钥、备份与认证需求；已收窄为 **REQ-120～REQ-122、REQ-125、REQ-147、REQ-154**；TBD-51 更正为 **TBD-52～TBD-58** |
| 审计/备份/删除域 | 原「REQ-83～REQ-88、REQ-109～REQ-120、REQ-136～REQ-139」范围过宽；已收窄为 **REQ-85～REQ-88、REQ-110、REQ-111、REQ-134、REQ-137、REQ-144～REQ-146、REQ-150**（REQ-83 归入知识版本域） |
| 导入导出 | 原「REQ-122～REQ-126、REQ-135」属**错误映射**；更正为 **REQ-123** |
| 认证与会话 | 补充核心需求 **REQ-153**（所有者账户、密码、TOTP、限速、会话与恢复） |
| 补充遗漏 | 条目与知识点补 REQ-02、REQ-28；标签补 REQ-94、REQ-95；依赖补 REQ-113；资料域补 REQ-90、REQ-91、REQ-92、REQ-93、REQ-107、REQ-112、REQ-114；知识版本补 REQ-83、REQ-109；计划任务补 REQ-66、REQ-68、REQ-96、REQ-97、REQ-115；优先级补 TBD-24；报告补 REQ-119、REQ-152；审计删除域补 REQ-124 |

以上修正均以 spec 需求条文原文为准；**未发现需要标注「待确认」的实体—需求关系**（各实体域均有可查证依据）。

**本次定向修订说明（2026-12-13，以 spec v0.9.7 为准，未改变已确认业务裁决）**

| 修订位置 | 内容 | 追溯依据 |
|---|---|---|
| 文首设计基线说明与 1.1 | **权威文件名已核实**：项目内实际冻结的规格文件为 `spec.md`（版本 0.9.7、2026-12-12 冻结、md5 `368dde90…`）；`spec-v0.9.7.md` 仅为更名前历史名，项目内无该文件。全文引用统一为 `spec.md`；原「未采纳项／待裁决」表述已随核实撤回 | spec 第 1 章元信息表、1.2 冻结声明、修订记录 0.9.7-m7、文件系统核实 |
| 4.7 ContentAccessList | 新增 `knowledge_point_id`、`access_mode`、`rule_version_id`；补充 `access_basis` 最小键集与临时通道开放条件 | spec 8.3.3、8.3.8、REQ-148、BI-89、AC-204、AC-205 |
| 10.2 / 10.2.1 | 落实掌握度阈值在 ConfigRule/ConfigRuleVersion 的全局与分支存储、作用域唯一、解析顺序与版本历史 | spec 7.3.2、REQ-31、NFR-08、BI-19、TBD-23、AC-33、AC-99 |
| 11.4 | 新增 KeyVersion；明确 API Key、TOTP 秘钥、备份数据与密钥组/版本的关联、轮换与销毁链路、删除域隔离 | spec 8.10.5～8.10.9、REQ-145、BI-86、第 6 章不变量第 13 条 |
| 15.5（新增） | 跨实体关联一致性矩阵：12 行约束、13 个组合外键 | spec 8.4.2、8.3.8、BI-71；物理建模建议 |
| 15.4 / 15.4.1（新增） | 幂等键与唯一约束落实矩阵；补齐 AITask、AIInvocation、DataImportItem、AssessmentEvidence、BackupRecord、DataImportJob、ConfigRule/ConfigRuleVersion | spec 7.2.10 第 3 条、BI-71、REQ-111、REQ-147 |
| 6.3 / 6.6 / 6.7 / 6.8 / 7.4 / 7.6 / 5.2 / 5.4 / 4.13 / 9.3 / 12.2 / 13.1 | 组合唯一键、组合外键与 CHECK 落位 | 见 15.5 矩阵 |
| 14.2 | 补录新增唯一索引与外键目标索引 | 与 15.5、15.4.1 一致 |

本次修订**未新增业务功能、未改变实体划分与既定物理选择、未填入任何待确定数值**；保留的待确定事项见 19.1、19.2 与 21.2。

---

## 19. 待验证项与实施前物理细化

### 19.1 不阻塞数据库结构基线的业务待验证项

- 可信度算法、最低可信度阈值和校准方式；
- 各证据类型有效期数值；
- 多目标相关程度聚合公式；
- 各类质量检测阈值；
- 预计耗时模型准确性、复杂度判定和异常值阈值；
- 上传大小、并发数、队列容量等资源限制；
- 模型性能基准及 SLA；
- 中文全文检索准确性。

数据库已为这些事项提供可承载结构，但不填入未经确认的值。

**结构承载对照（只确认"能否装下"，不填任何值）**

| 待验证参数 | 承载结构 | 说明 |
|---|---|---|
| 可信度算法与最低阈值 | `AssessmentRecord.confidence_value`、`confidence_status`、`algorithm_version`、`evidence_coverage` | 阈值与算法版本可随记录留存；最低阈值数值未定时不设默认值 |
| 各证据类型有效期 | `EvidenceValidityPolicy.validity_duration_seconds`（NULL 可空）、`policy_status` | 未定即保持 `undetermined`，不推定永久有效 |
| 多目标相关程度聚合公式 | `LearningGoalLink`（目标关联权重/相关度快照）、`LearningPriority` 的权重快照 | 公式未定则只保存输入与快照，不写入臆造系数 |
| 各类质量检测阈值 | `QualityScan.rule_version`、`QualityIssue.confidence`、`detection_basis` | 阈值随规则版本记录，不写入 DDL 默认值 |
| 预计耗时模型与异常值阈值 | `LearningTimeEstimate`、`LearningTimeEstimateHistory`、`LearningTimeCalibration` | 模型版本与校准样本可承载；系数与异常阈值待实测 |
| 上传大小/并发/队列容量 | `UploadResourcePolicy.max_file_size_bytes` 等（均 NULL 可空） | 未知时不虚构默认值，由部署实测填入 |
| 模型性能与 SLA | `AIBenchmarkRecord`、`AIInvocationMetric`、`AIModelPriceVersion` | 只记录实测与价格版本，不预设 SLA 数值 |
| 中文全文检索准确性 | 全文索引候选字段（见 14.4） | 效果须实测，不预设分词或召回指标 |

以上均为**实验/功能验收阶段**工作，不属于本次数据库结构缺陷；数据库结构不因这些数值未定而不成立。

### 19.2 实施前需进一步细化的物理细节（按关闭阶段分类）

**类别定义**

- **A（须项目所有者决定，部分阻塞定稿）**：决定实体是否出现或结构形态，无已确认裁决时必须先决。
- **B（基线可保留，DDL 或功能实现前关闭）**：不改变已确认实体关系，但影响建表脚本或实现正确性。
- **C（实测/上线阶段关闭）**：依赖真实负载与运行数据，不影响基线。

| # | 事项 | 当前设计状态 | 尚缺的决定/验证 | 影响实体结构 | 最晚关闭阶段 | 是否阻塞基线定稿 | 类别 |
|--:|---|---|---|:--:|---|:--:|:--:|
| 1 | UUID 版本与 `BINARY(16)` 编码/解码 | 双标识已定，`BINARY(16)` 列类型已定；**推荐 UUID v7**（按时间有序，减少索引碎片） | 固化字节序、编解码与读写统一规则 | 否（列类型不变） | **DDL 前** | 否（阻塞可建表定稿，不阻塞逻辑基线） | B |
| 2 | 枚举代码表、字段长度、排序规则、迁移策略 | 字段类型已定，词表未固化（见 21.3 Q-3） | 逐字段固化词表并与术语表对齐 | 否（词表不改列） | DDL 前 | 否 | B |
| 3 | 当前计划版本唯一性的物理实现 | **已裁决（2026-12-14）**：受控 active 指针；不新增上下文实体、不引入 `LearningPlan`/`plan_id`/`plan_context_id`，由 `LearningPlanVersion` 的 `active_flag` 生成列（`TINYINT`，`IF(status='active',1,NULL)` STORED）+ **全表唯一** `UNIQUE(active_flag)` 与切换事务保证全表至多一条 active（不保证恰好一条，允许 0 条）（见 7.3） | 无（已关闭）；未来多计划上下文需重新裁决 | 否（仅增生成列与唯一键，已落文） | 已关闭 | 否 | A→已关闭 |
| 4 | TOTP 恢复流程、恢复码、会话安全字段 | 字段骨架（`RecoveryCode`、`AuthSession`）已定 | 恢复流程与字段细化，安全评审 | 可能（补字段） | 功能实现前 | 否 | B |
| 5 | KMS / 操作系统安全存储适配 | 只存引用与元数据；接口能力未确认 | **是否具备销毁结果查询/审计核验能力**（11.4.2 的 `D/P/U` 判定依赖它） | 否（属部署能力登记） | 部署前 | 否（但影响 8.10.10 部署能力声明） | B |
| 6 | 聚类特征/向量的存储介质与版本化 | **已裁决（2026-12-14）**：首期接受现有轻量方案，不新增关系型向量载体表、不引入外部向量库，仅保留 `feature_version` 与 `input_snapshot` | 无（已关闭）；将来需向量检索时另行评估 | 否（不新增结构） | 已关闭 | 否 | A→已关闭 |
| 7 | 审计永久保留与正文销毁的字段级脱敏清单 | 原则已定（保留脱敏事实、不保留正文） | 逐字段核验清单 | 否 | 功能实现前 | 否 | B |
| 8 | 报告指标代码与 spec 2.4.1 六项指标逐项对齐（含指标 5 与 8.4.3 状态口径） | `LearningReportMetric.metric_code` 已存在，代码表未固化 | 逐项对齐并固化代码 | 否 | DDL 前 | 否 | B |
| 9 | 索引长度、执行计划、分区/归档策略、连接池参数 | 索引围绕六类查询设计，未做容量验证 | 真实负载与执行计划实测 | 否（参数调整，非结构） | 实测/上线前 | 否 | C |

**分类结论（2026-12-14 更新）**：原 A 类两项（第 3、6 项）**已由项目所有者裁决并落文，A 类清零**。剩余均属 B/C 类：第 1、2、8 项须在 **DDL 前**关闭，第 4、5、7 项在**功能实现/部署前**关闭，第 9 项在**实测/上线前**关闭。这些属于实施前置条件，**不是数据库逻辑设计缺陷**；**具体执行清单、验收标准与证据要求见 19.4 台账**。

**第 3 项（当前计划版本唯一性）：已裁决并落文**

- **业务边界（已确认，不得改写）**：① 用户确认计划调整方案后，系统创建新的正式计划版本；② 用户拒绝或暂缓调整方案时，当前有效计划版本保持不变；③ 同一计划上下文中，同一时刻最多只能存在一个当前有效版本；④ 版本切换必须由事务机制保证一致性。
- **裁决（2026-12-14）**：采用**受控 active 指针**。不新增独立计划上下文实体，**不引入 `LearningPlan`、`plan_id` 或 `plan_context_id`**；由 `LearningPlanVersion.active_flag`（生成列 `TINYINT`，`IF(status='active',1,NULL)` STORED，非 active 为 NULL）+ **全表唯一** `UNIQUE(active_flag)` 保证**全表至多一条 `active`（不保证恰好一条，允许 0 条）**，配合切换事务（锁行→校验→先降级旧版→再激活新版）与条件更新保证并发下也只有至多一条（详见 7.3）；未来多计划上下文需重新裁决。
- **取消的前置约束**：原“未确定前各实体不得假定 `plan_context_id` 存在”的约束**继续有效但已成结论**——本文所有实体均不包含该字段；将来若出现多计划上下文需求，须重新裁决并修订 spec/本文，不得静默扩表。

### 19.3 技术注意事项

- MySQL CHECK 不能替代复杂跨行校验；外键不能保证图无环。
- DATETIME 不携带时区，UTC 约定须由应用和连接配置共同保证。
- 默认排序规则不区分大小写/重音；需要区分的字段单独设置。
- MySQL FULLTEXT 中文检索效果须实测。
- 索引应依据实际执行计划、数据分布和读写比例复核，避免无依据堆叠。
- 历史快照不能成为删除正文的隐蔽副本；删除流程覆盖快照、导出文件、备份和衍生产物。

---


### 19.4 实施阶段待关闭事项台账（唯一执行清单）

> **边界声明**：第 1～18 章、第 20～21 章已确认的实体、字段、约束、索引、事务与业务裁决中，截至第九轮的设计基线属于**已冻结的数据库设计决策**；**第十轮（2026-12-14）对 4.10、9.4～9.6、11.1、15.1、15.3 的受控修改已落文，以及 2026-12-15 第二阶段修订（落实 D-02～D-14 批准，涉及 4.2、4.7、4.13、9.4、11.1、11.5、11.6、12.1、12.2、19.4、21.4 等）已落文，但均尚未完成重新定稿核验与签核，不自动获得冻结效力**。本节登记的是**实施阶段必须关闭的待办**，二者不得混淆。本节事项**不改变任何设计决策**，也不得在关闭过程中反向修改已确认结构；如关闭时发现结构确需调整，必须按 `AGENTS.md` 熔断流程先修订 `spec.md` 与本文，再实施。
>
> **编号规则**：`DDL-`（建表脚本前）、`IMP-`（功能实现前）、`DEP-`（部署前）、`TST-`（实测/上线前）、`PAR-`（业务参数待测）、`KEY-`（密钥侧实测，spec 8.10.12）、`GRP-`（密钥分组参数）。`tasks.md` 拆解任务时须逐条使用对应编号，保证任务与本表 1:1 可追溯。
>
> **通用验收规则**：本表任一项关闭都必须留下**可复核证据**（脚本输出、实测记录、评审结论、部署能力声明或演练报告），不得以"已确认""口头通过"代替；未关闭项不得写入 DDL 默认值、不得写成业务常量、不得对外宣称已验证。

#### 19.4.1 DDL 前关闭（建表脚本落地的直接前置）

| 编号 | 事项 | 当前状态 | 关闭阶段 | 验证/实施要求 | 验收标准 | 证据/交付物 | 依据 |
|---|---|---|---|---|---|---|---|
| DDL-01 | UUID v7 与 `BINARY(16)` 编解码 | **已关闭（2026-12-17）**：UUID v7 + 大端 `BINARY(16)` 编解码规范已固化，往返/跨表引用/导出表示测试通过（证据：`docs/uuid-binary16-convention.md`、`docs/evidence/m0/T007-uuid-codec.txt`）；原状态：双标识与列类型已定，版本推荐 UUID v7 | DDL 前 | 确定 UUID 版本（v7）、字节序、应用层编解码与读写统一规则；明确内部自增主键与外部稳定 UUID 的职责分工 | 同一 `public_id` 在写入、读取、跨表引用、导出与日志中表示一致；编解码可双向还原，无截断 | 编码规范 + 往返测试（round-trip）用例与结果 + 示例数据 | 3.1、3.2；19.2 #1 |
| DDL-02 | 字段物理规范（枚举/字符串长度、排序规则、索引字段顺序、迁移策略） | **已关闭（2026-12-17）**：字段物理字典、排序规则例外、索引顺序、迁移策略、Q-06 例外外键定义与清单已交付（证据：`docs/db-field-dictionary.md`、`docs/evidence/m0/T008-T012-schema-structure-summary.txt`、`docs/evidence/m0/T111-show-create-table.txt`）。原状态：枚举词表已按 21.4 固化（2026-12-15 D-02～D-07 七字段 + 2026-12-16 `AuditEvent.action_type`/`result_status`、`DeletionTombstone.backup_cleanup_status`、`KnowledgeSourceLink.locator_type`；`KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列、不阻塞 M0 建表，值域与聚合规则留待 M4/T121 前确认）；长度/排序/索引顺序/迁移策略待在 M0 固化；**含 4.10 的 `ON DELETE SET NULL` 例外外键（2026-12-14 已裁决）** | DDL 前 | 逐字段确定长度与排序规则（`utf8mb4_0900_ai_ci` 的例外字段须显式列出）；索引字段顺序与 14 章一致；给出迁移策略；**`DependencyHistory.dependency_id` 按 4.10 定义为可空 FK + `ON DELETE SET NULL`，并在字段字典中单列该例外**；**T012 前 T008 完成字段物理字典及 Q-06 例外外键设计定义（达到可进入基础迁移程度）；T012 后 T111 完成 Q-06 独立迁移及例外外键清单交付（T111 属后置交付，不阻塞 T012 启动）** | 字段字典与 21.4 词表逐项对应，无未定义枚举值；M4 待定来源核实字段以无 CHECK 的 `VARCHAR(32)` 落表；需要区分的字段单独设排序规则；索引顺序与 14 章声明一致；该例外外键的定义与 15.1 例外条款一致 | 字段字典 + 建表脚本评审记录 + Q-06 设计定义评审记录 + 例外外键清单（T111 后置交付）+ 枚举取值确认依据 | 3.2、3.3、4.10、14 章、15.1；19.2 #2；21.4 |
| DDL-03 | MySQL 8.0.43 约束能力核验 | **已关闭（2026-12-17）**：真实 MySQL 8.0.43 通用约束能力实测 15/15 通过，Q-06 外键行为实测通过（证据：`docs/evidence/m0/T009-difference-notes.md`、`docs/evidence/m0/T112-mysql-fk-behavior.md`）。原状态：未实测；本文多处依赖 CHECK、生成列与组合外键；**分阶段口径（2026-12-15）**：T012 前仅要求通用能力（T009）；Q-06 专项 `ON DELETE SET NULL` 实测（⑤）由 T112 在 T012 后完成 | DDL 前 | 用最小用例验证：① 引用 JSON 路径的生成列（如 `has_threshold_snapshot`）；② 含 `JSON_CONTAINS_PATH`/`TRIM` 的 CHECK；③ `UNIQUE` 对 NULL 的语义（如 `UNIQUE(active_flag)`、`UNIQUE(source_attempt_id)`）；④ 组合外键对所引用唯一键的左前缀要求；⑤ **`ON DELETE SET NULL`：删除父行后子行 `dependency_id` 自动置空、父行为 NULL 列时的行为、以及是否需额外索引（由 T112 在 T111 后/ T012 后验证，不作为 T012 启动前置）** | ①～④ 由 T009 在 T012 前验证且与本文假设一致，若某类不支持只能按 15.5 说明降级为 15.2 事务校验并回写，不得两者都不做；⑤ 必须在 MySQL 8.0.43 真实实例由 T112 验证（不得 H2/其他版本），结果不一致按 15.5 降级并回写；**T112 完成不等于 T012 前置未满足（非前置）** | T009 通用能力验证脚本 + 执行结果 + 差异说明；T112 的 Q-06 专项实测输出（版本号+脚本+结果，后置交付） | 15.1、15.5；4.7、4.10、11.4；2026-12-15 分阶段口径 |
| DDL-04 | 六项 `metric_code` 与 spec 2.4.1 逐项映射 | **已关闭（2026-12-17）**：六项代码 1:1 固化并落 `LearningReportMetric.metric_code` CHECK（证据：`docs/metric-code-mapping.md`、`docs/evidence/m0/T010-metric-code-check.txt`）；原状态：字段已存在，代码未固化 | DDL 前 | 六项指标逐项确定代码与定义：名称、统计范围、分子/分母、统计周期；指标 5 计入规则以 8.4.3 为唯一权威；指标 6 按 8.2.3 五级区间"至少升一级"且不作因果归因 | 6 个代码与定义表 1:1，无多余、无合并；报告快照可回溯当时口径；不修改 spec 的公式与达标线 | 映射表 + 评审结论 + 报告样例 | 18 章六项指标表；8.1；19.2 #8 |
| DDL-05 | 21.4 枚举词表落表 | **已关闭（2026-12-17）**：21.4 全部已确认字段落列定义与 CHECK，正反向数据验证通过；两项来源核实字段仅建无 CHECK 的 `VARCHAR(32)`（证据：`docs/controlled-vocabulary-alignment.md`、`docs/evidence/m0/T011-vocabulary-validation.txt`）。原状态：词表已固化（2026-12-15 D-02～D-07 七字段 + 2026-12-16 `AuditEvent.action_type`/`result_status`、`DeletionTombstone.backup_cleanup_status`、`KnowledgeSourceLink.locator_type`）；`KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列，值域/聚合规则留待 M4（`T121` 开工前）确认 | DDL 前 | 按 21.4 的真实字段名与已确认值域固化列定义与 CHECK；`KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 首批 DDL 仅建无 CHECK 的 `VARCHAR(32)` 列，待 M4 设计确认后补加约束；统一 `snake_case`；各实体状态边界独立，不建跨域通用状态字段 | 列定义/CHECK 与 21.4 完全一致；不含 spec 未定义状态；M4 待定来源核实字段未擅自写 CHECK；术语与 spec 术语表逐词对齐 | 代码表 + 列定义 + 对齐记录 | 21.4；21.3 Q-3；2026-12-15/16 裁决 |

#### 19.4.2 功能实现前关闭

| 编号 | 事项 | 当前状态 | 关闭阶段 | 验证/实施要求 | 验收标准 | 证据/交付物 | 依据 |
|---|---|---|---|---|---|---|---|
| IMP-01 | TOTP 恢复机制与恢复码 | `RecoveryCode`、`AuthSession` 字段骨架已定；流程未定 | 功能实现前 | 恢复码一次性、不可预测、只存强哈希；恢复过程须验证身份边界；恢复成功后原会话与失效凭据不可再用；全过程审计 | 恢复码不可重复使用、不可明文读取；绕过认证的路径不存在；恢复后旧会话立即失效 | 安全评审结论 + 恢复演练记录 | 13.1；REQ-153；AC-192；19.2 #4 |
| IMP-02 | 审计保留与正文销毁的字段级脱敏清单 | 原则已定（留脱敏事实、不留正文），清单未定 | 功能实现前 | 逐字段标注"长期保留 / 必须销毁 / 脱敏后可追溯"；覆盖归档、回收站、彻底删除、密钥销毁四阶段边界 | 抽样审计记录无正文残留且仍可定位对象；快照、导出、备份、衍生产物一并覆盖 | 字段级清单 + 抽样核查记录 | 11.1、11.5、16 章；19.2 #7 |
| IMP-03 | 指标 2/3 抽样快照流程约束 | 承载方式已裁决（报告快照 JSON），流程未验证 | 功能实现前 | 抽样清单必须在核验前写入且不可变；报告快照不随后续数据静默改写 | 可复核"未重抽/未替换"；报告中如实标注"快照无 FK 强制能力" | 流程说明 + 报告样本 | 18 章指标 2/3；21.3 Q-8 |
| IMP-04 | 归类来源历史数据处置 | `branch_assignment_source` 已裁决落地，历史数据未处理 | 功能实现前 | 历史条目来源不可还原时置 NULL/`unknown`；**不得伪造来源** | 历史条目在报告中单列并标注口径，不计入自动归类分母 | 处置脚本 + 统计口径说明 | 4.2；18 章指标 3；21.3 Q-10 |

#### 19.4.3 部署前关闭

| 编号 | 事项 | 当前状态 | 关闭阶段 | 验证/实施要求 | 验收标准 | 证据/交付物 | 依据 |
|---|---|---|---|---|---|---|---|
| DEP-01 | KMS 四项能力核实（别名、旧版本保留、透明历史解包、可核验轮换记录） | 方案 A 已裁决，能力未核实 | 部署前 | 在目标环境逐项验证 11.4.3 的四项前提 | 四项全部通过才可实施方案 A；缺任一项须改评方案 B 并另行裁决 | 部署能力声明 + 逐项验证记录 | 11.4.3；8.10.10；21.3 Q-9 |
| DEP-02 | **销毁结果查询与审计核验能力** | 未确认；直接决定 11.4.2 的 `D/P/U` 能否落地 | 部署前 | 确认 KMS 能提供可核验的"已销毁"证据（结果查询或操作审计） | **能给出可信证据才允许置 `destroyed`**；无法获得证据时，版本必须长期保持 `destroy_pending`、登记缺口并告警，**不得伪造销毁成功**，也不得绕过核验标记完成 | 能力验证记录 + 缺口登记（若适用） | 11.4.2；8.10.10；20.2 第 5 项 ③ |
| DEP-03 | KMS/OS 密钥库适配层 | 仅存引用与元数据，未适配 | 部署前 | 通过统一接口适配（OS 密钥库 / 本地加密密钥库 / 外部 KMS），业务模块不直接依赖厂商实现 | 更换实现不改 DEK/KEK 职责与分组规则；不支持的能力显式报错，不静默降级 | 适配层测试报告 | 11.4；8.10.11；19.2 #5 |
| DEP-04 | 部署能力声明登记（8.10.10 七项） | 未登记 | 部署前 | 初始化时登记：保护方式、持久化位置、恢复能力、轮换能力、销毁能力、外部依赖、无法满足的要求 | 七项全部登记且与实际实现一致；缺失项显式限制功能 | 初始化报告 | 8.10.10 |

#### 19.4.4 实测及上线前关闭

| 编号 | 事项 | 当前状态 | 关闭阶段 | 验证/实施要求 | 验收标准 | 证据/交付物 | 依据 |
|---|---|---|---|---|---|---|---|
| TST-01 | 索引长度与执行计划 | 索引按六类查询设计，未验证 | 实测/上线前 | 用真实数据量与分布执行 EXPLAIN，核对 14 章索引可用性 | 关键查询命中预期索引、无全表扫描；不达标的索引须调整并回写 | 执行计划报告 | 14 章；17 章；19.2 #9 |
| TST-02 | 分区/归档策略 | 未确定 | 实测/上线前 | 依据真实增量评估是否分区/归档及阈值 | 归档不破坏历史追溯与删除规则（快照不得成为正文副本） | 方案与验证记录 | 16 章；19.3 |
| TST-03 | 连接池与并发能力 | 未测；**新增「撤销依赖事务」失败回滚与并发重建集成测试要求** | 实测/上线前 | 压测连接池、并发写入与长事务场景；**另需在 MySQL 8.0.43 真实实例执行撤销依赖集成测试：删除当前行后历史 `dependency_id` 自动置空、`revoked` 历史字段完整保留、应用层无额外手动置空、事务中途失败时历史与当前行整体回滚、删除成功后可按相同端点重建新关系、其他外键仍为 RESTRICT/NO ACTION** | 无连接耗尽、无锁等待放大；事务边界（15.3）在并发下成立；上述 6 项集成测试全部通过并留存输出 | 压测报告 + 撤销依赖集成测试报告（含 MySQL 版本与 SQL 回放） | 15.1、15.3；4.10、4.9；19.2 #9 |
| TST-04 | 存储容量与软上限 | spec 软上限已定（5 万条目 / 5～10 万知识点 / 单次 1000 节点） | 实测/上线前 | 在软上限量级验证分页、局部图谱与查询耗时 | 超限不删除、不静默截断；降级路径可用 | 容量与性能报告 | 17 章 |
| TST-05 | 不可恢复性验证方法 | 原则已定，方法未验证 | 实测/上线前 | 验证删除后旧备份、旧密钥、恢复路径均无法取回数据 | 抽样对象验证通过；失败不得标记删除完成 | 验证方法与演练记录 | 11.4.1、11.4.2；8.10.7 |

#### 19.4.5 业务参数待测（不得填写默认值）

| 编号 | 事项 | 当前状态 | 关闭阶段 | 验证/实施要求 | 验收标准 | 证据/交付物 | 依据 |
|---|---|---|---|---|---|---|---|
| PAR-01 | 可信度算法与最低可信度阈值 | 未确定（TBD-22A/22B） | 业务验证阶段 | 通过实验确定算法与阈值，并证明可复现 | 同一输入得到同一可信度；阈值经验证后写入配置，不写 DDL 默认值 | 实验报告 + 配置记录 | 7.3.1；19.1 |
| PAR-02 | 各证据类型有效期数值 | `EvidenceValidityPolicy` 可空，数值未定 | 业务验证阶段 | 分证据类型确定有效期与起算口径 | 未定类型保持 `undetermined`，不得推定永久有效 | 策略配置 + 依据说明 | 6.4；REQ-155 |
| PAR-03 | 多目标相关程度聚合公式 | 未确定 | 业务验证阶段 | 确定聚合公式并保留输入快照 | 公式可复算、结果可解释 | 公式说明 + 复算样例 | 7.9；19.1 |
| PAR-04 | 各类质量检测阈值 | 未确定 | 业务验证阶段 | 五类检测逐类确定阈值与误报容忍 | 阈值随 `rule_version` 记录，不写死 | 检测规则与验证记录 | 8.2；19.1 |
| PAR-05 | 预计耗时模型与异常值阈值 | 未确定 | 业务验证阶段 | 用真实学习记录校准模型并定异常阈值 | 校准样本可追溯；异常值不静默丢弃 | 校准报告 | 7.7、7.8 |
| PAR-06 | 上传/并发/队列容量 | `UploadResourcePolicy` 字段可空，数值未定 | 业务验证阶段 | 依据部署环境实测确定上限 | 超限在入队前拒绝并说明原因，不静默截断 | 实测记录 + 策略配置 | 5.5；8.10/7.2.10 |
| PAR-07 | 模型性能基准与 SLA | 未确定 | 业务验证阶段 | 记录真实调用性能，不预设 SLA | 只记录实测值，不对外承诺未验证指标 | 基准记录 | 9.7；19.1 |
| PAR-08 | 中文全文检索准确性 | 未验证 | 业务验证阶段 | 用真实语料评估分词与召回 | 不假定默认分词满足；不达标须调整或声明限制 | 检索评测报告 | 14.4；19.1 |
| KEY-01 | 操作系统安全存储兼容范围 | 未验证 | 部署/验收前 | 在目标 OS 验证密钥库可用性与限制 | 不支持时显式限制功能并登记 | 兼容性记录 | 8.10.12 |
| KEY-02 | 本地加密密钥库具体实现 | 未确定 | 部署/验收前 | 选定实现并由独立机制解锁 | 不以明文保存 DEK/KEK；解锁失败显式报错 | 实现说明 + 验证记录 | 8.10.12 |
| KEY-03 | 用户口令派生与恢复密钥方案 | 未确定 | 部署/验收前 | 确定派生参数与恢复密钥形式 | 恢复材料不依赖同一份备份；不得明文保存 | 方案与演练记录 | 8.10.9、8.10.12 |
| KEY-04 | 外部 KMS/HSM 适配接口 | 未实现 | 部署/验收前 | 按统一接口适配，验证轮换与销毁调用 | 更换供应商不改分组规则 | 适配测试记录 | 8.10.11、8.10.12 |
| KEY-05 | KEK 轮换与恢复流程 | 方案 A 已裁决，流程未演练 | 部署/验收前 | 演练别名切换、旧版本保留与历史解包 | 轮换期间历史数据始终可解密（T1）；旧 KEK 无依赖前不销毁（T2） | 演练报告 | 11.4.3、8.10.12 |
| KEY-06 | 密钥丢失/损坏/灾难恢复演练 | 未演练 | 部署/验收前 | 在隔离环境演练丢失与恢复 | 缺密钥时明确报告无法解密，不声称恢复成功 | 演练记录 | 8.10.9、8.10.12 |
| KEY-07 | 组级密钥迁移性能与最长执行时间 | 未测 | 部署/验收前 | 实测单组迁移耗时与并发表现 | 结果作为 30 天期限可达性判断依据；超期按 8.10.7 处置 | 性能实测报告 | 8.10.12；13.3.4 |
| KEY-08 | 销毁后不可恢复性验证方法 | 未验证 | 部署/验收前 | 定义可复核的验证步骤与判定标准 | 未通过验证不得置 `destroyed`、不得声称已删除 | 验证方法 + 演练记录 | 11.4.2、8.10.12 |
| GRP-01 | 单组最大对象数量 | 未测（讨论区间不构成上限） | 部署/验收前 | 实测单组规模对性能与迁移的影响 | 以实测值写入分组参数，不采用经验值 | 实测记录 | 8.10.12 |
| GRP-02 | 单组最大数据容量 | 未测 | 部署/验收前 | 同上 | 同上 | 实测记录 | 8.10.12 |
| GRP-03 | 单组最大备份容量 | 未测 | 部署/验收前 | 同上 | 同上 | 实测记录 | 8.10.12 |
| GRP-04 | 最大迁移耗时 | 未测 | 部署/验收前 | 同上 | 与 30 天期限可达性联动 | 实测记录 | 8.10.12 |
| GRP-05 | 并发迁移数量 | 未测 | 部署/验收前 | 同上 | 并发不导致解密失败或数据不一致 | 实测记录 | 8.10.12 |
| GRP-06 | 迁移失败恢复策略 | 未确定 | 部署/验收前 | 定义失败回退与重试边界 | 失败不产生半成品、不重复迁移已成功对象 | 策略说明 + 演练 | 8.10.12 |

**台账维护规则**

1. 本表是实施阶段的**唯一执行清单**；19.1、19.2、20.2 与 21.2 只描述事项性质与归属，具体关闭以本表编号为准。
2. 任一事项关闭后，须在本表登记"关闭日期 + 证据引用"，并同步第 21 章修订记录；**不得只改状态不留证据**。
3. 本表**不得新增未经确认的设计决策**：关闭过程中若发现结构需调整，按熔断流程先改 spec 与设计文档，再动实现。
4. `tasks.md` 中的任务须带本表编号（如 `TST-01`），实现评审时按编号核对证据是否齐备。
5. **2026-12-14 例外外键的关闭证据（追加要求，不新增编号）**：`DependencyHistory.dependency_id` 的 `ON DELETE SET NULL` 须同时具备——① 4.10 定义与 15.1 例外条款落文（已完成）；② **DDL-02** 字段字典含该例外外键定义；③ **DDL-03** 在 MySQL 8.0.43 真实实例的实测输出（版本号 + 脚本 + 结果）；④ **TST-03** 撤销依赖集成测试的 6 项断言全部通过。四项缺一不得标记关闭，也不得以「已裁决」代替实测证据。三项编号仍为 DDL-02 / DDL-03 / TST-03，**19.4 事项总数保持 40 项不变**。

---

## 20. 设计结论

1. TrellisLearn 采用 MySQL 8.0.43、InnoDB、utf8mb4。
2. 使用内部自增主键与外部 UUID 双标识；大文件独立存储。
3. 知识内容与学习者状态分离；条目归属分支，知识点是最小知识单元。
4. 依赖采用有向当前关系与追加式历史；候选与生效严格区分。
5. 评估证据、掌握度、评估历史、题目版本和证据复核独立建模。
6. 学习计划按版本快照保存；任务、实际学习记录、预计耗时和校准分离。
7. AI 业务任务与实际模型调用分离；Token 配额采用账本式预留/结算。
8. 统计报告、质量问题、导入导出、系统配置、通知、初始化、审计、备份和删除清理均有独立数据结构。
9. 列表服务端分页并使用稳定排序；索引围绕六类已确认查询场景设计。
10. 未确定的业务阈值、公式和有效期均显式保留为待确定状态，不由数据库设计擅自裁决。

### 20.1 定稿状态与适用范围

**定稿结论**：本文件已于 **2026-12-16 完成定稿核验与签核**（涵盖第一～九轮基线、第十轮三项裁决、2026-12-15 第二阶段修订 D-02～D-14，以及 2026-12-16 词表补全与一致性修正）。原 19.2 的 A 类两项（第 3、6 项）已裁决并落文，结构层面无待决项；21.4 中除 `KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status`（首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列、值域与聚合规则留待 M4/`T121` 开工前确认）外，其余枚举取值已全部确认；**DDL 编写与执行仍须在 M0 阶段关闭 DDL-01～DDL-05（前置部分关闭后执行 `T012`，`T111`/`T112` 在 `T012` 后闭环）**。定稿范围为**逻辑与物理数据模型定义**（实体、字段、主外键、约束、索引、事务边界、历史与删除一致性）。

**定稿 ≠ 实现已确认。** 本文件不构成建表脚本交付、不构成技术方案的全部内容；当前仅获得 **M0 阶段启动授权**，M1+ 业务开发、部署与上线仍须按治理流程另行取得授权。

**定稿核验结果明细（涵盖第一～九轮基线、第十轮受控修改及 2026-12-15/16 第二阶段修订与词表补全，见第 15、16 项）**

| # | 核验项 | 结论 | 依据位置 |
|--:|---|---|---|
| 1 | 迁移核验字段配对 | `migration_verified_at` / `migration_verified_basis` 已定义；单行 CHECK 4（`completed`/`none` 必填、依据非空白）与 CHECK 5（`pending`/`in_progress`/`failed` 必须为空）成对生效；跨行部分（依据须指向清点计数、`none` 不得由"无记录"推导、历史由 `AuditEvent` 保留）列入事务校验 | 11.4、15.2 |
| 2 | 一组一 active 与七步顺序 | `UNIQUE(key_group_id, active_flag)` 与七步顺序一致：步骤 3 先降级旧版本、步骤 4 才激活新版本，唯一键不会看到两条 active；失败整体回滚 | 11.4 约束 2、11.4.1、14.2 |
| 3 | 迁移批次字段不存在（Q-7 已裁决） | 首期不引入 `KeyMigrationBatch`，`migration_batch_ids` **不存在、不引用**；销毁证据只要求版本级核验（`migration_status`/`migration_verified_at`/`migration_verified_basis`）+ 引用清点 | 11.4.1、21.3 Q-7 |
| 4 | 外部 KMS `D/P/U` | 三分类定义、各情形处理表、补偿收敛（`D` 收敛同一条 `KeyVersion`、不重建）、`P` 才可回退、`U` 保持 `destroy_pending` 且不重发、对账与超期处置均已明确 | 11.4.2 |
| 5 | `external_result_ref` 统一 | 全文统一为 `external_result_ref`；`external_evidence_ref` 仅作为"已废弃"说明出现，无实际引用；`external_request_id` 单独表示请求标识 | 11.4.2、11.6 |
| 6 | KEK 轮换历史保护 | 11.4.3 已明确 A/B 执行差异、A 的 4 项 KMS 前提与销毁前置、B 的重新包装与核验要求；以**共同安全目标 T1/T2 + 7 条禁止项**替代"统一重新包装"，消除 A 与共同约束的冲突 | 11.4.3 |
| 7 | 指标 1 取消阶段 | 已修正：入队前被拒绝/校验失败/取消**不计入**分母；**已进入分析队列后取消仍计入分母**；用 `AnalysisTask.task_status`、`processing_stage`、`started_at/completed_at` 追溯阶段 | 18 章指标表 |
| 8 | 指标 3 归类来源边界 | 已明确 `cluster_auto`（含未改动结论的 `cluster_accepted`）进入统计，`user_manual`/`cluster_adjusted` 不计入，来源 NULL/`unknown` 单列排除，"无法判定"不计入分母；`branch_assignment_source`/`branch_assigned_at` 已裁决落地 | 4.2、18 章、21.3 Q-10 |
| 9 | 21.1 第五轮记录与正文一致 | 逐项核对：①迁移核验字段统一与 CHECK ②删除 `migration_task_ids` 必填 ③七步顺序与 `active_flag` ④11.4.2 字段统一/待复核归属/补偿不重建/幂等分层 ⑤11.4.3 KEK ⑥21.4 枚举改用真实字段名 ⑦指标 1/3 口径 ⑧15.2/15.3 同步——**均有对应正文**，无虚记 | 21.1、11.4～11.6、18、21.4 |
| 10 | 20.3 与 21.1 轮次一致 | 两处均为「第一轮～第十轮」同一序列（第八轮裁决、第九轮台账、第十轮裁决落文）；20.1 本表与二者指向同一批次，第十轮修改待重新核验（第 15 项） | 20.3、21.1、21.3 |
| 11 | 重复定义与内部矛盾 | 无重复实体；`KeyGroup`/`KeyVersion` 重叠字段已按 11.4 权威表收敛；`rotating` 双角色已按 11.4.1 区分且未新增状态 | 11.4、11.4.1 |
| 12 | 待定事项保留 | 17 章待实测、19.1 八项业务参数、19.2 B/C 类、21.2 保留项均原样保留，**未把未决项改写为已确定** | 17、19、21.2 |
| 13 | 2026-12-14 裁决落实 | 六项结构性裁决（19.2 #3/#6、Q-2/Q-7/Q-9/Q-10）与五项非结构性裁决（Q-3/Q-4/Q-6/Q-8/Q-5）全部落文；A 类清零；已裁决项**不再标注待确认**，仅保留“实施阶段验证”边界 | 7.3、4.2、11.4.1、11.4.3、19.2、21.3 |
| 14 | 实施待办边界清晰 | 40 项实施待办已集中到 19.4 台账（DDL 5 / IMP 4 / DEP 4 / TST 5 / PAR 8 / KEY 8 / GRP 6），每项含关闭阶段、验收标准与证据要求；**第九轮台账整理未改动已冻结结构；第十轮受控修改的核验结果见第 15 项** | 19.4 |
| 15 | 第十轮受控修改已核验 | 第十轮落文修改 4.10（例外外键）、9.4～9.6（结果未知调用与账本边界）、11.1（人工核查审计）、15.1（例外条款）、15.3（撤销依赖与人工核查事务）、19.4（证据要求），未新增实体/字段/状态；2026-12-16 已随定稿签核复核通过 | 4.10、9.4～9.6、11.1、15.1、15.3、19.4；21.1 第十轮 |
| 16 | 2026-12-15 第二阶段修订及 2026-12-16 词表补全已核验 | 2026-12-15 D-02～D-14 落文与 2026-12-16 词表补全/一致性修正（4.13、11.1、11.5、18、19.4、21.4）已复核通过并完成签核；DDL-01～05、IMP、DEP、TST、PAR、KEY、GRP 等 40 项实施验证仍待在对应阶段执行并留证 | 4.2、4.7、4.13、9.4、11.1、11.5、11.6、12.1、12.2、19.4、21.4；21.1 |

### 20.2 定稿前置条件（实施前必须关闭，不阻塞本次基线定稿）

以下事项**不阻塞本文件作为设计基线定稿**，但在**建表脚本落地与功能实现前必须逐项关闭**；关闭方式与结论须留痕，不得以「设计已定稿」为由跳过。**当前状态（2026-12-16）**：本文已完成定稿核验与签核；但 **DDL-01～DDL-05 尚未在工程/MySQL 实例中执行关闭**，须在 M0 阶段按 19.4 台账逐项关闭。**逐项编号、验收标准与所需证据见 19.4 台账**；本节只说明定稿边界，不另立清单。

1. **19.2 的 9 项物理细化**，按该节 A/B/C 分类关闭。**A 类两项已于 2026-12-14 裁决并落文**（第 3 项受控 active 指针、第 6 项保留轻量方案），已不再作为待关闭事项；B/C 类须按 19.2 与 19.4 台账在 DDL、功能实现、部署或实测阶段分别关闭，主要包括：
   - B 类：UUID 版本与应用层编码/解码规范（第 1 项，见 DDL-01/T007）、字段物理规范（第 2 项，见 DDL-02/T008）、TOTP 恢复流程与恢复码（第 4 项，IMP-01）、KMS/OS 密钥库适配（第 5 项，DEP-01～04/KEY-04）、审计保留与正文销毁字段级脱敏清单（第 7 项，IMP-02）、报告指标代码映射（第 8 项，DDL-04/T010）；
   - C 类：索引长度、执行计划、分区/归档策略、连接池参数（第 9 项，TST-01/02/03）。
   - 当前计划版本唯一性（第 3 项）与聚类存储介质（第 6 项）均按已裁决方案落文，不再开放为待决策物理方式。
2. **17 章列明的全部待实测数值**：可信度算法与最低阈值、各证据类型有效期、多目标聚合公式、质量检测阈值、耗时模型准确性与异常阈值、上传/并发/队列资源限制、模型性能与 SLA、中文全文检索效果。上述数值在实测前**不得写入 DDL 默认值或业务常量**。
3. **枚举代码表、字段长度与排序规则**：规则已裁决（21.3 Q-3）；除 `KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status`（首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列、值域与聚合规则留待 M4/`T121` 开工前确认）外，21.4 所列全部枚举/受控词表（含 D-02～D-07 七字段、`AuditEvent.action_type`/`result_status`、`DeletionTombstone.backup_cleanup_status`、`KnowledgeSourceLink.locator_type`）均已确认并落文；具体列长度、排序规则例外及 DDL 落表须在 M0 按 DDL-02/DDL-05 关闭并留存证据。
4. **索引与容量验证**：14 章索引须依据真实执行计划、数据分布与读写比例复核；17 章软上限不得被当作已验证的性能承诺；`15.5` 组合外键带来的二级索引写放大须一并复核。
5. **删除与密钥链路的可验证性**：30 天清理、密钥销毁与不可恢复性验证须有可核验的测试与证据留存机制，期限不可达时按 8.10.7 的处置执行。同时须验证：① 归档、回收站、彻底删除、密钥版本销毁四阶段互不混淆，回收站 30 天内恢复能力完整；② 版本销毁的最终引用清点与并发防护（`destroy_pending` 期间拒绝新引用、发现新增引用时回退至 `retired`）可复核；③ **外部 KMS 销毁的 `D/P/U` 三分类收敛**（11.4.2）在超时、失败、重试、库回滚四种情形下均可复核，且不依赖未声明的 KMS 接口；④ **KEK 轮换的历史解密能力**（11.4.3，按方案分别验证，不得统一要求重新包装）：**方案 A** 须核实 KMS 能持续解密由旧 KEK 保护的历史 DEK，并确认旧 KEK 已不再存在必要解密依赖（若透明解包依赖旧版本保留，则旧版本必须继续保留）；**方案 B** 须完成全部必要的 DEK 重新包装与完整性验证，并确认历史数据可用新 KEK 正常解密。两种方案均须满足共同安全目标 T1（任一历史 DEK 包始终可被至少一个可用 KEK 解开）与 T2（旧 KEK 无未解除的必要解密依赖时才可销毁）。
6. **组级派生状态的对账**：`KeyGroup.migration_status` 由版本级汇总，须有对账任务或事务刷新机制，验证其不会长期与版本级矛盾；同时验证「同组至多一个 active」由 `UNIQUE(key_group_id, active_flag)` 与七步轮换顺序共同保证。

**本文件是数据库设计基线，不是实现或部署授权。** `spec.md` 明确规定，文档冻结、计划编制、开发启动和部署/上线授权彼此独立；实际开发、部署和上线仍须遵循项目治理流程并取得相应授权。

### 20.3 修订轮次与基线状态（与 21.1 一致）

| 轮次 | 主要内容 | 对基线的影响 |
|---|---|---|
| 第一轮（2026-12-13） | 掌握度阈值配置（10.2.1）、内容访问约束（4.7）、密钥组与 `KeyVersion`（11.4）、跨实体一致性（15.5）、幂等（15.4.1）、文件名口径、19.2 措辞 | 补充结构，未改既有实体关系 |
| 第二轮（2026-12-13） | 4.7 阈值版本与快照配对（`threshold_decision`、`has_threshold_snapshot`）；11.4.1 版本共享与引用清点；统一 `spec.md` 引用 | 同上 |
| 第三轮（2026-12-13） | `KeyVersion` 状态流转与八项销毁前置；`migration_status = none` 的核验字段；四阶段生命周期区分；根目录实测复核文件名 | 同上 |
| 第四轮（2026-12-13） | 修复 `retired` 与 `migration_status` 时序矛盾；`KeyGroup`/`KeyVersion` 字段职责与派生规则；新增 11.4.2 外部 KMS 销毁与失败恢复；11.5/11.6/15.2/15.3/16 同步；18 章六项指标承载对照、19.1 承载对照、19.2 三分类；20.1 核验更新、21.1 轮次补全 | 同上 |
| 第五轮（2026-12-13） | 迁移核验字段统一与 CHECK 补齐；删除 `migration_task_ids` 必填；七步轮换顺序 + `UNIQUE(key_group_id, active_flag)`；外部结果字段统一与「待复核」归属；新增 11.4.3 KEK 轮换；21.4 枚举清单改用真实字段名；指标 1/3 口径修正 | 仍为补充与收敛，未改已确认业务裁决 |
| 第六轮（2026-12-13） | ① 明确 `rotating` 的双角色（旧版本退出中／新版本待激活），不新增状态、不新增字段；② 11.4.3 补齐 A/B 执行差异（A 的 4 项 KMS 前提与透明解包、B 的重新包装边界与进度承载缺口）、共同安全目标 T1/T2 与禁止项；③ 20.1 核验结论更新至第五轮并第六轮确认，逐项列依据 | 同上，未改实体划分 |
| 第七轮（2026-12-13） | 修复两处跨章节矛盾：15.3 密钥轮换改七步顺序；11.4.3 以 T1/T2 共同安全目标替代“统一重新包装”，并补 A 的销毁前置；同步修正 20.2 第 5 项 ④ 与 20.1 第 10 项轮次 | 否 |
| 第八轮（2026-12-14） | 项目所有者最终裁决：19.2 #3 受控 active 指针、#6 保留轻量聚类；Q-2 保留 `KeyVersion`；Q-7 方案 A（不引入批次实体）；Q-9 方案 A + 四项部署前置；Q-10 新增归类来源两字段；Q-3/Q-4/Q-6/Q-8/Q-5 同步确认。A 类清零，逻辑基线冻结 | 否（落实裁决，未改 spec 规则） |
| 第九轮（2026-12-14） | 仅整理实施阶段待办：新增 19.4「实施阶段待关闭事项台账」（40 项：DDL 5、IMP 4、DEP 4、TST 5、PAR 8、KEY 8、GRP 6），逐项给出当前状态、关闭阶段、验证要求、验收标准、证据与依据；19.2/20.2/21.2 改为指向台账；**未改任何实体、字段、约束与业务规则** | 否 |
| 第十轮（2026-12-14） | 落实三项所有者裁决（受控修订，未新增实体/字段/状态）：4.10 `DependencyHistory.dependency_id` 可空 + `ON DELETE SET NULL` 例外外键；15.1 唯一例外条款；15.3 撤销依赖五步事务与 Owner 人工核查事务；9.4～9.6 结果未知调用与账本边界；11.1 人工核查写既有 `AuditEvent`；19.4 将证据要求并入 DDL-02/DDL-03/TST-03（40 项不变）；21.3 Q-1～Q-10 全部关闭 | **否（仅细化已裁决设计）；第十轮修改尚未重新定稿核验/签核，不自动获得冻结效力** |
| 2026-12-15 第二阶段统一修订（落实 D-02～D-14 批准） | 4.2 `buffer_status`、4.7 `access_status`、4.13 来源定位与两层核实职责、9.4 `AIInvocation.status`、11.1 审计动作口径、11.5/11.6 `purge_status`/`key_destruction_status` 及聚合/权威、12.1/12.2 导入状态、19.4 DDL-02/03 分阶段口径、21.4 七状态字段确认及来源字段补登；未新增实体/字段集合/业务状态 | **否（仅将已批准决策落文，未改 Spec 业务规则）；2026-12-15 第二阶段修订尚未重新定稿核验/签核，不自动获得冻结效力** |
| 2026-12-16 A 类文档一致性清扫（非设计轮次，不改设计裁决） | 修正 15.4.1 计划版本唯一性过期状态；7.3 字段表补 `active_flag` 并明确全表唯一/至多一条/非恰好一条及多计划上下文边界；4.2 Q-10 索引生效状态；15.3 Q-06 编号消歧；20.1/20.3/19.4/20.2 补充 2026-12-15 第二阶段修订待重新定稿核验/签核；21.3 Q-2 粒度表述；21.4/20.1/20.2 精确区分七字段已确认与其余待补证/待设计项 | **否；未改变实体、字段集合、约束、索引、事务或 D-01～D-14 决策；仍未重新定稿核验/签核** |
| 2026-12-16 词表补全、一致修正与定稿签核 | 固化 `AuditEvent.action_type`（含 `manual_verification`）、`AuditEvent.result_status`（`succeeded`/`failed`）、`DeletionTombstone.backup_cleanup_status`（`pending`/`in_progress`/`completed`/`failed`）、`KnowledgeSourceLink.locator_type`（`page`/`section`/`paragraph`/`unspecified`）；明确 `KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列、值域与聚合留待 M4/`T121` 前确认；修正 4.13（4.2→4.3）与 18 章（REQ-112→REQ-111）引用笔误；澄清 `T012` 与 `T111` 门禁顺序；完成定稿核验与签核 | **是（完成 21.4 剩余 M0 词表确认与定稿签核；DDL-01～05 仍待 M0 阶段执行脚本与实测关闭）** |

**结论**：本文已于 **2026-12-16 完成定稿核验与签核**，Q-1～Q-10 均已关闭，19.2 A 类已清零。DDL 落地仍以 19.4 的 DDL-01～DDL-05 在 M0 阶段关闭并取得证据为前提（`T012` 前完成 `DDL-01`～`DDL-05` 前置部分，`T111`/`T112` 在 `T012` 后闭环）；`KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 的值域与聚合规则留待 M4（`T121` 开工前）确认，首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列。

**2026-12-16 定稿签核说明**：已合入上述词表固化与笔误修正并完成签核；当前仅获得 M0 阶段（`T001`～`T013` + `T111`/`T112`）启动授权，M1+ 业务开发与部署/上线仍须另行取得授权。

---

## 21. 修订记录与待确认清单

### 21.1 修订记录

| 日期 | 版本性质 | 主要变更 | 是否改变业务裁决 |
|---|---|---|---|
| 2026-12-12 | 基线定稿（对应 spec v0.9.7） | 建立完整逻辑与物理模型；需求追溯矩阵定向修正（第 18 章） | 否 |
| 2026-12-13 | 定向完善（第一轮） | ① 10.2.1 掌握度阈值配置落实；② 4.7 内容访问约束补全；③ 11.4 密钥组与加密数据关联、新增 KeyVersion；④ 15.5 跨实体一致性矩阵；⑤ 15.4/15.4.1 幂等与唯一约束落实；⑥ 文首与 1.1 上游文件名口径；⑦ 19.2 待确定项措辞加固 | 否 |
| 2026-12-13 | 定向完善（第二轮） | ① 4.7 明确 `rule_version_id` 与 `threshold_percent_snapshot` 的配对不变式（新增 `threshold_decision` 与 `has_threshold_snapshot` 生成列 CHECK）；② 11.4.1 明确密钥版本可被多对象共享、销毁需引用清零；③ 权威规格文件核实为 `spec.md` 并统一引用 | 否 |
| 2026-12-13 | 定向完善（第三轮） | ① 11.4/11.4.1 补齐 `KeyVersion` 状态流转与八项销毁前置、`migration_status = none` 的核验依据（新增 `migration_verified_at`、`migration_verified_basis`）、销毁前最终清点与并发防护；② 11.4.1/11.5/11.6 明确四阶段边界；③ 以根目录实际文件复核 `spec.md`（SHA-256 `b97e47d1…`，全项目无 `spec-v0.9.7.md`） | 否 |
| 2026-12-13 | 定向完善（第四轮） | ① 修复 `retired` 与 `migration_status` 时序矛盾；② `KeyGroup`/`KeyVersion` 字段职责与组级派生规则；③ 新增 11.4.2 外部 KMS `D`/`P`/`U` 与失败恢复；④ 11.5/11.6/15.2/15.3/16 同步；⑤ 18 章六项指标承载、19.1 承载对照、19.2 A/B/C 分类；⑥ 20.1 核验更新至 2026-12-13、20.3 与 21.1 对齐、21.3 增 Q-7/Q-8 | 否 |
| 2026-12-13 | 定向完善（第五轮） | ① 迁移核验字段统一为 `migration_verified_at` / `migration_verified_basis` 并补 CHECK（`completed`/`none` 必填且依据非空白；其余状态必须为空，历史由 `AuditEvent` 保留）；② 删除 `migration_task_ids` 必填要求，改为条件字段 `migration_batch_ids` 并说明无批次实体（Q-7）；③ 11.4 约束 2 改为七步轮换顺序 + 生成列 `active_flag` 与 `UNIQUE(key_group_id, active_flag)`；④ 11.4.2 统一 `external_result_ref`、明确「待复核」属快照标记而非第七态、补偿收敛保留原 `KeyVersion` 记录、区分应用层与外部幂等；⑤ 新增 11.4.3 KEK 轮换与历史引用（Q-9）；⑥ 21.4 枚举清单改用真实字段名并修正 `rotation_status` 归属；⑦ 18 章修正指标 1「已入队后取消仍计入分母」、指标 3 归类来源（Q-10）；⑧ 15.2/15.3/20.2 同步 | 否 |
| 2026-12-13 | 定向完善（第六轮） | ① 11.4.1 明确 `rotating` 的双角色（旧版本退出加密职责／新版本已就绪待激活），由事务操作对象与 `AuditEvent` 区分，**不新增状态或字段**，七步流程与唯一约束不变；② 11.4.3 补齐 A/B 执行差异：A 需 4 项 KMS 前提（别名、旧版本保留、透明解包、可核验轮换记录）且不强制逐 DEK 重新包装，B 需显式重新包装与核验且进度承载存在缺口（归 Q-9）；列 7 条共同安全约束；③ 20.1 核验结论更新为第五轮复核、第六轮确认，逐项列依据；20.3 与 21.1 同步第六轮 | 否 |
| 2026-12-13 | 定向完善（第七轮） | 仅两处跨章节一致性修复：① 15.3「密钥轮换」改用 11.4 约束 2 的七步顺序（不再自述旧顺序：新版先 active→切指针→旧版 rotating）；② 11.4.3 删除与方案 A 冲突的“必须先完成全部 DEK 重新包装”共同约束，改以共同安全目标 T1（历史 DEK 始终可解密）与 T2（旧 KEK 无未解除依赖才可销毁）表述，A/B 手段分别展开，并补 A 的销毁前置；同步 15.2、20.1、21.3 与 20.3 轮次；另修正 20.2 第 5 项 ④ 残留的“全部 DEK 已重新包装”旧规则，改为按方案分别验证，并将 20.1 第 10 项的轮次表述同步为第一轮～第七轮 | 否 |
| 2026-12-14 | 最终裁决落实（第八轮） | ① 19.2 #3 受控 active 指针：`LearningPlanVersion.active_flag` 生成列 + `UNIQUE(active_flag)` + 切换事务（7.3、15.2、15.3），不引入 `plan_context_id`；② 19.2 #6 保留轻量聚类（无向量表/外部库）；③ Q-2 保留 `KeyVersion` 与版本级粒度；④ Q-7 方案 A：不新增 `KeyMigrationBatch`，首期无批次级追溯，`migration_batch_ids` 不引用；⑤ Q-9 方案 A（KMS 别名 + 透明解包）+ 四项部署前置，能力不足须重评 B；⑥ Q-10 新增 `branch_assignment_source`/`branch_assigned_at`（历史未知来源不得伪造、指标 3 分母口径）；⑦ Q-3 锁定 21.4 词表、Q-4 `mastery_threshold`、Q-6 两字段、Q-8 报告快照、Q-5 首期范围限制；⑧ 19.2 A 类清零，20.1/20.2/21.2/21.3 同步 | 否 |
| 2026-12-14 | 实施台账整理（第九轮） | 新增 19.4 实施阶段待关闭事项台账，按 DDL/IMP/DEP/TST/PAR/KEY/GRP 七类共 40 项列出：当前状态、关闭阶段、验证或实施要求、验收标准、证据或交付物、依据章节；明确「已冻结设计决策」与「实施待办」的边界；20.1/20.2/21.2 同步指向台账；未修改任何结构或业务规则 | 否 |
| 2026-12-14 | 裁决落文（第十轮，本次） | 落实所有者三项裁决，**不改动实体数量与字段集合**：① **4.10** 明确 `dependency_id` 可空 + `FK → KnowledgeDependency.id` **`ON DELETE SET NULL`**，声明为 15.1 默认策略的**唯一例外**，应用层不得代为置空，并说明其与 spec 8.1.2「撤销后同端点重建」判定的关系；② **15.1** 增「唯一例外」段（仅限该外键、不外推、不构成引入 CASCADE 的依据）；③ **15.3** 新增「撤销依赖」事务行（五步，含外键自动置空与整体回滚）与「Owner 人工核查未知结果调用」事务行（结论 A/B/C/D 分支与幂等要求）；④ **9.4** 增结果未知调用与人工核查规则（状态与用量真实性分离、待核查列表由 `usage_truth_status` 查询生成、A/B/C/D 落库矩阵、禁止项、不新增字段）；**9.5** 明确只有真实用量可核验才写 `actual`，`UNIQUE(invocation_id)` 下按更新而非重复插入；**9.6** 增 `reserve`/`settle`/`release`/`adjust` 使用边界与幂等要求；⑤ **11.1** 明确人工核查以既有 `AuditEvent` 记录（字段映射、不得含秘密与正文），不新增核查实体；⑥ **19.4** 将例外外键的关闭证据要求并入 DDL-02/DDL-03/TST-03 并在维护规则中追加证据清单，**40 项编号与总数不变** | 否（仅细化已裁决设计，未新增业务状态与实体） |
| 2026-12-15 | 文档一致性修订（非设计轮次，不改设计裁决） | 统一轮次记录与冻结口径：20.1/20.3 补第十轮记录与「待重新核验」说明，19.4 边界声明区分已冻结基线与第十轮未重新核验修改；21.4 标题与说明区分「词表规则已裁决」与「具体枚举值待确认」，补登 `AIInvocation.status`、`AuditEvent.action_type` 待确认行；DDL-02/DDL-05 补充枚举取值须有确认依据、未确认不得写入 DDL 的要求；未改动实体、字段、约束、索引、事务与业务裁决，未关闭任何实施事项 | 否 |
| 2026-12-15 | 第二阶段统一修订（落实 D-02～D-14 批准；未新增实体/表/字段） | ① 21.4 确认 D-02～D-07 七个状态字段值并补登 KnowledgePoint/KnowledgeSourceLink 相关待确认字段；② 4.2 确认 buffer_status 二态及 branch_id 权威/一致性；4.7 确认 access_status 二态及初始/转换；4.13 补充来源定位及两层核实职责（值域/聚合待设计）；9.4 确认 AIInvocation.status 四态及转换/核查映射、明确 AITask 独立；11.1 明确 D-08 统一核查动作口径（代码值待补证据）；11.5/11.6 确认 purge_status 四态、key_destruction_status 四态及聚合/权威、澄清密钥销毁条件矛盾；12.1/12.2 确认导入 Job 五态/Item 三态；19.4 明确 DDL-02/03 分阶段口径及 DDL-05 待补项；未关闭任何 DDL 门禁，未标记签核完成 | 否（仅将已批准决策落文，未改 Spec 业务规则） |
| 2026-12-16 | A 类文档一致性清扫（非设计轮次，不改设计裁决） | 修正 15.4.1 计划版本唯一性过期状态、7.3 `active_flag` 字段定义及全表唯一/至多一条/非恰好一条和多计划边界、4.2 Q-10 索引生效状态、15.3 Q-06 编号消歧、20.1/20.3/19.4/20.2 第二阶段未定稿核验/签核状态、21.3 Q-2 粒度表述、21.4 及 20.x 精确区分 D-02～D-07 已确认状态字段与 AuditEvent.action_type/result_status/来源字段/backup_cleanup_status 等待补证/设计项；未新增实体/字段、未改约束/索引/事务、未关闭任何 DDL 门禁、未标记签核完成 | 否（仅文档一致性清扫，未改 D-01～D-14 及设计裁决） |

| 2026-12-16 | 定稿签核与词表补全 | 固化 `AuditEvent.action_type`（含 `manual_verification`）、`AuditEvent.result_status`（`succeeded`/`failed`）、`DeletionTombstone.backup_cleanup_status`（`pending`/`in_progress`/`completed`/`failed`）、`KnowledgeSourceLink.locator_type`（`page`/`section`/`paragraph`/`unspecified`）；明确来源核实两字段首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列、值域与聚合留待 M4/`T121` 前确认；修正 4.13（4.2→4.3）与 18 章（REQ-112→REQ-111）笔误；澄清 `T012`/`T111` 门禁顺序；完成定稿核验与签核 | 否（仅补全待定词表并完成签核，未改 Spec 业务规则） |
| 2026-12-17 | M0 实施关闭登记（DDL-01～DDL-05；不改设计语义） | 登记 DDL-01～DDL-05 关闭日期与证据引用（T007/T008/T111/T009/T112/T010/T011）；字段字典、受控词表对齐、六项指标映射与 Flyway 迁移策略为实施交付物；未修改已签核实体、字段、关系、索引、约束或事务设计；如实记录 19.4.1 DDL-03 对 15.5 的疑似交叉引用问题待所有者裁决（未改原文）；Q-06 仅关闭局部数据库门禁，完整闭环仍待 M1 的 T027/T104/T113 | 否（仅实施状态与证据登记） |

### 21.2 保留的待确定事项（裁决后状态）

**A. 仍未确定、但属实施阶段关闭（不阻塞逻辑基线冻结；执行清单见 19.4）**

1. **UUID 版本与编解码规范**：版本选择未最终固化，**推荐 UUID v7 + `BINARY(16)`**，须在 DDL 前连同字节序、读写规则一并确定（19.2 第 1 项）。
2. **字段物理规范**：枚举/字符串长度、排序规则、索引顺序、迁移策略、MySQL 8.0.43 约束能力核验（19.2 第 2 项）。
3. **密钥与备份 8 项待验证、分组参数 6 项**：仍待实测，不固化单组容量、迁移耗时与并发（spec 8.10.12）。
4. **19.1 八项业务参数**：可信度算法与最低阈值、证据有效期、多目标聚合公式、质量检测阈值、耗时模型与异常阈值、上传/并发/队列限制、模型 SLA、中文全文检索效果——结构可承载，**数值不得提前填写**。

**B. 已裁决并关闭（不再视为待定）**

- 当前计划版本唯一性：受控 active 指针（2026-12-14，19.2 #3）；
- 聚类特征/向量存储：保留轻量方案（2026-12-14，19.2 #6）；
- `KeyVersion` 命名与粒度、迁移批次（不引入）、KEK 轮换方案（A + 部署前置）、归类来源字段（新增两字段）——见 21.3 Q-2/Q-7/Q-9/Q-10；
- 枚举词表规则与 21.4 字段清单（**规则已裁决；D-02～D-07 七个状态字段及 2026-12-16 补全的 `AuditEvent.action_type`/`result_status`、`DeletionTombstone.backup_cleanup_status`、`KnowledgeSourceLink.locator_type` 已全部确认并落文；仅 `KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 留待 M4/`T121` 开工前确认，首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列**）、`rule_code`、迁移核验字段形态、指标 2/3 证据承载、首期 `normal` 范围——见 21.3 Q-3/Q-4/Q-6/Q-8/Q-5 与 21.4。

**C. 将来若出现新需求再独立评估（当前不做，也不预先建结构）**

- 迁移批次级审计（Q-7 方案 B 的 `KeyMigrationBatch`）；
- 向量相似度检索的载体（关系表或外部向量库）；
- 独立的抽样/逐条核验实体（Q-8 方案 B）；
- KEK 逐版本追溯字段（Q-9 方案 B）；
- 多计划上下文（若不再单用户唯一，需重新裁决）。

### 21.3 裁决记录（Q-1～Q-10 状态）

> 2026-12-14 项目所有者已完成 Q-2～Q-10 的最终裁决；下列各项保留方案比较作为**决策依据留档**，裁决结果已同步正文。**已裁决项不得再标注为待确认**；仍待验证的仅是实施阶段的能力与数值（见 21.2 A 与 19.2 B/C）。

**Q-1 权威规格文件名（已关闭）**

三轮均以根目录实际文件复核：仅 `spec.md`（401,593 字节，SHA-256 `b97e47d12da3a1edec09e864ecc7f9e0c7484c90f5eb9bfd5dafa66621d50881`），全项目检索无 `spec-v0.9.7.md`；元信息表「版本 0.9.7 / 已冻结 / 唯一权威来源：本文件 / 文件路径 `spec.md`」，1.1 唯一事实来源，1.2 载明 2026-12-12 冻结。**结论：全文统一 `spec.md`，历史名仅作旧称说明。**

**Q-2 `KeyVersion` 命名与粒度（已裁决 2026-12-14：保留 `KeyVersion`）**

**裁决**：保留 `KeyVersion`，不改名 `KeyGroupVersion`；一记录一版本；版本级迁移状态与生命周期设计不变。

| 方案 | 语义准确性 | 风险 | 评价 |
|---|---|---|---|
| `KeyVersion`（现状） | 与「密钥版本」通用术语一致，明确是「某把 DEK 的版本」 | 与 `KeyGroup.key_version`（指针）同名不同义，需靠注释区分 | **推荐保留** |
| `KeyGroupVersion` | 强调「组内版本」，层级更显式 | 冗长；易被读成「密钥组自身的版本」，与组级 `rotation_status` 混淆 | 备选 |
| 合并进 `KeyGroup`（不建版本表） | — | 无法承载逐版本状态、迁移与销毁轨迹，与 8.10.6「每组记录密钥版本、轮换记录、迁移状态」冲突 | 不可行 |

**粒度（已确认，2026-12-14 裁决，非待确认）**：一版本一行，承载 `status`/`migration_status`/`destroyed_at`；**不**在本表承载逐批次迁移明细（见 Q-7）。**影响范围**：命名变更只影响表名与引用，不改字段语义；粒度变更会影响迁移追溯能力。

**Q-3 枚举代码表（已裁决 2026-12-14：接受 21.4 字段清单与词表规则）**

**裁决**：接受 21.4 的字段清单结构与词表规则（裁决时清单为 28 个真实字段名；2026-12-15 补登 `AIInvocation.status`、`AuditEvent.action_type` 后为 30 行，再补登 `KnowledgePoint.source_verification_status`、`KnowledgeSourceLink.locator_type`、`KnowledgeSourceLink.verification_status`、`DeletionTombstone.backup_cleanup_status` 后为 34 行）；统一 `snake_case`；保留各实体独立状态边界，不建跨域通用状态字段；不增删/改写 spec 已确认的业务状态。**固化动作本身属 DDL 前 B 类**（19.2 第 2 项）。**词表规则与字段清单已裁决，不等于所有具体代码值均已确定**：2026-12-15 已确认 D-02～D-07 七个状态字段值并落文；`AuditEvent.action_type` 已确认复用既有体系及 Q-04 统一人工核查动作语义，但既有完整 `action_type` 代码值及该统一动作具体代码值待补证据；`AuditEvent.result_status` 的允许值/编码及既有取值约定待补证/设计（动作/结果职责语义依 D-08 已批准）；`KnowledgePoint.source_verification_status`、`KnowledgeSourceLink.locator_type`/`verification_status` 具体值域/聚合规则待正式设计确认；`DeletionTombstone.backup_cleanup_status` 具体值域/状态定义待设计确认；未确认项不得写入 DDL，实施 Agent 不得自造。

spec 只定义业务语义，未定义代码词表。**推荐**：按 21.4 清单在建表前一次性固化，命名统一 `snake_case`、值域与 spec 术语一一对应，**不得新增 spec 未定义的业务状态**。本文只约束「取值不得越出 21.4 列出的语义范围」。

**Q-4 掌握度阈值 `rule_code`（已裁决 2026-12-14：`mastery_threshold`）**

**裁决**：采用 `mastery_threshold` 作为内部规则标识，不改变 spec 阈值业务含义，可配置机制不变。

- 推荐：`mastery_threshold`（`snake_case`，与字段语义一致，`VARCHAR(64)` 可容纳）。
- 备选：`mastery.threshold`（命名空间风格）——本文 `ConfigRule.rule_code` 未约定命名空间，采用点号会引入额外解析约定，**不推荐**。
- 边界：该串**仅为数据库内部规则标识**，不改变 spec 7.3.2 的阈值业务含义，也不得出现在用户可见文案中替代「掌握度阈值」术语。

**Q-5 首期 `normal` 访问模式（已裁决 2026-12-14：首期只产生 `temporary_channel`）**

**裁决**：首期不开放 `normal` 放行；AC-33/34/35 按 spec 8.2.4 验收“状态展示与提示正确”，实际放行另行验收；**不删除任何访问控制约束**。该事项从“待裁决”转为**已确认的首期范围限制**。

- 首期实际允许产生的访问记录：仅 `temporary_channel`（依据 8.3.3）；`normal` 属**未来预留结构**，用于 TBD-22A/22B 通过后启用正式解锁，**首期不产生**（除验收用的受控测试数据）。
- 验收边界：AC-203～AC-210、AC-223～AC-224 中与临时通道、内容单元相关的项可执行；AC-33/34/35 首期按 spec 8.2.4「状态展示与提示正确」验收，**正式放行行为待 TBD-22A/22B 通过后另验**。
- **不得**因首期无 `normal` 记录而删除 4.7 的配对约束或把 `rule_version_id` 降级为可空。

**Q-6 `migration_verified_*` 字段形态（已裁决 2026-12-14：方案 A，两个独立字段）**

**裁决**：保留 `migration_verified_at` 与 `migration_verified_basis` 两字段；不改 JSON 快照、不新增核验表；完整性由单行 CHECK 保证；历史核验依 `AuditEvent` 保留。

| 方案 | 追溯能力 | 实现复杂度 | 一致性 | 评价 |
|---|---|---|---|---|
| A 两个字段（现状：`migration_verified_at` + `migration_verified_basis`） | 可判「已核验/未核验」，可存依据摘要 | 最低，可单行 CHECK | 与 `migration_status` 同表，无跨表一致性风险 | **推荐** |
| B 单个结构化快照 JSON（如 `migration_evidence JSON`） | 可存更多细节（核验人、附件引用） | 中，CHECK 需依赖 JSON 路径 | 单行可判，但结构演进需迁移 | 备选 |
| C 独立核验记录表 | 最强（多次核验历史） | 高，新增实体 + 关联 | 需额外对账 | 本轮不建议 |

**边界**：A 只保证「有核验依据」，不保证核验可审计到人；若后续要求审计级证据，另行评估 C，不在本轮裁决。

**Q-7 迁移批次的数据追溯（已裁决 2026-12-14：方案 A，不引入批次实体）**

**裁决**：首期不新增 `KeyMigrationBatch`；沿用版本级迁移状态与核验两字段；销毁任务快照保存版本级核验信息；**首期不提供批次级追溯，且不得声称具备**；`migration_batch_ids` 不存在、不引用。将来需批次级审计时再评估方案 B。

现状：`KeyVersion` 仅有版本级 `migration_status` 与 `none` 核验两字段，**无法记录「一个版本多个批次」的开始/结束时间、对象数、成功/失败数与核验结果**；`CleanupTask` 属删除清理域（与墓碑、不可恢复性绑定），承载迁移会污染语义。

| 方案 | 能力 | 影响 | 评价 |
|---|---|---|---|
| A 不新增结构（现状） | 仅版本级状态 + 销毁前清点证据；批次不可追溯 | 无 | 可接受的最小基线，但无法证明「部分批次失败后未重复迁移」 |
| B 新增 `KeyMigrationBatch`（`id`、`key_version_id`、`batch_no`、`started_at`、`finished_at`、`object_type_counts`、`migrated_count`、`failed_count`、`verification_result`、`retry_of_batch_id`、`idempotency_key` UNIQUE；`UNIQUE(key_version_id, batch_no)`） | 批次可追溯、失败可重试、销毁任务可引用全部批次 | **新增一张表**，需所有者确认 | **推荐（若要求批次级可审计）** |
| C 复用 `CleanupTask`（新增 `cleanup_type = key_migration`） | 表面复用 | 与「清理=删除」语义冲突，`tombstone_id` 语义不成立 | 不推荐 |

**确认前的基线口径**：销毁任务只能引用「版本级完成状态 + 引用清点证据 + `none` 核验依据」；**不得声称已具备批次级追溯**。**影响范围**：若采纳 B，`KeyVersion` 字段不变，仅在销毁前增加「全部批次终态且成功计数=对象计数」的一致性校验。

**Q-8 指标 2/3 的抽样与逐条核验证据（已裁决 2026-12-14：方案 A，报告快照 JSON）**

**裁决**：抽样范围、样本结果与逐条核验结论保存在报告快照（`data_scope_snapshot`/`source_reference_snapshot`，不可变追加）；**明确 JSON 快照不具备逐条样本 FK 强制能力，不得宣称数据库能强制验证全部历史样本**；将来需独立样本审计再评估关系表。

| 方案 | 追溯能力 | 成本 | 评价 |
|---|---|---|---|
| A 报告快照 JSON（`LearningReportMetric.data_scope_snapshot` / `source_reference_snapshot`，不可变追加） | 可留抽样清单、抽取时间、原始标识、逐条结论 | 最低，无新实体 | **推荐（首期）** |
| B 新增抽样/核验实体 | 逐条可查询、可用 FK 锁定样本 | 高，新增实体 | 若审计要求逐条可查再评估 |

**限制说明**：方案 A 无法用外键强制「核验前锁定样本」，只能依赖「快照在核验前写入 + 报告快照不静默改写」的流程约束；该限制须在验收时如实记录，**不得表述为已由数据库强制**。

**Q-9 KEK 轮换的历史引用（已裁决 2026-12-14：方案 A + 四项部署前置）**

**裁决**：采用方案 A（KMS 稳定别名 + 旧版本保留 + 透明历史解包 + 可核验轮换记录），**不强制逐 DEK 重新包装**；四项能力须在 8.10.10 部署能力声明逐项核实，缺一项即不得实施 A 并须重评 B；旧 KEK 无必要解密依赖且满足 KMS 销毁条件前不得销毁。

| 方案 | 安全性 | 可追溯性 | 复杂度 | 供应商依赖 | 评价 |
|---|---|---|---|---|---|
| A KMS 别名 + KMS 内部版本保留；DB 只存别名与审计映射 | 高（DB 不接触 KEK 材料） | 中（版本映射在 KMS 审计 + `AuditEvent`） | 低（**前提成立时不要求逐 DEK 重新包装**） | 高（需 KMS 同时具备别名、旧版本保留、**透明历史解包**、可核验轮换记录四项能力） | **推荐（首期）**，前提须在部署能力声明中逐项核实 |
| B DB 显式保存旧 KEK 引用并追踪每个 DEK 的重新包装进度 | 中（DB 暴露更多引用元数据） | 高（逐版本可查） | 高（新增字段/记录，与 Q-7 同类） | 低 | 若要求逐版本可审计再评估 |

**共同安全目标（与方案无关，手段不同）**：T1 任一历史 DEK 包始终可被至少一个可用 KEK 解开；T2 旧 KEK 无未解除的必要解密依赖时才可销毁。A 由 KMS 透明解包与旧版本保留达成，**不要求应用层逐包重新包装**；B 由应用层逐包重新包装与核验达成。共同禁止项：更新 `KeyGroup.key_reference` 不等于旧 KEK 可删除；KEK 轮换不写入 `KeyGroup.rotation_status`；不得以 A 的判据用于 B，也不得以 B 的判据用于 A。详见 11.4.3。

**Q-10 指标 3 的归类来源字段（已裁决 2026-12-14：新增两字段）**

**裁决**：`KnowledgeEntry` 新增 `branch_assignment_source`（cluster_auto / user_manual / cluster_accepted / cluster_adjusted）与 `branch_assigned_at`；新增 `(branch_assignment_source, branch_assigned_at, id)` 索引；不改实体关系；历史来源不可还原者置 NULL/`unknown`，**不得伪造**，统计时单列排除。

- 现状：`KnowledgeEntry` 只有 `branch_id`，**无法区分自动归类 / 人工指定 / 人工确认 / 人工调整**，指标 3 的分母（“具备明确归类条件的自动归类条目”）无法准确圈定。
- 推荐：新增 `branch_assignment_source`（cluster_auto / user_manual / cluster_accepted / cluster_adjusted）与 `branch_assigned_at` 两个字段，`cluster_accepted` 单独可查以保证「用户确认未改动」与「人工调整」不混算。
- 影响：只增字段与一条索引，不改实体关系、不改 spec 指标公式；未确认前，报告**只能**依据 `ClusterMember` 是否存在做近似，且**不得声称已准确区分**。

**状态汇总（2026-12-14）**

- **已关闭（含裁决）**：Q-1（文件名核实）、Q-2、Q-3、Q-4、Q-5、Q-6、Q-7、Q-8、Q-9、Q-10。这些事项**不得再标注为待确认**，也不得在后续轮次中被重新打开，除非有新的裁决依据。**注：Q-3 的关闭指词表规则与字段清单获接受，不代表 21.4 中标注「待固化 / 待确认」的具体代码值已经确定（见 21.4）。**
- **仍待验证（实施阶段，非设计缺陷）**：Q-9 的 KMS 四项能力（部署前核实）、Q-10 的历史来源回填（若有历史数据）、Q-8 的抽样快照流程约束（验收时如实记录）、Q-3 的代码表落表（DDL 前）。
- **未决结构性问题**：**无**。19.2 A 类已清零。

### 21.4 Q-3 枚举/受控词表清单（2026-12-16 M0 词表已固化；来源核实两字段留待 M4/T121 前确认）

> **状态口径**：2026-12-16 已固化 `AuditEvent.action_type`（含统一人工核查 `manual_verification`）、`AuditEvent.result_status`（`succeeded`/`failed`）、`DeletionTombstone.backup_cleanup_status`（`pending`/`in_progress`/`completed`/`failed`）、`KnowledgeSourceLink.locator_type`（`page`/`section`/`paragraph`/`unspecified`）。仅 `KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 的具体值域及聚合规则留待 M4（`T121` 开工前）设计确认，**首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列，不阻塞 M0 建表**。

> 表中「字段」一律使用**真实字段名**（不把不同实体的状态都写成泛化 `status`）；「来源」区分 spec 明确规则与数据库物理设计；「状态边界」说明是否与其他实体状态独立，防止把版本状态、任务状态、对象状态混为一谈。

| 实体 | 字段 | 允许值 | 值的含义 | 来源 | 状态边界 |
|---|---|---|---|---|---|
| KeyVersion | `status` | active / rotating / retired / destroy_pending / destroyed | 版本 DEK 生命周期 | 物理设计（语义源自 8.10.6/8.10.7） | **版本级唯一权威**；不表示任务状态，不受 `CleanupTask.status` 赋值 |
| KeyGroup | `rotation_status` | none / rotating / completed / failed | 组级 **DEK 版本轮换**流程 | 物理设计 | 组级；**不含 KEK 轮换**（11.4.3），不与 `KeyVersion.status` 互相推导 |
| KeyVersion | `migration_status` | none / pending / in_progress / completed / failed | 该版本迁移进展 | 物理设计（8.10.7 约束） | 版本级权威；`KeyGroup.migration_status` 为其派生汇总 |
| KeyGroup | `migration_status` | 同上 | 组级派生汇总 | 物理设计 | **派生值**，不得反向覆盖版本级 |
| KeyGroup | `deletion_domain` | 至少 backup / model_credential / owner_credential（可扩展） | 删除域 | 物理设计（8.10.6 原则） | 组级；与 `DeletionTombstone.deletion_scope` 同一词表 |
| DeletionTombstone | `deletion_scope` | 与 `deletion_domain` 同一词表 | 删除范围 | 物理设计 | 对象级；不表示密钥版本状态 |
| DeletionTombstone | `purge_status` | **pending / in_progress / completed / failed（2026-12-15 D-02 确认）** | 对象级清理进度：待清理/执行中/清理验证完成/失败待处理 | **2026-12-15 所有者确认**；语义源自 8.8.6/8.10.1/8.10.7 | **对象级**；NOT NULL、初值 pending；`completed` 不代表密钥版本已销毁；不增 overdue/blocked/partially_completed/cancelled |
| DeletionTombstone | `key_destruction_status` | **not_started / in_progress / completed / failed（2026-12-15 D-03 确认）** | 该对象涉及密钥版本销毁的进展；NULL=对象不涉及密钥/不适用 | **2026-12-15 所有者确认**；聚合规则见 11.5 | 对象视角汇总；`KeyVersion.status` 唯一权威、不得反向更新；不增 pending_review |
| DeletionTombstone | `backup_cleanup_status` | **pending / in_progress / completed / failed（2026-12-16 确认）** | 备份清理子项进度（对象视角） | 2026-12-15 D-02 方案 A + 2026-12-16 确认；db-design 11.5/11.6 | 仅备份子项进度；NOT NULL、初值 pending；`purge_status` 为对象级总状态；不得覆盖 `purge_status` |
| ContentAccessList | `access_mode` | normal / temporary_channel | 访问通道 | **spec 8.3.3（已明确）** | 记录级；不表示任务状态或解锁状态 |
| ContentAccessList | `access_status` | **open / blocked（2026-12-15 D-04 确认）** | 内容单元开放状态：开放/阻塞 | **2026-12-15 所有者确认**；spec 8.3.7/8.3.8 | 记录级；NOT NULL、创建任务时预建清单初值 blocked；不增 pending/closed/temporary_unlocked/formal_unlocked；**不得**用于推导掌握度或任务完成 |
| ContentAccessList | `access_basis.threshold_decision` | applied / not_applicable_no_prerequisite / not_applicable_content_independence | 本次判定是否使用掌握度阈值 | 物理标记（4.7） | 仅判定依据标记，非业务状态，不进 spec 语义 |
| ContentAccessList | `access_basis.content_independence.result` | independent / dependent / undetermined | 内容独立性判定 | **spec 8.3.7（已明确）** | 判定结果；`undetermined` 不得视为可开放 |
| CleanupTask | `cleanup_type` | backup / primary_storage / derived_artifact / key_destruction / log_retention | 清理类型 | 物理设计 | **对象级清理与版本级销毁在同一字段上区分**，但不共享状态语义 |
| CleanupTask | `status` | 待执行 / 执行中 / 已完成 / 部分完成 / 失败 / 已取消（六态） | 后台任务状态 | **spec TBD-43（已明确六态）** | 任务级；**不新增「待复核」第七态**，复核写在 `target_snapshot.review_status` |
| AnalysisTask | `task_status` | 同上六态（含已取消） | 上传分析任务状态 | **spec TBD-43、7.2.10** | 任务级；**指标 1 分母**由「是否入队」决定，不由本字段回溯改写 |
| DataImportJob | `execution_status` | **pending / in_progress / completed / partially_completed / failed（2026-12-15 D-05 确认）** | 导入任务执行状态；不增 cancelled | **2026-12-15 所有者确认**；spec 8.11.3、TBD-43 异步任务 | 任务级；创建 pending、用户确认后 in_progress；逐条结果另存 `DataImportItem.item_status` |
| DataImportItem | `item_status` | **pending / succeeded / failed（2026-12-15 D-05 确认）** | 逐条导入结果；不采用 skipped | **2026-12-15 所有者确认**；spec 8.11.3 | 条目级；失败不得标成功；重复/冲突未裁决保持 pending 由 `conflict_snapshot` 表达；不增 needs_user_decision |
| KnowledgeEntry | `buffer_status` | **in_buffer / assigned（2026-12-15 D-06 确认）** | 条目缓冲区状态投影：在缓冲区/已归类 | **2026-12-15 所有者确认**；spec 3.1/8.8.1 | 条目级；branch_id 为结构权威、与 buffer_status 同事务维护并校验对账；独立于知识点生命周期；不混入六态/无法判定 |
| BackupRecord | `backup_type` | daily / weekly / monthly / protection / manual | 备份类型 | **spec 8.10.3（已明确）** | 对象级；不表示密钥状态 |
| LearningTask | `task_status` | 待开始 / 进行中 / 已完成 / 已延期 / 已跳过 / 已取消 | 任务六态 | **spec 8.4.1（已明确）** | 任务级；**指标 5 唯一权威**（8.4.3 口径） |
| LearningTask | `execution_marker` | 受限执行 / 阶段性完成 | 执行期标记 | **spec 8.3.8、8.4.1（已明确）** | **非第七/第八种状态**，不参与六态流转，不计完成率分子 |
| KnowledgeDependency | `dependency_kind` / `status` | hard/non_hard；pending/active | 依赖类型与状态 | **spec 8.1（已明确）** | 关系级；候选不约束学习顺序 |
| KnowledgeDependency | `source_layer` | L0 / L1 / L2 / L3 | 来源层 | 物理设计（spec 术语存在） | 关系级；不表示依赖强度 |
| AIInvocation | `usage_truth_status` | actual / estimated / pending_verification / unavailable | 用量真实性 | spec 7.2.4、8.12.3.1（语义已定；9.4 已列明） | 调用级；不得以估算冒充实际；`pending_verification` 仅属本字段 |
| AIInvocation | `status` | **pending / running / succeeded / failed（2026-12-15 D-07 确认）** | 本次实际调用的执行状态：创建/已发出未终结/明确成功/明确失败 | **2026-12-15 所有者确认**；spec 8.12.3.1、REQ-101；Plan 7.5 Q-09 | 调用级；NOT NULL、创建初值 pending；与 `usage_truth_status` 独立记录、不得混用；`pending_verification` 不属于本字段；API DTO 与数据库代码值一致；AITask.status 任务级独立 |
| AuditEvent | `action_type` | **create / update / delete / archive / recycle / restore / purge / confirm / reject / revoke / replace / plan_activate / config_change / backup / key_rotate / key_destroy / manual_verification（2026-12-16 确认，可扩展业务动作代码）** | 重要业务操作的动作类型（Q-04 统一人工核查动作为 `manual_verification`） | db-design 11.1、9.4（Q-04 + D-08 + 2026-12-16 固化）；spec 8.12.3.1、REQ-110 | 审计事件级；复用统一词表，不按 A/B/C/D 拆四个核查动作；A/B/C/D 结论写入 `result_status` 与 `after_summary` |
| AuditEvent | `result_status` | **succeeded / failed（2026-12-16 确认）** | 审计动作执行结果 | db-design 11.1（D-08 + 2026-12-16 固化） | 审计事件级；与 `action_type` 分离，表达动作成功或失败 |
| KnowledgePoint | `source_verification_status` | **M4/T121 前待确认（首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列；示例语义「已核实/待核实/来源信息不完整等」；D-12 确认其表达知识点整体层面来源核实情况）** | 知识点整体来源核实情况 | spec 8.9.5/REQ-108（语义）；db-design 4.3/4.13（2026-12-15 D-12 + 2026-12-16 分期） | 知识点级；不得与 `KnowledgeSourceLink.verification_status` 互相覆盖；值域/聚合规则留待 T121 开工前确认，不阻塞 M0 建表 |
| KnowledgeSourceLink | `locator_type` | **page / section / paragraph / unspecified（2026-12-16 确认）** | 来源定位类型：页码/章节小节/段落/定位不完整 | 2026-12-15 D-12 + 2026-12-16 确认；spec 8.9.5/REQ-108；db-design 4.13 | 单条来源关联级；精确定位不可用时记 `unspecified`，不得伪造定位 |
| KnowledgeSourceLink | `verification_status` | **M4/T121 前待确认（首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列；D-12 确认若保留则表达单条来源关联自身核实情况）** | 单条来源关联自身核实情况 | 2026-12-15 D-12 + 2026-12-16 分期；spec 8.9.5/REQ-108；db-design 4.13 | 来源关联级；不得与 `KnowledgePoint.source_verification_status` 互相覆盖；5 项设计问题留待 T121 开工前确认，不阻塞 M0 建表 |
| EvidenceValidityPolicy | `policy_status` | undetermined / proposed / validated / active | 有效期策略状态 | **spec REQ-155（已明确）** | 策略级；`undetermined` 不得视为永久有效 |
| ClusterRecord | `result_status` | completed / unable_to_determine / failed | 聚类结果 | **spec 8.7（已明确）** | 判定级；`unable_to_determine` 不生成条目 |
| KnowledgeEntry | `branch_assignment_source` | cluster_auto / user_manual / cluster_accepted / cluster_adjusted（历史未知可为 NULL/`unknown`） | 归类来源 | **2026-12-14 裁决落地（物理补充）** | 条目级；决定指标 3 分母归属，人工指定/调整不得计入自动归类 |
| KnowledgeEntry | `branch_assigned_at` | DATETIME(6) | 归类结果形成/最后变更时间 | **2026-12-14 裁决落地** | 与 `branch_assignment_source` 成对，历史变更由 `AuditEvent` 保留 |

> 说明：`AuditEvent.action_type`（含 `manual_verification`）、`AuditEvent.result_status`（`succeeded` / `failed`）、`DeletionTombstone.backup_cleanup_status` 及 `KnowledgeSourceLink.locator_type` 已于 2026-12-16 在上表完成固化；人工核查动作 A/B/C/D 结论写入 `result_status` 与 `after_summary`。

**说明**：

1. 原表中 `status | KeyGroup.rotation_status` 一行**字段名错误**，已按实际定义更正为 `rotation_status | KeyGroup`；并同步核对 `CleanupTask.status`、`AnalysisTask.task_status`、`DataImportJob.execution_status`、`DeletionTombstone.purge_status` 等真实字段名。
2. 本表登记「文档中已使用、但词表尚未固化」的字段；未列出的按同一流程在 DDL 前补齐。
3. 凡 spec 已明确语义者，代码值必须能一一映射回 spec 术语；**不得新增、删除或改变 spec 已定义的状态**。
4. 「待固化 / 待确认」不等于已决；在具体代码值获确认并写入本表前，相关字段不得进入 DDL，实施 Agent 不得自造。

**Q-1～Q-10 均已关闭（见 21.3）；本表中 M0 建表所需的全部枚举/受控词表（含 D-02～D-07 七字段、`AuditEvent.action_type`/`result_status`、`DeletionTombstone.backup_cleanup_status`、`KnowledgeSourceLink.locator_type`）均已于 2026-12-16 确认固化；仅 `KnowledgePoint.source_verification_status` 与 `KnowledgeSourceLink.verification_status` 的具体值域及聚合规则留待 M4（`T121` 开工前）确认，首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列。**
