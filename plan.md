# TrellisLearn 技术实施方案（plan.md）

> **版本：** 0.16（基于 v0.15；2026-12-18 M1 正式验收后文档一致性收尾）  
> **编制日期：** 2026-12-14  
> **修订日期：** 2026-12-14（v0.12，Q-01 / Q-04 / Q-06 裁决落文）；2026-12-15（v0.12.1 定点修订；v0.13 补充字段状态、API/DTO/流程/门禁说明）；2026-12-16（一致性校准并完成架构复核签核）；2026-12-18（v0.14 批次一阶段范围受控修订：D-M1-03 / D-M1-04 B 类 / ISS-07 Owner 身份；v0.15 M1 收尾：D-M1-01/D-M1-02/D-M1-04 A 类/D-M1-05/D-M1-06 设计与实现校准）；2026-12-18（v0.16 M1 正式验收后 2.3.1/2.3.2/7.5/7.6 现状与 19.4 台账一致性收尾）  
> **状态：** **M0 已完成**；**M1 已获授权并完成主体实施与收尾工作；M1 正式验收通过（2026-12-18，依据实际测试与证据：后端 139/139、前端 23/23、E2E 1/1）**；**M2/M3/M4/M5 尚未启动，M1 通过不自动授予 M2 启动授权**；**v0.16 为 M1 正式验收后的文档一致性收尾修订，待项目所有者复核签核**  
> **治理依据：** `.codebuddy/rules/constitution.md` v3.2（工程治理最高优先）、`AGENTS.md` v3.2（执行协议）  
> **业务依据：** `spec.md` v0.9.8（**2026-12-16 已冻结签核**）  
> **数据库依据：** `db-design.md`（**2026-12-16 定稿签核版**，含第 19.4 节待关闭事项台账）  
> **适用范围：** 为 `tasks.md`、接口设计、页面设计、测试设计与 M1 实施提供技术蓝图；本文件不构成 M2/M3/M4/M5 业务开发、部署或上线授权。

**冻结与落文说明（2026-12-14 原基线冻结；2026-12-15 v0.13 修订；2026-12-16 完成复核签核）**

**原冻结与第二阶段修订签核状态**：本文件原技术基线于 2026-12-14 冻结；2026-12-15 按项目所有者对 D-02～D-14 的批准形成 v0.13；2026-12-16 同步更新 1.1 基线引用、4.6.4/4.6.5 词表口径与 6.2 测试用例状态码后，**经项目所有者确认完成 v0.13 架构复核与冻结签核**。**文档冻结与裁决落文不等于实现完成，也不等于验证通过。**

**2026-12-18 v0.14 阶段范围受控修订说明**：按项目所有者已批准的 **D-M1-03（方案 1）**、**D-M1-04 B 类（方案 B1）**、**ISS-07（方案 O-3）** 修订 `plan.md` 的里程碑范围、生命周期职责边界、AC-21 阶段归属与 Q-04 Owner 身份/审计主体说明。本次修订仅落文阶段范围与设计口径，**未修改 `spec.md`/`db-design.md`**，未新增字段、表、受控词表或 DDL。

**2026-12-18 v0.15 M1 收尾设计与实施校准**：按已批准决策完成 D-M1-01（AC-25 重上传匹配与目标选择/版本追加/旧评估保留/计划提议）、D-M1-02（AC-04 分析后重复检测与三选项裁决，选择前不产生知识数据变更）、D-M1-04 A 类（依赖变化→pending `AdaptationProposal`）、D-M1-05（Q-04 C-2 受控执行结果证据）、D-M1-06（T109 真实 MySQL 并发核查测试）及 ISS-07 Owner O-3 的实现与验证。**未修改 `spec.md` 与 `db-design.md`，未新增数据库字段、表、枚举/CHECK 或 DDL 迁移**；设计细节见 4.6.2、4.6.6 及 `docs/evidence/m1/M1-remaining-decisions-closure-report.md`。**M1 正式验收通过（2026-12-18）**，但 M2 启动仍须项目所有者另行授权。

**已裁决并落文、且 M1 范围已实现/验证：**

- **Q-01**：撤销后同端点重建必须进入「待确认」；规则见 `spec.md` 8.1.2、`plan.md` 2.3.2/4.2/6.2。**M1 实现与验证已完成（T103/T104/T113，证据见 `tasks.md` 与 `M1-final-backend-tests.log`）。**
- **Q-04**：结果未知调用的 Owner 人工核查流程（结论 A/B/C/D、审计与账本边界）；规则见 `spec.md` 8.12.3.1、`db-design.md` 9.4～9.6/11.1/15.3、`plan.md` 4.2/4.3/5.5.1/6.2。**M1 已实现主体、C-2 受控执行结果证据、T109 真实 MySQL 并发测试及 ISS-07 Owner O-3 身份/审计主体并留存证据。**
- **Q-06**：`DependencyHistory.dependency_id` 采用 `ON DELETE SET NULL`；见 `db-design.md` 4.10/15.1/15.3、`plan.md` 2.3.2/4.2/5.5/6.1/6.2。**M1 规则、DDL、MySQL 实测与集成测试证据已留存。**

**仍为能力缺口（Plan 范围决定，非裁决）：** Q-02（历史分支快照）、Q-03/Q-07（导出任务幂等键与步骤级检查点），本版不扩展，不得表述为已解决。

**DB Design 19.4 的 40 项实施验证按最新台账区分状态（详见 7.6）**：DDL-01～05 已于 2026-12-17 关闭；IMP-01 已按 T016/T017 完成 M1 设计评审、实现与恢复测试（DB Design 原文状态冲突已登记，待项目所有者处理）；TST-03 为部分完成（Q-06 撤销依赖集成测试 6 项通过，连接池/并发/锁等待压测 T061 属 M5 未开始）；其余 M4/M5 验证项尚未执行，不得标记为验证通过。

**冻结边界：**

1. 后续 `tasks.md` 可以依据本技术基线进行任务规划，但必须继承上述能力缺口、M4/M5 未执行验证事项与验证门槛；M1 已通过验收的范围以 `tasks.md` 与 `docs/evidence/m1/` 证据为准，不因此提前关闭后续阶段验证。
2. 已裁决事项按裁决实现，**不得回退为候选方案**，也不得擅自替换方案；涉及新的业务规则变更仍须遵循 `AGENTS.md` 熔断机制。
3. 若后续裁决改变业务规则、技术方案、接口契约或关键约束，必须先更新对应权威文档，再恢复相关实施。
4. `spec.md` v0.9.8 与 `db-design.md`（2026-12-16 定稿签核版）已完成签核；`plan.md` v0.15 为 2026-12-18 M1 收尾修订（待项目所有者复核签核）；**M0 已完成，M1 已获授权并完成主体与收尾工作、M1 正式验收通过；M1 通过不自动授予 M2/M3/M4/M5 启动授权、部署或上线授权**，后续阶段启动仍须按治理流程另行取得项目所有者授权。

---

## 1. 审查结论与架构决策

### 1.1 文档基线与权威关系

| 文档 | 当前基线 | 权威职责 | 本方案处理规则 |
|---|---|---|---|
| `spec.md` | v0.9.8 已冻结签核（2026-12-16） | 业务行为、范围边界、业务不变量、REQ、AC、NFR、TBD 与实测门槛的唯一事实来源 | 任何业务语义冲突均以 Spec 为准；Plan 不得反向定义需求 |
| `db-design.md` | 2026-12-16 定稿签核版 | 已确认实体、字段、关系、主外键、索引、约束、事务边界、删除与保留策略 | 作为当前持久化设计基线（逻辑与物理设计）；Plan 不得擅自增删实体、字段或改变已裁决结构 |
| `.codebuddy/rules/constitution.md` | v3.2，已提供 | 项目治理与工程原则（工程治理最高优先） | 已完成原则核对：文档裁决、真理、验证、极简、演进、失败显式、人机责任七项原则均与本方案一致，未发现原则性冲突 |
| `AGENTS.md` | v3.2，已提供 | 项目执行规范、变更与熔断流程 | 已完成执行协议核对：编码前裁决、目标驱动闭环、外科手术式修改、先证后码、熔断机制与本方案流程一致，未发现原则性冲突 |

**工程治理优先级**：`.codebuddy/rules/constitution.md` > `AGENTS.md`。二者约束本 Plan 的编制过程、变更流程与交付要求；`AGENTS.md` 将宪法转化为可执行 SOP，不得反向削弱宪法原则。

**业务事实优先级**：`spec.md` > `plan.md` > `tasks.md` > 既有代码。业务行为、范围边界与验收标准只能由 `spec.md` 定义；`plan.md` 在其约束下给出技术实现路径；`tasks.md` 只拆解执行；既有代码是当前实现状态，不是事实来源。

**数据库设计定位**（`db-design.md`）：
1. `spec.md` 决定业务行为、业务范围与验收标准。
2. `db-design.md`（2026-12-16 定稿签核版）是当前持久化设计基线（逻辑与物理设计），约束实体、字段、关系、索引、约束、事务边界与数据生命周期实现。
3. `plan.md` 必须在 Spec 与 DB Design 的既定约束下制定技术实现方案，不得擅自增删实体、字段、索引或改变已裁决结构。
4. `tasks.md` 只能拆解执行任务，不得反向改变上述权威文档。
5. `db-design.md` 不得反向改变 Spec 已裁决的业务语义；两者冲突时以 Spec 的业务语义为准，并立即登记冲突、停止相关实现，不得由开发人员自行择一。

> 两套优先级分别作用于**治理**与**事实**，不得合并成一条含义不清的排序：治理优先级回答「谁约束流程与质量」，业务事实优先级回答「谁定义需求与数据」。`plan.md` 同时受两者约束。

### 1.2 系统定位与产品边界

TrellisLearn 是私人部署、单一所有者使用的个人自适应学习系统。核心价值链为：多模态资料输入 → 知识抽取与治理 → 知识依赖与版本管理 → 学习评估 → 学习计划与任务执行 → 统计分析与数据保护。

首期必须遵守：

- Web 应用；浏览器通过后端 API 使用系统，不交付原生桌面客户端。
- 单一 Owner 账户；不建设多用户注册、复杂 RBAC、多租户或协作体系。
- 首期联网使用；不支持离线写入、离线同步或多端冲突合并。
- 原始资料分析输入仅 PNG 与 Markdown；结构化知识 JSON 导入是独立流程，不进入原始资料的大模型分析链路。
- 不建设智能学习助手、RAG 问答、对话式辅导或开放式知识库问答。
- 首期不启用依赖可信度的正式自动解锁；仅按 Spec 提供受约束的临时学习通道。
- 首期正式题目由用户创建和维护，不实现 AI 自动出题。

### 1.3 Spec 审查结论

**已明确且必须实现的业务规则**：

1. 知识组织：条目与知识点分离；分支树最多五层；缓冲区条目不得进入主图谱、正式计划、分支统计或依赖引用。
2. 依赖治理：L0/L1/L2/L3 分层产生；候选依赖与已生效依赖两态；L0/L2 候选必须用户确认；L3 用户编辑拥有最终裁决权（BI-10），可覆盖 L0/L1/L2 产出，且不得被旧候选结果静默覆盖；已生效边发生实质性变更（含类型变更）必须重新进入待确认，仅说明文字修订可保持生效；仅同一分支的已生效硬依赖约束学习顺序；禁止循环依赖。
3. 聚类：独立确定性 Complete-linkage；首期阈值 0.82；簇内任意两条目均须达阈值；自动建分支至少 3 条有效缓冲区条目；相同输入、算法版本和参数必须得到相同结果；无法判定不得生成条目。
4. 掌握度：掌握度与可信度分离；首期证据权重为测试 35%、自评 10%、理解 25%、应用 30%；缺失维度按适用维度归一化，不按 0 处理；无有效证据为待评估，不显示 0%。
5. 正式前置资格：掌握度阈值初始 70%，全局默认、分支可覆盖；还必须满足可信度与当前知识版本适用性。首期正式自动解锁不启用，TBD-22A/22B 完成验证并取得相应启用批准后另行开放。
6. 学习计划：任务六态与执行期标记分离；TodoList 属学习计划中心；计划结构变更须用户确认并产生新版本；执行状态变化不产生计划结构版本；用户手动调整不得被系统静默覆盖。
7. 统计：原始计划完成率与有效任务完成率并行；取消/跳过对两者分母规则不同；受限执行、阶段性完成不计入任何完成率分子；历史统计按当时计划版本与状态快照计算。
8. 数据治理：知识语义版本完整快照；评估证据与知识版本关联；归档、回收站、彻底删除、密钥版本销毁是不同维度；备份恢复必须先应用删除墓碑。
9. AI：模型配置、任务、实际调用、用量、配额账本与性能测量分离；全局/单模型/单次请求硬配额并发预留；禁止静默切换备用模型；API Key 不得暴露给浏览器或日志。
10. 安全：Owner 密码认证；公网或跨不可信网络访问必须 TOTP；会话安全；本机/局域网访问也不得默认免认证；部署边界默认私人环境。

**架构层面仍待实测/关闭的事项（不是 Spec 缺陷）**：

- 可信度算法与最低阈值、证据类型有效期、多目标相关度聚合公式。
- 五类质量检测阈值、耗时异常值阈值、上传并发与队列容量。
- 聚类特征提取、相似度归一化、中文预处理、OCR 特征和 0.82 阈值效果。
- 模型性能基准与 SLA、中文全文检索效果。
- KMS/OS 密钥库能力、恢复凭据、密钥轮换与不可恢复性验证。
- MySQL 8.0.43 CHECK、生成列、NULL 唯一性及组合外键能力实测。

上述事项必须使用状态/配置/实验结果显式表达，不能在代码中填入未经确认的默认值。

### 1.4 核心架构决策

| 决策 | 选择 | 候选与取舍 | 来源 |
|---|---|---|---|
| AD-01 应用形态 | **模块化单体（Modular Monolith）**，单一后端部署单元 | 微服务会引入远程事务、部署、观测和数据一致性成本；当前单用户私人部署与单一 MySQL 基线不需要服务拆分 | spec 4.2、4.3、8.14；db-design 2 |
| AD-02 业务组织 | 按业务域模块化，模块内按 Interfaces / Application / Domain / Infrastructure 适度分层 | 不采用全局大而全 DDD 框架；只有复杂规则与事务一致性处引入领域对象/服务/仓储抽象 | spec 7.5；db-design 2、15 |
| AD-03 异步任务 | 首期采用**数据库持久化任务 + 有界后台 Worker** | 不先引入 Kafka/RabbitMQ/Redis；任务已有持久化实体，**部分任务具备专用幂等键与唯一约束**；Worker 按各任务实际数据模型落实重复提交识别、任务领取、重试与状态追踪，**不将幂等能力泛化至所有任务类型**（如 `DataExportJob` 无幂等键，见 3.5、7.1 能力矩阵、7.5 Q-03）；若实测吞吐或多实例协调不满足，再另行评估消息中间件 | spec REQ-92、NFR-02/03/14；db-design 5、9、12.3、15.4.1 |
| AD-04 持久化 | MySQL 8.0.43 + InnoDB + MyBatis；Flyway 版本化迁移（DDL 前验证） | 不引入 JPA 自动建模，避免 ORM 隐式 SQL/级联与冻结组合约束冲突；不使用 JSON 替代关系数据 | db-design 1.2、3、14、15 |
| AD-05 AI 接入 | 后端统一模型网关 + OpenAI 兼容协议首期适配器 + `RestClient` | 不把服务商 SDK 直接散落在业务模块；不承诺任意服务商只填 URL 即可用；非兼容协议后续独立适配器 | spec 8.12.1～8.12.10；db-design 9 |
| AD-06 前端 | Vue 3 + TypeScript 单页 Web 应用；同源部署优先 | 不采用微前端/BFF；前端只呈现业务状态、调用 API 与协调交互，不持有业务权威规则 | spec 4、8.14；db-design 2 |
| AD-07 密钥管理 | 统一 Key Management Port；首期按 DB Design 的 KMS 方案 A 作为目标，但部署前必须验证四项 KMS 能力 | 不绑定某个云厂商；若稳定别名、旧版本保留、透明历史解包、可核验轮换记录任一不具备，不得直接实施 A，须重评 B 并取得裁决 | spec 8.10；db-design 11.4.3、19.4 DEP-01/02/03 |
| AD-08 搜索与图谱 | MySQL 索引/必要 FULLTEXT + 应用层依赖图遍历；服务端分页、局部图谱 | 不引入 Elasticsearch/图数据库/向量数据库；中文全文检索与 1,000 节点渲染按实测决定是否需要扩展 | spec NFR-01；db-design 14、17、19.4 PAR-08/TST-04 |

### 1.5 不引入的架构复杂度

首期明确不预建：微服务、Kubernetes、服务网格、CQRS、事件溯源、Outbox、BFF、微前端、复杂 RBAC、多租户、通用插件市场、RAG、离线同步、分布式缓存体系、消息队列集群、独立向量数据库、独立搜索集群。

这些技术只有在明确需求或实测证据证明模块化单体无法满足时，才允许提出新方案；不得以“未来可能需要”为理由提前引入。

---

## 2. 领域建模与核心业务规则

### 2.1 业务模块与权威数据归属

| 模块 | 权威数据与职责 | 不允许承担的职责 |
|---|---|---|
| 学习工作台 | 聚合今日任务、待复习、待处理、进度、最近记录与快捷入口 | 不建立独立任务、掌握度或学习记录数据 |
| 资料中心 | OriginalFile、AnalysisTask、AnalysisTaskHistory、ParsingArtifact、UploadResourcePolicy；原始资料、上传与解析历史 | 不覆盖原始文件；不直接裁决知识结构或依赖生效 |
| 知识库管理 | KnowledgeBranch、KnowledgeEntry、KnowledgePoint、ContentUnit、标签、来源、版本、依赖、聚类与分支提议 | 不维护掌握度、正式学习任务或评估证据 |
| 知识评估中心 | AssessmentQuestion/Version、Attempt、Evidence、AssessmentRecord、KnowledgeMastery、EvidenceReview、错题与错因 | 不把任务完成当掌握；不覆盖历史评估 |
| 学习计划中心 | LearningGoal/Link、LearningPlanVersion、DailyTaskGroup、LearningTask、LearningTimeRecord、Estimate、Calibration、Readiness、Priority、AdaptationProposal | 不自行改写知识内容、掌握度或依赖；不静默确认计划 |
| 学习分析中心 | LearningReport、LearningReportMetric、QualityScan、QualityIssue 与历史 | 只读汇总，不反向修改知识、评估、任务或计划 |
| 系统配置中心 | AIModelConfig、用途映射、价格版本、配额策略/账本、SystemConfig/Version、ConfigRule/Version、备份策略、密钥组 | 不成为业务模块第二套配置权威；不得保存秘密明文 |
| 横向治理 | AuditEvent、SystemLog、Backup/Restore、DeletionTombstone、CleanupTask、通知、导入导出、认证会话 | 不混用运行日志与永久业务审计；不把普通导出当备份 |

### 2.2 领域模型与抽象边界

- **实体**：以 `db-design.md` 已定义的业务主实体为准；本 Plan 不新增持久化实体。
- **值对象/快照**：用于不可变计算依据，例如 `dependency_snapshot`、`goal_snapshot`、`estimate_snapshot`、`access_basis`、`calculation_basis`、`data_scope_snapshot`。快照仅保存当时事实，不成为第二权威数据源。
- **聚合/一致性边界**：只在事务需要共同提交的操作中形成逻辑聚合，不要求每张表都有独立 Aggregate Root。
  - 知识创建/编辑边界：条目、知识点、首个/新 KnowledgeVersion、来源链接、AuditEvent。
  - 依赖裁决边界：当前 KnowledgeDependency、DependencyHistory、影响分析记录；L0/L1/L2 候选与 L3 用户编辑共用同一裁决边界，来源层级由后端写入。
  - 评估提交边界：AssessmentEvidence、AssessmentRecord、KnowledgeMastery、审计。
  - 计划版本切换边界：AdaptationProposal、LearningPlanVersion 当前 active 指针、审计。
  - AI 调用边界：AITask（业务任务去重，`idempotency_key` UNIQUE）、AIInvocation（每次真实调用，`request_id` UNIQUE）、额度预留、AIUsageRecord 与 AIQuotaLedger；业务任务标识与实际调用标识分离，不共用同一唯一约束。
  - 删除/密钥销毁边界：DeletionTombstone、CleanupTask、KeyVersion；外部 KMS 调用采用补偿收敛，不假设跨系统原子事务。
- **领域服务**：仅用于跨实体规则，如依赖环检测、前置资格判定、掌握度综合评估、计划优先级/日程分配、聚类、配额预留、删除影响分析。
- **仓储/网关**：MyBatis Mapper 是数据访问实现；仅复杂事务边界通过应用层端口/仓储封装。外部模型、文件存储、密钥管理、时钟、通知等通过 Port/Gateway 隔离。
- **查询模型**：复杂列表、工作台聚合和报告查询允许使用面向查询的 DTO/Mapper，不要求所有查询都穿过完整领域对象。

### 2.3 核心状态机与不变量

#### 2.3.1 知识点生命周期（六态）

```mermaid
stateDiagram-v2
    state "待整理" as Organizing
    state "待确认" as PendingConfirmation
    state "有效" as Effective
    state "待复核" as ReviewPending
    state "已归档" as Archived
    state "已废弃" as Deprecated
    Effective --> Archived: 用户确认
    Effective --> Deprecated: 用户确认
    Archived --> Effective: 审核并确认
    Deprecated --> Effective: 重新审核并确认
```

图中只画出 Spec 8.8.5 明确列出的转换；待整理、待确认、待复核的其他转换条件须按对应场景/REQ 实现，不得由该图推断。回收站与彻底删除不是知识点生命周期第七/第八态；缓冲区状态属于 KnowledgeEntry；删除流程另由 DeletionTombstone 管理。

- **M1 基础生命周期治理责任（2026-12-18 D-M1-03 方案 1）**：AC-172～177 的**基础生命周期治理属于 M1 正式验收责任范围**，由 M1 任务承接：归档知识不得进入新计划、推荐和日常任务，并保留知识内容、来源、历史评估、学习记录及必要关联；废弃知识不得进入新计划、推荐、正式任务和新的前置判断，并保留历史与必要关联；已归档恢复为有效必须经过审核和用户确认，已废弃重新启用必须重新审核内容并经用户确认，不得自动恢复；归档、废弃不得自动删除历史学习、测试及必要审计记录；存在下游有效依赖时必须触发依赖待复核，不得静默解除、转移或虚构替代关系。M4 仅负责回收站、30 天恢复、彻底删除及逐项确认、删除墓碑等完整数据治理，并复用/回归 M1 已建立的基础生命周期与依赖复核能力，不再把 AC-172～177 作为 M4 重复主要实施责任。
- **当前实现与验收状态（2026-12-18 已完成）**：按 D-M1-03 方案 1，T122/T123 已实现并通过验收——生命周期 confirm/archive/deprecate/restore 状态流转、审核恢复与废弃重新审核、状态变更原因/操作来源/历史与审计、计划过滤、下游有效依赖触发 `dependency_review` 待复核及查询/处理闭环均已落地；保留知识内容/来源/历史评估/学习记录与必要关联，不静默解除/转移/虚构替代。AC-172～177 已纳入 M1 正式验收通过（`KnowledgeLifecycleApiTest`、`lifecycle.spec.ts`、E2E；证据 `docs/evidence/m1/T122-T125-backend-tests.log`、`M1-final-backend-tests.log` 139/139、`T032-e2e-run.log`）；未新增生命周期状态、字段或受控词值。详细 API 与状态转换口径见 4.6.6。
- **AC-173 替代知识点关系边界（保留）**：当前数据库没有明确的替代知识点关系字段或独立结构；不得自动虚构替代知识点、不得因知识点废弃自动创建替代关系、不得静默转移下游依赖，不存在替代对象时必须如实保留事实；当前实现以既有 `knowledge_dependency` / `dependency_review` / `impact_snapshot` 如实表达依赖待复核与无替代对象事实，未新增替代关系字段或表。后续如项目需要更完整的结构化替代关系能力，须单独进入 D-01 与 DDL 门禁流程并修订 `db-design.md`，本版不擅自扩展。

#### 2.3.2 依赖关系

```mermaid
stateDiagram-v2
    state "待确认（候选）" as Pending
    state "已生效" as Active

    [*] --> Pending: L0/L1/L2 系统候选，proposed
    [*] --> Active: L3 新建且非替换、校验通过，changed
    [*] --> Pending: L3 替换端点或撤销后同端点重建，待重新确认
    Pending --> Active: 用户确认，confirmed
    Pending --> [*]: 用户拒绝，rejected，历史保留且不自动重新生效
    Pending --> Pending: L3 修订，仍待确认，source_layer=L3
    Active --> Pending: 实质性变更，changed 后重新进入待确认
    Active --> Active: 仅说明文字修订且语义不变，changed 但不退回
    Active --> [*]: L3 用户撤销，revoked 且执行影响分析
```

> **图中「L3 替换端点 → 待确认」与「撤销后同端点重建 → 待确认」**：两者均已在 2026-12-14 裁决落文（场景 B 由 Spec 8.1.2 第 5 条推导；场景 C 由 Spec 8.1.2 新增规则明确）。Mermaid 以单一 `[*] --> Pending` 边表示「新建后即待确认」的两种入口，故不重复绘制；细节判定见下方场景 A / B / C。

- 依赖边只有「待确认 / 已生效」两态（DB Design 4.9）；拒绝与撤销不在依赖表引入第三态，只以 `DependencyHistory` 的 `rejected`/`revoked` 事件留痕。依赖待复核是受影响知识点的独立标记（`DependencyReview`，DB Design 4.11），不改写依赖边状态。
- **来源层级与裁决权**：`KnowledgeDependency.source_layer` 只由后端写入。L0/L1/L2 由服务端分析链路产生，进入「待确认」；L3 只由用户写接口产生（创建、修订、撤销），并拥有最终裁决权（BI-10、AC-23）。客户端不得提交或指定 `source_layer`，也不得通过 Owner 接口伪造系统候选来源层级。
- **L3 创建即裁决**（BI-10 / AC-23 的直接推导）：用户直接创建此前不存在、且**不命中「端点替换」或「撤销后同端点重建」判定**的新依赖边，通过同分支与无环校验后即为「已生效」，写 `changed` 历史并执行影响分析；校验不通过时整笔拒绝并显式返回原因，不得降级保存为「待确认」以弱化用户裁决。（命中场景 B / C 时按对应规则进入「待确认」，见下。）
- **替换与重建既有关系不得绕过重新确认（场景 A / B / C）**：
  - **判定基础（端点检索，不用「紧邻上一条」）**：以新关系的端点对为键，在 `DependencyHistory` 中检索该分支相关的 `revoked` 事件。**不得**以「同一分支内紧邻的上一条历史记录」作为唯一依据——否则用户撤销后先对同分支另一条依赖做 `changed`/`confirmed`，再重建原关系即可绕过检测。
  - **场景 C 撤销后以相同端点重建（两端完全相同）——已裁决规则（2026-12-14，Spec 8.1.2 已落文）**：存在**同端点对**的 `revoked` 记录时，新关系**必须进入「待确认」**，不得因两端相同而直接 active；须用户明确重新确认后才生效；原 `revoked` 记录保留，不覆盖、不恢复。判定只依赖端点对本身，不受中间插入的其他历史事件影响，也不受分支归属推导影响（同一对知识点只能在同一分支下建立依赖）。**方向性硬约束**：`(A→B)` 与 `(B→A)` 不是同一端点对，反向关系不得命中本规则，按场景 A 处理。
  - **场景 B 潜在替换（恰好共享一个端点）**：存在**恰好共享一个端点**的 `revoked` 记录，且该记录另一端点与新关系不同 → 新关系进入「待确认」，标注 `replacedDependencyRef`；该命中需通过分支一致性检查（见下方限制），不一致则不按 B 处理。此条由 Spec 8.1.2 第 5 条「对已生效依赖重新识别、修改或撤销时不得静默覆盖」推导，属 Plan 层保守实现（评审可对其严格程度提出异议）。
  - **场景 A 真正全新依赖**：不存在同端点对的 `revoked` 记录，也不存在通过分支一致性检查的共享端点 `revoked` 记录 → 通过同分支、防循环及其他既定业务校验后「已生效」。
  - **多条历史记录的确定性规则**：判定是**存在性判断**（命中任一相关 `revoked` 记录即成立），因此对历史条数、插入顺序与其他事件均不敏感，可复现；不得以「最近一条」「任意一条」决定结果。若需展示参考依据，命中集合按 `DependencyHistory.id` **升序**固定排序，取最早一条作为 `replacedDependencyRef` 展示；`occurred_at` 仅供展示，不参与判定或排序，**不设时间窗**，也不依赖服务端时钟。
  - **规则状态（Q-01 已裁决）**：Spec 8.1.2 已新增「撤销后以相同端点重建」8 条规则（2026-12-14，候选 A 已选定）；Plan 本节为其实施口径，**不再是候选方案**。待确认界面须展示命中的历史撤销记录与重新确认原因。
  - **判定实现（仅复用既有实体，不新增字段/实体）**：被撤销关系的端点读取 `DependencyHistory.prerequisite_public_id` / `dependent_public_id`（必要时以 `before_snapshot` 校正），当前关系读取 `KnowledgeDependency`；分支归属由 `KnowledgePoint` → `KnowledgeEntry` 推导。不新增列、新表，也不依赖服务端时钟。
  - **待确认期间与裁决**：新关系在确认前不得参与正式学习排序、前置判断与解锁；界面与接口须展示新旧关系、变更原因与影响分析；确认后转为「已生效」，拒绝后保留该关系的 `rejected` 记录与完整历史且不恢复旧关系；由依赖变化引起的计划调整只生成调整提议，用户确认后才创建正式计划版本（Spec 8.1.3）。
