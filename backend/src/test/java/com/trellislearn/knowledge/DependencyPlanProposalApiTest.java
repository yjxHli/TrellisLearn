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
 * T124/T125：D-M1-04 A 类 依赖变化→计划调整提议（spec 8.1.3 / AC-22/AC-23）。
 */
class DependencyPlanProposalApiTest extends AuthenticatedApiTestBase {

    private String createBranch(String name) throws Exception {
        MvcResult result = apiPost("/api/v1/knowledge/branches", Map.of("branchName", name));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return body(result).get("id").asText();
    }

    private String createActivePlan(String branchRef) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("branchId", branchRef);
        payload.put("goalRefs", List.of());
        payload.put("dailyBudgetMinutes", 30);
        payload.put("startDate", LocalDate.of(2026, 12, 20).toString());
        MvcResult generated = apiPost("/api/v1/planning/plans/generate", payload);
        assertThat(generated.getResponse().getStatus()).isEqualTo(201);
        String planRef = body(generated).get("id").asText();
        assertThat(apiPost("/api/v1/planning/plans/" + planRef + "/confirm", Map.of()).getResponse().getStatus())
                .isEqualTo(200);
        return planRef;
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

    private Map<String, Object> dependencyPayload(String prereq, String dep) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("prerequisitePointId", prereq);
        payload.put("dependentPointId", dep);
        payload.put("kind", "hard");
        payload.put("rationale", "测试依赖依据");
        payload.put("reason", "依赖变化触发计划提议");
        return payload;
    }

    @Test
    void dependencyCreateRevokeConfirmGenerateAndRefreshPendingProposalWithoutSilentlyChangingActivePlan()
            throws Exception {
        String branchRef = createBranch("提议分支");
        String pA = insertAssignedPoint(branchRef, "知识点A", "有效", 30);
        String pB = insertAssignedPoint(branchRef, "知识点B", "有效", 30);
        String pC = insertAssignedPoint(branchRef, "知识点C", "有效", 30);
        String planRef = createActivePlan(branchRef);
        JsonNode activeBefore = body(apiGet("/api/v1/planning/plans/current"));
        List<String> activeOrderBefore = taskPointRefs(activeBefore);
        assertThat(activeOrderBefore).containsExactlyInAnyOrder(pA, pB, pC);

        // 创建 active 依赖 C -> A：生成 pending 提议，返回真实 affectedPlanVersionRefs 与 planProposalRef
        MvcResult created = apiPost("/api/v1/knowledge/dependencies", dependencyPayload(pC, pA));
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        JsonNode createdBody = body(created);
        assertThat(createdBody.get("status").asText()).isEqualTo("active");
        JsonNode impact = createdBody.get("impact");
        assertThat(impact.get("affectedPlanVersionRefs").size()).isEqualTo(1);
        assertThat(impact.get("affectedPlanVersionRefs").get(0).asText()).isEqualTo(planRef);
        String proposalRef = impact.get("planProposalRef").asText();
        assertThat(proposalRef).isNotBlank();
        assertThat(querySingle("SELECT COUNT(*) FROM adaptation_proposal WHERE status = 'pending' "
                + "AND JSON_UNQUOTE(JSON_EXTRACT(basis_snapshot, '$.triggerSource')) = 'dependency_change'"))
                .isEqualTo("1");
        JsonNode proposal = body(apiGet("/api/v1/planning/proposals")).get(0);
        assertThat(proposal.get("basisSnapshot").get("triggerSource").asText()).isEqualTo("dependency_change");
        assertThat(proposal.get("reasonSnapshot").get("affectedPointRefs").size()).isGreaterThanOrEqualTo(2);
        // 新提议确实按依赖顺序重排（C 在 A 之前），而 active 计划与旧任务保持不变
        List<String> proposedOrder = new ArrayList<>();
        for (JsonNode task : proposal.get("proposedPlanSnapshot").get("tasks")) {
            proposedOrder.add(task.get("pointRef").asText());
        }
        assertThat(proposedOrder.indexOf(pC)).isLessThan(proposedOrder.indexOf(pA));
        assertThat(taskPointRefs(body(apiGet("/api/v1/planning/plans/current")))).isEqualTo(activeOrderBefore);
        assertThat(body(apiGet("/api/v1/planning/todo?date=2026-12-20")).toString()).isNotEmpty();

        // 撤销依赖：刷新同一 pending 提议（不重复创建），active 计划不变
        MvcResult revoked = apiDelete("/api/v1/knowledge/dependencies/" + createdBody.get("id").asText(),
                Map.of("reason", "撤销依赖"));
        assertThat(revoked.getResponse().getStatus()).isEqualTo(200);
        JsonNode revokeImpact = body(revoked).get("impact");
        assertThat(revokeImpact.get("affectedPlanVersionRefs").get(0).asText()).isEqualTo(planRef);
        assertThat(revokeImpact.get("planProposalRef").asText()).isEqualTo(proposalRef);
        assertThat(querySingle("SELECT COUNT(*) FROM adaptation_proposal WHERE status = 'pending' "
                + "AND JSON_UNQUOTE(JSON_EXTRACT(basis_snapshot, '$.triggerSource')) = 'dependency_change'"))
                .isEqualTo("1");
        assertThat(taskPointRefs(body(apiGet("/api/v1/planning/plans/current")))).isEqualTo(activeOrderBefore);

        // 拒绝提议：active 计划不变
        MvcResult rejected = apiPost("/api/v1/planning/proposals/" + proposalRef + "/decision",
                Map.of("decision", "reject", "reason", "暂不调整"));
        assertThat(rejected.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(rejected).get("activePlanChanged").asBoolean()).isFalse();
        assertThat(body(apiGet("/api/v1/planning/plans/current")).get("id").asText()).isEqualTo(planRef);

        // 再次创建同端点依赖：命中 Q-01 进入 pending（不触发计划提议）；确认后触发新 pending 提议
        MvcResult pendingCreated = apiPost("/api/v1/knowledge/dependencies", dependencyPayload(pC, pA));
        assertThat(pendingCreated.getResponse().getStatus()).isEqualTo(201);
        JsonNode pendingBody = body(pendingCreated);
        assertThat(pendingBody.get("status").asText()).isEqualTo("pending");
        assertThat(querySingle("SELECT COUNT(*) FROM adaptation_proposal WHERE status = 'pending'")).isEqualTo("0");
        MvcResult confirmed = apiPost("/api/v1/knowledge/dependencies/" + pendingBody.get("id").asText()
                + "/decision", Map.of("decision", "confirm", "reason", "确认依赖生效"));
        assertThat(confirmed.getResponse().getStatus()).isEqualTo(200);
        JsonNode confirmedBody = body(confirmed);
        String newProposalRef = confirmedBody.get("planProposalRef").asText();
        assertThat(newProposalRef).isNotBlank().isNotEqualTo(proposalRef);
        assertThat(confirmedBody.get("impact").get("affectedPlanVersionRefs").get(0).asText()).isEqualTo(planRef);
        // 接受提议：通过既有流程生成新 active 版本，旧版 superseded，新版本按依赖顺序排列
        MvcResult accepted = apiPost("/api/v1/planning/proposals/" + newProposalRef + "/decision",
                Map.of("decision", "accept", "reason", "接受依赖影响调整"));
        assertThat(accepted.getResponse().getStatus()).isEqualTo(200);
        JsonNode acceptBody = body(accepted);
        assertThat(acceptBody.get("activePlanChanged").asBoolean()).isTrue();
        String newPlanRef = acceptBody.get("activePlanVersionRef").asText();
        assertThat(newPlanRef).isNotBlank().isNotEqualTo(planRef);
        assertThat(querySingle("SELECT status FROM learning_plan_version WHERE public_id = UNHEX(REPLACE('"
                + planRef + "','-',''))")).isEqualTo("superseded");
        assertThat(querySingle("SELECT status FROM learning_plan_version WHERE public_id = UNHEX(REPLACE('"
                + newPlanRef + "','-',''))")).isEqualTo("active");
        List<String> acceptedOrder = taskPointRefs(body(apiGet("/api/v1/planning/plans/current")));
        assertThat(acceptedOrder.indexOf(pC)).isLessThan(acceptedOrder.indexOf(pA));
    }

    @Test
    void dependencyChangeWithoutActivePlanReturnsNoProposalAndNoError() throws Exception {
        String branchRef = createBranch("无计划分支");
        String pA = insertAssignedPoint(branchRef, "知识点A", "有效", 30);
        String pB = insertAssignedPoint(branchRef, "知识点B", "有效", 30);
        MvcResult created = apiPost("/api/v1/knowledge/dependencies", dependencyPayload(pA, pB));
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        JsonNode impact = body(created).get("impact");
        assertThat(impact.get("affectedPlanVersionRefs").size()).isZero();
        assertThat(impact.get("planProposalRef").isNull()).isTrue();
        assertThat(querySingle("SELECT COUNT(*) FROM adaptation_proposal")).isEqualTo("0");
    }
}
