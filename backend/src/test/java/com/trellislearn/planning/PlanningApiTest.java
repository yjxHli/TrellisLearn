package com.trellislearn.planning;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.support.AuthenticatedApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T030/T031：基础学习计划与 Todo 任务 API 集成测试。
 * 覆盖计划草案/确认/版本切换、依赖约束（AC-16/17/18）、任务六态与执行标记、手动调整保护（AC-22）、
 * 双完成率与历史快照（AC-165～AC-171）、每日学习记录与矛盾检测（AC-19/20）、调整提议（AC-21/39/40）。
 */
class PlanningApiTest extends AuthenticatedApiTestBase {

    private String createBranch(String name) throws Exception {
        MvcResult result = apiPost("/api/v1/knowledge/branches", Map.of("branchName", name));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return body(result).get("id").asText();
    }

    private List<JsonNode> allTasks(JsonNode plan) {
        List<JsonNode> tasks = new ArrayList<>();
        for (JsonNode day : plan.get("days")) {
            for (JsonNode task : day.get("tasks")) {
                tasks.add(task);
            }
        }
        tasks.sort((a, b) -> {
            int dateCompare = a.get("taskDate").asText().compareTo(b.get("taskDate").asText());
            if (dateCompare != 0) {
                return dateCompare;
            }
            return Integer.compare(a.get("taskOrder").asInt(), b.get("taskOrder").asInt());
        });
        return tasks;
    }