- **历史分支归属的可还原性限制（Q-02，本版不加字段；追溯局限保留）**：`DependencyHistory` **不保存历史分支快照**，因此不能保证完整还原依赖变更发生时所属的原分支；知识条目发生分支迁移后，旧历史分支归属可能无法还原。本版不扩展数据模型，**须承认历史追溯局限**（该局限不因本版范围取舍而消失）。实现约束：
  - 不得依据知识点**当前**所属分支伪造历史分支归属；
  - 场景 B 的「分支一致性检查」只使用**当前**归属作为当前事实，历史查询必须标注该分支为「当前推导值」而非历史快照；
  - 无法可靠判断时明确标记「分支归属无法还原」，不得将推断结果作为确定事实展示；
  - 不得因历史分支信息不足而错误阻断正常新建依赖（判为场景 A）；
  - **不得声称历史依赖检测在所有分支迁移场景下均完整可靠**：该限制对场景 B 带来两个方向的后果——①旧边原分支已迁移、当前推导为不同分支 → 漏判 B，存在**误放行**风险；②当前归属相同但历史原分支不同 → 误判 B，产生**保守误判**（多一次确认）。场景 C 不受此限制影响。两个后果均登记在 7.3 风险台账。
- **实质性变更必须重新进入待确认**（Spec 8.1.2 第 4、5 条）：对已生效边的依赖类型（hard ⇄ non_hard）变更，或系统重新识别导致的端点/关系实质变化，变更后的关系必须回到「待确认」，不得静默替换、不得就地保持生效。退回待确认期间，该边不参与正式学习顺序、前置条件判断与正式解锁；用户确认后方重新生效。
- **纯文字修订不退回**：仅修订 `rationale` 等说明文字，且端点与 `dependency_kind` 均未改变时，视为文档性修订：保持当前状态（已生效仍为已生效，待确认仍为待确认），追加 `changed` 历史，不要求重新确认，也不生成计划调整提议。文字修订不得夹带类型或端点变化。
- **实质变更与文字修订由后端判定**：语义是否实质变化由后端比对端点与 `dependency_kind` 得出，客户端不得自行声明「仅文字修订」以规避重新确认；端点变化不允许通过修订接口完成，须走替换接口（或撤销后按替换检测规则处理）。
- **历史与影响分析**：所有修订（含纯文字修订）都必须追加 `DependencyHistory`，保存变更前后快照、操作者与原因；实质性变更、替换与撤销必须执行依赖影响分析。影响涉及正式计划时只生成计划调整提议，**只有用户确认后才创建新的正式计划版本**，不得静默修改当前有效计划（Spec 8.1.3）。
- **依赖变化→计划调整提议（D-M1-04 A 类，2026-12-18 已实现并通过验收，T124/T125）**：依赖实际变化（创建 active、实质修改 active→pending、端点替换、撤销、pending 确认生效）在同一事务内分析受影响知识点/学习顺序/当前 active 计划；存在受影响 active 计划时生成 pending `AdaptationProposal`，返回真实 `affectedPlanVersionRefs` 与 `planProposalRef`，复用既有 `proposed_plan_snapshot`/`diff_snapshot`/`reason_snapshot`/`basis_snapshot`（`triggerSource=dependency_change`），不新增字段/表/受控值；**不修改 active 计划版本与 TodoList**，同一 active 版本仅保留一个 pending dependency_change 提议并在后续依赖变化时刷新，拒绝/暂缓保持原计划，接受才经既有流程创建新版本，失败整体回滚。证据：`DependencyPlanProposalApiTest`、E2E 依赖撤销提议；`M1-final-backend-tests.log`（139/139）、`T032-e2e-run.log`。本版仍不发明优先级、权重、掌握度或自适应规划算法，不得自动修改 active 计划或 TodoList。
- **今日学习记录驱动的自动重排提议归属（D-M1-04 B 类，方案 B1）**：M1 保留已实现的基础/显式或按需计划调整提议能力（创建 pending 提议、接受、拒绝、暂缓、手动调整保护，用户确认后才生成正式计划版本）；基于今日学习记录或任务完成情况自动判断并触发重排提议、触发时机/去重/幂等及自适应规划能力归入 M3（T040/T041）。AC-21 业务规则仍以 `spec.md` 为准，完整自动触发验收完成前不得将 AC-21 标记为全部完成。
- **L3 待确认关系的重新确认**：实质性变更或替换产生的「待确认」关系，通过依赖确认接口（confirm/reject）处理，与 L0/L1/L2 候选共用同一入口与同一事务；确认后置「已生效」，拒绝后保留 `rejected` 历史且不自动恢复被替换/撤销的原关系；两类操作都必须记录 actor、reason、时间与前后快照。
- **撤销的事务执行顺序（Q-06 已裁决：`ON DELETE SET NULL`，2026-12-14）**：撤销在**同一事务**内完成——① 校验当前 `KnowledgeDependency` 存在且状态符合撤销要求；② 追加 `revoked` 历史（`before_snapshot` + 两端 `prerequisite_public_id` / `dependent_public_id` + `decision_reason` + `actor` + `occurred_at`）；③ **删除当前 `KnowledgeDependency` 行**；④ 由外键 `ON DELETE SET NULL` **自动**将相关 `DependencyHistory.dependency_id` 置为 NULL；⑤ 提交。
  - **应用层不得**额外执行 `UPDATE DependencyHistory SET dependency_id = NULL`：若应用层代为置空，将无法验证数据库外键本身是否生效，且掩盖外键失效。
  - **失败整体回滚**：不得只写历史不删除当前关系，也不得只删除当前关系不保留历史；`rebuild` 须另起事务，唯一约束因旧行退出而释放。
  - **持久化保证的三项前提（2026-12-18 已全部满足）**：`db-design.md` 4.10/15.1 已落文 → DDL 按定义落地（DDL-02，T111 V2 迁移与字段字典例外清单）→ MySQL 8.0.43 实测（DDL-03，T112）与撤销依赖集成测试（TST-03 的 Q-06 子项，T113 六项断言）。**M1 范围已验证该外键行为并留存证据**（`M1-final-backend-tests.log` 139/139）；注意 TST-03 整体仍含 M5 的连接池/并发/锁等待压测（T061），不得据此宣称 TST-03 全部完成，也不得声称已完成生产部署验证。
- **禁止静默覆盖**：系统重新识别、重新分析或旧候选结果不得覆盖 L3 边。与既有 L3 边冲突的识别结果只能作为新候选提交，并在接口与界面上显式标注「与用户既有裁决冲突」，等待用户裁决；用户拒绝的候选保留 `rejected` 历史，不自动重新生效。
- **后续判定依据**：依赖判定、前置资格判断、学习顺序与计划生成/调整一律读取当前 `KnowledgeDependency` 状态，仅「已生效」边参与；用户编辑结果是其唯一依据，旧候选快照不得回写或回退该结果。
- 只有已生效硬依赖约束学习顺序；待确认依赖永不参与强制排序、前置判断或解锁。
- 同一分支是必要条件但不是充分条件；同分支本身不能推断依赖。
- 依赖确认、创建、修订、替换、撤销必须与 `DependencyHistory`、影响分析在同一事务内完成。
- 依赖图禁止自环与间接环；并发依赖写入必须避免两个并发事务各自通过检查后共同形成环。

#### 2.3.3 掌握度评估

```mermaid
flowchart TD
    A[采集新证据] --> B[检查证据来源/版本/有效性]
    B --> C{是否存在有效可用证据}
    C -->|否| D[待评估/证据不足，不赋值为0]
    C -->|是| E[按35/10/25/30适用维度归一化]
    E --> F[独立计算可信度与状态]
    F --> G[新增AssessmentRecord]
    G --> H[更新KnowledgeMastery当前指针/档案]
    H --> I[保留旧证据与旧评估]
```

首期五级掌握度区间：0–39 薄弱、40–59 初步掌握、60–69 接近掌握、70–84 基本掌握、85–100 熟练掌握。掌握度与可信度独立计算、记录和展示；无证据为待评估，不得当作 0%。

#### 2.3.4 临时学习通道

```mermaid
flowchart TD
    A[知识点任务与内容单元] --> B[检查已生效硬依赖]
    B --> C{是否存在阻塞前置}
    C -->|否| D[按普通任务规则安排；不创建normal访问记录]
    C -->|是| E[评估内容单元独立性]
    E --> F{independent 且不直接依赖待评估前置}
    F -->|是| G[写temporary_channel访问记录]
    F -->|否/不确定| H[阻塞该内容单元]
    G --> I[任务标记受限执行]
    I --> J[记录阶段进度，不推导正式完成/掌握]
```

首期 `ContentAccessList.access_mode` 仅允许 `temporary_channel`；不得创建 `normal` 放行记录（受控验收测试数据除外）。`undetermined` 不能视为独立。访问清单写入与任务 `execution_marker` 同事务；不更新 KnowledgeMastery，不写正式完成状态。

#### 2.3.5 计划版本与任务

```mermaid
stateDiagram-v2
    [*] --> draft: 生成提议/草案
    draft --> active: 用户确认，原子切换
    active --> superseded: 新版本激活
    draft --> failed: 生成/校验失败
    superseded --> [*]
```

- 全表至多一条 `LearningPlanVersion.status=active`；DB Design 已裁决 `active_flag + UNIQUE(active_flag)`，不新增 `plan_context_id`。
- 切换顺序：锁定当前 active → 校验新版本完整 → 旧版 active→superseded → 新版 draft→active → 提交；失败整体回滚。
- 任务六态：待开始、进行中、已完成、已延期、已跳过、已取消；受限执行/阶段性完成是执行标记，不是任务状态。
- 计划版本结构快照不可变；任务执行状态变化不创建计划结构版本。

#### 2.3.6 对象删除与密钥版本

```mermaid
stateDiagram-v2
    [*] --> 有效数据
    有效数据 --> 已归档: 普通删除默认归档
    已归档 --> 回收站: 用户明确移入
    回收站 --> 已归档: 30天内恢复
    回收站 --> 彻底删除处理中: 满30天且关闭恢复入口
    已归档 --> 彻底删除处理中: 用户直接确认
    彻底删除处理中 --> 对象级删除完成: 主存储/衍生/备份清理且不可恢复验证通过
    state "密钥版本独立生命周期" as K {
      [*] --> active
      active --> rotating
      rotating --> retired
      retired --> destroy_pending
      destroy_pending --> destroyed: KMS结果D
      destroy_pending --> retired: KMS结果P且确认仍存在
      destroy_pending --> destroy_pending: KMS结果U，待复核/告警
    }
```

对象级 `purge_status`、对象视角 `key_destruction_status`、`KeyVersion.status` 三者独立。对象删除不得直接销毁共享密钥版本；密钥版本销毁必须完成 DB Design 11.4.1 八项前置，`D/P/U` 按 11.4.2 收敛。首期不引入 `KeyMigrationBatch`，不得声称有批次级迁移追溯。

### 2.4 核心不变量的工程落点

| 不变量类别 | 必须保证的工程落点 | 主要测试 |
|---|---|---|
| 缓冲区隔离 | 查询过滤、图谱/统计/计划/导出边界统一 | 缓冲区条目跨模块不可见性测试 |
| 依赖合法性 | 同分支、无环、候选不生效、拒绝记录留存、实质变更退回待确认、**端点替换与撤销后同端点重建均须重新确认**（Q-01 已裁决）、文字修订保持生效、L3 用户裁决不被旧候选覆盖 | 图算法单测 + 并发事务集成测试 + 依赖变更分级与替换/重建回归测试（C 类用例自 2026-12-14 起纳入正式基线） |
| AI 调用标识 | 业务任务幂等键去重与调用记录唯一性分离；重试沿用幂等键但新建 `request_id` | 幂等重试集成测试 + 唯一约束负向测试 |
| 聚类确定性 | 固定输入排序、算法/参数版本、稳定并列规则 | 表格驱动 + 属性/重复运行一致性测试 |
| 掌握度证据 | 缺失不按 0、重复作答不重复证据、版本适用性 | 表格驱动 + 事务集成测试 |
| 前置资格 | 70%阈值与可信度/版本/有效硬依赖同时检查；首期不自动放行 | 边界组合测试、AC-33/34/35 首期展示验收 |
| 计划保护 | 用户确认、单一 active、失败不覆盖旧版、手动变更保留 | 并发切换、回滚、历史快照测试 |
| 任务统计 | 原始/有效两套分母与执行标记分离 | 表格驱动统计测试 |
| AI 配额 | 多层硬限制、并发预留、重试幂等与真实/估算区分 | 并发压测、账本一致性测试 |
| 删除与恢复 | 墓碑覆盖所有备份、恢复先应用墓碑、30天期限 | 恢复演练、不可恢复性测试 |
| 密钥生命周期 | 版本引用、轮换顺序、D/P/U 结果收敛 | KMS 沙箱/模拟器测试 + 部署演练 |

---

## 3. 总体架构与技术选型

### 3.1 部署与运行拓扑

```mermaid
flowchart TB
    B[Browser: Vue 3 + TypeScript]
    RP[同源反向代理 / TLS终止]
    APP[Spring Boot 模块化单体]
    DB[(MySQL 8.0.43 / InnoDB)]
    FS[(用户控制的文件存储)]
    WORKER[持久化任务 Worker]
    MODEL[用户配置的外部模型服务]
    KEY[OS安全存储 / 本地加密密钥库 / 满足能力要求的KMS]
    B --> RP --> APP
    APP <--> DB
    APP <--> FS
    APP --> WORKER
    WORKER <--> DB
    WORKER --> MODEL
    APP --> MODEL
    APP <--> KEY
    WORKER <--> KEY
```

部署建议：一个 Spring Boot 可执行服务 + 一个 MySQL 实例 + 用户控制的文件目录/存储 + 可选反向代理。Worker 首期与应用同部署单元、独立线程池/执行循环；任务状态持久化在数据库，不依赖内存队列作为唯一事实来源。

### 3.2 技术栈建议

| 层 | 技术建议 | 版本策略/说明 |
|---|---|---|
| 运行时 | Java 21 LTS | 首期基线建议；使用 Maven Wrapper 固定构建版本；启动和 CI 校验 JDK 一致 |
| 后端框架 | Spring Boot 3.5.x（优先选已验证的最新补丁） | 与 MyBatis Starter 3.0.x 的兼容线一致；不在未验证第三方依赖前升级 Spring Boot 4.x |
| Web | Spring MVC / REST Controller | 同步 API；长任务通过任务资源轮询，不将 HTTP 请求长期挂起 |
| 数据访问 | MyBatis + MyBatis Spring Boot Starter 3.0.x | SQL 显式、便于落实组合外键、锁、批量查询与查询计划；不采用 JPA 自动 DDL |
| 数据库 | MySQL 8.0.43 / InnoDB / utf8mb4 | 完全承接 DB Design；DDL 前完成 DDL-03 能力验证 |
| 数据库迁移 | Flyway（建议） | 版本化、可审计、禁止生产环境自动改表；须与现有 DDL/初始化脚本策略统一 |
| DTO 映射 | MapStruct（按实际映射复杂度引入） | 仅用于稳定 DTO/领域模型转换；不为简单查询强制引入 |
| JSON | Jackson | DTO 校验与结构化快照序列化；JSON schema/rule version 随快照保存 |
| 外部 HTTP | Spring `RestClient` | 同步阻塞调用配合专用线程池/超时；流式响应若确有需求再单独评估 WebClient，不默认引入 WebFlux |
| 日志 | SLF4J + Logback | 运行/安全日志与 AuditEvent 分离；默认不记录正文、提示词、API Key、密码、Token |
| 安全 | Spring Security + Argon2id/安全密码哈希 + TOTP | Session Cookie；CSRF 防护；公网访问密码+TOTP；会话值只存哈希 |
| 前端 | Vue 3 + TypeScript（strict） | Composition API；页面模型与后端 DTO 分离 |
| 前端构建 | Vite | 固定兼容版本；同源部署优先，开发代理 baseURL 与后端一致 |
| 前端路由/状态 | Vue Router + Pinia | Store 只管理客户端状态，不复制服务端业务规则 |
| 前端测试 | Vitest + Vue Test Utils；必要时 Playwright | 单元/组件测试 + 关键用户路径 E2E |
| 后端测试 | JUnit 5 + Spring Test + Mockito + Testcontainers（MySQL） | 核心事务必须使用真实 MySQL 集成测试，不能只依赖 H2 |
| API 契约 | OpenAPI 3（由接口设计阶段维护） | Plan 只定义路由骨架与 DTO 方向，不生成完整 OpenAPI |

**兼容性说明**：Spring Boot 3.5 官方系统要求支持 Java 17+；MyBatis Starter 3.0.x 官方兼容范围为 Spring Boot 3.2–3.5、Java 17+。因此 Java 21 + Spring Boot 3.5.x + MyBatis Starter 3.0.x 是本项目首期较稳妥的兼容组合。构建前仍须锁定实际补丁版本并检查完整依赖树；若团队/运行环境已指定其他 JDK 或 Spring 版本，以实测兼容矩阵重新裁决，不得只改版本号。参考：Spring Boot 3.5 系统要求、MyBatis Starter 兼容说明（见文末参考）。

### 3.3 后端模块结构建议

```text
backend/
  src/main/java/.../trellislearn/
    common/                 # 统一错误、分页、时钟、ID、审计上下文等少量横切设施
    identity/               # OwnerAccount、AuthSession、TOTP、恢复
    workspace/              # 工作台只读聚合查询
    material/               # OriginalFile、AnalysisTask、ParsingArtifact
    knowledge/               # Branch、Entry、Point、Dependency、Cluster、Version、Source
    assessment/              # Question、Attempt、Evidence、Mastery、Review、WrongAnswer
    planning/                 # Goal、PlanVersion、Task、TimeRecord、AdaptationProposal
    analytics/                # Report、Metric、QualityScan、QualityIssue
    ai/                       # ModelConfig、Adapter、AITask、Invocation、Quota、Metric
    systemconfig/             # SystemConfig、ConfigRule、Notification、Initialization
    governance/               # Audit、Backup、Restore、Tombstone、Cleanup、KeyManagement
  src/main/resources/
    mapper/<module>/*.xml
    db/migration/             # Flyway 版本化迁移（待 DDL 策略确认）
```

每个模块内部按需采用：

- `interfaces`：REST Controller、请求/响应 DTO、参数校验。
- `application`：用例服务、事务编排、权限上下文、任务提交。
- `domain`：真正复杂的业务规则、值对象、领域服务；简单 CRUD 不强制建立领域对象。
- `infrastructure`：MyBatis Mapper、文件存储、外部模型适配器、KMS/OS 密钥库实现。

**依赖规则**：Interfaces → Application → Domain；Infrastructure 实现 Application/Domain 所需端口；Domain 不依赖 Spring Web、MyBatis、数据库、HTTP 或浏览器。模块间只通过公开应用服务/查询接口协作，禁止跨模块直接修改他域权威表。

### 3.4 前端模块结构建议

```text
frontend/src/
  app/                 # 应用启动、路由守卫、全局错误与布局
  api/                 # 唯一 HTTP Client、请求/响应类型、错误归一化
  modules/
    workspace/
    material/
    knowledge/
    planning/
    assessment/
    analytics/
    settings/
  components/          # 通用展示组件
  composables/         # 可复用交互逻辑，不承载服务端权威规则
  stores/              # Pinia：登录态展示、筛选/页面状态、轻量缓存
  models/              # 页面展示模型；由 API DTO 映射而来
```

- 页面不直接绑定数据库实体；API DTO 与页面 ViewModel 分离。
- Store 不作为业务规则唯一执行位置；后端必须再次验证所有关键约束。
- 加载、空数据、无权限、网络失败、业务冲突、任务排队/处理中/失败、模型不可用均有统一状态呈现。
- 首期不做离线写入；提交失败必须明确显示未保存，不得乐观显示为已成功。

### 3.5 关键基础设施策略

**任务执行**：AnalysisTask、AITask、DataImportJob、DataExportJob、BackupRecord、CleanupTask 等使用 DB Design 已有持久化实体；提交事务先写任务记录，**仅对 DB Design 15.4.1 列出幂等键的实体同时写幂等键**；再由 Worker 领取。Worker 采用有界线程池、数据库条件更新/行锁、有限重试与退避；不得仅使用内存 `@Async` 作为可靠队列。不同任务类型使用独立并发上限；任务领取和状态更新必须防止重复执行。若后续需要多实例高吞吐队列，再提交架构变更论证。

**任务能力不均等（不得跨类型推定）**：现有模型没有通用的「任务步骤检查点」结构。`AnalysisTask` 以 `processing_stage` + `AnalysisTaskHistory` 表达阶段推进；`DataImportJob` 以 `DataImportItem` 逐条结果表达执行明细；`AITask` 以 `AIInvocation` 表达调用记录；`CleanupTask` 以 `target_snapshot` 表达目标与外部结果；`BackupRecord` 以 `BackupManifest` 表达对象清单；**`DataExportJob` 只有任务级字段，既无幂等键也无步骤级持久化记录**。因此「重复提交识别」「已成功步骤跳过」「部分完成明细」必须按任务类型分别声明，禁止以某一类型的幂等键推定全体具备（逐项见 7.1 能力矩阵、7.5 Q-03/Q-07/Q-08）。

**任务层级（业务任务 / 模型任务 / 实际调用）**：`AnalysisTask` 是资料侧业务任务，持有 `idempotency_key` 与 `retry_of_task_id`；其模型处理通过 `AITask`（`business_object_type`/`business_object_id` 指向该分析任务）承载；`AITask` 的每次真实请求对应一条 `AIInvocation`（`request_id` 唯一，`retry_of_request_id` 自引用）。业务任务去重与实际调用唯一性分别校验：重复提交返回既有 `AnalysisTask`/`AITask`，合法重试沿用业务幂等键但必须新建 `AIInvocation` 与新 `request_id`。不新增 DB Design 之外的任务实体，不以日志替代三层关联。

**M1 是否实际调用模型**：**会**。依据 Spec 原文：REQ-01（接受图片/文件上传并附自然语言指令）、REQ-02（从上传内容与指令中抽取一个或多个知识点组成条目）、REQ-90（首期仅 PNG/Markdown 并校验扩展名、MIME 与内容）、REQ-92（上传接收与 AI 分析解耦，异步任务提供排队/处理中/成功/失败状态）、REQ-100（模型配置须映射到图片解析、文本分析、知识抽取等用途）、REQ-101（记录每次模型调用的用量、用途、模型与状态），对应 AC-01、AC-73、AC-74、AC-75、AC-80、AC-81。这些条款共同要求「PNG/Markdown 被解析 → 知识点被抽取 → 解析与抽取用途映射到模型 → 按次记录调用」，因此 M1 的资料分析链路必然产生模型调用与调用记录。

> 引用边界：CON-04 仅说明特征提取阶段（如 OCR、嵌入）**可以**调用模型，属支撑性约束，**不能单独作为「整条资料分析链路必须调用模型」的依据**；本节结论由上述 REQ/AC 支撑，CON-04 只用于说明该调用不被规范禁止。M1 必须实现 `AITask`/`AIInvocation` 的基础调用追踪、失败记录与重试追溯，不得把模型调用留到 M2 才补任务追踪。M2 在此基础上扩展评估等其它业务场景的模型调用与通用模型任务治理。

**文件存储**：二进制文件放用户控制的文件系统/对象存储适配器，MySQL 仅存元数据、校验和、路径/存储标识；路径必须是受控相对路径或存储标识，防止路径穿越。临时文件任务结束后尽快清理，最长 24 小时（任务运行中除外）。

**搜索**：首期先使用 MySQL 索引、稳定分页和必要的 FULLTEXT 候选；中文分词、召回率必须实测。不得为了“全局搜索”直接引入 Elasticsearch。

**依赖图**：依赖边存 MySQL；图遍历由应用服务执行，限制可配置深度、去重节点并检测环；图谱单次渲染软上限 1,000 节点，超过提示缩小范围/局部查看，不静默截断底层数据。

**聚类**：特征提取（OCR/文本特征）与确定性聚类判定分离；Complete-linkage 判定模块不得调用 LLM 决定成员或通过与否。首期不新增向量表或外部向量库；保留 DB Design 定义的 `feature_version`、输入与结果快照。输入排序、并列处理、算法/参数版本固定，保证可复现。

---

## 4. 前后端边界与 API 契约

### 4.1 API 通用约定

- 前缀：`/api/v1`；统一 JSON；时间戳使用 ISO-8601 UTC，业务日期按部署时区解释；Token 周期由后端按 `Asia/Shanghai` 计算。
- 列表：统一 `page`、`size`、`sort` 或游标参数；稳定排序必须追加唯一 ID；服务端分页。
- 成功：返回资源 DTO 或 `data` 包装；异步操作返回任务资源标识与当前状态，不等待长任务结束。
- 错误：统一 `code`、`message`、`traceId`、可选 `details`；不得返回堆栈、SQL、内部网络拓扑、密钥或完整服务商响应。
- 幂等：写操作的幂等能力**按实体分别落实，不得跨任务类型推定**——只有 DB Design 15.4.1 明确列出幂等键/唯一约束的实体（`AnalysisTask`、`AITask`、`DataImportJob`、`DataImportItem`、`BackupRecord`、`CleanupTask`、`AIQuotaLedger` 等）才具备去重能力；`DataExportJob` 目前**无专用幂等键**，不得声称其具备跨请求重复提交识别（见 7.1 能力矩阵与 7.5 Q-03/Q-07）。幂等键作用域必须区分业务任务与实际调用。
- 乐观并发：仅在 DB Design 有 `row_version` 或明确版本字段的可变实体使用；冲突返回 409 并要求客户端刷新/重新确认。
- 认证：业务 API 默认需要 Owner 会话；Cookie 会话启用 CSRF 防护；公网/不可信网络登录必须通过 TOTP。
- 服务端权威字段：来源层级（如依赖 `sourceLayer`）、任务状态层级、结算/配额判定结果等由后端确定，不接受客户端提交；客户端提交即拒绝（400/422），不得静默忽略或按提交值落库。
- 留痕必填：依赖创建/修订/撤销/替换/确认、任务重试等操作必须携带非空 `reason`（去空白后非空），由服务端校验并写入对应历史记录（如 `DependencyHistory.decision_reason`）；缺失或空白返回 422，不得仅依赖前端校验。

### 4.2 核心 REST 路由骨架

以下为后续接口设计的核心路由清单，不是完整 OpenAPI。字段级 DTO、分页细节、权限矩阵、错误码和幂等头在接口设计阶段确定，并须与 DB Design 的实体/事务一致。

