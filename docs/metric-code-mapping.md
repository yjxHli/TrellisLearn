# TrellisLearn 六项成功指标 metric_code 映射（T010 / DDL-04）

> **状态：** M0 已固化  \n> **基线：** `spec.md` 2.4.1、2.4.2、2.4.3、8.2.3、8.4.3；`db-design.md` 8.1、19.4.1 DDL-04  \n> **落表位置：** `learning_report_metric.metric_code`（`V1__baseline_schema.sql`，含六值 CHECK `chk_learning_report_metric_metric_code`）  \n> **核对日期：** 2026-12-17

## 1. 映射表（1:1，无多余、无合并）

| # | `metric_code` | Spec 2.4.1 指标名称 | 分子（截止时间前可统计事实） | 分母 | 统计范围与周期 | 首期建议达标线 | 最低样本 |
|--:|---|---|---|---|---|---|--:|
| 1 | `parse_success_rate` | 有效内容解析成功率 | 成功完成解析并生成符合基本结构要求的条目数 | 有效上传总次数：通过服务端校验并成功进入分析队列的上传次数（被拒绝/校验失败/入队前取消不计；重试或重新提交再次入队每次均计） | 报告 `period_start`～`period_end`（部署时区业务日期），按 `data_cutoff_at` 固定数据截止时间 | ≥ 95% | 30 个有效样本 |
| 2 | `point_extraction_usability_rate` | 知识点抽取可用率 | 人工抽查后无需实质性修改即可使用的知识点数量 | 抽查知识点总数（按生成时间等距抽取，抽样清单在核验前固化，不得重抽/替换/剔除） | 同上；抽查清单与逐条结论写入报告快照 | ≥ 90% | 30 个有效样本 |
| 3 | `auto_classification_accuracy` | 自动归类正确率 | 人工核验后自动归入正确分支的条目数 | 具备明确归类条件的自动归类条目总数；口径按 `db-design.md` 4.2：`branch_assignment_source = 'cluster_auto'` 且 `branch_id` 非空且归类条件明确；`cluster_accepted` 可计入自动归类正确但单独可查；`user_manual`/`cluster_adjusted`/NULL/`unknown`/无法判定不计入分母 | 同上；来源未知单独统计并从自动归类分母排除 | ≥ 90% | 30 个有效样本 |
| 4 | `knowledge_entry_time_saving_rate` | 知识录入时间节省率 | 人工整理同类资料基准耗时 − 使用系统后整理同类资料耗时（同执行者、同范围/类型、同任务边界与计时起止点、同资料样本） | 人工整理同类资料基准耗时 | 同上；保留原始计时记录与可比较任务样本 | ≥ 50% | 10 组可比较任务 |
| 5 | `effective_plan_completion_rate` | 有效学习计划完成率 | 同周期正式完成的每日学习任务数（仅 `task_status = '已完成'` 且非受限执行/阶段性完成） | 同周期**有效任务总数 = 原计划任务总数 − 取消任务数 − 跳过任务数**（唯一权威：`spec.md` 8.4.3；受限执行/阶段性完成/延期/到期未完成仍计分母；有效任务总数为 0 时显示「暂无有效任务」，不得显示 100%） | 同上；按当时计划版本与状态快照统计 | ≥ 70% | 30 个到期任务 |
| 6 | `mastery_effective_improvement_rate` | 知识掌握度有效提升率 | 达到有效提升条件的知识点数：具备有效且可比较的前后测评证据，按 8.2.3 五级区间（0–39 薄弱 / 40–59 初步掌握 / 60–69 接近掌握 / 70–84 基本掌握 / 85–100 熟练掌握）判定后测较前测**至少上升一级** | 具备有效且可比较的前后测评证据的知识点总数（缺有效前测/后测/可比性不纳入样本） | 同上；只描述可观察到的提升，**不得作系统单独导致的因果归因** | ≥ 70% | 20 个具备有效前后测评的知识点 |

## 2. 通用口径约束（来自 Spec 2.4.2/2.4.3/2.4.5）

