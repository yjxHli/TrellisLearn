package com.trellislearn.planning;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.support.AuthenticatedApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ISS-10 / AC-20：未勾选完成但学习内容可能表明已学完时，仅提示并等待用户裁决；裁决前不改任何状态。
 * 关键词启发式仅作提示边界，不宣称语义级理解能力。
 */
class DailyStudyContradictionBoundaryTest extends AuthenticatedApiTestBase {

    private String createActivePlanWithOneTask() throws Exception {
        String branchRef = body(apiPost("/api/v1/knowledge/branches",
                Map.of("branchName", "AC20分支-" + java.util.UUID.randomUUID())))
                .get("id").asText();
        insertAssignedPoint(branchRef, "AC20知识点", "有效", 30);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("branchId", branchRef);
        payload.put("goalRefs", List.of());
        payload.put("dailyBudgetMinutes", 60);
        payload.put("startDate", LocalDate.of(2026, 12, 20).toString());
        String planRef = body(apiPost("/api/v1/planning/plans/generate", payload)).get("id").asText();
        assertThat(apiPost("/api/v1/planning/plans/" + planRef + "/confirm", Map.of()).getResponse().getStatus())
                .isEqualTo(200);
        JsonNode plan = body(apiGet("/api/v1/planning/plans/current"));
        return plan.get("days").get(0).get("tasks").get(0).get("id").asText();
    }

    private JsonNode daily(String taskRef, Boolean completed, String content, String decision) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("completed", completed);
        payload.put("studyContent", content);
        if (decision != null) {
            payload.put("contradictionDecision", decision);
        }
        MvcResult result = apiPost("/api/v1/planning/tasks/" + taskRef + "/daily-record", payload);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        return body(result);
    }

    private String taskStatus(String taskRef) throws Exception {
        return querySingle("SELECT task_status FROM learning_task WHERE public_id = UNHEX(REPLACE('"
                + taskRef + "','-',''))");
    }

    @Test
    void contradictionPromptsWithoutChangingStateAndNegativeBoundariesDoNotMisclassify() throws Exception {
        String taskRef = createActivePlanWithOneTask();
        int historyBefore = countRows("task_status_history");

        // 正向：未勾选 + 表明完成的内容 → 提示等待裁决；不修改状态、不写状态历史
        JsonNode prompted = daily(taskRef, false, "这一节我已经学完了", null);
        assertThat(prompted.get("contradictionDetected").asBoolean()).isTrue();
        assertThat(prompted.get("requiresDecision").asBoolean()).isTrue();
        assertThat(prompted.get("awaitingDecision").asBoolean()).isTrue();
        assertThat(prompted.get("recorded").asBoolean()).isFalse();
        assertThat(taskStatus(taskRef)).isEqualTo("待开始");
        assertThat(countRows("task_status_history")).isEqualTo(historyBefore);

        // 负向/边界：未勾选 + 否定句/未完成描述/空白内容 → 不误判，正常记录且任务状态不变
        for (String content : List.of("今天只学了一点，还有不少内容", "这一节还没看，只看了目录", "", "   ")) {
            JsonNode recorded = daily(taskRef, false, content, null);
            assertThat(recorded.get("contradictionDetected").asBoolean()).isFalse();
            assertThat(recorded.get("awaitingDecision").asBoolean()).isFalse();
            assertThat(recorded.get("recorded").asBoolean()).isTrue();
            assertThat(taskStatus(taskRef)).isEqualTo("待开始");
        }

        // 勾选完成 + 任意内容 → 完成并记录（不触发矛盾）
        JsonNode completed = daily(taskRef, true, "已看完本节内容", null);
        assertThat(completed.get("contradictionDetected").asBoolean()).isFalse();
        assertThat(completed.get("recorded").asBoolean()).isTrue();
        assertThat(completed.get("taskStatus").asText()).isEqualTo("已完成");

        // 新任务：矛盾后用户裁决 keep_uncompleted 保持待开始；mark_completed 才更新为已完成
        String task2 = createActivePlanWithOneTask();
        JsonNode keep = daily(task2, false, "这一节我已经学完了", "keep_uncompleted");
        assertThat(keep.get("recorded").asBoolean()).isTrue();
        assertThat(keep.get("taskStatus").asText()).isEqualTo("待开始");
        assertThat(taskStatus(task2)).isEqualTo("待开始");
        JsonNode mark = daily(task2, false, "这一节我已经学完了", "mark_completed");
        assertThat(mark.get("taskStatus").asText()).isEqualTo("已完成");
        assertThat(taskStatus(task2)).isEqualTo("已完成");
    }
}