| URL | Method | 功能 | 核心 Request | 核心 Response | 主要异常 |
|---|---|---|---|---|---|
| `/api/v1/auth/initialize` | POST | 首次创建 Owner | 初始化凭据、恢复设置 | 初始化状态 | 400/409/422 |
| `/api/v1/auth/login` | POST | 密码/TOTP 登录 | username、password、totpCode（按部署边界） | 会话建立结果 | 401/423/429 |
| `/api/v1/auth/logout` | POST | 退出并撤销会话 | 无 | revoked | 401 |
| `/api/v1/auth/password` | PUT | 修改密码 | currentPassword、newPassword | changed | 400/401/422 |
| `/api/v1/auth/recovery` | POST | 账户恢复 | 恢复凭据与验证信息 | recovery result | 400/401/409/429 |
| `/api/v1/workspace/summary` | GET | 工作台聚合 | date、display preferences | tasks、reviews、pending、progress、recent records | 401/500 |
| `/api/v1/material/files` | POST | 上传 PNG/MD | multipart files、optional instruction、idempotency key | OriginalFile/AnalysisTask refs | 400/413/415/429 |
| `/api/v1/material/reuploads` | POST | **AC-25 重新上传外部修改后的文件（不是导出回写通道）** | multipart files、optional instruction、`sourceFileId?`、`targetEntryId?`、idempotency key | `reuploadRef`/`analysisTaskRef`、匹配结果 `matchStatus`（`matched`/`ambiguous`/`unmatched`）、`matchedEntryRef?`、`candidateEntries[]`、`requiresTargetSelection` | 400/404/409/413/415/422/429 |
| `/api/v1/material/reuploads/{reuploadId}/target` | POST | **AC-25 匹配不确定时用户选择目标条目** | `targetEntryId`（必填）、reason（可选/按留痕要求） | 已绑定目标条目与更新任务引用 | 400/404/409/422 |
| `/api/v1/material/files` | GET | 资料列表 | page/filter/status | paged file summaries | 401/500 |
| `/api/v1/material/files/{fileId}` | GET | 资料详情 | — | file metadata/source links | 401/404 |
| `/api/v1/material/tasks/{taskId}` | GET | 查询分析状态 | — | task status/stage/failure + AITask 关联 | 401/404 |
| `/api/v1/material/tasks/{taskId}/retry` | POST | 重试资料分析任务（复用原业务任务，新建一次真实调用） | reason（必填）、confirmation | 既有 AnalysisTask + 既有 AITask 引用 + 新 AIInvocation（`requestId`、`retryOfRequestId`） | 400/409/422/429 |
| `/api/v1/material/tasks/{taskId}/cancel` | POST | 取消待执行任务 | confirmation | task state | 409 |
| `/api/v1/knowledge/branches` | GET/POST | 查询/创建分支 | branch fields | branch DTO | 400/409 |
| `/api/v1/knowledge/branches/{id}` | PATCH/DELETE | 编辑/删除分支 | changed fields/impact confirmation | branch/impact | 404/409/422 |
| `/api/v1/knowledge/entries` | GET | 查询条目含缓冲区 | filters: branch/buffer/status/tag | paged entries | 401/500 |
| `/api/v1/knowledge/entries/{id}/assign` | POST | 手动归类条目 | targetBranchId、reason | assignment result | 404/409 |
| `/api/v1/knowledge/entries/{id}/duplicate-decision` | POST | 重复内容裁决 | merge/new/cancel、target | decision result | 409/422 |
| `/api/v1/knowledge/points` | GET/POST | 查询/创建知识点 | filters / point content/source | point DTO | 400/409 |
| `/api/v1/knowledge/points/{id}` | GET/PATCH | 查看/编辑知识点 | patch、semantic change rationale | point + version status | 404/409/422 |
| `/api/v1/knowledge/points/{id}/sources` | GET | **AC-200 查看知识点多来源与来源定位** | — | 来源链接列表（`locator_type`/`locator_value`/定位完整性/`verification_status`/`source_snapshot`）、知识点整体 `source_verification_status`、待复核提示 | 404 |
| `/api/v1/knowledge/points/{id}/sources` | POST | **AC-200 手动关联/创建来源标记** | 来源引用、定位信息（页码/章节/段落或如实不完整）、reason | 来源关联记录 | 400/404/422 |
| `/api/v1/knowledge/source-links/{linkId}/review` | POST | **AC-200 来源核实/更新复核处理** | `action`、`reason`、`evidenceRef?`（具体可取值待两字段值域确认后补充，不编造） | 复核结果/来源关联与整体状态更新说明（一致性规则待设计确认） | 400/404/409/422 |
| `/api/v1/knowledge/points/{id}/versions` | GET | 版本列表 | — | versions | 404 |
| `/api/v1/knowledge/points/{id}/versions/compare` | POST | 任意版本差异比较 | fromVersion、toVersion | diff | 404/422 |
| `/api/v1/knowledge/dependencies` | GET | 查询依赖边（两态、来源层级、置信度、依据） | filters: branch/point/status/sourceLayer | paged dependencies + history refs | 400 |
| `/api/v1/knowledge/dependencies` | POST | 用户直接创建依赖（L3，后端固定来源层级） | prerequisitePointId、dependentPointId、kind、rationale（必填）、evidence?、reason（必填） | dependency（默认为 active；**命中端点替换或撤销后同端点重建判定时为 pending**，响应附 `pendingReason` 与 `matchedRevokedHistoryRef`）+ 影响分析摘要 + history ref | 400/404/409/422 |
| `/api/v1/knowledge/dependencies/{id}` | PATCH | 用户修订依赖：实质性变更退回待确认，纯文字修订保持状态 | kind?、rationale?、reason（必填） | dependency（实质变更后 status=pending）+ 影响分析摘要 + history ref + planProposalRef? | 400/404/409/422 |
| `/api/v1/knowledge/dependencies/{id}` | DELETE | 用户撤销依赖（L3；同事务删除当前行，历史由 `ON DELETE SET NULL` 自动保留） | reason（必填） | 撤销结果（含 `dependencyId`、`revokedHistoryRef`、历史 `dependencyId` 已置空标识）+ 影响分析摘要 | 400/404/409/422 |
| `/api/v1/knowledge/dependencies/{id}/replace` | POST | 替换已生效依赖的端点（按实质变更处理，新关系进入待确认） | newPrerequisitePointId、newDependentPointId、kind、rationale、reason（必填） | 旧边撤销结果 + 新边（status=pending）+ 影响分析摘要 + history refs | 400/404/409/422 |
| `/api/v1/knowledge/dependencies/{id}/history` | GET | 变更前后快照、操作者、原因与影响分析 | — | history entries（before/after、actor、reason、occurredAt）+ impact summary | 404 |
| `/api/v1/knowledge/dependencies/{id}/decision` | POST | 确认/拒绝待确认依赖（L0/L1/L2 候选，或 L3 实质变更/替换后的待确认关系） | decision、reason（必填） | dependency state + history ref + planProposalRef? | 400/404/409/422 |
| `/api/v1/knowledge/dependencies/impact` | POST | 依赖变更影响分析（写入前预览） | proposed changes | impacted points/tasks/plans | 422 |
| `/api/v1/knowledge/graph` | GET | 查询知识/依赖图 | branchId、scope、depth、cursor | nodes、edges、truncation hint | 400/413 |
| `/api/v1/knowledge/clusters` | GET | 聚类结果查询 | buffer scope/status | cluster records/proposals | 401 |
| `/api/v1/knowledge/branch-proposals/{id}/decision` | POST | 分支提议裁决 | accept/reject/revoke/rename | proposal/branch | 404/409 |
| `/api/v1/assessment/questions` | GET/POST | 查询/创建用户题目 | knowledgePointId、question body/type/rubric | question DTO | 400/422 |
| `/api/v1/assessment/questions/{id}` | PATCH | 编辑题目并保留版本 | question patch | question/version | 404/409 |
| `/api/v1/assessment/attempts` | POST | 提交测试作答 | question version refs、answers | attempt + score/evidence status | 400/409/422 |
| `/api/v1/assessment/points/{id}/mastery` | GET | 当前掌握度档案 | — | mastery/confidence/status/evidence summary | 404 |
| `/api/v1/assessment/points/{id}/evidence` | POST | 补充评估证据 | evidence type/value/source | evidence + assessment result | 400/422 |
| `/api/v1/assessment/evidence-reviews` | GET | 证据复核事项 | status/type filters | paged reviews | 401 |
| `/api/v1/assessment/evidence-reviews/{id}/decision` | POST | 证据复核裁决 | valid/invalid/supplement/replace + reason | review resolution | 404/409 |
| `/api/v1/planning/goals` | GET/POST | 查询/创建学习目标 | goal fields | goal DTO | 400/409 |
| `/api/v1/planning/goals/{id}` | PATCH | 编辑目标 | goal patch/reason | goal + history ref | 404/409 |
| `/api/v1/planning/plans/generate` | POST | 生成计划草案 | branch、goal refs、daily budget、duration preferences | plan draft/proposal ref | 409/422 |
| `/api/v1/planning/plans/current` | GET | 当前正式计划 | date range | active plan snapshot/tasks | 404 |
| `/api/v1/planning/plans/{id}` | GET | 历史计划版本 | — | immutable plan snapshot | 404 |
| `/api/v1/planning/plans/{id}/compare` | GET | 比较计划版本 | compareTo | diff | 404/422 |
| `/api/v1/planning/proposals/{id}/decision` | POST | 确认/拒绝/暂缓计划提议 | decision、reason | proposal + new active version if accepted | 404/409 |
| `/api/v1/planning/tasks/{id}/status` | PATCH | 更新任务状态 | taskStatus、executionMarker、reason | task + status history | 404/409 |
| `/api/v1/planning/tasks/{id}/mode-explanation` | GET | **AC-49 查询任务主模式、建议原因及依据** | — | `primaryMode`、建议原因、依据/快照引用（来源为既有 plan_snapshot/generation_basis/Proposal reasons；不默认新增字段） | 404 |
| `/api/v1/planning/tasks/{id}/time-records` | POST | 登记实际学习时长 | startedAt、endedAt、duration、note | time record | 400/409 |
| `/api/v1/planning/time-records/{id}/correction` | POST | 更正耗时 | corrected duration、reason | correction record | 404/422 |
| `/api/v1/planning/tasks/{id}/content-access` | GET | 内容单元开放清单 | — | access records/basis | 404 |
| `/api/v1/analytics/reports` | GET/POST | 查询/生成报告 | type、period、scope | report task/ref | 400/422 |
| `/api/v1/analytics/reports/{id}` | GET | 报告详情 | — | immutable report + metrics | 404 |
| `/api/v1/analytics/quality-scans` | POST | 启动质量检测 | scope | scan task | 409/429 |
| `/api/v1/analytics/quality-issues` | GET | 查询质量问题 | filters | paged issues | 401 |
| `/api/v1/analytics/quality-issues/{id}/decision` | POST | 忽略/处理/修正 | action、reason | issue/history | 404/409 |
| `/api/v1/settings/models` | GET/POST | 查询/新增模型配置 | provider、protocol、baseURL、key、modelId | masked model config | 400/409/422 |
| `/api/v1/settings/models/{id}` | PATCH/DELETE | 修改/删除模型配置 | config patch/confirmation | masked config/deleted | 404/409 |
| `/api/v1/settings/models/{id}/test` | POST | 连接与能力测试 | requested capabilities | connection/capability status | 422/429/502 |
| `/api/v1/settings/model-purposes` | GET/PUT | 模型用途映射 | purpose mappings | mapping list | 400/409 |
| `/api/v1/settings/ai-tasks/{taskId}` | GET | 查询模型业务任务与调用链 | — | task status + invocations（requestId、retryOfRequestId、状态、失败分类、用量真实性） | 404 |
| `/api/v1/settings/ai-tasks/{taskId}/retry` | POST | 重试模型业务任务（复用原业务任务，新建一次真实调用） | reason（必填）、confirmation | 既有 AITask + 新 AIInvocation（`requestId`、`retryOfRequestId`） | 400/409/422/429 |
| `/api/v1/settings/ai-usage` | GET | 查询模型用量/费用 | period/model/purpose | usage summary, actual/estimated flags | 400 |
| `/api/v1/settings/ai-invocations/pending-verification` | GET | 查询待核查调用列表（Owner；由 `usage_truth_status = pending_verification` 生成，不新增实体） | cursor、modelConfigId?、purpose?、status? | paged invocations（callId、requestId、providerRequestId、status、usageTruthStatus、failureCategory、业务任务引用、配额预留与账本摘要） | 401/403/400 |
| `/api/v1/settings/ai-invocations/{requestId}/verification` | POST | Owner 对结果未知调用执行人工核查（结论 A/B/C/D，写审计与账本） | outcome（A/B/C/D）、actualTokens?（仅 A 必填）、evidenceRef（必填）、reason（必填）、confirmation | 核查后 `status`/`usageTruthStatus`、`ledgerEvents[]`、`auditEventRef`、`usageRecordRef?` | 400/401/403/404/409/422 |
| `/api/v1/settings/ai-quotas` | GET/PUT | 配额策略 | global/model/per-request limits | quota policy | 400/409 |
| `/api/v1/settings/config` | GET/PATCH | 查询/修改系统配置 | config key/value/reason | config version | 400/409 |
| `/api/v1/settings/config-history/{key}` | GET | 配置历史 | — | version/change list | 404 |
| `/api/v1/imports/knowledge-json` | POST | JSON 校验与预览 | file/ref、format | validation preview | 400/413/422 |
| `/api/v1/imports/{jobId}/confirm` | POST | 确认逐条导入缓冲区 | confirmation、idempotency key | job + item results | 409/422 |
| `/api/v1/exports` | POST | 创建快照导出（**当前无幂等键**；本版不扩展数据库，重复提交识别能力受限） | type、scope、format | export job | 400/422 |
| `/api/v1/exports/{jobId}` | GET | 查询导出结果 | — | job status/download reference | 404 |
| `/api/v1/governance/audit-events` | GET | 查询重要操作历史 | time/object/action/result filters | paged audit events | 401 |
| `/api/v1/governance/backups` | GET/POST | 查询/创建备份 | backup type/scope | backup task/record | 409/422 |
| `/api/v1/governance/restores` | POST | 创建恢复预览/任务 | backupId、scope、confirmation | restore task/status | 409/422 |
| `/api/v1/governance/deletions/impact` | POST | 删除影响分析 | object refs/scope | dependency/derived/backup/key impact | 404/409 |
| `/api/v1/governance/deletions` | POST | 归档/回收站/彻底删除申请 | object refs、operation、confirmation | tombstone + cleanup status | 409/422 |
| `/api/v1/governance/deletions/{id}/restore` | POST | 回收站恢复 | confirmation | restored object/tombstone | 404/409 |
| `/api/v1/governance/cleanup-tasks/{id}` | GET | 查询清理任务 | — | cleanup state/result evidence | 404 |
| `/api/v1/governance/keys/capabilities` | GET | 查询密钥部署能力声明 | — | capability declaration | 401 |

**依赖接口语义约束**：`/knowledge/dependencies` 的写操作只产生 L3 来源；L0/L1/L2 候选由服务端分析链路在任务执行中写入，不经 Owner 可调用的写路由，也不接受请求体指定层级。创建与修订在响应中返回影响分析摘要与 `DependencyHistory` 引用；`impact` 路由只作写入前预览，写入路径仍必须在同一事务内自行执行并记录影响分析，不得依赖客户端先调用预览。

**PATCH 修订语义**：端点不可通过 PATCH 修改（出现端点字段即 422），端点变更须改用 `/{id}/replace`；后端比对提交的 `kind` 与当前值：

| 情形 | 状态结果 | 历史 | 影响分析 | 计划影响 |
|---|---|---|---|---|
| 已生效边 `kind` 变更（hard ⇄ non_hard） | 置为「待确认」，确认前不参与排序/前置判断/解锁 | 追加 `changed`（含 before/after 快照、actor、reason） | 必须执行并记录 | 只生成计划调整提议，用户确认后才创建新的正式计划版本 |
| 已生效边仅修订说明文字（`kind`、端点未变） | 保持「已生效」 | 追加 `changed`（语义字段前后一致） | 记录影响分析结果（无排序影响） | 不生成计划调整提议 |
| 待确认候选 `kind` 变更或文字修订 | 保持「待确认」 | 追加 `changed` | 记录影响分析结果 | 不生成计划调整提议 |

系统重新识别导致的实质变化不走 PATCH，而由分析链路写入新的待确认关系；其结果不得覆盖既有 L3 边（见 2.3.2）。是否属于实质性变更由后端按端点与 `dependency_kind` 判定，客户端不得声明「仅文字修订」以规避重新确认；`reason` 必填，文字修订须在 `reason` 中说明未改变依赖语义。

**依赖创建、替换与撤销后重建的边界（场景 A / B / C）**：

- **判定基础**：以新关系端点对为键检索 `DependencyHistory` 中的 `revoked` 事件（**不以「紧邻上一条」为依据**，否则撤销后先操作其他依赖再重建即可绕过）。判定为存在性判断，命中集合按 `DependencyHistory.id` 升序固定排序，取最早一条作 `replacedDependencyRef` 展示；不设时间窗、不依赖服务端时钟。
- **场景 A 真正全新依赖**：无同端点对 `revoked` 记录，也无通过分支一致性检查的共享端点 `revoked` 记录 → 创建结果为「已生效」（`changed` 历史 + 影响分析）。
- **场景 B 潜在替换（恰好共享一个端点）**：存在恰好共享一个端点的 `revoked` 记录且另一端点不同、分支一致性检查通过 → 创建结果为「待确认」，响应标注 `replacedDependencyRef`。端点替换也可通过 `POST /knowledge/dependencies/{id}/replace` 一次性表达（旧边撤销 + 新边待确认 + 影响分析，同一事务）。
- **场景 C 撤销后以相同端点重建（两端完全相同）——已裁决（2026-12-14，Spec 8.1.2）**：存在同端点对的 `revoked` 记录时，创建结果为「待确认」；响应返回 `pendingReason = same_endpoints_rebuild` 与 `matchedRevokedHistoryRef`（命中的最早 `revoked` 历史），供前端展示「命中的历史撤销记录 + 重新确认原因」。**方向性**：`(A→B)` 与 `(B→A)` 不视为同端点对，反向创建按场景 A 生效。该判定不受中间插入的其他历史事件影响。
- 判定输入只有 `DependencyHistory`、`KnowledgeDependency` 及由知识点反查的当前分支归属；不新增字段/实体/状态。分支归属的可还原性限制及其对场景 B 的两个后果见 2.3.2（Q-02）。

**依赖确认语义（含 L3 实质变更/端点替换/撤销后重建产生的待确认关系）**：

- `decision` 覆盖：L0/L1/L2 系统候选；L3 实质变更、端点替换、**撤销后同端点重建**产生的「待确认」关系；三类走同一确认入口与同一事务。确认前置校验：该关系必须为 pending，且（C 类）须能回指 `matchedRevokedHistoryRef`。
- 确认 → 置「已生效」并写 `confirmed` 历史；拒绝 → 写 `rejected` 历史，关系不生效，且**不得自动恢复**被替换或撤销的原关系。
- 确认与拒绝都必须记录 actor、reason、时间与变更前后快照；确认前该边不参与正式排序、前置条件判断与正式解锁。
- 若变更影响正式计划，只生成计划调整提议；用户确认提议后才创建新的正式计划版本（Spec 8.1.3）。

**AI 任务接口语义**：AI 业务任务由服务端在资料分析等处理链路内创建（`AITask` 幂等键按「业务类型 + 业务对象」派生），不提供 Owner 直接创建模型任务的写接口，避免绕过业务对象与配额。任务详情返回调用链，不得以 `idempotency_key` 充当调用唯一标识。

**重试与重复提交的返回语义（统一口径，替代「复用/新建标识」等模糊表述）**

| 操作 | 返回与处理规则 |
|---|---|
| 重复提交同一业务任务 | 返回既有业务任务（`AnalysisTask` / `AITask`），不重复创建 |
| 重试 `AnalysisTask` | 复用原 `AnalysisTask` 及其关联 `AITask`；不新建业务任务 |
| 重试 `AITask` | 复用原 `AITask`；不新建业务任务 |
| 发起一次真实模型调用 | 新建 `AIInvocation` 与新的 `request_id` |
| 重试追溯 | 新调用以 `retry_of_request_id` 关联被重试的原调用 |
| 幂等键 | 重试沿用原业务幂等键；`AIInvocation.idempotency_key` 仅为业务幂等键快照，不设唯一约束 |

**重试入口的状态校验与并发控制（所有重试入口一致）**

- 只有处于既定失败状态且满足重试条件的任务可进入重试流程；否则返回 409，且不产生任何调用记录。
- 已存在进行中调用时，重复点击或并发请求不得产生第二个并发调用（条件更新/行锁 + 进行中调用校验，冲突返回 409）。
- 重试保留原业务任务身份与全部历史；不得重复创建业务对象、知识条目、证据或账单。
- 每次真实调用的调用记录、额度预留与调用结果必须能够独立追溯。
- **重试语义按任务类型分别适用**：上述规则对具备幂等键与调用/历史记录的 `AnalysisTask`、`AITask`、`DataImportJob`、`BackupRecord`、`CleanupTask` 成立；`DataExportJob` 无幂等键、无步骤级持久化记录，因此只能保证「任务状态与失败原因可追溯」，**不得承诺跨请求重复识别与已成功步骤跳过**（见 7.1 能力矩阵）。

**未知结果调用的人工核查接口语义（Q-04 已裁决流程，Spec 8.12.3.1）**

- **仅 Owner 可用（ISS-07 O-3 决定，2026-12-18）**：未认证返回 401；权限判定基于已认证会话与当前唯一 Owner 账户的有效身份关联（如 `AuthenticatedSession.ownerId()` 与当前唯一 Owner 账户匹配），**不得继续将 `username == "owner"` 作为唯一权限依据**；会话 Owner 身份与当前唯一 Owner 账户不匹配或非法身份返回 403（不是 401），且不返回/不查询调用详情。Owner 初始化使用其他合法用户名时也必须可正常访问；不新增多用户系统、RBAC、数据库表或字段。
- **结论四选一**（服务端按 spec 8.12.3.1 落库，不接受其他取值）：
  - `A`：需 `actualTokens` 必填 → `status` = 成功、`usage_truth_status = actual`、写/更新 `AIUsageRecord`、幂等 `settle`；
  - `B`：`status` = 失败、`usage_truth_status` 不变或 `unavailable`、**不写用量记录**、幂等 `release`；
  - `C`：仅在有证据时更新 `status`、`usage_truth_status = unavailable`、**不释放预留**（后续凭账单 `adjust`）；
  - `D`：`status` 保持未终结、`usage_truth_status` 保持 `pending_verification`、不释放、不重发。
- **必填证据**：`evidenceRef`（服务商账单/控制台截图引用/工单号等）与 `reason`；缺失返回 422。`actualTokens` 仅在 `A` 必填，其余结论携带则 422。
- **幂等**：同一 `requestId` 重复核查，若目标状态与账本事件已存在，返回 200 并回放既有结果（`idempotentReplay = true`），**不得重复 `settle` / `release`**；若结论与既有终态冲突则 409。
- **不得**自动重发原请求：核查接口不提供「重试」副作用；需要重试须调用既有 `/retry` 接口并遵守其前置条件。
- **响应**：`status`、`usageTruthStatus`、`ledgerEvents[]`、`auditEventRef`、`usageRecordRef?`、`idempotentReplay`。

### 4.3 核心 DTO 轮廓

| DTO | 核心字段方向 | 约束 |
|---|---|---|
| `AnalysisTaskResponse` | `taskId`、`fileId`、`status`、`processingStage`、`failureCategory`、`failureReason`、`createdAt`、`aiTaskRef?`、`latestInvocationRef?`（`requestId`、`retryOfRequestId`） | 不把“待分析”表示为成功；失败不产生知识条目；业务任务与调用记录分别暴露，不以「复用/新建」标识混用 |
| `AITaskTraceDTO` | `taskId`、`taskType`、`purposeCode`、`businessObjectRef`、`status`、`invocations[]`（`requestId`、`retryOfRequestId`、`status`、`failureCategory`、`usageTruthStatus`） | 业务任务与调用记录分离；重试链通过 `retryOfRequestId` 展示；不返回幂等键原文，不以幂等键充当调用标识 |
| `TaskRetryRequestDTO` | `reason`（必填）、`confirmation` | 不携带幂等键、不携带调用标识；服务端复用原业务任务、沿用原业务幂等键并新建 `AIInvocation`（新 `request_id` + `retry_of_request_id`）；不得因幂等键重复而拒绝合法重试；任务状态不可重试或已有进行中调用时返回 409 |
| `PendingVerificationQueryDTO` | `cursor`、`modelConfigId?`、`purpose?`、`status?` | 仅 Owner；结果由 `usage_truth_status = pending_verification` 条件查询生成，不引入新实体；不返回 API Key、完整认证头、完整提示词或学习资料正文 |
| `InvocationVerificationRequestDTO` | `outcome`（A/B/C/D，必填）、`actualTokens?`（仅 A 必填）、`evidenceRef`（必填）、`reason`（必填）、`confirmation` | 仅 Owner（未认证 401；会话 Owner 身份与唯一 Owner 账户不匹配/非法身份 403，不依赖固定用户名）；`outcome` 不接受其他取值；`actualTokens` 与 `outcome ≠ A` 同时出现即 422；不得携带可覆盖 `requestId` 或状态的字段；不提供重发副作用 |
| `InvocationVerificationResultDTO` | `requestId`、`status`、`usageTruthStatus`、`ledgerEvents[]`（`eventType`、`tokens`、`occurredAt`）、`auditEventRef`、`usageRecordRef?`、`idempotentReplay` | 重复核查返回既有结果并置 `idempotentReplay = true`；不得在响应中返回密钥或原始资料 |
| `DependencyCandidateDTO` | `dependencyId`、`prerequisite`、`dependent`、`sourceLayer`（只读，后端写入 L0/L1/L2/L3）、`kind`、`confidence`、`rationale`、`evidence`、`status`、`confirmedAt`、`historyRef` | status 只映射待确认/已生效；候选不参与计划强约束；`sourceLayer` 不接受客户端提交；L3 边不得被候选覆盖 |
| `DependencyEditRequestDTO` | 创建：`prerequisitePointId`、`dependentPointId`、`kind`、`rationale`（必填）、`evidence?`、`reason`（必填） | 无 `sourceLayer` 字段，后端固定写 L3；校验失败整笔拒绝，不降级为待确认；不用于修订既有边；命中场景 B（共享一端点）或场景 C（两端相同且方向一致）时为「待确认」；C 类须返回 `pendingReason` 与 `matchedRevokedHistoryRef`（Q-01 已裁决，见 2.3.2 与 7.5） |
| `DependencyPatchRequestDTO` | `kind?`、`rationale?`、`reason`（必填） | 不含端点字段与 `sourceLayer`；`kind` 变更视为实质性变更，服务端将边置为待确认；仅 `rationale` 变化时保持原状态；客户端不得声明语义是否变化 |
| `DependencyReplaceRequestDTO` | `newPrerequisitePointId`、`newDependentPointId`、`kind`、`rationale`（必填）、`reason`（必填） | 服务端固定 L3；同一事务内撤销旧边并新建「待确认」关系；不得以新建接口替代本接口绕过重新确认 |
| `DependencyDecisionRequestDTO` | `decision`（confirm/reject）、`reason`（必填） | 仅对「待确认」关系有效；已生效或已撤销返回 409；客户端不得指定来源层级或直接把状态写成已生效 |
| `MasteryProfileDTO` | `masteryValue?`、`assessmentStatus`、`confidenceValue?`、`confidenceStatus`、`knowledgeVersion`、`evidenceCoverage`、`latestAssessmentAt` | 无证据时 mastery 为空且状态待评估，不输出伪 0 |
| `PlanProposalDTO` | `proposalId`、`currentPlanVersion`、`proposedSnapshot`、`diff`、`reasons`、`basis`、`status` | 不直接返回并应用正式计划；确认后新建版本 |
| `LearningTaskDTO` | `taskId`、`knowledgePoint`、`planVersion`、`date`、`allocatedMinutes`、`estimatedMinutesSnapshot`、`primaryMode`、`taskStatus`、`executionMarker` | 六态与执行标记分离；主模式为任务意图标签（非知识点永久属性）；建议原因/依据见任务 mode-explanation（不默认新增 DB 字段） |
| `ReuploadCreateResponse`（AC-25） | `reuploadId`、`analysisTaskRef`、`matchStatus`（`matched`/`ambiguous`/`unmatched`）、`matchedEntryRef?`、`candidateEntries[]`、`requiresTargetSelection`、`sourceFileRef?` | 导出文件仅为普通上传输入，不构成回写通道；匹配不确定必须由用户选择目标，不得静默覆盖；匹配算法/持久化关联设计已按 D-M1-01 落文 4.6.6 并实现（T116/T117） |
| `ReuploadTargetRequestDTO`（AC-25） | `targetEntryId`（必填）、`reason`（按留痕要求） | 仅在 `matchStatus` 为 `ambiguous`/`unmatched` 或用户主动指定时使用；不得借此绕过依赖确认/计划确认 |
| `ReuploadResultDTO`（AC-25） | `reuploadId`、`analysisTaskRef`、更新条目/知识点引用、新 KnowledgeVersion 引用、受影响依赖重分析摘要、旧评估保留/失效说明、`planProposalRef?` | 实质知识变化不沿用旧掌握度、旧评估保留；新增依赖仍须用户确认；学习计划只产生调整提议，不自动更新正式计划 |
| `SourceLinkDTO`（AC-200） | `linkId`、`knowledgePointRef`、`sourceRef`、`locatorType`、`locatorValue`、`locationCompleteness`、`verificationStatus?`、`sourceSnapshot`、`linkedAt` | 定位覆盖页码/章节/段落；定位不可用须如实表达不完整，不得伪造；`verification_status` 值域/与知识点整体状态关系待设计确认 |
| `SourceVerificationReviewRequestDTO`（AC-200） | `action`、`reason`、`evidenceRef?` | 仅记录人工核实/复核请求；具体动作值、两字段（整体/单条）保留与聚合/同步规则待正式设计确认，不编造值域 |
| `TaskModeExplanationDTO`（AC-49） | `taskId`、`planVersion`、`primaryMode`、`reason`、`basis`、`sourceRefs[]`（plan_snapshot/generation_basis/proposal reasons 等） | 展示模式与建议原因；硬依赖优先不可绕过；来源优先复用既有快照/依据，具体持久化结构为设计细节，不默认新增字段 |
| `AIModelConfigDTO` | `id`、`displayName`、`provider`、`protocol`、`baseUrl`、`modelId`、`enabled`、`connectionStatus`、`capabilityStatus`、`apiKeyConfigured` | 只返回是否已配置；永不返回密钥明文/密文 |
| `AIUsageDTO` | `inputTokens`、`outputTokens`、`totalTokens`、`usageTruthStatus`、`estimatedCost?`、`currency?`、`periodTimezone` | actual/estimated/pending/unavailable 明确区分；价格未知不返回伪金额 |
| `DeletionImpactDTO` | `objectRefs`、`dependentEdges`、`derivedArtifacts`、`backupScopes`、`keyGroups`、`irreversibleActions` | 删除确认前展示影响；不自动级联或自动替代依赖 |
| `ApiErrorDTO` | `code`、`message`、`traceId`、`details?` | details 脱敏；不包含 SQL、堆栈、密钥或服务商敏感响应 |

### 4.4 前后端联动验证约束