    private JsonNode generatePlan(String branchRef, List<String> goalRefs, int dailyBudget, LocalDate startDate,
                                  Integer totalDays) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("branchId", branchRef);
        payload.put("goalRefs", goalRefs);
        payload.put("dailyBudgetMinutes", dailyBudget);
        if (startDate != null) {
            payload.put("startDate", startDate.toString());
        }
        if (totalDays != null) {
            payload.put("totalDays", totalDays);
        }
        MvcResult result = apiPost("/api/v1/planning/plans/generate", payload);
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return body(result);
    }

    private JsonNode confirmPlan(String planRef) throws Exception {
        MvcResult result = apiPost("/api/v1/planning/plans/" + planRef + "/confirm", Map.of());
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return body(result);
    }

    private JsonNode patchTaskStatus(String taskRef, String status, String marker, String reason) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (status != null) {
            payload.put("taskStatus", status);
        }
        if (marker != null) {
            payload.put("executionMarker", marker);
        }
        payload.put("reason", reason);
        return body(apiPatch("/api/v1/planning/tasks/" + taskRef + "/status", payload));
    }

    @Test
    void planGenerationRespectsActiveHardDependenciesAndIgnoresPendingAndCrossBranch() throws Exception {
        // AC-15/16/17/18/38：总天数与每日任务、待确认依赖不约束、同分支已生效硬依赖 A→B 不逆序、跨分支依赖不参与
        String mathRef = createBranch("数学");
        String physicsRef = createBranch("物理");
        LocalDate start = LocalDate.of(2026, 12, 20);
        String pointA = insertAssignedPoint(mathRef, "知识点A", "有效", 30);
        String pointB = insertAssignedPoint(mathRef, "知识点B", "有效", null);
        String pointC = insertAssignedPoint(mathRef, "知识点C", "有效", null);
        String pointD = insertAssignedPoint(physicsRef, "物理D", "有效", 30);
        // 待确认依赖 C→A：不应约束顺序（若约束则 C 会排在 A 前）
        insertDependencyRow(pointC, pointA, "hard", "pending", "L1");
        // 同分支已生效硬依赖 A→B：B 不得出现在 A 的日期之前
        insertDependencyRow(pointA, pointB, "hard", "active", "L3");
        // 跨分支已生效硬依赖 D→A：不参与本分支计划
        insertDependencyRow(pointD, pointA, "hard", "active", "L3");

        MvcResult goalResult = apiPost("/api/v1/planning/goals", Map.of(
                "goalName", "掌握线性代数",
                "goalDescription", "期末复习",
                "goalType", "课程学习",
                "userPriority", 10,
                "links", List.of(Map.of("pointId", pointA, "targetLevel", "理解"))));
        assertThat(goalResult.getResponse().getStatus()).isEqualTo(201);
        String goalId = body(goalResult).get("id").asText();

        JsonNode draft = generatePlan(mathRef, List.of(goalId), 60, start, null);
        assertThat(draft.get("status").asText()).isEqualTo("draft");
        assertThat(draft.get("versionNumber").asInt()).isEqualTo(1);
        assertThat(draft.get("totalDays").asInt()).isEqualTo(2);
        assertThat(draft.get("startDate").asText()).isEqualTo("2026-12-20");
        assertThat(draft.get("endDate").asText()).isEqualTo("2026-12-21");
        assertThat(draft.get("branchRef").asText()).isEqualTo(mathRef);
        assertThat(draft.get("generationBasis").get("source").asText()).isEqualTo("generate");
        // 依赖快照：仅 A→B 作为已生效硬依赖参与；C→A 待确认与 D→A 跨分支不参与
        JsonNode depSnapshot = draft.get("dependencySnapshot");
        assertThat(depSnapshot.get("usedActiveHardDependencies").size()).isEqualTo(1);
        assertThat(depSnapshot.get("usedActiveHardDependencies").get(0).get("prerequisitePointRef").asText())
                .isEqualTo(pointA);
        assertThat(depSnapshot.get("usedActiveHardDependencies").get(0).get("dependentPointRef").asText())
                .isEqualTo(pointB);
        assertThat(depSnapshot.toString()).contains(pointC).contains(pointD).contains("pending_not_effective")
                .contains("cross_branch");
        // 目标快照保留当时目标与关联
        assertThat(draft.get("goalSnapshot").get("goals").size()).isEqualTo(1);
        assertThat(draft.get("goalSnapshot").get("goals").get(0).get("goalName").asText()).isEqualTo("掌握线性代数");
        // 估算快照：缺失预计耗时使用明确标识的保守估算
        assertThat(draft.get("estimateSnapshot").toString()).contains("conservative");
        // 每日任务
        List<JsonNode> tasks = allTasks(draft);
        assertThat(tasks).hasSize(3);
        JsonNode taskA = tasks.stream().filter(t -> t.get("knowledgePointRef").asText().equals(pointA)).findFirst()
                .orElseThrow();
        JsonNode taskB = tasks.stream().filter(t -> t.get("knowledgePointRef").asText().equals(pointB)).findFirst()
                .orElseThrow();
        JsonNode taskC = tasks.stream().filter(t -> t.get("knowledgePointRef").asText().equals(pointC)).findFirst()
                .orElseThrow();
        // AC-17：B 的日期不早于 A 的日期
        assertThat(LocalDate.parse(taskB.get("taskDate").asText()))
                .isAfterOrEqualTo(LocalDate.parse(taskA.get("taskDate").asText()));
        // AC-16：待确认依赖 C→A 不约束顺序：A（id 更小）应排在 C 之前
        assertThat(LocalDate.parse(taskA.get("taskDate").asText()) + " " + taskA.get("taskOrder").asText())
                .isLessThan(LocalDate.parse(taskC.get("taskDate").asText()) + " " + taskC.get("taskOrder").asText());
        // 每个任务主模式为任务意图标签且估算/分配明确
        for (JsonNode task : tasks) {
            assertThat(task.get("primaryMode").asText()).isEqualTo("新知识学习");
            assertThat(task.get("allocatedMinutes").asInt()).isEqualTo(30);
            assertThat(task.get("taskStatus").asText()).isEqualTo("待开始");
            assertThat(task.get("executionMarker").isNull()).isTrue();
        }
        // 任务初始历史
        assertThat(countRows("task_status_history")).isEqualTo(3);
        assertThat(countRows("learning_task")).isEqualTo(3);
        assertThat(countRows("daily_task_group")).isEqualTo(2);

        // AC-15：用户可微调总天数（草稿调整生成新版本；每日预算不足时显式拒绝而不压缩预计耗时）
        MvcResult infeasible = apiPost("/api/v1/planning/plans/" + draft.get("id").asText() + "/adjust",
                Map.of("totalDays", 1, "reason", "压缩到一天"));
        assertThat(infeasible.getResponse().getStatus()).isEqualTo(422);
        MvcResult adjusted = apiPost("/api/v1/planning/plans/" + draft.get("id").asText() + "/adjust",
                Map.of("totalDays", 3, "reason", "放宽到三天"));
        assertThat(adjusted.getResponse().getStatus()).isEqualTo(200);
        JsonNode adjustedPlan = body(adjusted);
        assertThat(adjustedPlan.get("totalDays").asInt()).isEqualTo(3);
        assertThat(adjustedPlan.get("versionNumber").asInt()).isEqualTo(2);
        assertThat(adjustedPlan.get("parentPlanRef").asText()).isEqualTo(draft.get("id").asText());
        assertThat(adjustedPlan.get("generationBasis").get("source").asText()).isEqualTo("manual_adjustment");
        assertThat(adjustedPlan.get("generationBasis").get("reason").asText()).isEqualTo("放宽到三天");

        // 空白分支无法生成计划（422 显式失败）
        String emptyBranch = createBranch("空分支");
        MvcResult emptyResult = apiPost("/api/v1/planning/plans/generate",
                Map.of("branchId", emptyBranch, "dailyBudgetMinutes", 60));
        assertThat(emptyResult.getResponse().getStatus()).isEqualTo(422);
    }

    @Test
    void planDraftRequiresConfirmationAndTaskStatusDoesNotCreateVersion() throws Exception {
        // 计划结构确认后才激活；任务执行状态变化不创建计划版本；终态默认保持；执行标记不是任务状态
        String branchRef = createBranch("英语");
        insertAssignedPoint(branchRef, "时态", "有效", 30);
        insertAssignedPoint(branchRef, "从句", "有效", 30);
        LocalDate start = LocalDate.of(2026, 12, 20);
        JsonNode draft = generatePlan(branchRef, List.of(), 60, start, null);
        String draftRef = draft.get("id").asText();
        // 草稿不改变当前有效计划（无 active 时 /current 404）
        assertThat(apiGet("/api/v1/planning/plans/current").getResponse().getStatus()).isEqualTo(404);
        assertThat(querySingle("SELECT COUNT(*) FROM learning_plan_version WHERE status = 'active'")).isEqualTo("0");

        JsonNode active = confirmPlan(draftRef);
        assertThat(active.get("status").asText()).isEqualTo("active");
        assertThat(active.get("effectiveAt").isNull()).isFalse();
        assertThat(body(apiGet("/api/v1/planning/plans/current")).get("id").asText()).isEqualTo(draftRef);
        // 已激活版本不能再次确认
        assertThat(apiPost("/api/v1/planning/plans/" + draftRef + "/confirm", Map.of()).getResponse().getStatus())
                .isEqualTo(409);

        JsonNode task = allTasks(active).get(0);
        String taskRef = task.get("id").asText();
        long historyBefore = countRows("task_status_history");
        // 合法六态流转与执行标记
        JsonNode inProgress = patchTaskStatus(taskRef, "进行中", "受限执行", "开始学习但前置未满足");
        assertThat(inProgress.get("taskStatus").asText()).isEqualTo("进行中");
        assertThat(inProgress.get("executionMarker").asText()).isEqualTo("受限执行");
        // 状态变化不创建计划版本
        assertThat(countRows("learning_plan_version")).isEqualTo(1);
        assertThat(countRows("task_status_history")).isEqualTo(historyBefore + 1);
        assertThat(querySingle("SELECT from_status FROM task_status_history ORDER BY id DESC LIMIT 1"))
                .isEqualTo("待开始");
        assertThat(querySingle("SELECT to_status FROM task_status_history ORDER BY id DESC LIMIT 1"))
                .isEqualTo("进行中");
        assertThat(querySingle("SELECT execution_marker_after FROM task_status_history ORDER BY id DESC LIMIT 1"))
                .isEqualTo("受限执行");

        // 非法状态与执行标记（受限执行不是任务状态）
        assertThat(apiPatch("/api/v1/planning/tasks/" + taskRef + "/status",
                Map.of("taskStatus", "受限执行", "reason", "错误状态")).getResponse().getStatus()).isEqualTo(422);
        assertThat(apiPatch("/api/v1/planning/tasks/" + taskRef + "/status",
                Map.of("taskStatus", "进行中", "executionMarker", "无效标记", "reason", "错误标记"))
                .getResponse().getStatus()).isEqualTo(422);
        assertThat(apiPatch("/api/v1/planning/tasks/" + taskRef + "/status",
                Map.of("taskStatus", "进行中")).getResponse().getStatus()).isEqualTo(422);

        // 完成任务进入终态，终态默认保持不可直接改写
        JsonNode completed = patchTaskStatus(taskRef, "已完成", "", "学完");
        assertThat(completed.get("taskStatus").asText()).isEqualTo("已完成");
        assertThat(completed.get("executionMarker").isNull()).isTrue();
        MvcResult terminalRewrite = apiPatch("/api/v1/planning/tasks/" + taskRef + "/status",
                Map.of("taskStatus", "待开始", "reason", "尝试回退"));
        assertThat(terminalRewrite.getResponse().getStatus()).isEqualTo(409);
        assertThat(querySingle("SELECT task_status FROM learning_task WHERE public_id = UNHEX('"
                + hexUuid(taskRef) + "')")).isEqualTo("已完成");

        // 新计划确认时旧 active 先 superseded，全表至多一条 active
        JsonNode secondDraft = generatePlan(branchRef, List.of(), 60, start, null);
        JsonNode secondActive = confirmPlan(secondDraft.get("id").asText());
        assertThat(secondActive.get("status").asText()).isEqualTo("active");
        assertThat(querySingle("SELECT COUNT(*) FROM learning_plan_version WHERE status = 'active'")).isEqualTo("1");
        assertThat(querySingle("SELECT status FROM learning_plan_version WHERE public_id = UNHEX('"
                + hexUuid(draftRef) + "')")).isEqualTo("superseded");
        assertThat(secondActive.get("versionNumber").asInt()).isEqualTo(2);
        assertThat(secondActive.get("parentPlanRef").isNull()).isTrue();

        // 版本比较：任务移动/顺序/时间差异可查询
        MvcResult compare = apiGet("/api/v1/planning/plans/" + secondDraft.get("id").asText()
                + "/compare?compareTo=" + draftRef);
        assertThat(compare.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(compare).has("movedTasks")).isTrue();
        assertThat(body(compare).has("timeChanges")).isTrue();
    }

    @Test
    void completionRatesHandleMarkersCancelledSkippedAndHistoryReplay() throws Exception {
        // AC-165～AC-171：正式完成计入分子；受限/阶段性完成不计入分子；取消/跳过原始分母保留/有效分母移除；
        // 有效任务总数为 0 显示「暂无有效任务」；历史统计可回放而不被静默改写
        String branchRef = createBranch("统计分支");
        for (int i = 1; i <= 5; i++) {
            insertAssignedPoint(branchRef, "知识点" + i, "有效", 30);
        }
        LocalDate start = LocalDate.of(2026, 12, 20);
        JsonNode draft = generatePlan(branchRef, List.of(), 300, start, null);
        JsonNode active = confirmPlan(draft.get("id").asText());
        String planRef = active.get("id").asText();
        List<JsonNode> tasks = allTasks(active);
        assertThat(tasks).hasSize(5);
        String t1 = tasks.get(0).get("id").asText();
        String t2 = tasks.get(1).get("id").asText();
        String t3 = tasks.get(2).get("id").asText();
        String t4 = tasks.get(3).get("id").asText();

        Thread.sleep(20);
        Instant asOfBeforeProgress = Instant.now();
        Thread.sleep(20);
        patchTaskStatus(t1, "已完成", null, "正式完成");
        // 阶段性完成：任务状态仍为已完成但带执行标记，不计入任何完成率分子
        patchTaskStatus(t2, "已完成", "阶段性完成", "仅完成开放内容单元");
        Thread.sleep(20);
        Instant asOfAfterFirstCompletion = Instant.now();
        Thread.sleep(20);
        patchTaskStatus(t3, "已取消", null, "取消任务");
        patchTaskStatus(t4, "已跳过", null, "跳过任务");

        JsonNode current = body(apiGet("/api/v1/planning/plans/" + planRef + "/completion"));
        assertThat(current.get("originalTotal").asInt()).isEqualTo(5);
        assertThat(current.get("rawNumerator").asInt()).isEqualTo(1);
        assertThat(current.get("rawDenominator").asInt()).isEqualTo(5);
        assertThat(current.get("rawCompletionRatePercent").asDouble()).isEqualTo(20.0);
        // 有效分母 = 5 - 1 取消 - 1 跳过 = 3；分子仍只有 1 个正式完成
        assertThat(current.get("effectiveDenominator").asInt()).isEqualTo(3);
        assertThat(current.get("effectiveNumerator").asInt()).isEqualTo(1);
        assertThat(current.get("effectiveCompletionRatePercent").asDouble()).isEqualTo(33.33);
        assertThat(current.get("effectiveRateDisplay").asText()).isEqualTo("33.33%");
        assertThat(current.get("statusCounts").get("已完成").asInt()).isEqualTo(2);
        assertThat(current.get("statusCounts").get("已取消").asInt()).isEqualTo(1);
        assertThat(current.get("statusCounts").get("已跳过").asInt()).isEqualTo(1);
        assertThat(current.get("statusCounts").get("待开始").asInt()).isEqualTo(1);
        assertThat(current.get("markerCounts").get("阶段性完成").asInt()).isEqualTo(1);
        assertThat(current.get("partiallyCompleted").asInt()).isEqualTo(1);

        // AC-171：历史统计按 asOf 回放，不受之后状态变更影响
        JsonNode beforeProgress = body(apiGet("/api/v1/planning/plans/" + planRef + "/completion?asOf="
                + asOfBeforeProgress));
        assertThat(beforeProgress.get("historyReplay").asBoolean()).isTrue();
        assertThat(beforeProgress.get("rawNumerator").asInt()).isZero();
        assertThat(beforeProgress.get("effectiveDenominator").asInt()).isEqualTo(5);
        JsonNode midProgress = body(apiGet("/api/v1/planning/plans/" + planRef + "/completion?asOf="
                + asOfAfterFirstCompletion));
        assertThat(midProgress.get("rawNumerator").asInt()).isEqualTo(1);
        assertThat(midProgress.get("effectiveDenominator").asInt()).isEqualTo(5);
        assertThat(midProgress.get("statusCounts").get("已取消").asInt()).isZero();
        // 历史任务状态变更记录完整保留
        assertThat(countRows("task_status_history")).isGreaterThanOrEqualTo(5 + 4);
        assertThat(querySingle("SELECT COUNT(*) FROM learning_plan_version")).isEqualTo("1");
    }

    @Test
    void zeroEffectiveTasksShowsNoEffectiveTasksInsteadOfHundredPercent() throws Exception {
        String branchRef = createBranch("全取消分支");
        insertAssignedPoint(branchRef, "唯一知识点", "有效", 30);
        JsonNode draft = generatePlan(branchRef, List.of(), 60, LocalDate.of(2026, 12, 20), null);
        JsonNode active = confirmPlan(draft.get("id").asText());
        String taskRef = allTasks(active).get(0).get("id").asText();
        patchTaskStatus(taskRef, "已取消", null, "取消唯一任务");
        JsonNode completion = body(apiGet("/api/v1/planning/plans/" + active.get("id").asText() + "/completion"));
        assertThat(completion.get("originalTotal").asInt()).isEqualTo(1);
        assertThat(completion.get("rawDenominator").asInt()).isEqualTo(1);
        assertThat(completion.get("rawCompletionRatePercent").asDouble()).isEqualTo(0.0);
        assertThat(completion.get("effectiveDenominator").asInt()).isZero();
        assertThat(completion.get("effectiveNumerator").asInt()).isZero();
        assertThat(completion.get("effectiveCompletionRatePercent").isNull()).isTrue();
        assertThat(completion.get("effectiveRateDisplay").asText()).isEqualTo("暂无有效任务");
        assertThat(completion.get("effectiveRateDisplay").asText()).isNotEqualTo("100.00%");
    }

    @Test
    void dailyStudyRecordDetectsContradictionAndRecordsContent() throws Exception {
        // AC-19/20：勾选完成与自由输入同时记录；未勾选但内容表明已学完时提示等待裁决，裁决前不改状态
        String branchRef = createBranch("学习记录分支");
        insertAssignedPoint(branchRef, "矩阵", "有效", 30);
        insertAssignedPoint(branchRef, "向量", "有效", 30);
        JsonNode draft = generatePlan(branchRef, List.of(), 60, LocalDate.of(2026, 12, 20), null);
        JsonNode active = confirmPlan(draft.get("id").asText());
        List<JsonNode> tasks = allTasks(active);
        String firstTask = tasks.get(0).get("id").asText();
        String secondTask = tasks.get(1).get("id").asText();

        // AC-19：勾选完成并输入今日学习内容 → 同时记录状态与自由输入内容
        MvcResult firstRecord = apiPost("/api/v1/planning/tasks/" + firstTask + "/daily-record",
                Map.of("completed", true, "studyContent", "今天理解了矩阵乘法的计算步骤并完成例题"));
        assertThat(firstRecord.getResponse().getStatus()).isEqualTo(200);
        JsonNode firstResult = body(firstRecord);
        assertThat(firstResult.get("recorded").asBoolean()).isTrue();
        assertThat(firstResult.get("taskStatus").asText()).isEqualTo("已完成");
        assertThat(firstResult.get("studyContent").asText()).contains("矩阵乘法");
        assertThat(querySingle("SELECT task_status FROM learning_task WHERE public_id = UNHEX('"
                + hexUuid(firstTask) + "')")).isEqualTo("已完成");
        assertThat(querySingle("SELECT reason FROM task_status_history WHERE learning_task_id = "
                + "(SELECT id FROM learning_task WHERE public_id = UNHEX('" + hexUuid(firstTask) + "')) "
                + "ORDER BY id DESC LIMIT 1")).contains("今天理解了矩阵乘法");

        // AC-20：未勾选但内容表明已学完 → 返回等待裁决，不修改任何状态
        long historyBefore = countRows("task_status_history");
        MvcResult contradiction = apiPost("/api/v1/planning/tasks/" + secondTask + "/daily-record",
                Map.of("completed", false, "studyContent", "这一节我已经学完了，例题都看懂了"));
        assertThat(contradiction.getResponse().getStatus()).isEqualTo(200);
        JsonNode contradictionBody = body(contradiction);
        assertThat(contradictionBody.get("contradictionDetected").asBoolean()).isTrue();
        assertThat(contradictionBody.get("requiresDecision").asBoolean()).isTrue();
        assertThat(contradictionBody.get("awaitingDecision").asBoolean()).isTrue();
        assertThat(contradictionBody.get("recorded").asBoolean()).isFalse();
        assertThat(contradictionBody.get("message").asText()).contains("裁决");
        assertThat(querySingle("SELECT task_status FROM learning_task WHERE public_id = UNHEX('"
                + hexUuid(secondTask) + "')")).isEqualTo("待开始");
        assertThat(countRows("task_status_history")).isEqualTo(historyBefore);

        // 裁决：保留未完成 → 记录内容但状态不变
        JsonNode keep = body(apiPost("/api/v1/planning/tasks/" + secondTask + "/daily-record",
                Map.of("completed", false, "studyContent", "这一节我已经学完了", "contradictionDecision",
                        "keep_uncompleted")));
        assertThat(keep.get("recorded").asBoolean()).isTrue();
        assertThat(keep.get("taskStatus").asText()).isEqualTo("待开始");
        assertThat(querySingle("SELECT task_status FROM learning_task WHERE public_id = UNHEX('"
                + hexUuid(secondTask) + "')")).isEqualTo("待开始");

        // 裁决：确认完成 → 更新为已完成并记录历史
        JsonNode mark = body(apiPost("/api/v1/planning/tasks/" + secondTask + "/daily-record",
                Map.of("completed", false, "studyContent", "这一节我已经学完了", "contradictionDecision",
                        "mark_completed")));
        assertThat(mark.get("recorded").asBoolean()).isTrue();
        assertThat(mark.get("taskStatus").asText()).isEqualTo("已完成");

        // 实际学习时长记录与更正保留原值
        MvcResult timeRecord = apiPost("/api/v1/planning/tasks/" + firstTask + "/time-records",
                Map.of("startedAt", "2026-12-20T01:00:00Z", "endedAt", "2026-12-20T01:40:00Z",
                        "actualDurationSeconds", 2400, "note", "首次记录"));
        assertThat(timeRecord.getResponse().getStatus()).isEqualTo(201);
        String recordRef = body(timeRecord).get("id").asText();
        MvcResult corrected = apiPost("/api/v1/planning/time-records/" + recordRef + "/correction",
                Map.of("actualDurationSeconds", 2700, "reason", "补记暂停外时间"));
        assertThat(corrected.getResponse().getStatus()).isEqualTo(201);
        assertThat(body(corrected).get("actualDurationSeconds").asInt()).isEqualTo(2700);
        assertThat(body(corrected).get("recordStatus").asText()).isEqualTo("correction");
        assertThat(countRows("learning_time_record")).isEqualTo(2);
        assertThat(querySingle("SELECT actual_duration_seconds FROM learning_time_record WHERE id = "
                + "(SELECT MIN(id) FROM learning_time_record)")).isEqualTo("2400");
    }

    @Test
    void manualAdjustmentAndProposalDecisionsProtectActivePlan() throws Exception {
        // AC-21/22/39/40：确认/拒绝/暂缓提议；拒绝不改 active；手动调整不被过期提议静默覆盖
        String branchRef = createBranch("提议分支");
        insertAssignedPoint(branchRef, "极限", "有效", 30);
        insertAssignedPoint(branchRef, "导数", "有效", 30);
        LocalDate start = LocalDate.of(2026, 12, 20);
        JsonNode draft = generatePlan(branchRef, List.of(), 60, start, null);
        JsonNode activeV1 = confirmPlan(draft.get("id").asText());
        String v1Ref = activeV1.get("id").asText();
        assertThat(activeV1.get("versionNumber").asInt()).isEqualTo(1);

        // 手动调整总天数：创建新 active 版本并保留原版本为 superseded
        JsonNode v2 = body(apiPost("/api/v1/planning/plans/" + v1Ref + "/adjust",
                Map.of("totalDays", 2, "reason", "用户手动调整到两天")));
        assertThat(v2.get("status").asText()).isEqualTo("active");
        assertThat(v2.get("versionNumber").asInt()).isEqualTo(2);
        assertThat(v2.get("parentPlanRef").asText()).isEqualTo(v1Ref);
        assertThat(v2.get("generationBasis").get("source").asText()).isEqualTo("manual_adjustment");
        String v2Ref = v2.get("id").asText();
        assertThat(querySingle("SELECT status FROM learning_plan_version WHERE public_id = UNHEX('"
                + hexUuid(v1Ref) + "')")).isEqualTo("superseded");
        assertThat(querySingle("SELECT COUNT(*) FROM learning_plan_version WHERE status = 'active'")).isEqualTo("1");

        // 生成重排提议：确认前不改变 active
        MvcResult proposalResult = apiPost("/api/v1/planning/proposals",
                Map.of("reason", "基于今日学习记录重排剩余任务", "fromDate", start.toString()));
        assertThat(proposalResult.getResponse().getStatus()).isEqualTo(201);
        JsonNode proposal = body(proposalResult);
        assertThat(proposal.get("status").asText()).isEqualTo("pending");
        assertThat(proposal.get("currentPlanVersionRef").asText()).isEqualTo(v2Ref);
        assertThat(proposal.get("diffSnapshot").has("movedTasks")).isTrue();
        assertThat(body(apiGet("/api/v1/planning/plans/current")).get("id").asText()).isEqualTo(v2Ref);

        // 拒绝：计划保持不变，提议记录为已拒绝
        JsonNode rejected = body(apiPost("/api/v1/planning/proposals/" + proposal.get("id").asText() + "/decision",
                Map.of("decision", "reject", "reason", "暂不调整")));
        assertThat(rejected.get("decision").asText()).isEqualTo("reject");
        assertThat(rejected.get("activePlanChanged").asBoolean()).isFalse();
        assertThat(rejected.get("proposal").get("status").asText()).isEqualTo("rejected");
        assertThat(body(apiGet("/api/v1/planning/plans/current")).get("id").asText()).isEqualTo(v2Ref);
        // 已处理提议不可重复裁决
        assertThat(apiPost("/api/v1/planning/proposals/" + proposal.get("id").asText() + "/decision",
                Map.of("decision", "accept", "reason", "重复裁决")).getResponse().getStatus()).isEqualTo(409);

        // 暂缓：计划保持不变
        JsonNode deferredProposal = body(apiPost("/api/v1/planning/proposals",
                Map.of("reason", "再次生成提议", "fromDate", start.toString())));
        JsonNode deferred = body(apiPost("/api/v1/planning/proposals/" + deferredProposal.get("id").asText()
                + "/decision", Map.of("decision", "defer", "reason", "稍后处理")));
        assertThat(deferred.get("proposal").get("status").asText()).isEqualTo("deferred");
        assertThat(deferred.get("activePlanChanged").asBoolean()).isFalse();
        assertThat(body(apiGet("/api/v1/planning/plans/current")).get("id").asText()).isEqualTo(v2Ref);

        // 确认：创建新的正式版本并保留旧版本
        JsonNode acceptedProposal = body(apiPost("/api/v1/planning/proposals",
                Map.of("reason", "按提议重排", "fromDate", start.toString())));
        JsonNode accepted = body(apiPost("/api/v1/planning/proposals/" + acceptedProposal.get("id").asText()
                + "/decision", Map.of("decision", "accept", "reason", "同意重排")));
        assertThat(accepted.get("activePlanChanged").asBoolean()).isTrue();
        String v3Ref = accepted.get("activePlanVersionRef").asText();
        assertThat(v3Ref).isNotEqualTo(v2Ref);
        JsonNode v3 = body(apiGet("/api/v1/planning/plans/" + v3Ref));
        assertThat(v3.get("status").asText()).isEqualTo("active");
        assertThat(v3.get("versionNumber").asInt()).isEqualTo(3);
        assertThat(v3.get("adaptationProposalRef").asText()).isEqualTo(acceptedProposal.get("id").asText());
        assertThat(v3.get("parentPlanRef").asText()).isEqualTo(v2Ref);
        assertThat(querySingle("SELECT status FROM learning_plan_version WHERE public_id = UNHEX('"
                + hexUuid(v2Ref) + "')")).isEqualTo("superseded");
        assertThat(querySingle("SELECT COUNT(*) FROM learning_plan_version WHERE status = 'active'")).isEqualTo("1");

        // AC-22：系统随后提出重排提议后用户手动调整 → 过期提议不得覆盖用户手动调整
        JsonNode staleProposal = body(apiPost("/api/v1/planning/proposals",
                Map.of("reason", "手动调整前的旧提议", "fromDate", start.toString())));
        JsonNode v4 = body(apiPost("/api/v1/planning/plans/" + v3Ref + "/adjust",
                Map.of("totalDays", 3, "reason", "用户随后手动调整到三天")));
        assertThat(v4.get("status").asText()).isEqualTo("active");
        String v4Ref = v4.get("id").asText();
        MvcResult staleAccept = apiPost("/api/v1/planning/proposals/" + staleProposal.get("id").asText()
                + "/decision", Map.of("decision", "accept", "reason", "尝试应用旧提议"));
        assertThat(staleAccept.getResponse().getStatus()).isEqualTo(409);
        // 当前有效计划仍是用户手动调整后的版本，未被静默覆盖
        JsonNode current = body(apiGet("/api/v1/planning/plans/current"));
        assertThat(current.get("id").asText()).isEqualTo(v4Ref);
        assertThat(current.get("totalDays").asInt()).isEqualTo(3);
        assertThat(current.get("generationBasis").get("source").asText()).isEqualTo("manual_adjustment");
        assertThat(current.get("generationBasis").get("reason").asText()).isEqualTo("用户随后手动调整到三天");
        // 调整提议历史记录保留
        assertThat(body(apiGet("/api/v1/planning/proposals")).size()).isGreaterThanOrEqualTo(4);
    }

    @Test
    void todoListAndGoalsAndModeExplanation() throws Exception {
        // TodoList 归属学习计划中心；目标编辑留痕；任务主模式解释可追溯
        String branchRef = createBranch("Todo分支");
        String pointA = insertAssignedPoint(branchRef, "知识点A", "有效", 30);
        String pointB = insertAssignedPoint(branchRef, "知识点B", "有效", 30);

        MvcResult goal = apiPost("/api/v1/planning/goals", Map.of("goalName", "目标一", "userPriority", 5,
                "links", List.of(Map.of("pointId", pointA, "targetLevel", "掌握"))));
        assertThat(goal.getResponse().getStatus()).isEqualTo(201);
        String goalRef = body(goal).get("id").asText();
        assertThat(body(apiGet("/api/v1/planning/goals")).size()).isEqualTo(1);
        MvcResult patched = apiPatch("/api/v1/planning/goals/" + goalRef,
                Map.of("goalName", "目标一（修订）", "userPriority", 8, "reason", "提高优先级"));
        assertThat(patched.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(patched).get("goalName").asText()).isEqualTo("目标一（修订）");
        assertThat(countRows("learning_goal_history")).isEqualTo(2);
        // 非法目标层级与缺少原因均显式 422
        assertThat(apiPost("/api/v1/planning/goals", Map.of("goalName", "坏目标",
                "links", List.of(Map.of("pointId", pointB, "targetLevel", "随便")))).getResponse().getStatus())
                .isEqualTo(422);
        assertThat(apiPatch("/api/v1/planning/goals/" + goalRef, Map.of("goalName", "无原因修改"))
                .getResponse().getStatus()).isEqualTo(422);

        LocalDate yesterday = LocalDate.now().minusDays(1);
        JsonNode draft = generatePlan(branchRef, List.of(goalRef), 30, yesterday, null);
        JsonNode active = confirmPlan(draft.get("id").asText());
        List<JsonNode> tasks = allTasks(active);
        assertThat(tasks).hasSize(2);
        String overdueTask = tasks.get(0).get("id").asText();
        String todayTask = tasks.get(1).get("id").asText();

        JsonNode todo = body(apiGet("/api/v1/planning/todo"));
        assertThat(todo.get("planVersionRef").asText()).isEqualTo(active.get("id").asText());
        assertThat(todo.get("tasks").size()).isEqualTo(1);
        assertThat(todo.get("overdueTasks").size()).isEqualTo(1);
        assertThat(todo.get("overdueTasks").get(0).get("id").asText()).isEqualTo(overdueTask);
        assertThat(todo.get("tasks").get(0).get("id").asText()).isEqualTo(todayTask);

        JsonNode explanation = body(apiGet("/api/v1/planning/tasks/" + todayTask + "/mode-explanation"));
        assertThat(explanation.get("primaryMode").asText()).isEqualTo("新知识学习");
        assertThat(explanation.get("reason").asText()).contains("新知识学习");
        assertThat(explanation.get("sourceRefs").size()).isEqualTo(1);
        assertThat(explanation.get("basis").get("planVersionRef").asText()).isEqualTo(active.get("id").asText());
        // 内容单元开放清单查询（无记录时返回空列表，不伪造放行）
        JsonNode access = body(apiGet("/api/v1/planning/tasks/" + todayTask + "/content-access"));
        assertThat(access.get("records").size()).isZero();
    }
}
