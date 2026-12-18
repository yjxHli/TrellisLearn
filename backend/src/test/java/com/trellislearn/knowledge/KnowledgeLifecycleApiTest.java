package com.trellislearn.knowledge;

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

/**
 * T122/T123：AC-172～AC-177 基础生命周期治理与依赖待复核（D-M1-03 方案 1）。
 */
class KnowledgeLifecycleApiTest extends AuthenticatedApiTestBase {

    private String createBranch(String name) throws Exception {
        MvcResult result = apiPost("/api/v1/knowledge/branches", Map.of("branchName", name));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return body(result).get("id").asText();
    }

    private JsonNode generatePlan(String branchRef) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("branchId", branchRef);
        payload.put("goalRefs", List.of());
        payload.put("dailyBudgetMinutes", 30);
        payload.put("startDate", LocalDate.of(2026, 12, 20).toString());
        return body(apiPost("/api/v1/planning/plans/generate", payload));
    }

    private List<String> taskPointRefs(JsonNode plan) {
        List<String> refs = new ArrayList<>();
        for (JsonNode day : plan.get("days")) {
            for (JsonNode task : day.get("tasks")) {
                refs.add(task.get("knowledgePointRef").asText());
            }
        }
        return refs;
    }

    private void insertVersionAndAssessment(String pointRef, String title) throws Exception {
        long pointId = pointInternalId(pointRef);
        long versionId = insertAndReturnKey("INSERT INTO knowledge_version (public_id, knowledge_point_id, "
                + "version_number, content_snapshot, change_summary, created_at) VALUES (UNHEX(REPLACE(UUID(),'-','')), "
                + pointId + ", 1, JSON_OBJECT('text','" + title + "内容'), '初始版本', UTC_TIMESTAMP(6))");
        executeSql("INSERT INTO assessment_record (public_id, knowledge_point_id, knowledge_version_id, mastery_value, "
                + "assessment_status, confidence_value, confidence_status, evidence_coverage, calculation_basis, "
                + "assessed_at, created_at) VALUES (UNHEX(REPLACE(UUID(),'-','')), " + pointId + ", " + versionId
                + ", 80.00, '已评估', 70.00, '已评估', JSON_OBJECT('covered', 1), JSON_OBJECT('basis', 'test'), "
                + "UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))");
    }

    @Test
    void archiveDeprecateRestoreDependencyReviewAndHistoryPreservation() throws Exception {
        String branchRef = createBranch("生命周期分支");
        String pA = insertAssignedPoint(branchRef, "知识点A", "有效", 30);
        String pB = insertAssignedPoint(branchRef, "知识点B", "有效", 30);
        String pC = insertAssignedPoint(branchRef, "知识点C", "有效", 30);
        // 下游有效依赖 A -> B
        Map<String, Object> depPayload = new LinkedHashMap<>();
        depPayload.put("prerequisitePointId", pA);
        depPayload.put("dependentPointId", pB);
        depPayload.put("kind", "hard");
        depPayload.put("rationale", "A 是 B 的前置");
        depPayload.put("reason", "创建前置依赖");
        MvcResult depCreated = apiPost("/api/v1/knowledge/dependencies", depPayload);
        assertThat(depCreated.getResponse().getStatus()).isEqualTo(201);
        // 激活计划（A/B/C），并准备历史版本/评估/任务记录
        JsonNode plan = generatePlan(branchRef);
        String planRef = plan.get("id").asText();
        assertThat(apiPost("/api/v1/planning/plans/" + planRef + "/confirm", Map.of()).getResponse().getStatus())
                .isEqualTo(200);
        insertVersionAndAssessment(pA, "知识点A");
        int versionsBefore = countRows("knowledge_version");
        int assessmentsBefore = countRows("assessment_record");
        int tasksBefore = countRows("learning_task");
        int historyBefore = countRows("task_status_history");

        // 缺少确认 → 422；正常归档 A
        assertThat(apiPost("/api/v1/knowledge/points/" + pA + "/lifecycle/archive",
                Map.of("reason", "暂时归档")).getResponse().getStatus()).isEqualTo(422);
        MvcResult archived = apiPost("/api/v1/knowledge/points/" + pA + "/lifecycle/archive",
                Map.of("reason", "暂时归档", "confirmed", true));
        assertThat(archived.getResponse().getStatus()).isEqualTo(200);
        JsonNode archiveBody = body(archived);
        assertThat(archiveBody.get("lifecycleStatus").asText()).isEqualTo("已归档");
        assertThat(archiveBody.get("triggeredReviews").size()).isEqualTo(1);
        assertThat(archiveBody.get("triggeredReviews").get(0).get("pointRef").asText()).isEqualTo(pB);
        assertThat(archiveBody.get("auditEventRef").asText()).isNotBlank();
        // AC-172/176：状态与历史保留，不自动删除已有版本/评估/学习记录
        assertThat(querySingle("SELECT lifecycle_status FROM knowledge_point WHERE public_id = UNHEX(REPLACE('"
                + pA + "','-',''))")).isEqualTo("已归档");
        assertThat(countRows("knowledge_version")).isEqualTo(versionsBefore);
        assertThat(countRows("assessment_record")).isEqualTo(assessmentsBefore);
        assertThat(countRows("learning_task")).isEqualTo(tasksBefore);
        assertThat(countRows("task_status_history")).isEqualTo(historyBefore);
        // AC-177：存在下游有效依赖 → 触发依赖待复核；不得静默解除/转移/虚构替代
        assertThat(querySingle("SELECT COUNT(*) FROM dependency_review WHERE status = 'pending'")).isEqualTo("1");
        assertThat(querySingle("SELECT dependency_review_status FROM knowledge_point WHERE public_id = "
                + "UNHEX(REPLACE('" + pB + "','-',''))")).isEqualTo("pending");
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_dependency WHERE status = 'active' "
                + "AND prerequisite_knowledge_point_id = (SELECT id FROM knowledge_point WHERE public_id = "
                + "UNHEX(REPLACE('" + pA + "','-',''))) AND dependent_knowledge_point_id = "
                + "(SELECT id FROM knowledge_point WHERE public_id = UNHEX(REPLACE('" + pB + "','-','')))"))
                .isEqualTo("1");
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_dependency")).isEqualTo("1");
        // 原 active 计划不被静默修改
        JsonNode currentPlan = body(apiGet("/api/v1/planning/plans/current"));
        assertThat(taskPointRefs(currentPlan)).containsExactlyInAnyOrder(pA, pB, pC);
        // 新计划排除已归档 A 与处于依赖待复核的 B，仅包含 C
        JsonNode newPlan = generatePlan(branchRef);
        assertThat(taskPointRefs(newPlan)).containsExactly(pC);
        // 重复归档 → 409
        assertThat(apiPost("/api/v1/knowledge/points/" + pA + "/lifecycle/archive",
                Map.of("reason", "重复归档", "confirmed", true)).getResponse().getStatus()).isEqualTo(409);

        // 依赖复核查询与处理：resolve 后 B 标记更新为 resolved，但依赖边未被静默解除
        JsonNode reviews = body(apiGet("/api/v1/knowledge/dependency-reviews?status=pending"));
        assertThat(reviews.size()).isEqualTo(1);
        String reviewId = reviews.get(0).get("id").asText();
        MvcResult resolved = apiPost("/api/v1/knowledge/dependency-reviews/" + reviewId + "/decision",
                Map.of("decision", "resolve", "resolution", "已确认前置归档影响并保留原依赖", "reason", "人工复核完成"));
        assertThat(resolved.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(resolved).get("status").asText()).isEqualTo("resolved");
        assertThat(querySingle("SELECT dependency_review_status FROM knowledge_point WHERE public_id = "
                + "UNHEX(REPLACE('" + pB + "','-',''))")).isEqualTo("resolved");
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_dependency WHERE status = 'active'")).isEqualTo("1");
        // 重复处理 → 409
        assertThat(apiPost("/api/v1/knowledge/dependency-reviews/" + reviewId + "/decision",
                Map.of("decision", "dismiss", "reason", "重复处理")).getResponse().getStatus()).isEqualTo(409);
        assertThat(taskPointRefs(generatePlan(branchRef))).containsExactlyInAnyOrder(pB, pC);

        // AC-174：已归档恢复必须经过审核 + 用户确认；缺少 reviewNote/确认 → 422
        assertThat(apiPost("/api/v1/knowledge/points/" + pA + "/lifecycle/restore",
                Map.of("reason", "恢复", "confirmed", true)).getResponse().getStatus()).isEqualTo(422);
        assertThat(apiPost("/api/v1/knowledge/points/" + pA + "/lifecycle/restore",
                Map.of("reason", "恢复", "reviewNote", "内容仍有效", "confirmed", false)).getResponse().getStatus())
                .isEqualTo(422);
        MvcResult restored = apiPost("/api/v1/knowledge/points/" + pA + "/lifecycle/restore",
                Map.of("reason", "恢复使用", "reviewNote", "审核确认内容仍有效", "confirmed", true));
        assertThat(restored.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(restored).get("lifecycleStatus").asText()).isEqualTo("有效");
        assertThat(taskPointRefs(generatePlan(branchRef))).containsExactlyInAnyOrder(pA, pB, pC);
        // 历史记录保留状态变更原因、操作来源、操作者与审核说明
        JsonNode history = body(apiGet("/api/v1/knowledge/points/" + pA + "/lifecycle-history"));
        assertThat(history.toString()).contains("archive").contains("restore")
                .contains("暂时归档").contains("审核确认内容仍有效").contains("owner");
        // 对有效状态直接 restore → 409
        assertThat(apiPost("/api/v1/knowledge/points/" + pA + "/lifecycle/restore",
                Map.of("reason", "无效恢复", "reviewNote", "无需恢复", "confirmed", true)).getResponse().getStatus())
                .isEqualTo(409);

        // AC-173/175：废弃后不进入新计划；重新启用必须重新审核内容并经用户确认，不得自动恢复
        String branchD = createBranch("废弃分支");
        String pD = insertAssignedPoint(branchD, "知识点D", "有效", 30);
        MvcResult deprecated = apiPost("/api/v1/knowledge/points/" + pD + "/lifecycle/deprecate",
                Map.of("reason", "内容已过时", "confirmed", true));
        assertThat(deprecated.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(deprecated).get("lifecycleStatus").asText()).isEqualTo("已废弃");
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_point WHERE public_id = UNHEX(REPLACE('" + pD
                + "','-','')) AND lifecycle_status = '已废弃'")).isEqualTo("1");
        assertThat(apiPost("/api/v1/planning/plans/generate", Map.of("branchId", branchD,
                "goalRefs", List.of(), "dailyBudgetMinutes", 30, "startDate", "2026-12-20"))
                .getResponse().getStatus()).isEqualTo(422);
        assertThat(apiPost("/api/v1/knowledge/points/" + pD + "/lifecycle/restore",
                Map.of("reason", "重新启用", "reviewNote", "重新审核内容通过", "confirmed", true))
                .getResponse().getStatus()).isEqualTo(200);
        assertThat(querySingle("SELECT lifecycle_status FROM knowledge_point WHERE public_id = UNHEX(REPLACE('"
                + pD + "','-',''))")).isEqualTo("有效");
    }
}