| 目标 | 约束 | 落地/验证方式 |
|---|---|---|
| 环境与配置 | API baseURL 与后端/反向代理配置一致 | `.env`/Vite proxy 与部署配置校验；启动时输出脱敏后的目标环境标识 |
| 类型契约 | TypeScript API 类型与后端 DTO 语义一致 | OpenAPI 生成或契约测试；页面 ViewModel 可独立，不要求与领域实体同构 |
| 异常拦截 | 统一 API Client 归一化网络/HTTP/业务错误 | 拦截器统一转换 `ApiErrorDTO`；组件不吞异常，Store 不伪造成功 |
| 错误反馈 | 4xx/5xx、业务冲突、任务失败有用户级提示 | 全局错误提示 + 页面内可恢复状态；任务状态提供重试/取消（按规则允许） |
| 契约同步 | 路由/DTO 变更同步更新前端 Service | CI 契约差异检查 + PR 检查清单 |
| 依赖替换与确认 | 前端不得用「撤销 + 新建」模拟替换；确认入口唯一（`/{id}/decision`） | 契约测试：PATCH 含端点字段返回 422；`replace` 后新边为 pending；decision 仅对 pending 生效；两步绕过命中场景 B / C 均为 pending，且 C 类须回指 `matchedRevokedHistoryRef` |
| 未知结果核查 | 前端不自行判定成功；不提供「跳过核查」入口；不展示秘密与正文 | 契约测试：未认证 401；会话 Owner 身份与唯一 Owner 账户不匹配/非法身份 403；默认用户名与非默认合法用户名初始化的唯一 Owner 均可访问；`outcome` 非法值 422；`A` 缺 `actualTokens` 422；重复核查返回 `idempotentReplay` 且账本事件数不变 |
| 任务重试 | 前端不生成幂等键、不伪造调用记录；重试后展示新调用与重试链 | 契约测试：重试响应含新 `requestId` 与 `retryOfRequestId`；重复提交返回既有任务标识 |
| 未保存状态 | 请求未成功时不得显示已保存 | 表单保留未提交内容并显示失败；重试写操作携带幂等键 |
| 密钥保护 | 浏览器不得持有模型 API Key/TOTP 秘钥明文 | 网络响应检查、浏览器存储扫描、日志脱敏测试 |
| 来源层级 | 依赖 `sourceLayer` 由后端写入，前端不提交、不推断 | 契约测试：客户端提交 `sourceLayer` 被拒绝；用户写接口落库恒为 L3；候选接口落库为 L0/L1/L2 |

### 4.5 HTTP 状态码与错误分类

- `400`：请求语法/参数格式错误。
- `401`：未认证或会话无效；`403`：已认证但操作边界不允许（单用户模型下主要用于安全策略/管理边界）。
- `404`：资源不存在或按安全策略隐藏资源。
- `409`：业务状态冲突、版本冲突、幂等冲突、依赖环、当前计划版本竞争、删除与恢复互斥；对非「待确认」依赖执行确认/拒绝、对不可重试状态的任务发起重试、已有进行中调用时再次触发同一任务，同样返回 409。
- `413`：文件/请求体超限；`415`：文件类型不支持；`422`：结构校验失败或业务前置条件不满足，含缺少非空 `reason`、端点字段出现在修订请求中、替换检测无法判定的情形。
- `429`：登录/上传/模型调用限流或配额不足（响应中不泄露敏感配额细节）。
- `500`：未预期应用故障；`502/503/504`：外部服务错误、暂不可用或超时。
- **人工核查相关（Q-04）**：未认证调用核查或待核查列表 → `401`；会话 Owner 身份与当前唯一 Owner 账户不匹配、或非法 Owner 身份 → `403`（不泄露调用详情；Owner 判定不依赖固定用户名）；调用不存在或 `requestId` 不匹配 → `404`；调用不处于待核查状态（已终态且结论冲突）→ `409`；`outcome` 非 A/B/C/D、缺 `evidenceRef` / `reason`、`outcome ≠ A` 却携带 `actualTokens`、`A` 缺 `actualTokens`、非 C 携带 `executionOutcome`、C 的 `executionOutcome` 非 `succeeded`/`failed` → `422`；同 `outcome` 且同 `executionOutcome` 重复核查 → `200` + `idempotentReplay = true`（不重复记账）；同 `outcome` 但 C 执行结果证据不同或其他异结论 → `409`。
- 可预期业务失败用明确错误码/结果；系统故障统一异常处理并记录 traceId；不吞异常、不把失败伪装成成功。

---

### 4.6 AC-24/25/49/200 补充设计与字段状态边界（2026-12-15 D-07～D-12 批准）

**4.6.1 AC-24 依赖边置信度与依据展示（D-09 批准）**

- 复用现有 `GET /api/v1/knowledge/dependencies` 与 `DependencyCandidateDTO` 的 `confidence`、`rationale`、`evidence`、`sourceLayer`、`status`；不新增置信度算法、阈值或 L0/L1/L2/L3 产生规则。
- 前端依赖列表、依赖图谱、候选确认界面展示置信度与判定依据（`rationale` 与可用 `evidence`）；无 `confidence` 时按既有/缺失规则展示，不伪造 0 或暗示已确认。
- 高、低置信度均不得替代用户确认、改变依赖边正式生效状态或绕过既有确认规则；不新增排序规则。
- 测试任务 T114 先于实现 T115；直接测试/实现证据纳入 M1→M2 门禁（见 `tasks.md` 8.1）。

**4.6.2 AC-25 导出后外部修改与重新上传（D-10 批准：先补设计再实现）**

- **边界**：导出文件为快照，不构成回写通道（BI-09）；外部修改只能通过重新上传进入系统，不提供导出回写接口。
- **接口/流程**：① `POST /api/v1/material/reuploads` 接收重新上传文件，经既有上传校验/持久化/分析链路，优先匹配并更新原条目；返回 `matchStatus`（`matched`/`ambiguous`/`unmatched`）、候选条目；② 匹配不确定时由用户经 `POST /api/v1/material/reuploads/{reuploadId}/target` 选择目标条目；③ 更新后重新分析受影响知识点和依赖：新建 `KnowledgeVersion`（历史版本永久保留，不覆盖旧版本），新增依赖仍须用户确认；④ 实质知识变化不得沿用旧掌握度，旧评估保留并标记适用性；⑤ 学习计划只提出受影响范围调整建议，用户确认后才更新正式计划；⑥ 失败场景：匹配不确定暂停更新等待选择、分析失败保留任务/失败记录且不覆盖既有知识、导出文件本身修改不自动生效。
- **设计细节（2026-12-18 D-M1-01 落文，已落实）**：匹配优先级为 ① 用户显式 `targetEntryId`；② 导出文件内嵌 `条目标识`（`KnowledgeReference` 导出锚点）；③ `sourceFileId` 经 `KnowledgeEntry.source_analysis_task_id` → `AnalysisTask.original_file_id` 的可靠来源关联；④ 候选列表（保守阈值 0.92，基于既有 `TextFeatureExtractor` 字符二元组余弦；候选按标题线索/相似度降序/entryRef 升序确定性排序，最多 5 条）。**不将聚类阈值 0.82 当作重上传阈值，不因文件名相同直接覆盖**；匹配不确定或未匹配时必须由用户选择目标。持久化复用 `AnalysisTask.public_id` 作为 `reuploadId` 与 `AnalysisTask.idempotency_key`（`reupload:` 前缀），匹配/目标绑定/候选/选择原因追加到 `analysis_task_history.detail`（append-only，任务行 `FOR UPDATE` 锁保护，目标条目校验可用性，不改写历史），不新增表/列/JSON 临时结构。实质知识变化更新既有条目并追加新 `KnowledgeVersion`（旧版本保留）、追加 `KnowledgeSourceLink`、旧评估记录保留且不复制到新版本；新抽取依赖仍为 pending；受影响 active 计划仅在 `AdaptationProposal` 生成 pending 依赖影响提议，不修改 active 计划/TodoList；失败（模型超时/无法判定/目标全部归档废弃/目标冲突 409/同目标选择幂等 200）显式记录且不覆盖既有知识。
- **任务/门禁**：T116（测试先行）+ T117（实现）已完成（2026-12-18）；不并入 T019/T025/T045/T046；直接证据纳入 M1→M2 门禁（见 `tasks.md` 与 `M1-final-backend-tests.log`）。

**4.6.3 AC-49 学习模式与建议原因展示（D-11 批准）**

- 每项任务只有一个主模式（新知识学习/薄弱巩固/周期复习）；已生效硬依赖始终优先，不得被模式、目标优先级或任务排序绕过；严格遵循 Spec 8.4.5，不额外创造排序规则。
- `GET /api/v1/planning/tasks/{id}/mode-explanation` 返回 `primaryMode`、建议原因与 `basis`/`sourceRefs`；优先复用既有 `LearningPlanVersion.plan_snapshot`、`generation_basis`、`PlanProposalDTO.reasons/basis`；不默认新增数据库字段；任务级原因快照/持久化结构在实现前核对设计细节，无法唯一确定的部分保留为设计细节。
- 测试任务 T118（先于 T119）；不并入 T038/T039；直接证据纳入 M3→M4 门禁。

**4.6.4 AC-200 多来源追踪、来源定位与复核（D-12 批准：先补设计再实现）**

- **来源定位**：保留 `KnowledgeSourceLink.locator_type`（2026-12-16 已固化：`page` / `section` / `paragraph` / `unspecified`）、`locator_value`；定位覆盖页码、章节/小节、段落；精确定位不可用时 `locator_type` 记 `unspecified` 并在 `locator_value`/`source_snapshot` 如实表达定位不完整，不得伪造；手动创建知识点必须标记来源；来源更新触发待复核提示但不自动使知识失效；来源数量不代表正确性。
- **API/流程**：`GET /api/v1/knowledge/points/{id}/sources` 查看多来源/定位；`POST /api/v1/knowledge/points/{id}/sources` 手动关联/标记来源；`POST /api/v1/knowledge/source-links/{linkId}/review` 记录核实/复核请求（具体 action 值待两字段值域确认后补充，不编造）。
- **两层核实字段**：`KnowledgePoint.source_verification_status` 表达知识点整体来源核实情况；`KnowledgeSourceLink.verification_status`（若保留）表达单条来源关联自身核实情况；二者不得互相覆盖。以下 5 项待正式设计确认：① 两字段是否都保留；② 单条与整体关系；③ 多来源不一致时整体表达；④ 是否需聚合规则及由应用服务/数据库/人工裁决负责；⑤ 人工核查、来源新增、删除、失效时一致性与审计。**不编造具体状态值、聚合优先级或同步算法**；首批 DDL 先以无 CHECK 的 `VARCHAR(32)` 建列、不阻塞 M0 建表，值域与聚合规则留待 M4（`T121` 开工前）确认。
- **任务/门禁**：T120（测试先行）+ T121（实现），不并入 T045/T046；T121 开工前须完成上述设计确认；直接证据纳入 M4→M5 门禁。

**4.6.6 M1 收尾设计裁定（2026-12-18，D-M1-01 / D-M1-02 / D-M1-04 A 类 / D-M1-05 / D-M1-06）**

- **D-M1-02（AC-04 重复上传三选项）**：分析成功后、知识正式入库前执行重复检测（精确条目标题优先；标题相似度≥0.92 且内容相似度≥0.92 才作为相似重复候选；不将聚类阈值 0.82 直接作为重复阈值；模糊匹配仅作候选不自动修改知识）。命中重复时任务进入 `部分完成` + `duplicate_decision_pending`，候选/产物引用追加到 `analysis_task_history.detail`，**用户选择前不创建或修改任何 `KnowledgeEntry`/`KnowledgePoint`/`KnowledgeVersion`/依赖**。裁决接口 `POST /api/v1/material/tasks/{taskId}/duplicate-decision`：`decision=merge`（必须指定目标条目，复用 `ExtractionIngestion.merge` 追加版本/来源/待确认依赖）/`new`（正常入库为新条目）/`cancel`（任务取消，无知识变更）；同裁决幂等重放 `idempotentReplay=true`，不同裁决 409；任务行 `FOR UPDATE` 保护并发裁决；目标条目全部知识点归档/废弃返回 409。
- **D-M1-04 A 类（依赖变化→计划调整提议）**：依赖创建（active）、实质修改（active→pending）、端点替换、撤销、pending 确认生效等实际影响依赖关系的操作，在**同一事务**内由 `PlanningService.createDependencyImpactProposal` 分析受影响知识点、学习顺序与当前 active 计划；若 active 计划包含受影响知识点则生成 pending `AdaptationProposal` 并返回真实 `affectedPlanVersionRefs` 与 `planProposalRef`；复用既有 `AdaptationProposal` 表及 `proposed_plan_snapshot`/`diff_snapshot`/`reason_snapshot`/`basis_snapshot`（`triggerSource=dependency_change`），不新增字段/表/受控值；仅生成 pending 提议，不修改 active 计划版本与 TodoList；同一 active 版本仅保留一个 pending dependency_change 提议，后续依赖变化刷新该提议（幂等/共存规则）；`lockActivePlan` 与依赖事务锁顺序一致，失败整体回滚。拒绝/暂缓保持原计划，接受仅经既有计划接受流程创建新版本。
- **D-M1-05（Q-04 C-2 受控执行结果证据）**：`outcome=C` 请求可携带可选 `executionOutcome ∈ {succeeded, failed}`；仅 C 允许（其他结论携带 422）；提供时按证据更新 `AIInvocation.status` 与 `completed_at`，未提供时保持原执行状态；`usage_truth_status=unavailable`；不伪造 Token/费用、不写 `AIUsageRecord`、不 settle/release、不因核查改变 `AITask.status`；审计 `result_status` 取 `executionOutcome`（未提供时为动作成功），`after_summary` 记录 `executionOutcome`/`statusAfter`；同 C 但 `executionOutcome` 不同返回 409（防止改写既有核查结果）。
- **D-M1-06（T109 并发核查验证）**：新增 `InvocationVerificationConcurrencyTest` 使用真实 MySQL 8.0.43、Spring 事务代理、独立线程事务（测试方法不加 `@Transactional`）、`ExecutorService`/`CountDownLatch` 与超时收集；覆盖同结论并发（一个真实执行其余幂等重放、审计 1 条、用量/账本每个策略仅结算 1 次）、异结论并发（仅一个成功另一个 409、账本/用量与胜者一致、审计 1 条）、D 同结论与 C/D 并发（无用量/账本写入、审计 1 条）。核查前将 `findLatestAuditEvent` 改为锁定读（`FOR UPDATE`），修复 REPEATABLE READ 下并发重放漏读审计导致的重复审计缺陷。
- **AC-172～177 基础生命周期（D-M1-03 方案 1 落实）**：新增 `POST /api/v1/knowledge/points/{id}/lifecycle/{confirm|archive|deprecate|restore}`、`GET .../lifecycle-history`、`GET /api/v1/knowledge/dependency-reviews`、`POST .../dependency-reviews/{id}/decision`；`confirm` 允许 待整理/待确认→有效（用户确认）；archive/deprecate 仅允许 有效→已归档/已废弃；restore 仅允许 已归档/已废弃→有效且必须提供 `reviewNote` + `confirmed=true`；归档/废弃写入 `AuditEvent`（复用既有 action_type `archive`/`update`/`restore`/`confirm`，不改受控词表）并保留全部版本/评估/学习记录；存在下游 active 依赖时为受影响依赖点写入 `dependency_review`（`status=pending`，`dependency_id` 可空，结构化 `dependencyRef` 存于 `impact_snapshot`，避免后续撤销依赖破坏复核历史）并置 `knowledge_point.dependency_review_status='pending'`；复核 resolve/dismiss 后按剩余 pending 更新为 `pending`/`resolved`/`dismissed`（与 `DependencyReview.status` 语义一致，未新增受控值）；新计划过滤已归档/已废弃与 `dependency_review_status='pending'` 知识点，不静默解除/转移依赖、不虚构替代关系。

**4.6.5 字段状态边界补充（D-02～D-07 批准；2026-12-16 词表补全）**

- `AIInvocation.status`：`pending`（创建未发出）→ `running`（已发出/未终结）→ `succeeded`/`failed`；结果未知保持 `running` 并置 `usage_truth_status = pending_verification`；`pending_verification` 永不作为执行状态；Owner A/B/C/D 是核查结果不是执行状态；`AITask.status` 任务级独立；API DTO `status` 与数据库代码值一致。
- `DataImportJob.execution_status` 五态 `pending/in_progress/completed/partially_completed/failed`（无 `cancelled`）；`DataImportItem.item_status` 三态 `pending/succeeded/failed`（无 `skipped`/`needs_user_decision`）；确认前不执行导入；Job 状态不掩盖逐条失败。
- `DeletionTombstone.purge_status` 四态、`backup_cleanup_status` 四态（`pending/in_progress/completed/failed`）、`key_destruction_status` 四态（NULL=不涉及密钥）、`ContentAccessList.access_status` 二态、`KnowledgeEntry.buffer_status` 二态及转换/权威/聚合规则以 `db-design.md` 4.2、4.7、9.4、11.5、11.6、12.1、12.2、21.4 为准；本 Plan 不重复定义或扩展。
- **D-08 审计动作口径**：`AuditEvent.action_type` 复用统一词表（含 2026-12-16 固化的 `manual_verification` 及核心业务动作代码，见 `db-design.md` 21.4），不按 A/B/C/D 拆四个核查动作；A/B/C/D 结论写入 `result_status`（`succeeded` / `failed`）与 `after_summary`；`action_type` 表示动作、`result_status` 表示结果；纠错追加新事件；不记录密钥/认证头/模型正文。

---

## 5. 非功能设计、安全与数据治理

### 5.1 认证、会话与访问边界

- Owner 账户只能由部署初始化创建；密码使用 Argon2id 或经安全评审认可的专用密码哈希算法，不存明文。
- **单一 Owner 身份判定（ISS-07 O-3，2026-12-18）**：Owner 专属操作的权限校验基于已认证会话与当前唯一 Owner 账户的有效身份关联（例如 `AuthenticatedSession.ownerId()` 与唯一 Owner 账户一致），不依赖固定用户名字符串 `owner`；初始化使用其他合法用户名不得导致合法 Owner 被拒绝。审计主体（actor）记录实际认证会话的 Owner 用户名或稳定身份标识，不得无条件写死为 `"owner"`；不新增多用户系统/RBAC/数据库表或字段。
- Session Cookie 使用 HttpOnly、Secure（HTTPS 场景）、SameSite；会话 ID 登录成功后轮换；支持主动退出、过期、空闲超时与登录限速。
- 公网/跨不可信网络访问必须密码 + TOTP；本机和局域网也必须密码认证。
- 首期部署默认不监听公网所有网卡；公网访问必须显式配置 TLS、认证、会话安全和访问频率限制。
- TOTP 恢复码/恢复机制按 IMP-01 在功能实现前完成设计和演练；不得提供仅凭部署地址或直接访问数据库绕过认证的恢复路径。

### 5.2 模型 API 安全与数据边界

- 所有模型请求由后端发出；API Key 只在后端加密保存，浏览器只得到 `apiKeyConfigured` 等状态。
- API Base URL 默认 HTTPS；本机/局域网 HTTP 必须用户显式授权。协议、主机/IP、端口、DNS 解析结果、重定向目标和最终连接目标逐层校验；拒绝云元数据地址、未授权内部地址、危险协议、嵌入式凭据和不安全重定向。
- 连接状态与能力状态分开；文本、视觉、流式、Token 用量返回等能力逐项测试，未验证能力不得用于对应业务任务。
- 首期优先 OpenAI 兼容 API；不得宣称所有服务商均可只填 URL 即用。非兼容协议通过独立 Adapter 后续接入。
- 备用模型不自动切换；必须向用户展示服务商、数据发送范围、能力差异、费用变化并取得确认。
- 调用前说明服务商、数据类型和用途；按任务最小化发送内容。第三方保留/训练/删除政策未知时标记未知，不承诺本地删除能删除第三方数据。

### 5.3 AI 任务、配额、幂等与性能

- **业务任务与实际调用的标识分离（按 DB Design 9.4 冻结规则）**：
  - `AITask.idempotency_key` 只用于**业务任务创建**去重；重复提交同一业务任务时返回既有 `AITask`，不新建任务。
  - 同一业务任务的合法重试**沿用原业务幂等键**（Spec 8.12「超时与重试」第 3 条）。
  - 每次真正发出的模型请求**必须新建** `AIInvocation` 并生成**新的 `request_id`**；重试通过 `retry_of_request_id` 指向被重试的原调用。
  - `AIInvocation.idempotency_key` 仅作业务幂等键快照，**不建唯一约束**；合法重试不得因幂等键重复被数据库或业务校验拒绝。
  - 重试只新增调用记录，**不得重复创建业务对象、知识证据、用量或账单记录**（`AIUsageRecord.invocation_id` UNIQUE 兜底）。
  - 业务任务去重与调用记录唯一性必须分别校验，不得用同一约束表达两者。
- 任务层级与关联（不使用 DB Design 之外的实体）：`AnalysisTask`（业务任务，`idempotency_key`、`retry_of_task_id`）→ `AITask`（`business_object_type='analysis_task'`、`business_object_id` 指向该分析任务）→ `AIInvocation`（每次真实调用）。三者关联必须可从任务详情反查，不得以日志替代持久化关联。
- **M1 边界**：资料解析与知识点抽取会实际调用模型——依据 REQ-02（抽取知识点）、REQ-92（上传接收与 AI 分析解耦、异步状态）、REQ-100（用途映射含图片解析/文本分析/知识抽取）、REQ-101（按次记录调用）及 AC-01、AC-75、AC-80、AC-81；CON-04 仅说明解析/特征提取阶段允许调用模型，是支撑性约束而非唯一依据。因此 `AITask`/`AIInvocation` 的**基础调用追踪、失败记录与重试追溯属于 M1 交付物**，不得推迟到 M2（见 7.1）。
- 每次调用记录用途、模型、状态、失败分类、请求 ID、Token 实际/估算状态、价格版本与时间。
- **执行状态与用量真实性是两个独立维度（Q-09；2026-12-15 D-07 确认取值）**：`AIInvocation.status` 取值为 `pending`（创建未发出）/ `running`（已发出、未终结/等待响应）/ `succeeded`（明确成功）/ `failed`（明确失败）；`AIInvocation.usage_truth_status` 只表示用量真实性（actual / estimated / pending_verification / unavailable）。**`pending_verification` 只能出现在 `usage_truth_status`，不得作为 `status` 的取值**；结果未知时 `status` 保持 `running` + `usage_truth_status = pending_verification`。`AITask.status` 为任务级状态，不得与单次调用状态混用；API DTO 的 invocation `status` 与数据库代码值一致；A/B/C/D 是 Owner 核查结果，不是新增执行状态。
- 配额采用全局、单模型、单次请求三层硬限制；并发调用前原子预留，结束后按服务商可核验用量结算并释放差额；账本追加式，预留/结算/释放分别幂等。
- 不可重试错误不循环重试；超时/限流/服务端错误按任务用途有限重试，重试沿用业务幂等键并跳过已完成步骤；不得在用户不知情时重复执行可能计费的请求。
- 性能阶段分开记录：排队、预处理、服务商响应、首 Token（仅可靠流式场景）、生成、后处理、端到端。非流式记录首响应耗时，不伪称 TTFT；不可测记 unavailable，不写 0。
- 汇总支持平均值、P50/P95/P99、样本量、成功率、超时率与失败分类；样本不足不输出误导性分位数。性能比较同时展示质量、成功率、Token/费用与延迟，不只按速度评判。
- 默认不持久化完整提示词、图片或原始学习资料正文用于性能监控。

### 5.4 时间与时区

- 数据库时间戳统一 UTC；Java 时间抽象统一使用 `Clock` 注入，避免业务逻辑直接依赖系统时钟。
- 学习任务、学习记录、计划日程、分析报告、备份调度和普通界面日期按部署时区。
- Token 每日/月配额边界及用量统计周期按 IANA `Asia/Shanghai`：每日 00:00、每月 1 日 00:00 重置。
- 时区变更必须记录配置版本与影响；不得静默重算历史统计。

### 5.5 事务与并发控制

事务必须按 DB Design 15.3 的边界实现，关键操作至少包括：

1. 创建知识点：Entry/Point + 首个 KnowledgeVersion + 来源链接 + AuditEvent。
2. 依赖裁决（确认/拒绝/创建/修订/替换/撤销）：同分支/无环校验 + 当前依赖变更（**实质性变更、端点替换、撤销后同端点重建**均置「待确认」）+ DependencyHistory（before/after 快照、两端 `public_id`、actor、reason）+ 影响分析；替换须在同一事务内完成旧边撤销与新边待确认。**撤销的事务顺序**（详见 2.3.2、DB Design 15.3）：同一事务内 ① 校验状态 → ② 追加 `revoked` 历史（含两端 `public_id` 与 before 快照）→ ③ 删除当前 `KnowledgeDependency` 行 → ④ 由外键 `ON DELETE SET NULL` **自动**置空历史 `dependency_id` → ⑤ 提交；**应用层不得额外 `UPDATE ... SET dependency_id = NULL`**；失败整体回滚，不得只写历史不删行或只删行不写历史。影响正式计划时只生成 AdaptationProposal，不创建计划版本；L3 用户写入同事务完成，来源层级由后端写入。
3. 提交评估：新增证据 + 新 AssessmentRecord + 更新 KnowledgeMastery + AuditEvent。
4. 题目作答：固化题目版本 + Attempt + 错题/错因 + 测试证据。
5. 确认计划调整：锁 active 行 + 校验快照完整 + 旧版降级 + 新版激活 + AuditEvent。
6. 学习时间记录：新增记录 + 重叠区间检查 + 样本集更新。
7. 临时学习通道：依赖/独立性/阈值版本校验 + ContentAccessList + 受限执行标记 + 审计。
8. AI 调用：按 5.5.1 的三阶段边界执行（调用前短事务完成状态校验、业务任务复用、调用记录创建与多层额度预留；事务外调用模型；调用后短事务结算并更新状态）；重试不得重复创建业务对象、知识证据或账单。
9. 后台任务重试（**按类型逐项适用，能力不等同**；统一前置为：校验任务状态可重试且无进行中执行 → 复用原业务任务 → 沿用原业务幂等键）：
   - `AnalysisTask`：按 `processing_stage` 与 `ParsingArtifact` 版本识别已完成阶段，跳过已完成步骤；产物不重复写入；追加 `AnalysisTaskHistory`。
   - `AITask`：依据既有 `AIInvocation` 记录避免重复发起已完成调用；重试新建调用（新 `request_id`、`retry_of_request_id`）。
   - `DataImportJob`：依据 `DataImportItem.item_status` 跳过已成功条目；不得重复创建条目。
   - `BackupRecord`、`CleanupTask`：允许按现有模型做**任务级**重试与状态追踪（`idempotency_key` 去重、`target_snapshot`/`BackupManifest` 作为目标记录）；**不承诺阶段级断点续做**，部分完成只能按任务级呈现。
   - `DataExportJob`：**不承诺跨请求重复识别与步骤级跳过**；重试语义为**用户重新发起一次独立导出任务**（产生新的 `DataExportJob` 记录），不暗示系统具备「续做原任务」或与原任务的重试关联能力。
   - 以上类型均不得重复创建业务对象、知识条目、证据或重复记账。
10. 报告生成：固定截止时间/口径 + 指标计算 + 报告/指标原子提交。
11. JSON 导入：预览与用户确认后逐条事务写入缓冲区并保存 item 结果。
12. 密钥轮换：严格按 DB Design 11.4 七步顺序；锁顺序固定；失败整体回滚。
13. 密钥销毁：八项前置 + 最终引用清点锁 + destroy_pending + CleanupTask 同事务；提交后才调用外部 KMS；D/P/U 补偿收敛。
14. 回收站恢复：校验期限/依赖/关联 + 取消未执行清理 + 返回原归档态 + 纳入后续备份。
15. 彻底删除：依赖逐条处理/二次确认 + 墓碑 + 对象级主存储/衍生/备份清理 + 不可恢复验证；不得在对象删除事务中销毁共享密钥版本。

**并发策略**：

- 单行状态竞争：条件更新（期望旧状态）+ 受影响行数检查。
- 计划 active 切换：`SELECT ... FOR UPDATE` + `active_flag` 唯一约束 + 旧版先降级再激活新版本。
- 依赖图变更：事务内检查环；建议按所属 KnowledgeBranch 行加锁串行化同分支依赖变更，避免并发写入形成环；须通过并发集成测试验证。
- Token 配额：对适用的 quota policy/周期账本执行原子预留，不能仅先读余额再写入。
- KeyGroup/KeyVersion：按“组→版本”固定锁顺序；销毁期间阻止新引用。
- 所有重试必须沿用原业务幂等键，且每次重试新建调用记录（新 `request_id`）；合法重试不得被业务幂等校验误拒绝，也不得因调用记录唯一约束失败。

#### 5.5.1 AI 调用的三阶段事务边界与异常恢复

**第一阶段：调用前短事务（数据库内）**

1. 校验业务任务状态与幂等条件：重复提交返回既有业务任务；状态不可重试或已存在进行中调用时返回 409。
2. 创建或复用 `AITask`（`business_object_type` / `business_object_id` 关联业务对象）。
3. 创建本次 `AIInvocation`（新 `request_id`；重试时写 `retry_of_request_id` 指向原调用）。
4. 对全局、单模型、单次请求三层额度执行原子预留，并写账本 `reserve`。
5. 记录调用状态与关联信息（用途、模型配置、价格版本、开始时间）。
6. 提交事务。事务失败必须整体回滚，不得留下部分创建的调用记录或不一致的额度预留。

**第二阶段：事务外执行模型调用**

- 外部网络请求**不得持有数据库事务**；调用期间不得持有不必要的数据库行锁。
- 遵守既定超时、有限重试与失败分类规则；不可重试错误不得循环重试；不得静默切换备用模型。
- 外部调用失败、超时或结果不确定，**不得伪装为成功结果**。

