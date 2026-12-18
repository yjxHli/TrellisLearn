package com.trellislearn.workspace;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.support.AuthenticatedApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * T028/T029：学习工作台聚合与七个独立导航入口 API 测试（AC-193～AC-199、AC-201）。
 */
class WorkspaceApiTest extends AuthenticatedApiTestBase {

    private String createBranch(String name) throws Exception {
        MvcResult result = apiPost("/api/v1/knowledge/branches", Map.of("branchName", name));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return body(result).get("id").asText();
    }

    private List<String> navigationCodes(JsonNode summary) {
        List<String> codes = new ArrayList<>();
        for (JsonNode entry : summary.get("navigation")) {
            codes.add(entry.get("code").asText());
        }
        return codes;
    }

    @Test
    void workspaceSummaryRequiresAuthentication() throws Exception {
        // AC-185：所有业务访问入口必须经过身份认证
        int status = mockMvc.perform(get("/api/v1/workspace/summary")).andReturn().getResponse().getStatus();
        assertThat(status).isEqualTo(401);
    }

    @Test
    void emptyWorkspaceShowsSevenIndependentEntriesAndInitializationGuidance() throws Exception {
        // AC-193/194/195/197/199/201：六个一级业务入口 + 独立系统配置入口；工作台独立首页；TodoList 不单独成入口；
        // 空数据时给出初始化引导
        JsonNode summary = body(apiGet("/api/v1/workspace/summary?date=2026-12-20"));
        JsonNode navigation = summary.get("navigation");
        assertThat(navigation.size()).isEqualTo(7);
        long businessCount = 0;
        int settingsCount = 0;
        boolean hasDefaultHome = false;
        for (JsonNode entry : navigation) {
            if ("business".equals(entry.get("entryType").asText())) {
                businessCount++;
            }
            if ("settings".equals(entry.get("entryType").asText())) {
                settingsCount++;
            }
            if (entry.get("defaultHome").asBoolean()) {
                hasDefaultHome = true;
                assertThat(entry.get("code").asText()).isEqualTo("workspace");
                assertThat(entry.get("route").asText()).isEqualTo("/");
            }
        }
        assertThat(businessCount).isEqualTo(6);
        assertThat(settingsCount).isEqualTo(1);
        assertThat(hasDefaultHome).isTrue();
        // 六个一级业务入口职责边界与名称
        assertThat(navigationCodes(summary)).containsExactly("workspace", "material", "knowledge", "planning",
                "assessment", "analytics", "settings");
        // AC-197：TodoList 不得单独增加一级导航入口
        assertThat(summary.get("navigation").toString()).doesNotContain("todo").doesNotContain("Todo");
        // AC-196/资料中心独立一级业务入口
        assertThat(summary.get("navigation").toString()).contains("资料中心");
        // AC-201：快捷入口包含知识库、计划、图谱、统计、资料、设置
        JsonNode quickEntries = summary.get("quickEntries");
        assertThat(quickEntries.size()).isEqualTo(6);
        assertThat(quickEntries.toString()).contains("/knowledge").contains("/planning").contains("/knowledge/graph")
                .contains("/analytics").contains("/material").contains("/settings");
        // AC-201：空数据提供初始化引导
        assertThat(summary.get("emptyState").asBoolean()).isTrue();
        assertThat(summary.get("initializationGuidance").size()).isGreaterThanOrEqualTo(3);
        assertThat(summary.get("initializationGuidance").toString()).contains("/material").contains("/knowledge")
                .contains("/planning");
        assertThat(summary.get("todayTasks").size()).isZero();
        assertThat(summary.get("reviews").size()).isZero();
        assertThat(summary.get("recentRecords").size()).isZero();
        assertThat(summary.get("progress").isNull()).isTrue();
        // 默认模块顺序与显示
        assertThat(summary.get("sections").size()).isEqualTo(5);
        assertThat(summary.get("sections").get(0).get("moduleCode").asText()).isEqualTo("today_tasks");
        assertThat(summary.get("sections").get(0).get("visible").asBoolean()).isTrue();
    }

