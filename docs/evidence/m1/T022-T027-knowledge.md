# M1 第三批（T022～T027、T103/T104）执行证据：知识抽取、缓冲区、聚类、分支、依赖治理与 Q-01

- 日期：2026-12-18
- 数据库：真实 MySQL 8.0.43（`trellislearn_m1_test`，非 H2）
- 测试类与结果：

| 测试类 | 用例数 | 结果 | 覆盖 |
|---|---|---|---|
| `CompleteLinkageClustererTest` | 6 | 通过 | AC-149/150/153/154/155/156/157；阈值 0.82、完整链接、顺序无关、无法判定 |
| `KnowledgeFlowApiTest` | 5 | 通过 | AC-01/02/05/07/08/09/10/11/12/13/14/42/44/221/223/224；缓冲隔离、聚类提议/自动创建/撤销/重命名、页面与导出一致、五层分支树、内容单元候选与维护留痕 |
| `DependencyGovernanceApiTest` | 5 | 通过 | AC-15～23/24/43/47/48；L1 候选待确认与依据字段、同分支、无环、reason/rationale 必填、sourceLayer 服务端权威、L3 生效/修订/替换/撤销、Q-01 六组、Q-06 撤销外键、并发不双 active |

## 执行命令

```powershell
.\mvnw.cmd -B "-Dtest=CompleteLinkageClustererTest,KnowledgeFlowApiTest,DependencyGovernanceApiTest" test
```

证据：`docs/evidence/m1/T022-T027-run.log`、`com.trellislearn.knowledge.CompleteLinkageClustererTest.txt`、`KnowledgeFlowApiTest.txt`、`DependencyGovernanceApiTest.txt`。

## 主要交付

- 确定性聚类：`TextFeatureExtractor`（NFKC/小写/字母数字、字符二元组、余弦相似度 4 位小数）+ `CompleteLinkageClusterer`（阈值固定 0.82，簇最小自动创建规模 3，并列确定性排序，无法判定显式返回）；不调用任何大模型；cluster_record/cluster_member 记录算法/参数/输入/结果快照。
- 抽取入库：分析成功且可抽取特征 → `knowledge_entry`（in_buffer）+ 知识点 + 知识版本 v1 + 来源链接（待核实）+ L1 候选内容单元（candidate）+ L1 候选依赖（pending，0.68，含依据/证据）；无法提取特征 → 任务失败 `unable_to_determine`，不生成条目、不进缓冲区，保留原始文件与失败记录。
- 分支：L1 簇 ≥3 自动创建分支并立即告知（accepted 提议，可 revoke/rename）；=2 生成 pending 提议，用户确认后创建（cluster_accepted），拒绝不创建；手动归类 user_manual；五层上限；同级唯一与排序；页面双向链接；导出快照不含缓冲区；主图谱仅已归类条目，含依赖边 sourceLayer/confidence/rationale/evidence/status。
- 内容单元：用户新增/编辑/调整/合并/删除（软删除保留历史）全部写 `content_unit_history`；系统重跑不修改既有结构。
- 依赖治理：`DependencyService`（L3 创建 active 例外：同端点 revoked 历史存在性判断 → pending + `pendingReason=same_endpoints_rebuild` + `matchedRevokedHistoryRef`，方向一致匹配；实质变更回 pending；文字修订保持；替换同事务旧撤新 pending；撤销追加 revoked 历史后删除当前行，由 FK `ON DELETE SET NULL` 自动置空历史 `dependency_id`，应用层无 `UPDATE ... SET NULL`；确认前不参与 active 图/影响分析；确认/拒绝留痕；影响分析）。
- Q-01：六组用例通过（含中间事件、反向不命中、真正新建 active、pending 不参与影响/active、确认后生效、拒绝追加 rejected 且不自动恢复）。
- Q-06 撤销：历史行 `dependency_id` 自动置 NULL 且 public_id/event_type/before_snapshot/after_snapshot/actor/reason/occurred_at 完整。
- 并发：并发撤销与重建循环下无双 active，当前行最多一条且为 pending。
- 已知边界：AC-04 重复上传提示裁决尚未实现专用流程（需在后续阶段补齐）；AC-24 前端展示与 T114 前端组件测试待前端批次完成；影响分析当前不影响既有学习计划（学习计划模块在后续任务落地后接入调整提议）。