**第三阶段：调用后短事务（数据库内）**

1. 更新 `AIInvocation` 的**执行状态**（`status`，取值 `pending`/`running`/`succeeded`/`failed`）与失败分类、服务商请求 ID、完成时间；创建时为 `pending`，发出请求时置 `running`，明确成功/失败分别置 `succeeded`/`failed`；结果未知保持 `running` 并由 `usage_truth_status = pending_verification` 表达；**不得把 `pending_verification` 写成 `status` 的取值**；A/B/C/D 核查结论不是执行状态；`AITask.status` 独立。
2. 记录实际用量及**用量真实性**（`usage_truth_status`：actual / estimated / pending_verification / unavailable）；两个维度分别落库、分别展示，不得互相替代。
3. 按既定规则结算已预留额度或释放差额，写账本 `settle` / `release`（幂等键唯一）。
4. 更新 `AITask` 及关联业务任务状态（含失败、部分完成）。
5. 保存必要的脱敏诊断与追溯信息。
6. 提交事务。终态更新与账本结算必须在同一事务内完成或可幂等重放。

**异常恢复与幂等对账**

- 进程崩溃、网络中断、模型超时或结果无法确认时：**执行状态不得直接置为成功**（保持执行中或失败/结果未知），**用量真实性置 `pending_verification`**；两者分别记录，不得用 `status` 表达用量真实性，也不得用 `usage_truth_status` 表达调用成败。
- 恢复与重放以 `invocation_id` 与账本幂等键对账：已存在的预留不得重复扣减，已进入终态的调用不得重复结算。
- 无法确认实际用量时保留 `pending_verification`，不得伪造 actual Token 数与费用。
- 对无法安全自动重试的结果未知调用，保留明确状态并进入人工核查；不得自动重复计费、不得静默丢弃。
- 以上实现不得改变 DB Design 已冻结的账本追加式结构、幂等键唯一约束与调用记录结构；不新增字段。

**人工核查事务边界（Q-04 已裁决，2026-12-14）**

- **前置**：Owner 身份校验（基于已认证会话与当前唯一 Owner 账户的身份关联判定，不依赖固定用户名；未认证 401，会话 Owner 身份与唯一 Owner 账户不匹配或非法身份 403）→ 校验调用存在且 `usage_truth_status = pending_verification`（或结论允许的等价条件）→ 校验 `outcome` 与 `actualTokens` 组合合法 → 进入事务。
- **事务内**（单事务，失败整体回滚）：
  1. 以 `(requestId, outcome)` 派生账本幂等键查询既有事件；已存在则**不重复写入**，直接返回 `idempotentReplay = true`；
  2. 按结论更新 `AIInvocation.status` 与 `usage_truth_status`；
  3. `A`：写/更新 `AIUsageRecord`（`UNIQUE(invocation_id)` 约束下按更新处理）+ 幂等 `settle`；
     `B`：幂等 `release`，不写用量记录；
     `C`：不释放、不改用量记录，等待证据后 `adjust`；
     `D`：不改状态、不释放、不重发；
  4. 写 `AuditEvent`（`object_type = AIInvocation`、`actor` 记录实际认证会话的 Owner 用户名或稳定身份标识（不得无条件写死为 `"owner"`）、`before/after_summary` 记录 `status` 与 `usage_truth_status`、结论、`evidenceRef`、`reason`、账本结果、`operation_id` 关联本次账本事件）；
  5. 提交。
- **禁止**：不得在核查事务内发起外部模型请求；不得自动重发原调用；不得仅因核查完成就释放 C 类预留；不得写入伪造用量；不得把 `pending_verification` 写进 `status`。
- **对账**：核查后仍无法确定（D）时保留待核查事项与告警；后续如出现可核验账单，允许追加 `adjust` 收敛，但**不得回退已终态的核查结论**，只能追加新事件。

### 5.6 备份、恢复与删除治理

- 自动备份每日执行，分层保留每日最近 7 份、每周最近 4 份、每月最近 6 份；重要操作前保护快照；用户手动备份也受删除后 30 天清理约束。
- 备份与运行数据独立存储并加密；恢复密钥材料不能只与备份位于同一故障域。API Key 可加密备份或恢复后要求重录，绝不明文导出。
- 恢复前创建保护快照、展示恢复点/范围/后续数据影响并取得用户确认；执行前检查结构版本与密钥可用性；先应用删除墓碑，再开放恢复后的系统；恢复后校验知识、依赖、评估、计划、学习记录和审计关联。
- 删除数据在全部备份层级最长残留 30 天；到期不等于清除完成。若预见期限不可达，提前告警登记、不得标记彻底删除完成、限制新增删除积压并留痕。
- 普通运行/安全日志默认保留 180 天；重要 AuditEvent 永久保留必要脱敏事实，但不保留应销毁正文、图片、完整提示词或秘密凭据。
- 归档、回收站、对象级彻底删除、KeyVersion 密钥销毁分别建状态与任务；不能互相推导完成。

### 5.7 可观测性与运行保障

- 每个 HTTP 请求、后台任务、AI Task/Invocation、导入导出、备份恢复、清理任务都具备关联 ID/traceId。
- 日志字段：时间、级别、模块、请求/任务 ID、操作类型、对象类型/脱敏标识、耗时、结果、失败分类；禁止秘密值和不必要正文。
- 健康检查区分进程存活、数据库连接、文件存储可用、Worker 状态、模型连接（模型异常不应导致整个系统健康检查误判为不可用，需分项展示）。
- 指标至少包括 API 响应时间、关键查询耗时、队列长度/等待时间、任务成功失败率、AI 阶段耗时、Token/费用、数据库连接与锁等待、备份/删除积压与密钥销毁待复核数。
- 外部模型不可用时，浏览、搜索、手动编辑、学习记录、既有计划/评估/报告查看和已有数据导出继续可用；依赖模型的处理暂停并明确提示。

### 5.8 性能与容量边界

- 软上限：元数据 50,000 条目；知识点检索 50,000–100,000；单次图谱渲染 1,000 节点。
- 超过软上限不得删除/静默截断；分页、分批、局部图谱并发出性能告警；明确提示超出已验证范围。
- 不预设普通 API 的未经确认 SLA，不预设 AI 服务商 SLA；性能测试必须记录环境、数据量、模型/适配器/提示模板版本与参数。
- 连接池、索引长度、分区/归档策略、批量大小、上传并发、队列容量均按真实负载实测，不填经验值。

---

## 6. 测试策略与验收追踪

### 6.1 测试分层

| 层级 | 重点 | 建议工具/方式 | 完成标准 |
|---|---|---|---|
| Domain 单元测试 | 依赖判定、依赖变更分级（实质变更/纯文字修订）、环检测、掌握度计算、可信度状态、优先级、耗时估算、聚类、统计口径、删除资格 | JUnit 5；表格驱动；必要时属性测试 | 关键规则覆盖正常、边界、缺失、冲突、非法状态 |
| Application 测试 | 用例编排、事务边界、用户确认、幂等、权限、依赖实质变更退回待确认、依赖端点替换与**撤销后同端点重建**重新确认（Q-01 已裁决，纳入正式用例）、重试沿用幂等键但新建调用（**仅适用于有幂等键的任务类型**）、**Owner 人工核查四结论分支与账本幂等**、计划提议不自动生效 | JUnit 5 + Mockito；Spring Test | 正常/失败分支均不产生半提交或静默覆盖 |
| Persistence 集成测试 | CHECK、FK、UNIQUE、组合外键、生成列、事务并发、锁顺序；`AIInvocation.request_id` 唯一、`AIInvocation.idempotency_key` 非唯一、`retry_of_request_id` 自引用 CHECK；**依赖撤销集成测试（Q-06 已裁决）**：删除当前行后历史 `dependency_id` 由外键自动置空、`revoked` 历史字段完整、应用层无手动置空、事务中途失败整体回滚、删除后可按相同端点重建、其他外键仍为 RESTRICT/NO ACTION（**必须 MySQL 8.0.43 真实实例，不得用 H2**） | Testcontainers + MySQL 8.0.43 | 真实数据库约束与设计一致；不以 H2 代替 MySQL 验证 |
| API 集成测试 | 路由、DTO、状态码、认证、错误、分页、幂等 | Spring MockMvc/WebTestClient（MVC 使用 MockMvc） | API 契约稳定，异常脱敏、未认证拒绝 |
| 前端单元/组件 | 页面状态、表单校验、错误展示、用户确认流程 | Vitest + Vue Test Utils | 加载/空态/错误/冲突/成功状态覆盖 |
| E2E | 登录、上传、知识治理、学习任务、评估、计划确认、恢复等用户主流程 | Playwright | 核心端到端场景可重复运行 |
| 安全测试 | 认证绕过、会话固定、CSRF、SSRF、密钥泄露、权限边界 | 自动化安全测试 + 人工评审 | 不存在匿名降级、密钥回显或未授权内网访问 |
| 性能/容量测试 | 查询、图谱、上传队列、AI 延迟、配额并发、密钥迁移 | JMeter/k6/自定义压测 | 记录环境、样本、数据规模；结果不冒充未测 SLA |
| 灾备/删除演练 | 备份恢复、墓碑、30天清理、KMS D/P/U、密钥丢失 | 隔离环境演练 | 完整恢复可验证；删除不可恢复性可验证；失败不虚报成功 |

### 6.2 表格驱动测试示例

**前置资格判定（首期只验证状态与提示，不验证正式自动放行）**

| 有效硬依赖 | 掌握度 | 可信度 | 知识版本/证据 | 首期预期 |
|---|---:|---|---|---|
| 无 | NULL | unknown | 无证据 | 待评估；不得显示 0；不得生成伪放行结论 |
| 有 | 69.99 | valid | 当前版本 | 未达到 70% 阈值，展示阻塞原因 |
| 有 | 70.00 | unknown | 当前版本 | 可信度未知，不满足正式前置；展示补证入口 |
| 有 | 85.00 | insufficient | 当前版本 | 不满足正式前置；不得由高掌握度抵消低可信度 |
| 有 | 90.00 | valid | 旧知识版本 | 不得直接作为当前版本结论 |
| 有 | 90.00 | valid | 当前版本且证据冲突待复核 | 不满足正式前置，进入待复核展示 |
| 待确认依赖 | 90.00 | valid | 当前版本 | 候选依赖不得约束排序或前置判断 |

**计划完成率**

| 任务情况 | 原始计划完成率分子 | 原始计划分母 | 有效完成率分子 | 有效完成率分母 |
|---|---:|---:|---:|---:|
| 正式完成 | 1 | 1 | 1 | 1 |
| 受限执行 | 0 | 1 | 0 | 1 |
| 阶段性完成 | 0 | 1 | 0 | 1 |
| 延期/到期未完成 | 0 | 1 | 0 | 1 |
| 跳过 | 0 | 1 | 0 | 0 |
| 取消 | 0 | 1 | 0 | 0 |
| 全部任务均取消/跳过 | 0 | 原始任务数 | 0 | 0；展示“暂无有效任务”，不显示 100% |

**依赖变更与重新确认（Spec 8.1.2、8.1.3）**

| 操作 | 变更前状态 | 预期结果 |
|---|---|---|
| 已生效硬依赖改类型（hard→non_hard） | active | 状态置为 pending；确认前不参与学习顺序、前置判断与解锁；追加 `changed`（before/after、actor、reason）；记录影响分析 |
| 已生效硬依赖仅修订说明文字 | active | 保持 active；追加 `changed` 且语义字段前后一致；不重新确认；不生成计划调整提议 |
| 待确认候选改类型或修订文字 | pending | 仍为 pending；追加 `changed`；不参与排序 |
| 通过 PATCH 提交端点变更 | active/pending | 422 拒绝；须改用 `replace`；若改走「撤销 + 新建」，命中场景 B / C 均按 pending 处理 |
| 通过 `replace` 替换已生效边端点 | active | 旧边 `revoked`（历史保留）+ 新边 pending；执行影响分析；计划调整提议不自动生效 |
| 全新依赖：无同端点对撤销记录、无共享端点撤销记录 | 不存在 | 场景 A：完成同分支/防循环校验后 active |
| 存在**同端点对**的 `revoked` 记录（两端完全相同） | 已撤销 | **场景 C（正式用例）**：新边 pending、不得直接 active；响应含 `pendingReason` 与 `matchedRevokedHistoryRef`；原 `revoked` 记录保留、不恢复 |
| 撤销后先对同分支另一条依赖做 `changed`/`confirmed`，再重建原关系 | 已撤销 + 中间事件 | 检测层面**仍命中场景 C → pending**（中间事件不得使原撤销记录失效）；确认后 active |
| **反向端点**（`B→A`）而历史为 `A→B` | 已撤销（反向） | **不命中 C**，按场景 A 处理：active（方向性要求，不得误判） |
| 无 `revoked` 历史的真正全新 L3 依赖 | 不存在 | 按「L3 创建即裁决」直接 active（原规则不变） |
| 存在**恰好共享一个端点**的 `revoked` 记录、另一端点不同 | 已撤销 | 场景 B：新边 pending + `replacedDependencyRef`；不得直接 active |
| 共享端点但在当前推导下不属于同一分支 | 已撤销 | 分支一致性不通过 → 不按 B 处理，按场景 A：active（并记录 Q-02 误放行风险） |
| 撤销记录的两个端点与新关系均不同 | 已撤销 | 不判为替换/重建，按场景 A 处理：active（不得误判） |
| 历史中存在多条相关 `revoked` 记录 | 已撤销 | 判定为存在性判断，结果与条数/顺序无关；展示引用按 `id` 升序固定取最早一条 |
| 新关系处于 pending（B / C 命中） | pending | 不参与正式依赖排序、前置判断与正式解锁（图谱可见但标记待确认） |
| 确认 pending 的新关系 | pending | 转为 active；确认前该边不约束排序 |
| 拒绝 pending 的新关系 | pending | 写 `rejected`；保留完整历史与被撤销边的 `revoked` 记录；不自动恢复旧边 |
| 撤销（事务边界，Q-06 已裁决） | active | 同事务：① 校验状态 → ② 追加 `revoked` 历史（两端 public_id、actor、reason、before 快照）→ ③ 删除当前 `KnowledgeDependency` 行 → ④ 外键 `ON DELETE SET NULL` 自动置空历史 `dependency_id` → ⑤ 提交；**应用层无额外 `UPDATE`**；失败整体回滚 |
| 撤销后历史完整性（Q-06） | 已撤销 | 历史行保留、`dependency_id` 为空、`revoked` 事件与两端 `public_id`/快照可追溯；唯一约束因旧行退出而释放，重建可写入；不因旧行退出而丢失历史 |
| 并发创建/撤销/确认同分支依赖 | 并发 | 无状态不一致：同一 (前置, 后续) 不出现双 active；环检测在事务内完成；pending 不入判定 |
| 历史分支归属查询（Q-02） | 条目已迁移分支 | 历史视图标注「当前推导值 / 无法还原」，不伪造历史分支；不因此阻断正常新建 |
| 创建/修订/替换/撤销/确认缺少 `reason` | — | 422；整笔回滚，不写依赖表与历史 |
| 对已生效或已撤销边调用 decision | active / 已撤销 | 409；不得改写既有状态 |
| 变更导致正式计划受影响 | active | 只生成计划调整提议；用户确认前正式计划版本与执行中任务不变 |
| 系统重新识别与既有 L3 边冲突 | active | 仅生成冲突候选并显式标注；原 L3 边不被覆盖或回退 |

**AI 任务与调用记录（业务任务 ≠ 实际调用）**

| 场景 | 预期 |
|---|---|
| 重复提交同一业务任务（相同幂等键） | 返回既有 `AnalysisTask`/`AITask`，不新建业务任务；不产生新调用记录 |
| 重试 `AnalysisTask` | 复用原 `AnalysisTask` 与关联 `AITask`；新建一次 `AIInvocation`；不新建业务任务 |
| 重试 `AITask` | 复用原 `AITask`；新建一次 `AIInvocation`；不新建业务任务 |
| 同一业务任务合法重试 | 沿用原业务幂等键；新建 `AIInvocation` 与新 `request_id`；`retry_of_request_id` 指向原调用 |
| 重试成功 | 原失败调用保留；任务状态收敛为完成/部分完成；不重复创建解析产物/知识候选/证据/账单 |
| 幂等键重复但属合法重试 | 不得被 `AITask` 唯一约束或业务校验拒绝；`AIInvocation.idempotency_key` 无唯一约束 |
| 并发点击重试 / 已有进行中调用 | 仅一次进入调用；第二次返回 409；不产生第二个并发 `AIInvocation` |
| 任务状态不可重试 | 返回 409；不产生调用记录、不预留额度 |
| 查询任务详情 | 返回调用链（`requestId`、`retryOfRequestId`、状态、失败分类、用量真实性）；不以幂等键充当调用标识 |
| 分析任务与模型任务关联 | `AnalysisTask` → `AITask`（`business_object_type='analysis_task'`）→ `AIInvocation` 三层可反查 |
| 调用结果未知（超时/进程中断） | `status` 保持未终结（非成功）；`usage_truth_status = pending_verification`；两字段分别落库；不重复扣减预留；不自动重复计费 |
| 执行状态与用量真实性组合校验（Q-09） | 任何组合下 `pending_verification` 只出现在 `usage_truth_status`，不得作为 `status` 取值；不得以 `estimated` 冒充 `actual` |
| 不可重试错误 | 不自动重试；`status` 与 `failure_category` 显式记录，不伪装成功 |

**未知结果调用的人工核查（Q-04 已裁决流程，Spec 8.12.3.1）**

| 场景 | 预期 |
|---|---|
| 结果未知（超时/连接中断/进程中断/不可解析） | `status` 不置成功；`usage_truth_status = pending_verification`；不自动重发；进入待核查列表 |
| 结论 A：有证据成功且用量可核验 | `status = succeeded`；`usage_truth_status = actual`；写/更新 `AIUsageRecord`；账本新增 1 条 `settle`；差额释放 |
| 结论 B：有证据未执行/失败且无费用 | `status = failed`；不写用量记录；账本新增 1 条 `release`；保留失败分类与证据 |
| 结论 C：已确认执行但用量不可得 | `usage_truth_status = unavailable`；**不释放预留**、不写 actual；后续凭账单追加 `adjust` |
| 结论 D：仍无法确定 | `status` 保持未终结；`usage_truth_status` 保持 `pending_verification`；不释放、不重发；持续告警 |
| 同一 `requestId` 重复核查（同结论） | 200 + `idempotentReplay = true`；账本事件数不变；不重复结算/释放 |
| 同一 `requestId` 重复核查（结论冲突） | 409；不改既有终态 |
| `outcome ≠ A` 携带 `actualTokens` / `A` 缺 `actualTokens` | 422；不产生任何写入 |
| 缺少 `evidenceRef` 或 `reason` | 422；不产生任何写入 |
| 非 Owner 调用核查或待核查列表 | 403；不泄露调用详情 |
| 核查事务中途失败 | 整体回滚：`status`、`usage_truth_status`、用量记录、账本事件、审计事件均不落地 |
| 审计完整性 | `AuditEvent` 含核查人、时间、结论、证据引用、原因、前后状态与账本结果；不含密钥、完整认证头与学习资料正文 |
| 账本事件与调用关联 | 每条 `settle`/`release`/`adjust` 的 `invocation_id` 指向被核查调用，幂等键由 `(requestId, outcome)` 派生 |

**Token 并发配额**

| 场景 | 预期 |
|---|---|
| 全局、模型、单次额度均足够 | 原子预留后允许调用 |
| 全局额度不足但模型额度足够 | 拒绝调用，不发请求 |
| 模型额度不足但全局额度足够 | 拒绝调用，不发请求 |
| 单次请求超过上限 | 调用前拒绝或按规则分段；不得静默截断 |
| 两个并发请求争用最后额度 | 只能允许预留成功的请求；不得穿透硬配额 |
| 服务商返回真实用量 | 结算真实值并释放差额 |
| 真实用量不可得 | 标记 estimated/pending_verification/unavailable，不伪装 actual |
| 合法重试 | 新建 Invocation/request_id，关联 retry_of_request_id；不重复创建业务对象/证据/账单 |

**聚类确定性**

| 输入/条件 | 预期 |
|---|---|
| 相同条目集合、算法版本、参数版本，多次运行 | 簇成员与结果完全一致 |
| 输入顺序变化但集合不变 | 最终聚类结果不变 |
| 簇内任意一对相似度低于 0.82 | 不得将该组判为通过簇 |
| 簇成员少于 3 条 | 不得自动创建分支 |
| 特征提取失败/数据异常 | unable_to_determine 或 failed；不生成条目/不进入缓冲区 |
| 聚类通过但 LLM 命名失败 | 保留确定性簇结果；命名失败不得改变簇成员或判定 |

**密钥销毁外部结果**

| KMS 结果 | KeyVersion | CleanupTask | 禁止行为 |
|---|---|---|---|
| D：已销毁且证据可信 | 收敛同一记录为 destroyed | completed + external_result_ref | 不得新建 KeyVersion 替代 |
| P：确认仍存在且可安全使用 | 满足条件时回退 retired | failed + 证据，作废旧清点 | 不得标 destroyed |
| U：结果不确定 | 保持 destroy_pending | running/failed + review_status=pending，告警 | 不得回退、不得自动重发销毁 |
| 外部销毁后 DB 未更新 | 补偿收敛为 destroyed | 同一任务补写证据 | 不得因 DB 回滚假定密钥仍存在 |

### 6.3 Spec 验收标准覆盖索引（AC 分组）

**本表性质**：下表按连续编号段分组，是 **AC 分组覆盖索引**，用于说明各业务域的主要测试责任与验收重点；**它不是逐条追踪矩阵**，不构成 AC 逐条覆盖证据，也不得作为里程碑完成的举证材料。

- 每条 AC 在后续任务和测试用例中必须保留原编号；AC 与 REQ 的原始关联以 `spec.md` 第 9.3 节为准。
- 后续 `tasks.md` 必须对 AC-01～AC-227 **逐条**建立映射：AC 编号 → 任务 → 模块 → 测试用例 → 验收证据，逐条可核对；**不得只引用编号区间**，也不得用本表分组替代逐条映射。
- 本表分组在 `tasks.md` 逐条矩阵建立后可继续作为导航索引使用，但其分组描述不得被解释为“该区间内所有 AC 均已覆盖”。

| AC 编号 | 主要业务域 | 测试责任/验收重点 |
|---|---|---|
| AC-01～AC-14 | 资料中心、知识库、缓冲区、聚类、分支 | 上传成功/失败、重复裁决、缓冲区隔离、聚类确定性、用户确认与自动建分支条件、Markdown/图谱/导出快照 |
| AC-15～AC-27 | 学习计划、依赖、任务记录 | 计划生成、待确认/已生效依赖、已生效边实质变更退回待确认、端点替换与两步绕过检测、L3 用户编辑最终裁决（AC-23）与置信度/依据展示（AC-24）、手动调整保护、冲突裁决、任务完成与掌握度分离；**AC-21 区分阶段：M1 仅基础/显式提议流程，M3 承接基于今日学习记录的自动触发，完整验收在 M3** |
| AC-28～AC-46 | 知识评估、掌握度、可信度、版本 | 测试证据、缺失维度、可信度状态、历史评估、70%阈值展示、当前知识版本适用性 |
| AC-47～AC-52 | 依赖图谱、学习模式、错题 | 图谱只读、影响分析、模式不绕过依赖、错题和错因留痕 |
| AC-53～AC-71 | 学习分析、质量治理、耗时、审计、备份恢复 | 指标周期与口径、报告快照、质量问题用户裁决、耗时更正、审计不可变、恢复前保护和完整性校验 |
| AC-72～AC-88 | Web、上传资源限制、AI 模型管理与任务 | Web 交互、PNG/MD 白名单、服务端大小/像素限制、异步任务状态、模型配置与用途能力校验 |
| AC-89～AC-123 | 系统配置、时间、性能、部署与跨模块约束 | API 安全、连接/能力分离、硬配额、无静默切换、第三方数据边界、时区、日志脱敏、性能指标与部署边界、后台任务幂等重试与部分完成（AC-105 按 7.1 能力矩阵逐类型验收；`DataExportJob` 的重复识别与步骤跳过无模型支撑，本版不扩展数据库、缺口如实保留，见 7.5 Q-03/Q-07） |
| AC-124～AC-157 | AI 调用追踪、性能、来源/依赖与聚类追溯 | AITask/AIInvocation 分离（业务幂等键 ≠ 调用 request_id）、重试 `retry_of_request_id` 追溯、请求关联、分阶段耗时、指标真实性、聚类版本/参数/输入/成员追溯 |
| AC-158～AC-164 | 知识 JSON 导入 | 语法/结构/关联校验、预览确认、进入缓冲区、逐条失败、无重复 AI 分析、不自动覆盖 |
| AC-165～AC-171 | 双完成率统计 | 原始/有效任务分母分子、执行标记、取消/跳过、延期/逾期、零有效任务和历史不可改写 |
| AC-172～AC-177 | 生命周期与依赖复核（M1 基础生命周期主要责任） | 归档/废弃不进入新计划、恢复需审核、下游依赖待复核与局部阻塞；历史记录不得自动删除；不得静默解除/转移/虚构替代关系。**M1 负责基础生命周期治理（T122/T123），M4 仅复用并回归，不重复承担主要实施责任** |
| AC-178～AC-184 | 证据有效期与复核 | 未定期限状态、禁止推断永久有效/过期、复核触发与历史保留 |
| AC-185～AC-192 | 认证与会话 | 未认证拒绝、Owner 初始化、TOTP、公网安全、本机/局域网认证、密码保护、限速、恢复机制 |
| AC-193～AC-199 | 导航与工作台 | 六业务入口+独立配置入口、首页聚合、TodoList 归属、工作台不重复维护业务数据 |
| AC-200～AC-202 | 来源追踪与部署边界 | 多来源定位、来源变化复核、私人部署认证/TLS/网络边界 |
| AC-203～AC-210 | 临时学习通道与内容单元 | 独立内容开放、硬依赖不绕过、受限执行、阶段性完成不等于正式完成/掌握 |
| AC-211～AC-214 | 生命周期删除与依赖待复核 | 默认归档、30 天回收站、彻底删除确认、局部阻塞与任务进度保留 |
| AC-215～AC-219 | 前置状态、学习记录、掌握档案 | 待评估、证据触发评估、计划调整确认、知识内容与掌握度分离 |
| AC-220～AC-222 | 聚类无法判定 | 原始上传可见、原因留痕、重新分析仍走确定性判定且不入缓冲区 |
| AC-223～AC-224 | 内容单元候选与用户维护 | L1 抽取只生成候选；用户确认结构不被自动改写 |
| AC-225～AC-227 | 证据复核 | 自动触发、用户结论留痕、无统一强制期限、不自动改变计划 |

**Done 判定**：每条 AC 至少关联一个 Plan 模块、一个任务/接口（如适用）、一个测试用例或明确的“不适用”理由；通过结果须附测试报告/证据。该判定在 `tasks.md` 的逐条映射矩阵中执行，本节的 AC 分组不构成完成证据。AC-33/34/35 首期按 Spec 8.2.4 仅验收状态展示与提示正确，正式放行行为不得在首期标记为已验收。

### 6.4 NFR 追踪

| NFR | 方案承接 | 验证方式 |
|---|---|---|
| NFR-01 | 分页/分批/局部图谱/软上限告警 | TST-04 容量测试 |
| NFR-02～04 | 文件先持久化、异步任务、有界队列、模型不可用时非模型能力可用 | API 集成、Worker 故障注入 |
| NFR-05、13、15、18、24、29 | 数据最小化、后端密钥、输入白名单、脱敏、幂等 | 安全测试、日志扫描、上传负向测试 |
| NFR-06～12 | 评估追溯、规划一致性、配置版本、统计口径、质量解释、备份恢复 | 领域/集成测试与演练 |
| NFR-14、17、19～27 | AI 超时/重试/任务状态/阶段性能/可复现基准/样本充分性 | AI Adapter 集成与性能测试 |
| NFR-28、32、33、34 | 私人部署、联网、SSRF 防护、能力状态分离 | 部署安全检查、模型能力测试 |
| NFR-30、36 | 数据保留、删除墓碑、独立密钥、恢复与 30 天清理 | 删除/灾备演练 |
| NFR-31 | UTC + 部署时区 + Asia/Shanghai Token 周期 | 时区边界测试（夏令时/跨月/跨日） |
| NFR-16 | AI 用量统计的并发额度预留/结算/释放：`AIQuotaLedger` 追加式账本（reserve/settle/release/adjust 各自幂等），结算按可核验真实用量并释放差额，真实/估算/待核实状态明确区分 | **并发压测**：多请求争用最后额度时仅预留成功者可调用，不穿透全局/单模型/单次硬配额，被拒请求不产生预留；**账本一致性核对**：账本事件汇总与 Invocation 用量、策略周期（Asia/Shanghai）及幂等键逐笔对齐，无重复记账、无悬挂预留、无未释放差额 |
| NFR-35 | 多层硬配额和并发预留结算 | 并发压测与账本核对 |
| NFR-37 | 运行日志与业务审计分离、配置历史脱敏 | 日志/审计字段抽检 |

---

## 7. 实施里程碑、技术风险与约束

### 7.1 里程碑划分

每个里程碑必须交付一个端到端可运行、可测试的增量；里程碑完成不自动授予下一阶段开发或部署权限。