    @Test
    void summaryAggregatesReadOnlyAndSectionPreferencesAdjustOrderAndVisibility() throws Exception {
        // AC-198/201：工作台只读聚合今日任务、待复习、待处理事项、学习进度、最近学习记录；模块可配置
        String branchRef = createBranch("工作台分支");
        String pointA = insertAssignedPoint(branchRef, "知识点A", "有效", 30);
        String pointB = insertAssignedPoint(branchRef, "知识点B", "有效", 30);
        insertDependencyRow(pointA, pointB, "hard", "pending", "L1");
        LocalDate day = LocalDate.of(2026, 12, 20);

        MvcResult goal = apiPost("/api/v1/planning/goals", Map.of("goalName", "工作台目标", "userPriority", 3));
        assertThat(goal.getResponse().getStatus()).isEqualTo(201);
        MvcResult generate = apiPost("/api/v1/planning/plans/generate",
                Map.of("branchId", branchRef, "dailyBudgetMinutes", 60, "startDate", day.toString()));
        assertThat(generate.getResponse().getStatus()).isEqualTo(201);
        String planRef = body(generate).get("id").asText();
        JsonNode active = body(apiPost("/api/v1/planning/plans/" + planRef + "/confirm", Map.of()));
        List<JsonNode> tasks = new ArrayList<>();
        for (JsonNode dayNode : active.get("days")) {
            for (JsonNode task : dayNode.get("tasks")) {
                tasks.add(task);
            }
        }
        String taskRef = tasks.get(0).get("id").asText();
        // 任务状态变更产生最近学习记录
        assertThat(apiPatch("/api/v1/planning/tasks/" + taskRef + "/status",
                Map.of("taskStatus", "进行中", "reason", "开始学习")).getResponse().getStatus()).isEqualTo(200);
        // 将一项今日任务标记为周期复习以验证待复习聚合（只读汇总，不新增复习数据）
        executeSql("UPDATE learning_task SET primary_mode = '周期复习' WHERE public_id = UNHEX('"
                + hexUuid(taskRef) + "')");
        // 生成待处理计划提议
        MvcResult proposal = apiPost("/api/v1/planning/proposals",
                Map.of("reason", "生成待处理提议", "fromDate", day.toString()));
        assertThat(proposal.getResponse().getStatus()).isEqualTo(201);

        long taskCountBefore = countRows("learning_task");
        long planCountBefore = countRows("learning_plan_version");
        long historyCountBefore = countRows("task_status_history");
        long masteryCountBefore = countRows("knowledge_mastery");

        JsonNode summary = body(apiGet("/api/v1/workspace/summary?date=" + day));
        // 今日任务
        assertThat(summary.get("todayTasks").size()).isEqualTo(2);
        assertThat(summary.get("todayTasks").toString()).contains("知识点A").contains("知识点B");
        // 待复习
        assertThat(summary.get("reviews").size()).isEqualTo(1);
        assertThat(summary.get("reviews").get(0).get("primaryMode").asText()).isEqualTo("周期复习");
        // 待处理事项聚合：待确认依赖、待处理计划提议
        assertThat(summary.get("pendingItems").toString()).contains("dependency_review").contains("plan_proposal");
        // 学习进度聚合（双完成率）
        JsonNode progress = summary.get("progress");
        assertThat(progress.isNull()).isFalse();
        assertThat(progress.get("originalTotal").asInt()).isEqualTo(2);
        assertThat(progress.get("rawDenominator").asInt()).isEqualTo(2);
        assertThat(progress.get("effectiveRateDisplay").asText()).isNotBlank();
        // 最近学习记录
        assertThat(summary.get("recentRecords").size()).isGreaterThanOrEqualTo(1);
        assertThat(summary.get("recentRecords").toString()).contains("开始学习");
        // 有数据后不再显示初始化引导
        assertThat(summary.get("emptyState").asBoolean()).isFalse();
        assertThat(summary.get("initializationGuidance").size()).isZero();

        // AC-198：工作台只聚合展示，不产生独立任务、计划版本、状态历史或掌握度数据
        assertThat(countRows("learning_task")).isEqualTo(taskCountBefore);
        assertThat(countRows("learning_plan_version")).isEqualTo(planCountBefore);
        assertThat(countRows("task_status_history")).isEqualTo(historyCountBefore);
        assertThat(countRows("knowledge_mastery")).isEqualTo(masteryCountBefore);

        // AC-201：模块顺序与显示可调整
        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put("reason", "调整工作台模块顺序与显示");
        updates.put("modules", List.of(
                Map.of("moduleCode", "recent_records", "visible", true, "displayOrder", 1),
                Map.of("moduleCode", "progress", "visible", false, "displayOrder", 2),
                Map.of("moduleCode", "pending", "visible", true, "displayOrder", 3),
                Map.of("moduleCode", "today_tasks", "visible", true, "displayOrder", 4),
                Map.of("moduleCode", "reviews", "visible", true, "displayOrder", 5)));
        MvcResult putResult = apiPut("/api/v1/workspace/sections", updates);
        assertThat(putResult.getResponse().getStatus()).isEqualTo(200);
        JsonNode sections = body(putResult);
        assertThat(sections.size()).isEqualTo(5);
        assertThat(sections.get(0).get("moduleCode").asText()).isEqualTo("recent_records");
        assertThat(sections.get(0).get("displayOrder").asInt()).isEqualTo(1);
        assertThat(sections.get(1).get("moduleCode").asText()).isEqualTo("progress");
        assertThat(sections.get(1).get("visible").asBoolean()).isFalse();
        JsonNode refreshed = body(apiGet("/api/v1/workspace/summary?date=" + day));
        assertThat(refreshed.get("sections").get(0).get("moduleCode").asText()).isEqualTo("recent_records");
        assertThat(refreshed.get("sections").get(1).get("visible").asBoolean()).isFalse();

        // 非法模块与缺少原因显式失败
        assertThat(apiPut("/api/v1/workspace/sections", Map.of("reason", "非法",
                "modules", List.of(Map.of("moduleCode", "unknown_module", "displayOrder", 1))))
                .getResponse().getStatus()).isEqualTo(422);
        assertThat(apiPut("/api/v1/workspace/sections",
                Map.of("modules", List.of(Map.of("moduleCode", "today_tasks", "displayOrder", 1))))
                .getResponse().getStatus()).isEqualTo(422);
    }
}
