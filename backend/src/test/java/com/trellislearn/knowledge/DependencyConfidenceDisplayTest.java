package com.trellislearn.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.support.AuthenticatedApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T114/T115：AC-24 依赖边置信度与依据展示契约（TC-AC-24-1）。
 * 验证 confidence/rationale/evidence/sourceLayer/status 返回；NULL 不伪造 0；高/低置信度不替代用户确认、不改变排序/生效状态。
 */
class DependencyConfidenceDisplayTest extends AuthenticatedApiTestBase {

    private String createBranch(String name) throws Exception {
        MvcResult result = apiPost("/api/v1/knowledge/branches", Map.of("branchName", name));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return body(result).get("id").asText();
    }

    private String insertCandidate(String prerequisiteRef, String dependentRef, String sourceLayer, String confidence,
                                   String rationale, String evidenceJson) throws Exception {
        long prereqId = pointInternalId(prerequisiteRef);
        long depId = pointInternalId(dependentRef);
        String uuid = java.util.UUID.randomUUID().toString();
        executeSql("INSERT INTO knowledge_dependency (public_id, "
                + "prerequisite_knowledge_point_id, dependent_knowledge_point_id, source_layer, dependency_kind, "
                + "status, confidence, rationale, evidence_snapshot, confirmed_at, created_at, updated_at) "
                + "VALUES (UNHEX('" + hexUuid(uuid) + "'), " + prereqId + ", " + depId + ", '" + sourceLayer
                + "', 'hard', 'pending', " + confidence + ", '" + rationale + "', "
                + (evidenceJson == null ? "NULL" : "'" + evidenceJson + "'")
                + ", NULL, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))");
        return uuid;
    }

    @Test
    void dependencyResponsesExposeConfidenceAndBasisWithoutAutoConfirmingOrReordering() throws Exception {
        String branchRef = createBranch("AC24分支");
        String pointA = insertAssignedPoint(branchRef, "知识点A", "有效", 30);
        String pointB = insertAssignedPoint(branchRef, "知识点B", "有效", 30);
        String pointC = insertAssignedPoint(branchRef, "知识点C", "有效", 30);
        // 高置信度待确认候选 C→A（若被误当生效，会把 C 排到 A 之前）
        String high = insertCandidate(pointC, pointA, "L1", "0.99", "高置信度候选依据",
                "{\"type\":\"same_entry_sequence\"}");
        // 低置信度待确认候选 B→C（无 evidence 快照）
        String low = insertCandidate(pointB, pointC, "L2", "0.10", "低置信度候选依据", null);

        JsonNode pending = body(apiGet("/api/v1/knowledge/dependencies?status=pending"));
        assertThat(pending.size()).isEqualTo(2);
        JsonNode highNode = null;
        JsonNode lowNode = null;
        List<String> returnedIds = new ArrayList<>();
        for (JsonNode node : pending) {
            returnedIds.add(node.get("id").asText());
            if (high.equals(node.get("id").asText())) {
                highNode = node;
            }
            if (low.equals(node.get("id").asText())) {
                lowNode = node;
            }
        }
        assertThat(highNode).isNotNull();
        assertThat(lowNode).isNotNull();
        // TC-AC-24-1：字段完整且均保持待确认
        assertThat(highNode.get("confidence").decimalValue()).isEqualByComparingTo("0.99");
        assertThat(highNode.get("rationale").asText()).isEqualTo("高置信度候选依据");
        assertThat(highNode.get("evidence").get("type").asText()).isEqualTo("same_entry_sequence");
        assertThat(highNode.get("sourceLayer").asText()).isEqualTo("L1");
        assertThat(highNode.get("status").asText()).isEqualTo("pending");
        assertThat(lowNode.get("confidence").decimalValue()).isEqualByComparingTo("0.10");
        assertThat(lowNode.get("rationale").asText()).isEqualTo("低置信度候选依据");
        assertThat(lowNode.get("evidence").isNull()).isTrue();
        assertThat(lowNode.get("sourceLayer").asText()).isEqualTo("L2");
        assertThat(lowNode.get("status").asText()).isEqualTo("pending");
        // 不按置信度重新排序：返回顺序与既有排序（created_at desc, id desc）一致，高置信度不自动提前
        assertThat(returnedIds.size()).isEqualTo(2);
        assertThat(returnedIds.get(0)).isEqualTo(low);
        assertThat(returnedIds.get(1)).isEqualTo(high);
        // 高置信度未自动确认：active 列表为空
        assertThat(body(apiGet("/api/v1/knowledge/dependencies?status=active")).size()).isZero();

        // 生成学习计划：待确认候选（即使置信度 0.99）不约束学习顺序
        MvcResult generate = apiPost("/api/v1/planning/plans/generate",
                Map.of("branchId", branchRef, "dailyBudgetMinutes", 300, "startDate", "2026-12-20"));
        assertThat(generate.getResponse().getStatus()).isEqualTo(201);
        List<JsonNode> tasks = new ArrayList<>();
        for (JsonNode day : body(generate).get("days")) {
            for (JsonNode task : day.get("tasks")) {
                tasks.add(task);
            }
        }
        JsonNode taskA = tasks.stream().filter(t -> t.get("knowledgePointRef").asText().equals(pointA))
                .findFirst().orElseThrow();
        JsonNode taskC = tasks.stream().filter(t -> t.get("knowledgePointRef").asText().equals(pointC))
                .findFirst().orElseThrow();
        assertThat(taskA.get("taskOrder").asInt()).isLessThan(taskC.get("taskOrder").asInt());

        // 用户确认高置信度候选后才生效；未确认的低置信度候选仍为 pending
        JsonNode decided = body(apiPost("/api/v1/knowledge/dependencies/" + high + "/decision",
                Map.of("decision", "confirm", "reason", "用户确认依赖")));
        assertThat(decided.get("dependency").get("status").asText()).isEqualTo("active");
        assertThat(decided.get("dependency").get("confirmedAt").isNull()).isFalse();
        JsonNode active = body(apiGet("/api/v1/knowledge/dependencies?status=active"));
        assertThat(active.size()).isEqualTo(1);
        assertThat(active.get(0).get("id").asText()).isEqualTo(high);
        assertThat(body(apiGet("/api/v1/knowledge/dependencies?status=pending")).size()).isEqualTo(1);

        // L3 用户手工建立依赖：confidence/evidence 为 NULL（不伪造 0），sourceLayer 由后端写入 L3
        MvcResult created = apiPost("/api/v1/knowledge/dependencies", Map.of(
                "prerequisitePointId", pointA, "dependentPointId", pointB, "kind", "hard",
                "rationale", "用户手工建立", "reason", "建立依赖"));
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        JsonNode l3 = body(created);
        assertThat(l3.get("sourceLayer").asText()).isEqualTo("L3");
        assertThat(l3.get("status").asText()).isEqualTo("active");
        assertThat(l3.has("confidence")).isTrue();
        assertThat(l3.get("confidence").isNull()).isTrue();
        assertThat(l3.has("evidence")).isTrue();
        assertThat(l3.get("evidence").isNull()).isTrue();
        assertThat(l3.get("rationale").asText()).isEqualTo("用户手工建立");
        // 客户端不得伪造来源层级
        MvcResult forged = apiPost("/api/v1/knowledge/dependencies", Map.of(
                "prerequisitePointId", pointB, "dependentPointId", pointA, "kind", "non_hard",
                "rationale", "伪造来源层级", "reason", "尝试伪造", "sourceLayer", "L1"));
        assertThat(forged.getResponse().getStatus()).isEqualTo(422);
    }
}