| 里程碑 | 目标与范围 | 主要交付 | 通过条件 |
|---|---|---|---|
| M0 架构与 DDL 准备 | 完成技术栈锁定、工程骨架、DDL-01～05、迁移策略与 MySQL 能力核验 | 工程仓库骨架、CI、API 错误/日志基线、DDL 脚本评审、字段词表/UUID规范 | DDL-01～05 全部有证据；关键 MySQL 约束实测通过；Spec/DB 冲突为零或已登记阻塞 |
| M1 知识管理基础闭环（Spec 阶段一核心） | Owner 登录；资料中心 PNG/MD 上传、异步解析（任务状态跟踪、失败记录、幂等重试、已完成步骤识别、部分完成状态展示；**依据 REQ-01、REQ-02、REQ-90～REQ-92、REQ-100、REQ-101、REQ-111**）；**AITask/AIInvocation 基础调用追踪（业务幂等去重、实际调用记录、失败分类、`retry_of_request_id` 追溯）**；知识条目/知识点/缓冲区；确定性聚类与分支提议；知识维护/来源/依赖（含 L3 用户编辑与重新确认）；**知识生命周期基础治理（AC-172～177：归档/废弃、审核恢复、依赖待复核，D-M1-03 方案 1）**；工作台基础；基础计划与每日 Todo；**基础/显式计划调整提议（创建、接受、拒绝、暂缓、手动调整保护；AC-21 仅覆盖此范围，今日学习记录自动触发归 M3）** | 可运行 Web 应用；资料→分析任务→模型调用→缓冲区/知识条目→用户治理→基础计划/任务端到端流程；分析任务状态、失败/重试/部分完成与调用链可见；**基础生命周期治理、依赖待复核与基础/显式计划调整提议可验证** | AC-01～26（其中 AC-21 仅验收 M1 基础/显式提议部分，完整自动触发验收归 M3）、AC-42～44、AC-47～48、AC-51～52、AC-72～85、AC-105（AnalysisTask 与 AITask/AIInvocation 基础链路）、AC-125～126、AC-129（配额时区基础）、AC-131～134、AC-149～157、AC-165～177、AC-185～199、AC-201、AC-220～224 对应首期范围测试通过；**AC-172～177 基础生命周期与依赖复核、依赖变更触发计划调整提议（spec 8.1.3，D-M1-04 A 类）须有测试与验收证据**；缓冲区/依赖/计划硬约束无违规 |
| M2 知识评估基础闭环（Spec 阶段二） | 用户自建题目、题目版本、测试作答、错题/错因、证据、综合掌握度、可信度状态、知识版本；模型调用扩展到评估场景并复用 M1 的任务与调用追踪 | 可运行评估中心；知识点掌握档案与历史；补充证据入口 | AC-27～35、AC-45～46、AC-64～65、AC-86、AC-178～184、AC-215～219、AC-225～227 中对应范围通过；新增模型调用场景复用 AC-105 规范并验证（基础链路已在 M1 验收）；无证据不显示 0；历史不覆盖 |
| M3 自适应规划闭环（Spec 阶段三） | 多学习目标、优先级、预计耗时、实际耗时校准、依赖影响、计划提议（**含基于今日学习记录/任务完成情况的自动重排提议，AC-21**）、用户确认、计划版本、内容单元临时通道 | 可运行目标驱动规划；正式计划版本切换；双完成率；受限执行/阶段性完成；**今日学习记录驱动的自动重排提议（触发时机、去重/幂等、提议原因与计划变化、手动调整保护，M3 T040/T041）** | AC-16～18、**AC-21（今日学习记录自动触发与完整验收）**、AC-22、AC-28～41（按首期限制）、AC-45～46、AC-49～50、AC-66、AC-139～142、AC-144～148、AC-165～171、AC-203～210 对应范围通过；未经确认正式计划变更次数为 0 |
| M4 治理、分析与数据保护增强（Spec 阶段三/四按范围） | 统计报告、六项成功指标、质量检测、操作审计、基础备份恢复、JSON 导入导出、**回收站/30 天恢复/彻底删除逐项确认/删除墓碑与墓碑恢复**、密钥管理/轮换/清理；**复用 M1 基础生命周期与依赖复核能力并做集成回归（不重复承担 AC-172～177 主要实施）** | 报告快照、审计查询、备份恢复流程、导入导出、删除与密钥任务治理；**AC-158～164、AC-211～214 完整数据治理，复用并回归 M1 生命周期/依赖复核能力** | AC-53～71、AC-82、AC-87～124（含 AC-105 按能力矩阵验收：DataImportJob/BackupRecord/CleanupTask 完整验收，**DataExportJob 仅状态跟踪与失败原因部分验收**）、AC-127～130、AC-133、AC-135～138、AC-143、**AC-158～164、AC-211～214**、AC-193～202（含 AC-200 多来源追踪与定位）、NFR-09～12/26/30/36/37 通过；**复用并回归 M1 基础生命周期与依赖复核（AC-172～177 不作为 M4 主要实施例收项）**；IMP/DEP/TST/KEY/GRP 对应事项按所属阶段关闭 |
| M5 部署验证与首期验收 | 真实部署环境、安全、容量、模型性能、备份恢复、不可恢复性、六项成功指标实测 | 部署能力声明、测试报告、演练报告、首期指标报告、未达项清单 | AC-80、AC-82、AC-158～164、AC-185～192 实测复核通过，Spec 13.3/15.4 与 DB Design 19.4 中适用于上线的事项有证据；未通过项不得标记完成或对外宣称达标 |

**阶段四能力边界**：AI 自动出题、增强错因、增强知识库治理、遗忘趋势/复习提醒、增强备份恢复属于后续增强；不得提前混入 M1/M2 的首期验收范围。

**AC-105 能力矩阵（按任务类型逐项声明，禁止跨类型推定）**：AC-105（REQ-111）是后台任务通用要求，但**现有数据模型对各项子能力的支撑并不均等**。下表逐类型列出真实模型支撑与验收边界；`✔ 有模型支撑` 指 DB Design 已冻结字段/唯一约束可直接承载，`△ 部分` 指仅任务级字段可承载、无步骤级明细，`✘ 无模型支撑` 指当前设计无法可靠实现、不得宣称已实现。

| 后台任务类型 | 幂等键/唯一约束 | 步骤或明细记录 | 重复提交识别 | 合法重试 | 已成功步骤跳过 | 部分完成展示 | 验收里程碑与 AC-105 边界 |
|---|---|---|---|---|---|---|---|
| AnalysisTask | `UNIQUE(idempotency_key)`；`retry_of_task_id` | `processing_stage` + `AnalysisTaskHistory`（阶段变更、失败、重试）+ `ParsingArtifact` 版本 | ✔ | ✔ | ✔（按阶段/产物版本判断，跳过已完成阶段） | ✔ 状态 + 阶段明细 | M1 完整验收 AC-105 |
| AITask + AIInvocation | `AITask.UNIQUE(idempotency_key)`；`AIInvocation.UNIQUE(request_id)`；`retry_of_request_id` | 每次调用一条 `AIInvocation`（状态、失败分类、用量真实性） | ✔（业务任务级） | ✔（沿用幂等键 + 新调用） | ✔（已完成调用不重复发起） | ✔ 任务状态 + 调用链 | M1 完整验收 AC-105（基础链路）；M2 起扩展场景复用 |
| DataImportJob + DataImportItem | `DataImportJob.UNIQUE(idempotency_key)`；`UNIQUE(import_job_id, source_item_key)` | `DataImportItem` 逐条结果（`item_status`、`validation_errors`、`failure_reason`） | ✔ | ✔（逐条幂等，已完成条目不再处理） | ✔（按 `source_item_key` 跳过已成功条目） | ✔ 逐条成功/失败明细 | M4 完整验收 AC-105 |
| BackupRecord | `UNIQUE(idempotency_key)` | `BackupManifest` 对象清单 + `status` | ✔ | ✔ | △（可按 manifest 判断已纳入对象，无阶段级检查点） | △ 任务状态 + 清单，无阶段级百分比 | M4 验收：重复识别/重试幂等/失败记录；**不得宣称阶段级断点续做** |
| CleanupTask | `UNIQUE(idempotency_key)`；`KeyVersion.destruction_task_id` 1:1 | `target_snapshot`（目标、外部结果 D/P/U、`review_status`）+ `attempt_count`/`next_retry_at` | ✔ | ✔（重试不新建并行任务） | △（目标为快照整体，无逐对象断点） | △ 状态 + `target_snapshot`，`U` 情形不得标 `completed` | M4 验收：去重/重试/失败与结果分类；部分完成仅限「任务级」 |
| DataExportJob | **无幂等键**（DB Design 12.3 未定义） | **无步骤级记录**，仅 `status`、`failure_reason`、`requested_at`、`completed_at`、`scope_snapshot` | **✘ 无模型支撑** | △（可重建任务，但无法识别重复请求） | **✘ 无模型支撑** | △ 仅任务级状态，**不能展示具体已完成/未完成步骤** | M4 **部分验收**：只验收状态跟踪与失败原因；重复识别与步骤跳过**不得宣称已实现**（见 7.5 Q-03/Q-07） |
| 其他后台任务 | 按 DB Design 15.4.1 逐项核对 | 按各自实体字段 | 视模型而定 | 视模型而定 | 视模型而定 | 视模型而定 | 各自里程碑；未获模型支撑者按部分验收登记 |

- **能力声明纪律**：不得以「某一类型有幂等键」推定全体具备；不得通过接口 DTO、内存缓存或运行日志伪造持久化幂等/检查点能力；不得把「只显示部分完成状态」表述为「能展示已完成/未完成步骤明细」。
- **AC-105 整体结论**：本 Plan **不声称 AC-105 对所有后台任务类型已通过**；`DataExportJob` 的重复请求识别与步骤级跳过保持「无模型支撑」状态，登记跨 Spec / DB Design 待裁决（Q-03/Q-07）。
- M2 起新增的模型调用场景（评估等）复用同一 `AITask`/`AIInvocation` 规范并补充场景验证，不再重复验收 M1 已通过的基础链路。
- 未进入本阶段的任务类型不得在 M1 标记为 AC-105 已验收，也不得在 `tasks.md` 中以「AC-105 已通过」笼统替代按类型的验证证据。

### 7.2 DB Design 第 19.4 节实施事项承接

`db-design.md` 19.4 是数据库实施待关闭事项的唯一执行台账。后续 `tasks.md` 必须按编号逐项引用，Plan 不把待办状态改成已完成。

| 编号 | 关闭阶段 | Plan 承接位置/任务方向 |
|---|---|---|
| DDL-01 | DDL 前 | UUID v7、BINARY(16) 字节序与编解码规范、round-trip 测试 |
| DDL-02 | DDL 前 | 枚举/字段长度/排序规则/索引顺序/迁移策略字段字典 |
| DDL-03 | DDL 前 | MySQL 8.0.43 CHECK、生成列、NULL UNIQUE、组合外键最小验证脚本 |
| DDL-04 | DDL 前 | 六项 `metric_code` 与 Spec 2.4.1 一一映射 |
| DDL-05 | DDL 前 | DB Design 21.4 词表固化到列定义/CHECK，不新增 Spec 未定义状态 |
| IMP-01 | 功能实现前 | TOTP 恢复码、一次性使用、哈希存储、恢复后撤销旧会话与演练 |
| IMP-02 | 功能实现前 | 审计保留/正文销毁/脱敏字段清单，覆盖快照、导出、备份、衍生产物 |
| IMP-03 | 功能实现前 | 指标 2/3 抽样清单在核验前固化为不可变报告快照；明确 JSON 无 FK 强制能力 |
| IMP-04 | 功能实现前 | 历史归类来源无法还原时置 NULL/unknown，不伪造，单列统计 |
| DEP-01 | 部署前 | KMS 稳定别名、旧版本保留、透明历史解包、轮换记录四项能力核实 |
| DEP-02 | 部署前 | 销毁结果查询/审计核验能力；无可信证据不得置 destroyed |
| DEP-03 | 部署前 | OS/本地加密库/KMS 统一适配层；不得绑定单一厂商 |
| DEP-04 | 部署前 | 8.10.10 七项部署能力声明完整登记 |
| TST-01 | 实测/上线前 | 真实数据量 EXPLAIN、索引长度与关键查询执行计划 |
| TST-02 | 实测/上线前 | 分区/归档是否必要及其对追溯/删除的影响验证 |
| TST-03 | 实测/上线前 | 连接池、并发写入、长事务、锁等待压测 |
| TST-04 | 实测/上线前 | 5万条目/5–10万知识点/1,000节点软上限与分页/局部图谱测试 |
| TST-05 | 实测/上线前 | 旧备份/旧密钥/其他恢复路径不可恢复性验证方法 |
| PAR-01 | 业务验证阶段 | 可信度算法与最低阈值实验；不得硬编码临时值 |
| PAR-02 | 业务验证阶段 | 分证据类型有效期策略；未定保持 undetermined |
| PAR-03 | 业务验证阶段 | 多目标相关度归一化聚合公式验证 |
| PAR-04 | 业务验证阶段 | 五类质量检测各自阈值/误报漏报验证 |
| PAR-05 | 业务验证阶段 | 耗时模型准确性与异常值阈值实测 |
| PAR-06 | 业务验证阶段 | 上传/并发/队列容量实测后配置 |
| PAR-07 | 业务验证阶段 | 模型性能基准与 SLA 只记录实测，不预设承诺 |
| PAR-08 | 业务验证阶段 | 中文全文检索召回/准确性实测 |
| KEY-01 | 部署/验收前 | 目标 OS 安全存储兼容性验证 |
| KEY-02 | 部署/验收前 | 本地加密密钥库实现与独立解锁机制 |
| KEY-03 | 部署/验收前 | 口令派生与恢复密钥方案；恢复材料独立保护 |
| KEY-04 | 部署/验收前 | 外部 KMS/HSM 适配接口及能力测试 |
| KEY-05 | 部署/验收前 | KEK 轮换/历史解包演练，满足 T1/T2 |
| KEY-06 | 部署/验收前 | 密钥丢失、损坏与灾难恢复演练 |
| KEY-07 | 部署/验收前 | 组级密钥迁移性能与最长执行时间实测 |
| KEY-08 | 部署/验收前 | 销毁后不可恢复性验证方法与演练 |
| GRP-01 | 部署/验收前 | 单组最大对象数量实测 |
| GRP-02 | 部署/验收前 | 单组最大数据容量实测 |
| GRP-03 | 部署/验收前 | 单组最大备份容量实测 |
| GRP-04 | 部署/验收前 | 最大迁移耗时实测并关联 30 天承诺 |
| GRP-05 | 部署/验收前 | 并发迁移数量实测，验证无解密失败/数据不一致 |
| GRP-06 | 部署/验收前 | 迁移失败恢复策略与演练；不得要求首期迁移批次实体 |

### 7.3 关键风险与缓解

| 风险 | 影响 | 缓解/停止条件 |
|---|---|---|
| KMS 能力不满足方案 A | 历史 DEK 解密/密钥销毁链路不成立 | DEP-01/02 不通过时停止部署级密钥销毁能力；重评方案 B 并另行裁决 |
| 30 天清理期限不可兑现 | 删除承诺失效 | 提前告警、登记、限制新增彻底删除请求；不得虚报完成 |
| 可信度算法/阈值未定 | 正式前置自动放行可能错误 | 首期不启用正式自动解锁；AC-33/34/35 只验收状态与提示 |
| 聚类阈值/特征不适配真实数据 | 自动建分支低效或误聚类 | 阈值 0.82 不由开发擅改；实测记录误报/漏报与性能，另行裁决参数变更 |
| DB 约束与 MySQL 实际行为不符 | DDL 失败或约束缺失 | DDL-03 先行验证；降级只能转成显式事务校验并回写 DB Design，不能两边都不做 |
| 中文全文检索效果不足 | 检索体验不达标 | PAR-08 语料评测；先调整 MySQL 查询与索引，不直接引入搜索集群 |
| AI 服务商限流/超时/成本变化 | 上传/抽取链路受阻或费用不可控 | 有界队列、多层配额、有限重试、显式失败；模型故障时非模型能力继续可用 |
| 计划/依赖并发竞争 | 形成错误路径或双 active | DB 唯一约束、行锁、条件更新、并发集成测试；失败整体回滚 |
| **Q-02 后果①：历史分支不可还原导致漏判场景 B** | 旧依赖原分支已迁移、当前推导为不同分支 → 替换被当作全新依赖直接 active，存在**误放行/绕过重新确认**风险 | 场景 B 误放行风险显式登记，依赖影响分析与计划提议仍执行；**场景 C（已裁决规则）只依赖端点对、不受分支还原影响**；如需彻底消除需 DB Design 增加历史分支快照（Q-02 仍为已知限制），本版不新增字段 |
| **Q-02 后果②：当前归属相同但历史原分支不同** | 误判为场景 B → 新关系进入 pending，产生**保守误判**（多一次确认） | 属可接受代价：确认一次即生效，不削弱用户最终裁决；历史视图标注「当前推导值」，人工可纠正 |
| **Q-04 未知结果调用的人工核查（已裁决，M1 已实现并验证）** | 流程已实现并通过顺序/并发/权限与账本对账验证，但若后续维护引入回归仍可能：预留悬挂、重复计费、状态失真、审计缺失 | 已裁决规则：不置成功、不伪造用量、不自动重发、四结论分支与幂等账本；M1 已由 T105～T110/T126/T127 实现并通过验证（C-2、T109 真实 MySQL 并发、O-3 身份/审计、异常回滚）；残余风险：① 结论 A/C 的用量真实性依赖服务商证据质量；② 账本/审计并发与幂等键派生需持续以回归与并发测试保障；③ 生产环境与真实服务商验证仍待后续阶段 |
| DataExportJob 缺幂等键与步骤级记录 | 重复导出任务、重复资源消耗、请求重放无法识别；AC-105 该类型只能部分验收 | 本版不扩展数据库（Plan 范围决定）：接口与界面不承诺重复识别与步骤跳过；缺口登记为已知能力边界（Q-03/Q-07），不以 DTO/缓存/日志伪造能力 |
| **Q-01 已裁决后的残余风险** | 规则已落文，但实现若漏检或按「紧邻上一条」实现，仍会重开绕过路径 | 已裁决并要求：端点对检索 + 方向一致 + 存在性判断；以 6.2 正式用例（含中间事件、反向端点）与并发用例覆盖；`revoked` 历史完整保留以备追溯 |
| **Q-06 裁决后的实现与验证风险（2026-12-18 M1 已核验）** | `ON DELETE SET NULL` 若未落到 DDL 或应用层擅自 `UPDATE ... SET NULL` 会掩盖外键失效 | 已裁决为唯一路径；DDL-02/T111、DDL-03/T112、TST-03 Q-06 子项/T113 证据已齐备并通过；后续变更须重新核验建表脚本确含 `ON DELETE SET NULL` 且业务代码无手动置空；TST-03 其余连接池/并发压测（T061，M5）仍待执行 |
| 历史审计与删除冲突 | 隐私泄露或删除不可验证 | IMP-02 字段级分类；审计保留脱敏事实，不复制正文/秘密 |
| 指标抽样偏差 | 成功指标失真 | IMP-03 在核验前固化样本快照；报告注明 JSON 快照不具 FK 强制能力 |

### 7.4 实施限制与变更控制

1. 未确认的业务参数不得写成常量、DDL 默认值或用户可见的确定性承诺。
2. 不得新增 Spec 未定义的业务状态；状态字段按 DB Design 21.4 独立归属，不建立跨域通用状态。
3. 不得新增 `plan_context_id`、`KeyMigrationBatch`、向量载体表、额外抽样关系表或其他已明确不纳入首期的实体。
4. 不得把聚类判定交给 LLM；LLM 仅可在确定性聚类通过后提供簇命名候选。
5. 不得让前端承担后端必须保证的权限、依赖、配额、事务、删除或一致性规则。
6. 不得因开发便利改变 DB Design 的组合外键、事务边界、唯一约束、密钥生命周期或幂等语义。
7. 如果实现发现 Spec 或 DB Design 必须变更，先记录问题与影响，停止相关实现，按项目治理流程修订 `spec.md` 与 `db-design.md`，再更新 Plan/Tasks；不得先改代码再补文档。
8. `.codebuddy/rules/constitution.md` v3.2 与 `AGENTS.md` v3.2 已完成原则与执行协议核对（见 1.1），治理依据已具备；后续治理文本若修订，按 `.codebuddy/rules/constitution.md` > `AGENTS.md` 的优先级重新核对，并同步更新 1.1 与本条。
9. Plan 评审通过后才能编制 `tasks.md`；Tasks 必须保留 Spec 的 REQ/AC/NFR/BI/TBD 编号及 DB Design 19.4 的 DDL/IMP/DEP/TST/PAR/KEY/GRP 编号，并对 AC-01～AC-227 逐条建立任务、模块、测试用例与验收证据映射，不得只引用第 6.3 节的编号区间。
10. 本文档、数据库设计定稿与 Spec 冻结均不等同开发、部署或上线授权；授权按 Spec 1.2、15.6 及项目治理流程另行取得。

### 7.5 问题台账：已处理 / 待确认 / 待裁决

**状态口径**：`已裁决` = 项目所有者已给出决定且权威文档已落文；`已落文` = 规则写入权威文档但未实现；`已在 Plan 层处理` = 规则或范围已在 Plan 明确并可执行；`待裁决` = 需 Spec 或 DB Design 先明确规则或数据模型；`待验证` = 需实测，见 7.6。**「已裁决」≠「已实现」≠「已验证」。**

> **记录纪律**：裁决落文后才可标注「已裁决」；未落文的候选建议（若仍存在）不得表述为已裁决。任何事项即使已裁决，也不得据此声称已实现或已通过验证——实现看 `tasks.md`，验证看 7.6。

| 编号 | 主题 | 状态 | Plan 落点 |
|---|---|---|---|
| Q-01 | 撤销后以相同端点重建依赖关系 | **已裁决、已落文且 M1 已实现并验证**：`spec.md` 8.1.2 规则 + T103/T104/T113；M1 验收证据见 `DependencyGovernanceApiTest`、`DependencyRevocationIntegrationTest`、`M1-final-backend-tests.log`（139/139） | 2.3.2、4.2、6.2、7.3、本节 |
| Q-02 | `DependencyHistory` 缺少历史分支快照 | **本版不增加字段（Plan 范围决定，非业务裁决）；历史追溯局限保留（未解决）** | 2.3.2、4.2、6.2、7.3、本节 |
| Q-03 | `DataExportJob` 缺少 `idempotency_key` | **本版不增加字段（Plan 范围决定）；能力缺口如实保留（未解决）** | 7.1、6.3、本节 |
| Q-04 | 结果未知的模型调用缺少人工核查闭环 | **已裁决、已落文且 M1 已实现并验证**（`spec.md` 8.12.3.1、`db-design.md` 9.4～9.6/11.1/15.3）；T105～T110/T126/T127 完成 A/B/C/D、C-2 受控执行结果证据（D-M1-05）、T109 真实 MySQL 并发（D-M1-06）、ISS-07 O-3 Owner 身份与审计主体；证据 `M1-final-backend-tests.log`（139/139）、`T109-concurrency-backend-tests.log`、`T109-O3-C2-backend-tests.log` | 4.2、4.3、5.5.1、6.2、本节 |
| Q-05 | 替换检测以「紧邻上一条历史」为唯一依据存在绕过路径 | **已在 Plan 层处理**（改为端点检索；M1 已实现并通过 T103/T104/T113 验证） | 2.3.2、4.2、6.2、本节 |
| Q-06 | 撤销事务的外键删除行为未定义 | **已裁决（2026-12-14，候选 A：`ON DELETE SET NULL`）、已落文且 M1 已实现并验证**（`db-design.md` 4.10/15.1/15.3）；DDL-02/T111、DDL-03/T112 MySQL 8.0.43 实测与 TST-03 的 Q-06 撤销依赖集成测试/T113（6 项断言）均已完成并留存证据；TST-03 其余连接池/并发压测（T061，M5）尚未执行 | 2.3.2、4.2、5.5、6.1、6.2、7.6、本节 |
| Q-07 | AC-105 步骤级检查点与部分完成明细的能力边界 | **已在 Plan 层按类型拆分**；`DataExportJob` 缺口如实保留 | 7.1、4.2、5.5、本节 |
| Q-08 | 后台任务幂等能力的过度概括 | **已在 Plan 层修正** | 3.5、4.1、4.2、5.5、6.1、6.2、7.1 |
| Q-09 | `AIInvocation.status` 与 `usage_truth_status` 混淆风险 | **已在 Plan 层拆分**（Q-04 落文时再次确认） | 5.3、5.5.1、6.2、4.3 |
| Q-10 | 7.6 验证事项编号映射错误（PAR-06/07、TST-02、DEP-04） | **已在 Plan 层修正**（7.6 全量台账） | 7.6 |

**未决与未验证事项统一说明（2026-12-18 M1 正式验收后更新）**

- **已裁决、已落文、M1 已实现并验证（M1 范围关闭）**：Q-01（同端重建须重新确认；T103/T104/T113）、Q-04（人工核查流程；T105～T110/T126/T127，含 C-2、T109 真实 MySQL 并发与 ISS-07 O-3）、Q-06（外键 `ON DELETE SET NULL`；T111 DDL、T112 MySQL 8.0.43 实测、T113 Q-06 集成测试 6 项断言）。三项 M1 范围均已取得实现与验证证据（`M1-final-backend-tests.log` 139/139 等）；**M1 关闭不等于 M5 全部验证完成**：TST-03 的连接池/并发/锁等待压测（T061）仍属 M5，未执行。
- **能力缺口（Plan 范围决定，非裁决，仍保留）**：Q-02（历史分支快照）、Q-03/Q-07（导出幂等与步骤级检查点）继续保留，不得表述为已解决。
- **关闭口径**：① 裁决 → ② 权威文档落文 → ③ 实现（tasks 完成并有代码/接口证据）→ ④ 验证（7.6 / 19.4 有可核验证据）→ ⑤ 方可标记关闭。Q-01/Q-04/Q-06 已按 M1 范围完成 ①～④；生产部署/上线授权与 M5 压力/恢复演练不在 M1 关闭范围。
- 上述事项中未关闭的能力缺口与后续阶段验证必须继续保留在未决/未验证跟踪记录中，不得因 M1 正式验收通过而误报为后续阶段已完成。

**未决事项与风险跟踪（持续保留）**

| 编号 | 未决或未验证内容 | 当前处理 | 关闭前置条件 |
|---|---|---|---|
| Q-01 | **已按 M1 范围关闭（2026-12-18）**；实现与用例已落地（T103/T104/T113） | Plan 按裁决写死规则，6.2 纳入正式基线；证据 `DependencyGovernanceApiTest`、`DependencyRevocationIntegrationTest`、`M1-final-backend-tests.log` | 已满足（实现 → 6.2 用例通过 → 证据留存）；后续阶段仅按新变更流程处理 |
| Q-02 | `DependencyHistory` 无历史分支快照，历史归属不可完整还原 | 不加字段/实体/迁移；历史视图标注「当前推导值/无法还原」 | DB Design 评审是否为历史增加快照能力（含迁移与回填口径）→ 落文 → 实测 |
| Q-03 | `DataExportJob` 无 `idempotency_key` | 不加字段；不承诺跨请求重复识别 | Spec 明确任务幂等要求 → DB Design 增字段/约束 → DDL 实测 → 用例 |
| Q-07 | 导出任务无步骤级检查点，部分完成仅任务级 | 不加步骤表；不承诺步骤级断点续跑与明细 | 同上；并明确「部分完成明细」的展示口径 |
| Q-04 | **已按 M1 范围关闭（2026-12-18）**：结果未知调用的人工核查入口、操作、关闭条件、审计事件 | 已裁决并落文；T105～T110/T126/T127 已实现并被测试验证（A/B/C/D、C-2、T109 真实 MySQL 并发、ISS-07 O-3 Owner 身份与审计主体、顺序幂等/异常回滚）；复用既有实体/字段/账本/`AuditEvent`，不新增核查专用实体、字段或业务状态 | 已满足（接口/前端/后端/审计与账本对账/异常 + 6.2 用例与并发/权限证据）；证据 `M1-final-backend-tests.log` 139/139、`T109-O3-C2-backend-tests.log`、`T109-concurrency-backend-tests.log` |
| Q-06 | `DependencyHistory.dependency_id` 外键删除行为（**已裁决 A：`SET NULL`**） | 已按 A 写死事务顺序；T111 DDL、T112 MySQL 8.0.43 实测、T113 撤销事务集成（6 项断言）均已完成并留存证据 | 已满足 M1 范围（DB Design 落文 → DDL 落地 + MySQL 8.0.43 实测 → 撤销事务集成测试）；TST-03 其余连接池/并发压测（T061，M5）仍待后续阶段 |

#### Q-01 撤销后以相同端点重建（已裁决 2026-12-14：候选 A，已落文）