- 样本不足必须标记 `result_status = 'insufficient_sample'` 并在报告中显示「样本不足，暂不判定」，不得判定达标或不达标。
- 无数据、样本不足、异常、计算失败分别通过 `LearningReportMetric.result_status` 的 `valid` / `no_data` / `insufficient_sample` / `abnormal` / `calculation_failed` 表达；不得以 0 或空值伪装。
- 报告生成时间、数据截止时间、周期、计算口径、数据范围快照与来源引用写入 `LearningReport` / `LearningReportMetric`；报告快照不随后续数据静默改写。
- 六项指标独立统计，不得以某项达标抵消另一项未达标；不得排除失败样本或选择性抽样提高结果。
- 指标 5 的任务状态计入规则只取 `spec.md` 8.4.1 六态与 8.4.3 状态统计表；指标 6 的「至少上升一级」只取 8.2.3 五级区间。

## 3. 逐项核对记录

| 核对项 | 结果 |
|---|---|
| 六项 `metric_code` 唯一且与 Spec 2.4.1 六项逐一对应；无多余、无合并 | 通过（6 / 6） |
| 每项均明确名称、分子、分母、统计范围与周期来源 | 通过 |
| 指标 5 以 `spec.md` 8.4.3 为唯一状态口径（有效任务总数 = 原计划 − 取消 − 跳过） | 通过 |
| 指标 6 以 `spec.md` 8.2.3 五级区间判定「至少上升一级」且不作因果归因 | 通过 |
| 不修改 Spec 的公式、目标值与样本要求 | 通过 |
| 数据库落表：`learning_report_metric.metric_code` CHECK 仅允许上述六值 | 通过（`V1__baseline_schema.sql`；`information_schema.check_constraints` 已核对） |

> 核对结论由执行 Agent 按权威文档逐项完成；项目所有者可在阶段验收时复核。

## 4. 报告样例（结构示意，数值为占位示例，不代表实测结果）

> 以下仅展示 `LearningReport` / `LearningReportMetric` 报告快照的字段承载与六项代码落位，数值、分子分母均为**示意值**，不得用于宣称首期达标。

```json
{
  "report": {
    "reportType": "period_summary",
    "periodStart": "2026-12-01",
    "periodEnd": "2026-12-31",
    "dataCutoffAt": "2027-01-01T00:00:00Z",
    "calculationVersion": "sample-report-schema-only",
    "status": "insufficient_data"
  },
  "metrics": [
    {
      "metricCode": "parse_success_rate",
      "metricNameSnapshot": "有效内容解析成功率",
      "metricValue": 96.67,
      "numerator": 29,
      "denominator": 30,
      "unit": "percent",
      "sampleCount": 30,
      "resultStatus": "valid"
    },
    {
      "metricCode": "point_extraction_usability_rate",
      "metricNameSnapshot": "知识点抽取可用率",
      "metricValue": null,
      "numerator": null,
      "denominator": null,
      "unit": "percent",
      "sampleCount": 12,
      "resultStatus": "insufficient_sample"
    },
    {
      "metricCode": "auto_classification_accuracy",
      "metricNameSnapshot": "自动归类正确率",
      "metricValue": null,
      "numerator": null,
      "denominator": null,
      "unit": "percent",
      "sampleCount": 0,
      "resultStatus": "no_data"
    },
    {
      "metricCode": "knowledge_entry_time_saving_rate",
      "metricNameSnapshot": "知识录入时间节省率",
      "metricValue": null,
      "numerator": null,
      "denominator": null,
      "unit": "percent",
      "sampleCount": 0,
      "resultStatus": "insufficient_sample"
    },
    {
      "metricCode": "effective_plan_completion_rate",
      "metricNameSnapshot": "有效学习计划完成率",
      "metricValue": 71.43,
      "numerator": 15,
      "denominator": 21,
      "unit": "percent",
      "sampleCount": 30,
      "resultStatus": "valid"
    },
    {
      "metricCode": "mastery_effective_improvement_rate",
      "metricNameSnapshot": "知识掌握度有效提升率",
      "metricValue": null,
      "numerator": null,
      "denominator": null,
      "unit": "percent",
      "sampleCount": 8,
      "resultStatus": "insufficient_sample"
    }
  ]
}
```