- **Spec 核对结论（原 8.1.2 第 3、4、5、6 条）**：第 3 条约束**系统**重新提交已被用户拒绝的候选；第 4 条要求已生效依赖变化后重回待确认；第 5 条要求撤销/修改不得静默覆盖；第 6 条要求确认前不参与排序与强制约束。原条款**未直接规定**「用户主动撤销后重建完全相同端点关系」的处理。
- **裁决**：项目所有者选定**候选 A** —— 同端点对（方向一致）存在 `revoked` 历史时，L3 新建**必须进入「待确认」**，须用户明确重新确认后才生效；原 `revoked` 记录保留。
- **落文位置**：`spec.md` 8.1.2「撤销后以相同端点重建（2026-12-14 已裁决，候选 A）」8 条规则（含方向性要求与与既有条款关系）；`plan.md` 2.3.2 场景 C、4.2 创建接口、5.5 事务、6.2 表格。
- **候选 B（按新建生效）已废弃**，不再作为可选方案出现；如后续需要改回，须重新裁决并修订 Spec。
- **当前状态（2026-12-18 更新）**：**已裁决 + 已落文，M1 已实现并通过验证（T103/T104/T113）**。6.2 相关用例通过并留存证据（`DependencyGovernanceApiTest` 六组专项、`DependencyRevocationIntegrationTest`、`M1-final-backend-tests.log` 139/139）；后续阶段变更仍须遵循本裁决与治理流程。

#### Q-02 历史分支快照（本版不增加字段；追溯局限保留）

- **本版范围决定**：`DependencyHistory` **不增加分支快照字段/实体/迁移**，避免扩展已冻结的数据模型；该决定是 Plan 的范围取舍，**不构成对该追溯缺陷的关闭**。
- **现状限制**：`DependencyHistory`（DB Design 4.10）不含分支标识，不能保证完整还原依赖变更发生时所属的原分支；知识条目迁移分支后，旧历史归属可能无法还原。
- **实现约束**（同 2.3.2）：不得据条目现所属分支伪造历史分支归属；历史视图标注「当前推导值」或「无法还原」；不得把推断当确定事实；不得因历史信息不足阻断正常新建。
- **对 Q-01/Q-05 检测的影响**（登记 7.3）：①旧分支已迁移 → 场景 B 漏判，存在**误放行**；②当前归属相同但原分支不同 → 误判场景 B，**多一次确认**。场景 C（Q-01 已裁决规则）的**端点检索**只依赖端点对，不受该限制影响。
- **保留状态**：历史追溯不完整的问题**仍然存在**；如未来需要精确历史归属，须由 DB Design 评审新增历史快照能力，本版不设计、不预留字段。

#### Q-03 `DataExportJob` 缺少 `idempotency_key`（本版不扩展数据库；能力缺口保留）

- **现状（DB Design 12.3）**：字段仅 `export_type`、`scope_snapshot`、`format`、`status`、`storage_path`、`checksum`、`requested_at`、`completed_at`、`failure_reason`；**无 `idempotency_key`，也无步骤级执行记录或持久化检查点**。
- **能力逐项声明**（不得合并为笼统「部分支持」）：

| AC-105 子能力 | `DataExportJob` 现状 | 结论 |
|---|---|---|
| 任务状态跟踪 | `status` 可承载 | 可验收 |
| 失败原因记录 | `failure_reason` 可承载 | 可验收 |
| 跨请求/跨进程重复提交识别 | 无幂等键、无唯一业务约束 | **无模型支撑，不得宣称已实现** |
| 步骤级成功检查点 | 无步骤/批次表、无检查点字段 | **无模型支撑** |
| 已成功步骤跳过 | 依赖检查点，缺失 | **无模型支撑，不得宣称可靠支持** |
| 部分完成展示 | 仅任务级状态；无明细载体 | 只能显示「部分完成状态」，**不能展示具体已完成/未完成步骤** |

- **潜在影响**：重复导出任务创建、重复存储与计算资源消耗、请求重放无法识别既有任务；导出为快照操作，重复执行的业务风险低于写入型任务，但仍不得据此虚报幂等能力。
- **本版范围决定（Plan 层，非业务裁决）**：**不扩展数据库**——不新增 `idempotency_key`、不新增步骤表或检查点字段；**能力缺口如实保留**，不得虚构步骤级恢复能力，也不得以 DTO/缓存/运行日志替代持久化保障。
- **不得误读范围限制**：本版「不扩展」**不得**被表述为「导出任务已具备幂等识别」「步骤级续跑已实现」或「该问题已解决」；跨请求重复识别、步骤级断点续跑与精确部分完成追踪三项缺口**继续存在**，须保留在未决与风险跟踪记录中。
- **保留可验收内容**：AC-105 不整体删除；导出类型只按上表前两行验收，其余行按「能力缺口（已知限制）」记录，并在 `tasks.md` 中标注为已知限制而非待办修复。
- **后续条件**：若未来要求导出任务具备完整 AC-105 能力，须先由 Spec 明确任务幂等要求、DB Design 增加相应字段/结构并通过 DDL 实测，再更新本节与 7.1。

#### Q-07 AC-105 步骤级检查点与部分完成明细（已按类型拆分；`DataExportJob` 缺口保留）

- **问题**：AC-105 要求「识别重复请求、重试不重复执行已成功步骤、呈现部分完成」。这三项在现有数据模型中**支撑程度不同**，若合并为笼统「部分支持」会掩盖能力缺口。
- **拆分结论**（详见 7.1 能力矩阵）：
  - 任务状态跟踪：`AnalysisTask.task_status`、`AITask.status`、`DataImportJob.execution_status`、`BackupRecord.status`、`CleanupTask.status`、`DataExportJob.status` 均可承载；
  - 失败原因记录：`failure_reason` / `failure_category` / `last_error` 可承载（各实体字段名不同，不得互相假设）；
  - 重复提交识别：仅 DB Design 15.4.1 列出幂等键的实体可承载；`DataExportJob` 无；
  - 步骤级检查点：`AnalysisTask`（阶段+历史+产物版本）、`DataImportJob`（逐条 item）、`AITask`（逐次 invocation）有；`BackupRecord`、`CleanupTask` 仅有整体目标/清单，**无阶段级断点**；`DataExportJob` 无；
  - 已成功步骤跳过：仅前三类可可靠支持；`BackupRecord`/`CleanupTask` 为部分；`DataExportJob` 不支持；
  - 部分完成展示：前三类可展示明细；`BackupRecord`/`CleanupTask` 只能任务级；`DataExportJob` **仅状态，不能展示已完成/未完成步骤**。
- **验收纪律**：`tasks.md` 必须按类型与子能力分别建立证据，不得以「AC-105 已通过」笼统替代；`DataExportJob` 的缺口登记并入 Q-03。

#### Q-04 结果未知调用的 Owner 人工核查（已裁决并落文；M1 已实现并验证）

- **触发场景**：调用已发出但结果不可确认——连接中断、响应超时且无法判定服务商是否已执行、进程崩溃后恢复、返回不可解析结果。
- **裁决**：接受补齐 **Owner 人工核查闭环**；**不允许**结果未知的调用被自动认定成功，**不允许**因不确定而盲目重试，**不允许**伪造 Token 用量或费用；优先复用既有 `AITask`、`AIInvocation`、`AIQuotaLedger`、`AIUsageRecord`、`AuditEvent`，**不新增实体、字段或任务状态**。
- **落文位置**：
  - `spec.md` **8.12.3.1**：触发条件、核查入口（仅 Owner / 待核查列表 / 可展示字段 / 禁止展示项）、结论 A/B/C/D 与落库结果、核查记录 8 项、字段边界、与既有条款关系；
  - `db-design.md` **9.4**（状态与用量真实性分离、待核查列表查询条件、A/B/C/D 落库矩阵）、**9.5**（仅真实用量可写 `actual`）、**9.6**（`reserve/settle/release/adjust` 使用边界与幂等）、**11.1**（核查写入既有 `AuditEvent`）、**15.3**（核查事务边界）；
  - `plan.md` **4.2**（两个接口 + 语义）、**4.3**（3 个 DTO）、**4.4**（契约校验）、**4.5**（403/404/409/422 与幂等重放）、**5.5.1**（五步事务）、**6.2**（13 条用例）。
- **不新增的能力**：无核查专用表/列/状态；待核查列表由 `usage_truth_status = pending_verification` 条件查询生成；核查历史由 `AuditEvent` 追加保存。
- **Owner 身份与审计主体（2026-12-18 ISS-07 方案 O-3）**：权限校验基于已认证会话与当前唯一 Owner 账户的有效身份关联（如 `AuthenticatedSession.ownerId()`），禁止继续以 `username == "owner"` 作为唯一依据；Owner 初始化使用其他合法用户名时仍可访问。审计记录 actor 记录实际认证会话的 Owner 用户名或稳定身份标识，不再无条件写死为 `"owner"`；不新增多用户系统/RBAC/数据库表或字段。详细要求见 4.2、4.3、4.4、4.5、5.1、5.5.1。
- **当前状态（2026-12-18 更新）**：**已裁决 + 已落文；M1 已实现并通过验证**：A/B/C/D 主体、顺序幂等、审计/账本/回滚（T105～T110）、结论 C 受控执行结果证据 C-2（D-M1-05，T107/D-M1-05）、T109 真实 MySQL 并发核查（D-M1-06，`InvocationVerificationConcurrencyTest` 3/3）与 ISS-07 O-3 Owner 身份/审计主体（T126/T127，`OwnerIdentityO3ApiTest` 3/3）均已闭环；证据 `M1-final-backend-tests.log` 139/139、`T109-O3-C2-backend-tests.log`、`T109-concurrency-backend-tests.log`。验收证据以 6.2 用例与 15.3 事务边界为准；历史批次未完成记录保留在 `tasks.md` 执行记录中，不覆盖。

#### Q-05 检测绕过路径（已在 Plan 层处理）

- **原缺陷**：以「同一分支内紧邻的上一条 `DependencyHistory`」为唯一依据时，用户可「撤销原依赖 → 对同分支另一条依赖执行 `changed`/`confirmed` → 再重建原关系」，使紧邻记录不再是 `revoked`，从而被判为全新依赖并直接 active。
- **修正**（见 2.3.2）：改为**按端点检索**——同端点对的 `revoked` 记录命中即归入场景 C（**已裁决：必须 pending**；本项同时修正检测依据，状态规则见 2.3.2）；恰好共享一端点且分支一致性通过的 `revoked` 记录命中即场景 B；判定为存在性判断，与历史条数、插入顺序、中间事件无关；展示引用按 `id` 升序固定取最早一条。
- **不采用的方案**：不以时间窗、也不以服务端时钟推断替换关系（不可复现且可被绕过）。
- **残余风险**：仅场景 B 受 Q-02 分支归属限制影响；场景 C（已裁决规则）的检测只依赖端点对、不受该限制影响。

#### Q-06 撤销事务与外键删除行为（已裁决 2026-12-14：候选 A `ON DELETE SET NULL`，已落文；M1 已实现并验证）

- **DB 事实**：`KnowledgeDependency.status` 仅 pending/active（无 revoked 态）；`UNIQUE(prerequisite_knowledge_point_id, dependent_knowledge_point_id)`；`DependencyHistory` 追加式，`dependency_id` 可空；DB Design 15.1 原规定「外键默认 `RESTRICT`/`NO ACTION`，禁止业务数据 `ON DELETE CASCADE`」。
- **裁决**：`DependencyHistory.dependency_id → KnowledgeDependency.id` 使用 **`ON DELETE SET NULL`**；这是该外键的**明确例外**，不改变其他外键默认策略，**不允许借此引入业务数据 `ON DELETE CASCADE`**。
- **落文位置**：`db-design.md` 4.10（可空 + 外键行为 + 应用层不得代为置空）、15.1（唯一例外汇总）、15.3（撤销事务五步）、19.4（DDL-02/DDL-03/TST-03 证据要求）；`plan.md` 2.3.2、4.2（DELETE 接口）、5.5（事务第 2 条）、6.1（Persistence 用例）、6.2（撤销与历史完整性用例）。
- **事务顺序**（唯一路径，取消候选 A/B 分叉）：① 校验当前依赖存在且状态符合撤销要求 → ② 同事务追加 `revoked` 历史（两端 `public_id`、`before_snapshot`、`actor`、`reason`、`occurred_at`）→ ③ 删除当前 `KnowledgeDependency` 行 → ④ 外键自动将相关历史 `dependency_id` 置 NULL → ⑤ 提交。**应用层不得额外 `UPDATE ... SET NULL`**；失败整体回滚。
- **`dependency_id` 可空的实际用途**：行删除后历史仍以两端 `public_id` 与快照独立追溯，不依赖当前行存活。
- **当前状态（2026-12-18 更新）**：**已裁决 + 已落文 + M1 已实现并验证**：DDL-02/T111（V2 迁移与字段字典例外清单）、DDL-03/T112（MySQL 8.0.43 真实实例实测）、TST-03 的 Q-06 撤销依赖集成测试/T113（6 项断言，含失败回滚与同端点重建）均已完成并留存证据（`docs/evidence/m0/T112-mysql-fk-behavior.md`、`docs/evidence/m1/com.trellislearn.persistence.DependencyRevocationIntegrationTest.txt`、`M1-final-backend-tests.log` 139/139）。TST-03 整体仍包含 M5 的连接池/并发/锁等待压测（T061），尚未执行，不得将 Q-06 子项完成误报为 TST-03 全部通过。

#### Q-08 后台任务幂等能力的过度概括（已在 Plan 层修正）

- **修正点**：3.5 明确「仅对 DB Design 15.4.1 列出幂等键的实体写幂等键」并增「任务能力不均等」段；4.1 幂等约定改为按实体分别落实；4.2 重试语义增「按任务类型分别适用」；5.5 第 9 条按类型限定；6.1 Application 测试注明适用范围；7.1 改为 AC-105 能力矩阵。
- **保留的禁止项**：不得以接口 DTO、内存缓存或运行日志伪造持久化幂等/检查点能力；不得以某一类型具备幂等键推定全体具备。

#### Q-09 `AIInvocation.status` 与 `usage_truth_status` 分离（已在 Plan 层拆分）

- `status`：本次实际调用的执行状态，取值为 `pending` / `running` / `succeeded` / `failed`（2026-12-15 D-07 确认；`pending_verification` 永不属于执行状态）；`AITask.status` 为任务级独立状态，不得混用。
- `usage_truth_status`：actual / estimated / pending_verification / unavailable（21.4 已列）。
- **禁止**：`pending_verification` 不得作为 `status` 取值；不得以 `estimated` 冒充 `actual`；不得用单一字段同时表达成败与用量真实性；不得重复结算或释放已处理账本事件。
- 落地位置：5.3 维度声明、5.5.1 第三阶段与异常恢复、6.2 组合校验用例、4.3 `AITaskTraceDTO` 分别暴露 `status` 与 `usageTruthStatus`。

#### Q-10 7.6 验证事项编号映射（已在 Plan 层修正）

- 原 7.6 将 PAR-06、PAR-07、TST-02 合并描述为「模型能力与配额验证」，与 DB Design 19.4 不符；且遗漏 DEP-04。
- 修正：PAR-06 = 上传/并发/队列容量；PAR-07 = 模型性能基准与 SLA；TST-02 = 分区/归档策略；DEP-04 = 部署能力声明登记。模型能力/上下文与 Token 容量/连接与能力测试/超时策略/配额执行**独立按 Spec 追溯**（REQ-98～101、REQ-106、AC-79～AC-85、NFR-14/16/19/22/23、Spec 8.12），**不虚构 19.4 编号**。
- 7.6 现为 19.4 全量 40 项台账（DDL 5 + IMP 4 + DEP 4 + TST 5 + PAR 8 + KEY 8 + GRP 6），逐项保留编号、关闭阶段、当前状态、验证方式与证据要求。

### 7.6 DB Design 19.4 全量 40 项验证台账（逐项对照；部分已关闭，后续阶段事项保留未完成）

以下 40 项与 DB Design 19.4 一一对应，**逐项对照 DB Design 19.4、`tasks.md` 对应任务与真实证据**：DDL-01～DDL-05 已于 2026-12-17 关闭；IMP-01 已按 T016/T017 完成设计评审、实现与恢复演练测试（M1 范围）；TST-03 仅完成 Q-06 撤销依赖集成测试子项，连接池/并发/锁等待压测仍属 M5 未完成；其余 IMP（02～04，M4）、DEP（M5）、TST-01/02/04/05（M5）、PAR/KEY/GRP（M5）均未执行，继续标记未完成。不得以静态文档审查代替数据库实测、以接口设计完成代替模型能力实测、以架构方案完成代替部署验证、以理论分析代替性能测试；不得因 M0 DDL 工作或 Q-06 专项完成而误报后续数据库治理与部署验证完成。

> **台账冲突登记（2026-12-18，待项目所有者处理；本轮未修改 `db-design.md`）**：① `db-design.md` 19.4 的 IMP-01 仍记「流程未定」，而 `tasks.md` T016/T017 记录恢复设计评审与 `OwnerRecoveryApiTest` 5/5 通过；Plan 7.6 按任务与真实证据记为 M1 已完成，建议所有者决定是否同步 DB Design 状态。② DB Design 19.4 TST-03 将 Q-06 撤销依赖集成测试与连接池/并发压测合并；Q-06 子项（T113）已完成，但连接池/并发/锁等待压测（T061）未开始，Plan 7.6 明确标注 TST-03 部分完成，不宣称整体通过。

| 编号 | 事项 | 关闭阶段 | 当前状态 | 验证方式与证据要求 |
|---|---|---|---|---|
| DDL-01 | UUID v7 与 `BINARY(16)` 编解码 | DDL 前 | **已完成（2026-12-17 关闭）**：UUID v7 + 大端 `BINARY(16)` 编解码规范与往返测试通过（证据：`docs/uuid-binary16-convention.md`、`docs/evidence/m0/T007-uuid-codec.txt`；T007） | 编码规范 + round-trip 测试 + 示例数据 |
| DDL-02 | 字段物理规范（长度/排序规则/索引顺序/迁移策略） | DDL 前 | **已完成（2026-12-17 关闭）**：字段物理字典、排序规则、索引顺序、迁移策略、Q-06 例外外键定义与清单已交付（证据：`docs/db-field-dictionary.md`、`docs/evidence/m0/T008-T012-schema-structure-summary.txt`、`docs/evidence/m0/T111-show-create-table.txt`；T008/T012/T111） | 字段字典 + 建表脚本评审记录 + Q-06 设计定义评审记录 + 例外外键清单（T111 后置）+ 枚举取值确认依据 |
| DDL-03 | MySQL 8.0.43 约束能力核验（CHECK、生成列、NULL UNIQUE、组合外键；**分阶段：T012 前 T009 通用能力；T012 后 T112 Q-06 `ON DELETE SET NULL` 专项实测**） | DDL 前 | **已完成（2026-12-17 关闭）**：真实 MySQL 8.0.43 通用能力 15/15 通过（T009），Q-06 `ON DELETE SET NULL` 外键行为专项实测通过（T112）（证据：`docs/evidence/m0/T009-difference-notes.md`、`docs/evidence/m0/T112-mysql-fk-behavior.md`） | T009 通用能力验证脚本 + 执行结果 + 差异说明（记录 MySQL 8.0.43 版本号，不得 H2 替代）；T112 Q-06 专项实测输出后置交付；不支持时按 15.5 降级并回写 |
| DDL-04 | 六项 `metric_code` 与 Spec 2.4.1 映射 | DDL 前 | **已完成（2026-12-17 关闭）**：六项 `metric_code` 1:1 固化并落 `LearningReportMetric.metric_code` CHECK（证据：`docs/metric-code-mapping.md`、`docs/evidence/m0/T010-metric-code-check.txt`；T010） | 映射表 + 评审结论 + 报告样例 |
| DDL-05 | 21.4 词表落列定义/CHECK | DDL 前 | **已完成（2026-12-17 关闭）**：21.4 已确认词表落列定义与 CHECK，正反向验证通过；两项来源核实字段仅建无 CHECK 的 `VARCHAR(32)`（证据：`docs/controlled-vocabulary-alignment.md`、`docs/evidence/m0/T011-vocabulary-validation.txt`；T011） | 代码表 + 列定义 + 词表对齐记录 |
| IMP-01 | TOTP 恢复机制与恢复码 | 功能实现前 | **已完成（M1，2026-12-18）**：恢复码方案与安全评审完成（T016，`docs/auth-recovery-design.md`），一次性/强哈希/旧会话与旧凭据失效/限速/审计实现并通过 `OwnerRecoveryApiTest` 5/5（T017；`M1-final-backend-tests.log` 139/139）；**台账冲突登记：DB Design 19.4 原文仍记「流程未定」，本轮未修改 DB Design，待项目所有者处理状态同步** | 安全评审结论 + 恢复演练记录 |
| IMP-02 | 审计保留与正文销毁字段级清单 | 功能实现前 | **未完成**（M4：T050 未开始） | 字段级清单 + 抽样核查记录 |
| IMP-03 | 指标 2/3 抽样快照流程约束 | 功能实现前 | **未完成**（M4：T051 未开始） | 流程说明 + 报告样本（标注 JSON 无 FK 强制） |
| IMP-04 | 归类来源历史数据处置 | 功能实现前 | **未完成**（M4：T052 未开始） | 处置脚本 + 统计口径说明（不得伪造来源） |
| DEP-01 | KMS 四项能力核实 | 部署前 | **未完成**（M5：T055 未开始；部署环境 KMS 能力未核实） | 部署能力声明 + 逐项验证记录 |
| DEP-02 | 销毁结果查询/审计核验能力 | 部署前 | **未完成**（M5：T056 未开始；销毁证据能力未确认） | 能力验证记录 + 缺口登记（无证据不得置 `destroyed`） |
| DEP-03 | KMS/OS 密钥库统一适配 | 部署前 | **未完成**（M5：T057 未开始；KMS/OS 密钥库统一适配未实现） | 适配层测试报告 |
| DEP-04 | 部署能力声明登记（8.10.10 七项） | 部署前 | **未完成**（M5：T058 未开始；部署能力声明未登记） | 初始化报告（七项与实际实现一致） |
| TST-01 | 索引长度与执行计划 | 实测/上线前 | **未完成**（M5：T059 未开始；真实数据量 EXPLAIN 未执行） | 真实数据量 EXPLAIN 报告 |
| TST-02 | **分区/归档策略** | 实测/上线前 | **未完成**（M5：T060 未开始；分区/归档策略未确定） | 方案与验证记录（归档不破坏追溯，快照不得成为正文副本） |
| TST-03 | 连接池与并发能力；**含撤销依赖集成测试（Q-06 已裁决）** | 实测/上线前 | **部分完成**：Q-06 撤销依赖集成测试 6 项断言已通过（T113，真实 MySQL 8.0.43；证据 `docs/evidence/m1/com.trellislearn.persistence.DependencyRevocationIntegrationTest.txt`、`M1-final-backend-tests.log` 139/139）；**剩余**：连接池/并发写入/长事务/锁等待压测（T061，M5）未开始。不得据此标记 TST-03 整体通过 | 压测报告（连接耗尽、锁等待放大、15.3 边界成立）+ 撤销依赖集成测试：删除当前行后 `dependency_id` 自动置空、`revoked` 历史字段完整、应用层无手动置空、中途失败整体回滚、删除后可按相同端点重建、其他外键仍 RESTRICT（**MySQL 8.0.43 实测**） |
| TST-04 | 存储容量与软上限（5 万条目 / 5–10 万知识点 / 1,000 节点） | 实测/上线前 | **未完成**（M5：T062 未开始；容量/性能未测） | 容量与性能报告（超限不删除、不静默截断） |
| TST-05 | 不可恢复性验证方法 | 实测/上线前 | **未完成**（M5：T063 未开始；不可恢复性演练未执行） | 验证方法与演练记录 |
| PAR-01 | 可信度算法与最低阈值 | 业务验证阶段 | **未完成**（M5：T064 未开始；可信度算法与阈值未确定） | 实验报告 + 配置记录（不写 DDL 默认值） |
| PAR-02 | 各证据类型有效期数值 | 业务验证阶段 | **未完成**（M5：T065 未开始；证据有效期未确定） | 策略配置 + 依据说明（未定保持 `undetermined`） |
| PAR-03 | 多目标相关程度聚合公式 | 业务验证阶段 | **未完成**（M5：T066 未开始；多目标聚合公式未确定） | 公式说明 + 复算样例 |
| PAR-04 | 五类质量检测阈值 | 业务验证阶段 | **未完成**（M5：T067 未开始；质量检测阈值未确定） | 检测规则 + 验证记录 |
| PAR-05 | 预计耗时模型与异常值阈值 | 业务验证阶段 | **未完成**（M5：T068 未开始；预计耗时模型未校准） | 校准报告 |
| PAR-06 | **上传/并发/队列容量** | 业务验证阶段 | **未完成**（M5：T069 未开始；部署环境上传/并发队列容量未实测） | 部署环境实测记录 + 策略配置 |
| PAR-07 | **模型性能基准与 SLA** | 业务验证阶段 | **未完成**（M5：T070/T090 未开始；真实模型性能基准与 SLA 未测） | 基准记录（只记录实测，不对外承诺未验证指标） |
| PAR-08 | 中文全文检索准确性 | 业务验证阶段 | **未完成**（M5：T071 未开始；中文检索评测未执行） | 检索评测报告 |
| KEY-01 | 操作系统安全存储兼容范围 | 部署/验收前 | **未完成**（M5：T072 未开始） | 兼容性记录 |
| KEY-02 | 本地加密密钥库实现与独立解锁 | 部署/验收前 | **未完成**（M5：T073 未开始） | 实现说明 + 验证记录 |
| KEY-03 | 口令派生与恢复密钥方案 | 部署/验收前 | **未完成**（M5：T074 未开始） | 方案与演练记录 |
| KEY-04 | 外部 KMS/HSM 适配接口 | 部署/验收前 | **未完成**（M5：T075 未开始） | 适配测试记录 |
| KEY-05 | KEK 轮换与历史解包演练（T1/T2） | 部署/验收前 | **未完成**（M5：T076 未开始；轮换演练未执行） | 演练报告 |
| KEY-06 | 密钥丢失/损坏/灾难恢复演练 | 部署/验收前 | **未完成**（M5：T077 未开始；灾难恢复演练未执行） | 演练记录 |
| KEY-07 | 组级密钥迁移性能与最长执行时间 | 部署/验收前 | **未完成**（M5：T078 未开始） | 性能实测报告（联动 30 天可达性） |
| KEY-08 | 销毁后不可恢复性验证方法 | 部署/验收前 | **未完成**（M5：T079 未开始） | 验证方法 + 演练记录 |
| GRP-01 | 单组最大对象数量 | 部署/验收前 | **未完成**（M5：T080 未开始） | 实测记录（不采用经验值） |
| GRP-02 | 单组最大数据容量 | 部署/验收前 | **未完成**（M5：T081 未开始） | 实测记录 |
| GRP-03 | 单组最大备份容量 | 部署/验收前 | **未完成**（M5：T082 未开始） | 实测记录 |
| GRP-04 | 最大迁移耗时 | 部署/验收前 | **未完成**（M5：T083 未开始） | 实测记录（关联 30 天承诺） |
| GRP-05 | 并发迁移数量 | 部署/验收前 | **未完成**（M5：T084 未开始） | 实测记录（无解密失败/数据不一致） |
| GRP-06 | 迁移失败恢复策略 | 部署/验收前 | **未完成**（M5：T085 未开始） | 策略说明 + 演练 |

**模型能力与配额相关验证（不属于 19.4 编号，按 Spec 独立追溯）**

19.4 中没有「模型能力/上下文容量/连接测试/超时策略/配额执行」编号，这些验证**不得借用 PAR/TST 编号**，须按 Spec 条款独立建立追溯：

| 验证事项 | Spec 依据 | 证据要求 | 责任阶段 |
|---|---|---|---|
| 模型连接与分项能力验证（文本/视觉/流式/用量返回分离） | REQ-98、REQ-141（SYS-02）、AC-79 | 逐项能力验证记录（未验证能力不得用于对应任务） | M1（首个模型用途接入前） |
| 用途映射与能力匹配（图片解析/文本分析/知识抽取） | REQ-100、AC-80、Spec 8.12 | 映射校验与阻止保存记录 | M1 |
| 单次调用 Token/上下文上限、输入超限分段或拒绝 | REQ-101、REQ-103、Spec 7.2.4 | 超限用例与拒绝记录（不得无提示截断） | M1 起分用途 |
| 超时与有限重试、不可重试分类 | NFR-14、NFR-25、Spec 8.12 | 超时/重试用例与失败分类记录 | M1 起分用途 |
| 三层硬配额与并发预留/结算/释放 | REQ-102、REQ-142（SYS-03）、NFR-16、NFR-35、AC-82 | 并发压测记录 + 账本一致性核对 | M1（配额启用前） |
| 模型性能基准（延迟分项、成功率） | NFR-20～NFR-23、PAR-07 | 基准记录（固定环境/模型版本/提示模板） | 业务验证阶段 |

- 上述事项在 `tasks.md` 中必须保留独立任务、编号与验收证据；未取得证据前，相关里程碑不得标记完成。
- 本 Plan 不声称 Spec 13.3 / 15.4 的实测门槛、DB Design 19.4 未完成项已关闭，也不声称生产环境/真实服务商模型能力已实测通过；M1 已通过本机回环 Fake 覆盖基础调用、配额边界与 C-2/并发核查（见 `tasks.md` 与证据），真实服务商沙箱验证、M4/M5 压测与部署恢复演练仍待后续阶段。

---

## 修订记录

| 版本 | 日期 | 修订内容 | 影响章节 | 未变更声明 |
|---|---|---|---|---|
| 0.1 | 2026-12-14 | 基于 `spec.md` v0.9.7 与 `db-design.md` 最终定稿编制初版技术实施方案 | 全文 | — |
| 0.2 | 2026-12-14 | ①补齐 L3 用户编辑最终裁决路径：重绘 2.3.2 依赖状态图并重写说明，区分 L0/L1/L2 系统候选与 L3 用户编辑，明确用户编辑/修改/撤销须留 `DependencyHistory` 并执行影响分析、结果不得被旧候选静默覆盖；②4.1 增加服务端权威字段约定，4.2 拆分依赖查询/创建/修改/撤销/决策路由并补接口语义，4.3 补 `DependencyEditRequestDTO` 并限定 `sourceLayer` 只读，4.4 增加来源层级契约校验；③6.4 增加 NFR-16 独立映射（预留/结算/释放 + 并发压测与账本一致性核对）；④6.3 明确为 AC 分组覆盖索引而非逐条追踪矩阵，并规定 `tasks.md` 逐条映射 AC-01～AC-227；⑤7.1 将 AC-105 纳入 M1 验收范围，7.4 第 9 条补逐条映射要求；⑥1.3、2.2、2.4、5.5 同步术语与事务口径 | 1.3、2.2、2.3.2、2.4、4.1、4.2、4.3、4.4、5.5、6.3、6.4、7.1、7.4 | 未修改 `spec.md` 与 `db-design.md`；未新增业务规则、实体或持久化字段；未将 DB Design 19.4 与 Spec TBD 待关闭事项标记为已完成；`source_layer` 取值仍为 L0/L1/L2/L3，依赖仍为两态 |
| 0.3 | 2026-12-14 | ①修正 2.3.2 依赖状态流转：删除「已生效边就地修改保持生效」的 `Active --> Active` 语义，改为实质性变更（`dependency_kind` 变更、系统重新识别的端点/关系变化）后必须重新进入「待确认」，确认前不参与学习顺序、前置判断与解锁；纯说明文字修订（端点与类型均未变）保持原状态；两者均追加 `DependencyHistory`（前后快照、actor、reason），实质变更与撤销执行影响分析，计划影响只生成提议、用户确认后才创建新计划版本（Spec 8.1.2/8.1.3）；②4.2 PATCH 改为「修订」语义并新增修订情形表，4.3 拆分 `DependencyPatchRequestDTO`、`DependencyEditRequestDTO` 仅用于创建；③5.5 事务补实质变更置 pending 与 AdaptationProposal 边界；④6.1/6.2 增加依赖变更分级测试与表格用例；⑤7.1 明确 AC-105 分阶段验收口径（M1 仅 AnalysisTask，AITask/DataImportJob/DataExportJob/BackupRecord/CleanupTask 随所属里程碑复用验证），M2/M4 通过条件同步 | 1.3、2.3.2、2.4、4.2、4.3、5.5、6.1、6.2、6.3、7.1 | 未修改 `spec.md` 与 `db-design.md`；未新增业务规则、实体、字段或依赖状态；依赖仍为「待确认/已生效」两态；L3 最终裁决权不变（用户确认即生效，仅变更路径须经重新确认） |

| 0.4 | 2026-12-14 | ①统一 AITask/AIInvocation 标识规则（2.2、3.5、4.2、4.3、5.3、5.5、6.1、6.2、7.1）：业务任务幂等键去重、重试沿用原幂等键、每次真实调用新建 `request_id` 并以 `retry_of_request_id` 追溯、`AIInvocation.idempotency_key` 不建唯一约束；删除 AC-105 表中「重试沿用原 request ID」的错误表述；②明确 M1 资料分析实际调用模型，将 AITask/AIInvocation 基础调用追踪纳入 M1（3.5、5.3、7.1），M2 起扩展其它场景；③补齐 L3 实质变更/替换后的待确认关系重新确认入口（2.3.2、4.2 decision 语义与 `/{id}/history`、4.3 `DependencyDecisionRequestDTO`、4.4 契约校验、6.2）；④新增场景 A/B 与端点替换防绕过规则（2.3.2、4.2 `/{id}/replace`、4.3 `DependencyReplaceRequestDTO`、5.5、6.2），以 `DependencyHistory` 做替换检测，不新增字段/状态；⑤统一 `reason` 必填（4.1、4.2 创建接口、4.3 DTO、4.5 错误分类、6.2 测试）；⑥全文一致性复核：NFR-16 独立映射保留、AC-01～AC-227 逐条追踪要求保留、DB Design 19.4 的 40 个编号全部承接、`constitution.md`/`AGENTS.md` 仍为待核验 | 2.2、2.3.2、2.4、3.5、4.1、4.2、4.3、4.4、4.5、5.3、5.5、6.1、6.2、6.3、7.1 | 未修改 `spec.md` 与 `db-design.md`；未新增业务规则、实体、字段或状态；依赖仍为两态；L3 最终裁决权未削弱；未把 TBD/19.4 待关闭事项标记为已完成 |

| 0.5 | 2026-12-14 | ①治理核验闭环：1.1 将 `constitution.md`/`AGENTS.md` 标记为 v3.2 已提供并完成核对，明确区分「工程治理优先级 `constitution.md` > `AGENTS.md`」与「业务事实优先级 `spec.md` > `plan.md` > `tasks.md` > 既有代码」，并补充 `db-design.md` 的五条定位；同步修订 7.4 第 8 条与页首治理依据，删除全部"未提供/待核验"表述；②收紧 L3 端点替换检测（2.3.2、4.2、6.2）：改为「同一分支内按 `DependencyHistory.id` 取紧邻上一条记录 + 该记录为 `revoked` + 恰好共享一个端点且另一端点变化」三条件同时满足才判为潜在替换（pending），否则按真正新建（active）；说明仅用既有实体实现，不新增字段/实体/状态；③修正 M1 模型调用依据引用（3.5、5.3、7.1、AC-105 表）：由 REQ-01、REQ-02、REQ-90～REQ-92、REQ-100、REQ-101、REQ-111 与 AC-01、AC-73～AC-75、AC-80、AC-81、AC-105 支撑，CON-04 降为支撑性边界说明；④统一重试返回语义（4.2、4.3、4.5、6.2）：删除「task ref 复用/新建标识」模糊表述，改为复用业务任务 + 新建 `AIInvocation`（新 `request_id` + `retry_of_request_id`），并补并发与状态校验；⑤新增 5.5.1 AI 调用三阶段事务边界（调用前短事务 / 事务外调用 / 调用后短事务）与异常恢复、幂等对账；⑥新增 7.5 待裁决问题 Q-01～Q-04 | 1.1、2.3.2、3.5、4.2、4.3、4.5、5.3、5.5、5.5.1、6.2、7.1、7.4、7.5、页首 | 未修改 `spec.md`、`db-design.md`、`constitution.md`、`AGENTS.md`；未新增业务规则、实体、字段、索引或技术依赖；依赖仍为两态；L3 最终裁决权未削弱；未将未实测事项标记为已完成 |

| 0.6 | 2026-12-14 | **〔本条为历史记录；其中「Q-01 关闭为 Plan 层规则」的表述已于 v0.9 撤回，Q-01 现为待负责人确认，见 7.5〕** ①新增「场景 C 撤销后以相同端点重建」，紧邻 `revoked` 且前置/后续完全相同时新关系必须 pending，不得直接 active，原 `revoked` 记录保留（2.3.2、4.2、6.2）；核对 Spec 8.1.2 第 3/5 条未发现明文冲突，并记录解释边界；②Q-02 在 2.3.2/4.2/6.2 明确历史分支不可完整还原的四条实现约束（不得伪造历史分支、须标注「当前推导值/无法还原」、不得因不可还原阻断新建），并登记为 DB Design 评审事项；③Q-03 在 7.1、6.3、7.5 明确 `DataExportJob` 无 `idempotency_key`、AC-105 的跨请求重复识别缺字段支撑，按部分验收记录、不得宣称已实现；④Q-04 在 5.5.1、7.5 明确当前技术边界与缺失能力，登记为跨 Spec/DB Design 待裁决，不宣称闭环成立；⑤7.5 重构为「已处理 / 待裁决」状态台账；⑥新增 7.6 未执行验证事项表（DDL-03、KMS/密钥能力、模型能力与配额、性能与容量、不可恢复性、部署验证），明确不得以静态审查/接口设计/架构方案/理论分析替代实测 | 2.3.2、4.2、5.5.1、6.2、6.3、7.1、7.5、7.6、页首 | 未修改 `spec.md`、`db-design.md`、`constitution.md`、`AGENTS.md`；未新增实体、字段、索引、约束、状态、API 或审计事件；未将任何未执行验证项标记为通过；依赖仍为两态 |

| 0.7 | 2026-12-14 | ①Q-05 关闭检测绕过路径：2.3.2/4.2 由「紧邻上一条历史」改为**按端点检索** `revoked` 记录——同端点对命中即场景 C、恰好共享一端点且分支一致性通过即场景 B，判定为存在性判断并对条数/顺序/中间事件不敏感，展示引用按 `id` 升序取最早，不设时间窗、不依赖服务端时钟；②Q-01 性质更正：明确其为依据 8.1.2 第 5 条的 Plan 层保守推导，Spec 四条均未唯一规定该场景，登记为**待项目负责人确认的业务解释事项**；③Q-02 补齐两个后果（漏判误放行 / 误判保守过度）并写入 7.3 风险台账，历史视图标注「当前推导值/无法还原」；④Q-06 明确撤销事务序列与 `dependency_id` 可空用途，默认 `RESTRICT` 下历史外键阻止删除当前行的问题登记为 DB Design 待裁决；⑤Q-07 将 AC-105 改为**能力矩阵**（6 类任务 × 幂等键/明细记录/重复识别/重试/步骤跳过/部分完成明细），`DataExportJob` 标为无模型支撑、仅部分验收；⑥Q-08 清理 3.5/4.1/4.2/5.5/6.1 的「所有后台任务均具幂等/步骤跳过」类概括；⑦Q-09 在 5.3/5.5.1/6.2 严格拆分 `AIInvocation.status` 与 `usage_truth_status`，`pending_verification` 不得作为状态取值；⑧Q-10 修正 7.6：PAR-06=上传/并发/队列、PAR-07=模型基准与 SLA、TST-02=分区归档、补 DEP-04，并将 7.6 重建为 19.4 **全量 40 项台账**，模型能力与配额验证改按 Spec 条款独立追溯 | 2.3.2、2.4、3.5、4.1、4.2、4.4、5.3、5.5、5.5.1、6.1、6.2、6.3、7.1、7.3、7.5、7.6、页首 | 未修改 `spec.md`、`db-design.md`、`constitution.md`、`AGENTS.md`；未新增实体、字段、索引、约束、状态、API 或审计事件；依赖仍为两态；Q-01/Q-03/Q-04/Q-06 的待裁决状态如实保留，40 项验证全部保持未关闭 |

| 0.8 | 2026-12-14 | **〔本条为历史记录；其「负责人裁决」「已裁决」表述已于 v0.9 撤回，Q-01 现为待负责人确认，Q-06 现为待 DB Design 裁决，见 7.5〕** 按项目负责人 2026-12-14 裁决更新问题台账：①Q-01 记录「同端重建必须重新确认」裁决，并明确其**权威载体为 `spec.md` 8.1.2**、给出拟增补条款草案，Spec 未回写前不得进入实现（治理阻塞，依据 `AGENTS.md` 第 2 章强制文档同步与第 5 章熔断）；②Q-02 裁决首期不增加历史分支快照，限制与两个后果保留在 2.3.2/7.3；③Q-03/Q-07 裁决首期不扩展数据库，export 能力缺口保留为「已知能力边界」而非待办修复；④Q-04 记录负责人决定暂缓设计、保留待裁决；⑤Q-06 记录裁决方向 `ON DELETE SET NULL`，并明确**不得只改 Plan**：须依次落实 DB Design 外键修订、DDL 字段字典与 MySQL 实测、删除事务集成测试三项，齐备前不得声称具备该持久化保证；给出拟修订草案，同步 2.3.2/5.5/6.1/7.3/7.6；⑥7.5 状态口径新增「已裁决」并逐项标注 | 2.3.2、5.5、6.1、7.3、7.5、7.6、页首 | 未修改 `spec.md`、`db-design.md`、`constitution.md`、`AGENTS.md`（Q-01/Q-06 的上游修订仅提供草案，未代改权威文件）；未新增实体、字段、索引、约束、状态、API；依赖仍为两态；Q-04 仍为待裁决，40 项验证仍全部未关闭 |

| 0.9 | 2026-12-14 | **修正决策记录真实性（最高优先）**：撤回 v0.8 中把评审建议记为「负责人已裁决」的表述——Q-01 恢复为**待负责人确认**并并列候选 A/B（删除原「Spec 第 7 条增补草案」，改为由负责人确认后再起草措辞）；Q-06 恢复为**待 DB Design 裁决**，`ON DELETE SET NULL` 仅列候选 A（候选 B 为保持 `RESTRICT` + 应用层置空）；Q-02/Q-03/Q-07 改标注为「本版不扩展（Plan 范围决定）」，并明确追溯局限/能力缺口**仍然存在、不因范围取舍而关闭**；Q-04 改标注为「本版不设计、问题保留」；7.5 新增记录纪律条款（候选建议不得表述为已裁决）。**修正 5.5 第 9 条与 7.1 能力矩阵的矛盾**：按类型逐项声明重试能力——`AnalysisTask` 按阶段/产物版本跳过、`AITask` 依调用记录避免重复发起、`DataImportJob` 依逐条结果跳过、`BackupRecord`/`CleanupTask` 仅任务级重试与状态追踪（不承诺阶段级断点续做）、`DataExportJob` 不承诺跨请求识别与步骤跳过且「重试」明确为用户重新发起独立导出任务（新建记录、不暗示续做关联）。同步 2.3.2/5.5/6.1/6.2/7.3/7.6/4.2 措辞 | 2.3.2、4.2、5.5、6.1、6.2、7.3、7.5、7.6、页首 | 未修改 `spec.md`、`db-design.md`、`constitution.md`、`AGENTS.md`；未新增实体、字段、索引、约束、状态、API；未声称任何待确认事项已裁决；Q-01/Q-04/Q-06 仍未决，40 项验证仍全部未关闭 |

| 0.10 | 2026-12-14 | 强化未决事项的记录口径：①7.5 新增「未决事项统一说明」（五项未决事项不得表述为已裁决/已解决/已通过验证；范围限制仅表示本版不处理，不构成规则裁决、设计确认或验证通过；关闭须四步：负责人确认 → 权威文档更新 → 数据库设计调整与 DDL 实测 → 测试与可核验证据）；②新增「未决事项与风险跟踪」表（Q-01/Q-02/Q-03/Q-04/Q-06/Q-07 的未决内容、本版范围限制、关闭前置条件）；③Q-01 补「是否回写 Spec 8.1.2 亦未确认」，两种路径均需负责人明确；④Q-03 补「不得把范围限制表述为能力已实现/问题已解决」；⑤Q-04 补「不得据此认定问题已关闭」；⑥7.3 修正场景 C 表述（规则待 Q-01 确认，不预判为强制 pending），并新增 Q-04 风险行 | 7.3、7.5、页首 | 未修改 `spec.md`、`db-design.md`、`constitution.md`、`AGENTS.md`；未新增实体、字段、索引、约束、状态、API；未作出任何新裁决；Q-01/Q-04/Q-06 仍未决，Q-02/Q-03/Q-07 的缺口与追溯局限继续保留；40 项验证仍全部未关闭 |

| 0.11 | 2026-12-14 | ①**修正状态图与 Q-01 的矛盾**（2.3.2）：Mermaid 中删除「撤销后同端点重建」这一未裁决流转，仅保留「L3 新建且非替换 → 生效」「L3 替换端点 → 待确认」；图后增加说明——场景 C 规则待 Q-01 确认，未纳入正式状态流转，确认候选 A 后再补分支、确认候选 B 则按新建处理；同步修正「L3 创建即裁决」条的措辞；②**修正 AD-03 对幂等能力的概括**（1.4）：改为「任务已有持久化实体，部分任务具备专用幂等键与唯一约束；Worker 按各任务实际数据模型落实重复提交识别、任务领取、重试与状态追踪，不将幂等能力泛化至所有任务类型」，并指向 3.5、7.1、7.5 Q-03；③**文档状态更新为已冻结**（页首）：状态改为「已冻结（Plan 技术基线，含明确未决事项及实施验证门槛）」，冻结日期 2026-12-14，写入冻结说明（保留 Q-01/Q-04/Q-06 未决、Q-02/Q-03/Q-07 缺口、19.4 的 40 项未验证）与四条冻结边界（tasks 须继承未决与门槛、实现不得擅自采用候选方案并遵循熔断、变更须先改权威文档、冻结不构成开发/部署/上线授权） | 页首、1.4、2.3.2 | 未修改 `spec.md`、`db-design.md`、`constitution.md`、`AGENTS.md`；未新增实体、字段、索引、约束、状态、API；冻结不改变任何未决事项状态，Q-01/Q-04/Q-06 仍未决，40 项验证仍未执行 |

| 0.11.1 | 2026-12-14 | 冻结后定点一致性修正（不新增规则、不改变未决状态）：清除 Q-01（同端重建）在非 2.3.2/7.5 章节的**确定性表述**——①2.4 不变量表改为「端点替换按已明确规则重新确认；撤销后同端点重建待 Q-01 裁决，不纳入当前确定性不变量」；②4.2 创建接口响应改为「默认 active；命中端点替换为 pending；同端重建状态待 Q-01，不形成正式接口验收规则」，场景 C 说明改为「结果待 Q-01 裁决、不约定返回状态」，decision 语义改为「若 Q-01 确认候选 A 亦走同一入口，裁决前不作契约」；③4.3 `DependencyEditRequestDTO`、4.4 契约校验、5.5 事务第 2 条、6.1 Application 测试同步去确定性；④6.2 两条场景 C 用例明确标为「条件式、Q-01 裁决前不属正式验收基线」；⑤7.5 Q-05 残余风险表述改为「场景 C 的检测不受分支限制影响，其状态规则仍待 Q-01」。场景 B（共享一端点）规则未改动 | 2.4、4.2、4.3、4.4、5.5、6.1、6.2、7.5、页首 | 未修改 `spec.md`、`db-design.md`、`constitution.md`、`AGENTS.md`；未新增字段/实体/接口/规则；未裁决 Q-01/Q-04/Q-06；冻结基线与四条冻结边界不变；19.4 的 40 项验证仍未执行、未标记通过 |

| 0.11.2 | 2026-12-14 | 冻结后定点一致性修正（唯一事项：统一 Q-06 撤销事务执行顺序）：将 2.3.2、5.5 第 2 条、6.2 撤销用例、6.1 Persistence 用例、7.5 Q-06 的撤销事务描述统一为同一骨架 + 两候选分叉——骨架：① 校验状态 → ② 追加 `revoked` 历史 → ③ 解除历史关联并删除当前行 → ④ 提交，失败整体回滚；**候选 A**：③ 直接删除当前行，由 `ON DELETE SET NULL` 自动置空历史 `dependency_id`（应用层不额外 `UPDATE`）；**候选 B**：③-1 同事务内 `UPDATE DependencyHistory SET dependency_id = NULL WHERE dependency_id = :id`，③-2 再删除当前行；两方案均须原子提交、历史不丢失，最终顺序由 DB Design 裁决、Plan 不预选 | 2.3.2、5.5、6.1、6.2、7.5、页首 | 未修改 `spec.md`、`db-design.md`、`constitution.md`、`AGENTS.md`；未新增字段/实体/接口/规则；Q-06 仍为待 DB Design 裁决，A/B 均未选定；未改变其他冻结决策；19.4 的 40 项验证仍未执行 |

| 0.12 | 2026-12-14 | 三项所有者裁决落文（受控修订，与 `spec.md` v0.9.8、`db-design.md` 第十轮同步）：① **Q-01 已裁决（候选 A）**——2.3.2 场景 C 改为正式规则（同端点对 + 方向一致 → 必须 pending；反向端点不命中）、状态图恢复两条 `[*] --> Pending` 入口并改写图注、「L3 创建即裁决」补回例外；4.2 创建接口返回 `pendingReason`/`matchedRevokedHistoryRef`、decision 覆盖三类对象；2.4 不变量表、5.5 第 2 条同步；6.1/6.2 纳入正式基线（含中间事件、反向端点、无历史、确认/拒绝、并发 6 组用例）。② **Q-04 已裁决并落文**——4.2 新增待核查列表与核查接口（仅 Owner、结论 A/B/C/D、幂等重放）、4.3 新增 3 个 DTO、4.4 契约校验、4.5 错误码（403/404/409/422）、5.5.1 替换为「人工核查事务边界」五步、6.2 新增 13 条核查用例。③ **Q-06 已裁决（`ON DELETE SET NULL`）**——2.3.2 撤销事务改为唯一五步路径并删除候选 A/B 分叉、4.2 DELETE 接口语义、5.5 第 2 条、6.1/6.2 单一 A 路径用例、7.6 的 DDL-02/DDL-03/TST-03 证据要求。④ 7.3 风险行由「未决风险」改为「已裁决后的实施风险」；7.5 台账 Q-01/Q-04/Q-06 改为「已裁决且已落文，未实现/未验证」，新增状态口径「已裁决 ≠ 已实现 ≠ 已验证」。⑤ 删除全部「候选 A/B 未选定」「待 Q-01 裁决」「场景 C 不属验收基线」等过期表述 | 页首、2.3.2、2.4、4.2、4.3、4.4、4.5、5.5、5.5.1、6.1、6.2、7.3、7.5、7.6 | 未新增实体、字段、索引、约束或业务状态；三项裁决均为所有者已定事项，本版仅落文与细化；Q-02/Q-03/Q-07 能力缺口保留；19.4 的 40 项验证未执行、未标记通过；未宣布 `spec.md` / `db-design.md` / `tasks.md` 冻结 |
| 0.12.1 | 2026-12-15 | 定点一致性修订（不改裁决、不改任务清单）：① 7.5「未决事项与风险跟踪」Q-04 行删除过时表述「不设计流程、不新增 API/字段/状态/审计事件」，改为与已落文设计一致的状态（流程/接口/DTO/事务/审计已定义，待实现与验证；复用既有实体/字段/账本/`AuditEvent`，不新增核查专用实体、字段或业务状态）；② 同步 Q-09 与 5.5.1 的 `AIInvocation.status` 说明：DB Design 21.4 已登记为待确认项，具体取值未确认前不得写入 DDL、Plan 与实施 Agent 均不得自造；③ 7.6 台账 DDL-02/DDL-05 补充枚举字段取值须有确认依据、21.4 待确认项不得进入 DDL（含 `AuditEvent.action_type` 核查动作值） | 页首、5.5.1、7.5、7.6 | 本行为 plan.md 的定点一致性修订；未新增实体、字段、索引、约束、API 或业务状态；未改变 Q-01/Q-04/Q-06 裁决；未新增/删除任务；19.4 的 40 项仍全部未关闭 |
| 0.13 | 2026-12-15 | 按 D-02～D-14 批准执行第二阶段统一修订：① 4.2 新增 AC-25 重新上传/目标选择、AC-200 来源查询/手动标记/复核、AC-49 任务模式说明 API；② 4.3 补对应 DTO（重上传匹配/目标/结果、来源链接/复核、模式解释）并保持不默认新增 DB 字段；③ 新增 4.6 节明确 AC-24/25/49/200 补充设计及 D-02～D-07 字段状态边界；④ 5.5.1/7.5 Q-09 更新 `AIInvocation.status` 四态及 AITask/API 边界；⑤ 7.6 同步 DDL-02/03 分阶段口径（T111/T112 后置非 T012 前置）及 DDL-05 已确认/待补证项；⑥ **2026-12-16 校准与签核**：同步 1.1 基线表、`4.6.4/4.6.5` 词表与 `6.2` 英文状态码 `succeeded`/`failed`，完成 v0.13 修订后架构复核与冻结签核（仅授权启动 M0 阶段） | 页首、1.1、4.2、4.3、4.6、5.5.1、6.2、7.5、7.6、修订记录 | 未改 Spec 业务规则；未新增实体/数据库字段；DDL-01～05 仍待在 M0 关闭；测试未执行；仅授权启动 M0 阶段，不构成 M1+ 或部署/上线授权 |
| 0.14 | 2026-12-18 | **批次一阶段范围受控修订（待项目所有者审阅/重新签核）**：按已批准 D-M1-03 方案 1、D-M1-04 B 类方案 B1、ISS-07 方案 O-3：① 2.3.1 明确 M1 对 AC-172～177 基础生命周期治理的主要责任、当前实现缺口与 AC-173 替代关系边界；② 2.3.2 明确依赖变化→计划调整提议为 M1 遗留未完成事项（A 类），今日学习记录自动触发归 M3；③ 4.2/4.3/4.4/4.5/5.1/5.5.1/7.5 明确 Q-04 Owner 身份基于已认证会话与唯一 Owner 账户身份判定（不依赖固定用户名），审计 actor 记录实际会话主体；④ 6.3、7.1 同步 M1/M3/M4 范围：AC-172～177 归 M1 基础生命周期、M4 聚焦 AC-158～164/AC-211～214 并复用回归；AC-21 基础/显式提议在 M1、自动触发在 M3；⑤ 7.5 更新 Q-04 当前部分实现状态 | 页首、2.3.1、2.3.2、4.2、4.3、4.4、4.5、5.1、5.5.1、6.3、7.1、7.5、修订记录 | 未修改 `spec.md`/`db-design.md`；未新增字段、表、受控词表或 DDL；未修改源码/测试/配置/数据库；未将未实施工作标记完成；未改变 D-01～D-14 已批准决策；不构成 M1+ 或部署/上线授权；**M1 正式验收仍不通过、M1→M2 门禁仍未通过** |
| 0.15 | 2026-12-18 | **M1 收尾设计与实施校准**：按已批准决策落实 D-M1-01（AC-25 重上传匹配/目标选择/版本追加/旧评估保留/计划提议）、D-M1-02（AC-04 重复检测与三选项裁决，选择前零知识变更）、D-M1-04 A 类（依赖变化→pending `AdaptationProposal`）、D-M1-05（Q-04 C-2 受控执行结果证据）、D-M1-06（T109 真实 MySQL 并发核查，含并发审计锁定读修复）与 ISS-07 O-3（Owner 身份/审计主体）；更新页首授权状态（M0 完成、M1 完成并通过正式验收、M2～M5 未启动、M1 通过不自动授予 M2 授权）、4.5 Q-04 状态码、4.6.2/4.6.6 设计细节；同步 AC-172～177 生命周期实现口径（新增 confirm 确认生效过渡、废弃/复核语义与依赖待复核计划过滤） | 页首、4.5、4.6.2、4.6.6、修订记录 | 未修改 spec.md/db-design.md；未新增字段、表、受控词表或 DDL；未改变 D-01～D-14 已批准决策；M1 正式验收通过（后端 139/139、前端 23/23、E2E 1/1），M2 启动仍须项目所有者另行授权 |
| 0.16 | 2026-12-18 | **M1 正式验收后文档一致性收尾（待项目所有者复核签核）**：① 2.3.1 更新 AC-172～177 为 M1 已实现并验收（T122/T123），保留 AC-173 不虚构替代/不静默转移边界；② 2.3.2 更新 D-M1-04 A 类为已完成（同事务 pending `AdaptationProposal`、真实 `affectedPlanVersionRefs`/`planProposalRef`、不改 active 计划/TodoList、复用既有结构），保留 B 类自动触发归 M3 T040/T041；③ 7.5 全面更新 Q-01/Q-04/Q-06 为 M1 已实现并验证（Q-04 含 C-2/T109/O-3），保留 Q-02/Q-03/Q-07 能力缺口，消除“未决/未验证”矛盾；④ 7.6 按 DB Design 19.4 逐项对照 Tasks 与真实证据：DDL-01～05 已完成关闭、IMP-01 按 T016/T017 记 M1 已完成并登记 DB Design 状态冲突、TST-03 标注部分完成（Q-06 子项通过、T061 压测未开始），其余 M4/M5 未完成项保留；同步 2.3.2/7.3/4.3 相关旧口径 | 页首、2.3.1、2.3.2、4.3、6.2、7.3、7.5、7.6、修订记录 | 仅修改 plan.md 与 tasks.md；未修改 spec.md、db-design.md、源码/测试/配置/数据库；未新增字段/表/受控词表/DDL；M1 正式验收通过结论不变；M2/M3/M4/M5 未启动，M1 通过不自动授予 M2 启动授权 |

---

## 附录 A：技术选型核验参考

1. Spring Boot 3.5 系统要求：Java 17 或更高；本项目建议 Java 21 LTS，并在构建前核验具体补丁与依赖树。  
   https://docs.spring.io/spring-boot/3.5/system-requirements.html
2. MyBatis Spring Boot Starter 兼容说明：3.0.x 对应 Spring Boot 3.2–3.5、Java 17+；本项目据此将 Boot 3.5.x 与 Starter 3.0.x 作为首期兼容基线。  
   https://github.com/mybatis/spring-boot-starter
3. MySQL 8.0.43 的 CHECK、生成列、唯一索引 NULL 语义和组合外键能力，以 DB Design DDL-03 的目标版本实测为准；不得以其他 MySQL 版本测试结果代替。

## 附录 B：本方案范围声明

本文件是技术实施蓝图，不是：

- 完整数据库 DDL 或数据库设计替代品；
- 完整 OpenAPI 文档；
- 页面视觉稿或 UI 组件规范；
- 原子化开发任务清单；
- 完整测试用例集；
- 开发、部署或上线授权文件。

上述交付分别由后续阶段产生，并持续追踪本文件与 `spec.md`、`db-design.md` 的一致性。
