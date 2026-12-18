package com.trellislearn.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.material.application.AnalysisTaskWorker;
import com.trellislearn.support.AuthenticatedApiTestBase;
import com.trellislearn.support.FakeOpenAiServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/**
 * T026/T027/T103/T104/T114：通用依赖治理、Q-01 同端点重建、Q-06 撤销外键行为、AC-24 依赖依据字段。
 */
class DependencyGovernanceApiTest extends AuthenticatedApiTestBase {

    private static final String API_KEY = "sk-test-dependency-123456";

    @Autowired
    private AnalysisTaskWorker worker;

    private FakeOpenAiServer fakeServer;

    @BeforeEach
    void startFakeServer() {
        fakeServer = new FakeOpenAiServer();
    }

    @AfterEach
    void stopFakeServer() {
        if (fakeServer != null) {
            fakeServer.close();
        }
    }

    private void rejectPendingL1Candidates() throws Exception {
        for (JsonNode dep : body(apiGet("/api/v1/knowledge/dependencies?status=pending&sourceLayer=L1"))) {
            MvcResult rejected = apiPost("/api/v1/knowledge/dependencies/" + dep.get("id").asText() + "/decision",
                    Map.of("decision", "reject", "reason", "测试准备：清理自动生成的 L1 候选"));
            assertThat(rejected.getResponse().getStatus()).isEqualTo(200);
        }
    }

    private void configureModel() throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("displayName", "dep-model");
        payload.put("providerName", "local");
        payload.put("protocolType", "openai_compatible");
        payload.put("apiBaseUrl", fakeServer.baseUrl());
        payload.put("apiKey", API_KEY);
        payload.put("modelId", "fake-model-1");
        payload.put("enabled", true);
        MvcResult created = apiPost("/api/v1/settings/models", payload);
        String modelId = body(created).get("id").asText();
        apiPost("/api/v1/settings/models/" + modelId + "/test", Map.of());
        apiPut("/api/v1/settings/model-purposes", Map.of("mappings",
                List.of(Map.of("purposeCode", "knowledge_extraction", "modelConfigRef", modelId))));
    }

    private String extractionJson(String entryTitle, String... pointContents) throws Exception {
        List<Map<String, Object>> points = new ArrayList<>();
        for (int i = 0; i < pointContents.length; i++) {
            points.add(Map.of("title", "知识点" + (i + 1), "content", pointContents[i]));
        }
        return JSON.writeValueAsString(Map.of("entryTitle", entryTitle, "points", points));
    }

    private JsonNode ingest(String entryTitle, String... pointContents) throws Exception {
        fakeServer.setExtractionContent(extractionJson(entryTitle, pointContents));
        MvcResult upload = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", "n.md", "text/markdown",
                                "# 资料".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        assertThat(upload.getResponse().getStatus()).isEqualTo(202);
        assertThat(worker.processPending()).isEqualTo(1);
        for (JsonNode entry : body(apiGet("/api/v1/knowledge/entries"))) {
            if (entryTitle.equals(entry.get("title").asText())) {
                return entry;
            }
        }
        throw new AssertionError("未找到条目: " + entryTitle);
    }

    private String createBranch(String name) throws Exception {
        MvcResult result = apiPost("/api/v1/knowledge/branches", Map.of("branchName", name));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return body(result).get("id").asText();
    }

    private void assign(String entryRef, String branchRef) throws Exception {
        assertThat(apiPost("/api/v1/knowledge/entries/" + entryRef + "/assign",
                Map.of("targetBranchId", branchRef)).getResponse().getStatus()).isEqualTo(200);
    }

    private JsonNode createDependency(String prereqPointRef, String depPointRef, String kind, String rationale,
                                      String reason, int expectedStatus) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("prerequisitePointId", prereqPointRef);
        payload.put("dependentPointId", depPointRef);
        payload.put("kind", kind);
        payload.put("rationale", rationale);
        payload.put("reason", reason);
        MvcResult result = apiPost("/api/v1/knowledge/dependencies", payload);
        assertThat(result.getResponse().getStatus()).isEqualTo(expectedStatus);
        return body(result);
    }

    @Test
    void l1CandidatesStayPendingWithEvidenceAndRequireConfirmation() throws Exception {
        // AC-15/16/17/23/24/47：L1 候选带置信度与依据，待确认不生效；高置信/低置信都不替代确认
        configureModel();
        JsonNode entry = ingest("算法条目", "排序算法复杂度分析详解", "动态规划状态转移方程详解", "图论最短路径算法详解");
        String branchRef = createBranch("算法");
        assign(entry.get("id").asText(), branchRef);
        JsonNode deps = body(apiGet("/api/v1/knowledge/dependencies?branchId=" + branchRef));
        // L1 候选 2 条（相邻知识点顺序建议），全部 pending
        long l1Count = 0;
        for (JsonNode dep : deps) {
            if ("L1".equals(dep.get("sourceLayer").asText())) {
                l1Count++;
                assertThat(dep.get("status").asText()).isEqualTo("pending");
                assertThat(dep.get("confidence").asDouble()).isEqualTo(0.68);
                assertThat(dep.get("rationale").asText()).isNotBlank();
                assertThat(dep.get("evidence").get("type").asText()).isEqualTo("same_entry_sequence");
                assertThat(dep.get("kind").asText()).isEqualTo("hard");
                assertThat(dep.get("pendingReason").isNull()).isTrue();
            }
        }
        assertThat(l1Count).isEqualTo(2);
        assertThat(body(apiGet("/api/v1/knowledge/dependencies?status=active")).size()).isZero();

        // 确认一条：缺少 reason → 422；确认后 active 并写历史、执行影响分析
        String firstDepRef = deps.get(0).get("id").asText();
        assertThat(apiPost("/api/v1/knowledge/dependencies/" + firstDepRef + "/decision",
                Map.of("decision", "confirm")).getResponse().getStatus()).isEqualTo(422);
        MvcResult confirmed = apiPost("/api/v1/knowledge/dependencies/" + firstDepRef + "/decision",
                Map.of("decision", "confirm", "reason", "确认学习顺序"));
        assertThat(confirmed.getResponse().getStatus()).isEqualTo(200);
        JsonNode confirmBody = body(confirmed);
        assertThat(confirmBody.get("rejected").asBoolean()).isFalse();
        assertThat(confirmBody.get("dependency").get("status").asText()).isEqualTo("active");
        assertThat(confirmBody.get("dependency").get("confirmedAt").isNull()).isFalse();
        assertThat(confirmBody.get("impact")).isNotNull();
        String historyEventTypes = querySingle(
                "SELECT GROUP_CONCAT(event_type ORDER BY id) FROM dependency_history WHERE dependency_id = "
                        + "(SELECT id FROM knowledge_dependency WHERE public_id = UNHEX(REPLACE('" + firstDepRef
                        + "', '-', '')))");
        assertThat(historyEventTypes).contains("proposed").contains("confirmed");
        assertThat(apiPost("/api/v1/knowledge/dependencies/" + firstDepRef + "/decision",
                Map.of("decision", "confirm", "reason", "重复确认")).getResponse().getStatus()).isEqualTo(409);
    }

    @Test
    void l3CreateValidatesScopeCycleReasonSourceLayerAndReturnsNullConfidence() throws Exception {
        // AC-18/23/AC-24：同分支约束、循环禁止、reason/rationale 必填、sourceLayer 服务端权威、L3 confidence 为 NULL
        configureModel();
        JsonNode entryA = ingest("科目A", "矩阵乘法与向量空间定义详解", "特征值与特征向量理论详解");
        JsonNode entryB = ingest("科目B", "牛顿运动定律与受力分析详解");
        JsonNode bufferEntry = ingest("缓冲条目", "热力学第一定律与内能变化详解");
        String branchRef = createBranch("统一分支");
        String otherBranchRef = createBranch("另一分支");
        assign(entryA.get("id").asText(), branchRef);
        assign(entryB.get("id").asText(), branchRef);
        rejectPendingL1Candidates();
        String p1 = entryA.get("points").get(0).get("id").asText();
        String p2 = entryA.get("points").get(1).get("id").asText();
        String p3 = entryB.get("points").get(0).get("id").asText();
        String bufferPoint = bufferEntry.get("points").get(0).get("id").asText();

        // 跨分支（未归类缓冲区）被拒绝
        createDependency(p1, bufferPoint, "hard", "跨分支依赖", "测试", 422);
        // 自依赖
        createDependency(p1, p1, "hard", "自依赖", "测试", 422);
        // 缺 reason / 缺 rationale / 非法 kind
        Map<String, Object> noReason = new LinkedHashMap<>();
        noReason.put("prerequisitePointId", p2);
        noReason.put("dependentPointId", p1);
        noReason.put("kind", "hard");
        noReason.put("rationale", "依据");
        assertThat(apiPost("/api/v1/knowledge/dependencies", noReason).getResponse().getStatus()).isEqualTo(422);
        Map<String, Object> noRationale = new LinkedHashMap<>();
        noRationale.put("prerequisitePointId", p2);
        noRationale.put("dependentPointId", p1);
        noRationale.put("kind", "hard");
        noRationale.put("reason", "原因");
        assertThat(apiPost("/api/v1/knowledge/dependencies", noRationale).getResponse().getStatus())
                .isEqualTo(422);
        // 客户端提交 sourceLayer 被拒绝（服务端权威字段）
        Map<String, Object> withSourceLayer = new LinkedHashMap<>();
        withSourceLayer.put("prerequisitePointId", p2);
        withSourceLayer.put("dependentPointId", p1);
        withSourceLayer.put("kind", "hard");
        withSourceLayer.put("rationale", "依据");
        withSourceLayer.put("reason", "原因");
        withSourceLayer.put("sourceLayer", "L1");
        assertThat(apiPost("/api/v1/knowledge/dependencies", withSourceLayer).getResponse().getStatus())
                .isEqualTo(422);

        // L3 真正新建：active、sourceLayer=L3、confidence 为 NULL、evidence 缺失为 NULL（不伪造 0）
        JsonNode created = createDependency(p2, p1, "hard", "用户依据：先掌握特征值再理解矩阵", "用户创建", 201);
        assertThat(created.get("status").asText()).isEqualTo("active");
        assertThat(created.get("sourceLayer").asText()).isEqualTo("L3");
        assertThat(created.get("confidence").isNull()).isTrue();
        assertThat(created.get("evidence").isNull()).isTrue();
        assertThat(created.get("pendingReason").isNull()).isTrue();
        assertThat(created.get("confirmedAt").isNull()).isFalse();
        // 同端点重复创建 → 409
        createDependency(p2, p1, "hard", "重复", "重复", 409);

        // 循环检测：p3→p1 active；再 p1→p3 形成环 → 422
        createDependency(p3, p1, "hard", "跨册先修", "用户创建", 201);
        createDependency(p1, p3, "hard", "形成环", "用户创建", 422);
        // 跨分支显式拒绝：把 p2 所在条目移到其他分支？保持同条目；改用另一分支条目
        JsonNode entryOther = ingest("其他分支条目", "概率论随机变量定义详解");
        String otherBranch = createBranch("第三分支");
        assign(entryOther.get("id").asText(), otherBranch);
        String otherPoint = entryOther.get("points").get(0).get("id").asText();
        createDependency(p1, otherPoint, "hard", "跨分支", "用户创建", 422);
        // 准备后检查列表：L3 列表 confidence 字段为 null、evidence 为 null
        JsonNode l3List = body(apiGet("/api/v1/knowledge/dependencies?sourceLayer=L3"));
        assertThat(l3List.size()).isGreaterThanOrEqualTo(2);
        for (JsonNode dep : l3List) {
            assertThat(dep.get("confidence").isNull()).isTrue();
        }
        // 影响分析：p3→p1→p2 方向：影响 p1 的下游
        JsonNode impact = body(apiPost("/api/v1/knowledge/dependencies/impact",
                Map.of("prerequisitePointId", p3)));
        assertThat(impact.get("impactedPointRefs")).isNotNull();
    }

    @Test
    void reviseReplaceAndRevokeFollowTwoStateGovernanceAndQ06ForeignKey() throws Exception {
        // AC-43/48/Q-06：文字修订保持状态、实质变更待确认、替换端点 pending、撤销保留历史且 dependency_id 由外键置空
        configureModel();
        JsonNode entry = ingest("治理条目", "排序算法复杂度分析详解", "动态规划状态转移方程详解", "图论最短路径算法详解");
        String branchRef = createBranch("治理分支");
        assign(entry.get("id").asText(), branchRef);
        rejectPendingL1Candidates();
        String p1 = entry.get("points").get(0).get("id").asText();
        String p2 = entry.get("points").get(1).get("id").asText();
        String p3 = entry.get("points").get(2).get("id").asText();

        JsonNode dep = createDependency(p1, p3, "hard", "初始依据", "创建依赖", 201);
        String depRef = dep.get("id").asText();

        // 禁止通过修订修改端点
        assertThat(apiPatch("/api/v1/knowledge/dependencies/" + depRef,
                Map.of("prerequisitePointId", p2, "reason", "尝试改端点")).getResponse().getStatus()).isEqualTo(422);
        // 缺 reason → 422
        assertThat(apiPatch("/api/v1/knowledge/dependencies/" + depRef,
                Map.of("rationale", "新依据")).getResponse().getStatus()).isEqualTo(422);
        // 文字修订保持 active
        JsonNode textRevised = body(apiPatch("/api/v1/knowledge/dependencies/" + depRef,
                Map.of("rationale", "修订后的文字依据", "reason", "文字修订")));
        assertThat(textRevised.get("status").asText()).isEqualTo("active");
        assertThat(textRevised.get("rationale").asText()).isEqualTo("修订后的文字依据");
        // 实质性变更（kind 改变）回到 pending
        JsonNode substantive = body(apiPatch("/api/v1/knowledge/dependencies/" + depRef,
                Map.of("kind", "non_hard", "reason", "调整依赖类型")));
        assertThat(substantive.get("status").asText()).isEqualTo("pending");
        assertThat(substantive.get("pendingReason").asText()).isEqualTo("substantive_change");
        assertThat(substantive.get("confirmedAt").isNull()).isTrue();
        // 重新确认
        JsonNode reconfirmed = body(apiPost("/api/v1/knowledge/dependencies/" + depRef + "/decision",
                Map.of("decision", "confirm", "reason", "重新确认")));
        assertThat(reconfirmed.get("dependency").get("status").asText()).isEqualTo("active");

        // 替换端点：旧边撤销 + 新边 pending，同一事务
        Map<String, Object> replacePayload = new LinkedHashMap<>();
        replacePayload.put("newPrerequisitePointId", p2);
        replacePayload.put("newDependentPointId", p3);
        replacePayload.put("kind", "hard");
        replacePayload.put("rationale", "替换依据");
        replacePayload.put("reason", "调整前置知识点");
        MvcResult replaced = apiPost("/api/v1/knowledge/dependencies/" + depRef + "/replace", replacePayload);
        assertThat(replaced.getResponse().getStatus()).isEqualTo(200);
        JsonNode replaceBody = body(replaced);
        assertThat(replaceBody.get("revoked").get("revokedHistoryRef").asText()).isNotBlank();
        assertThat(replaceBody.get("revoked").get("historyDependencyIdNull").asBoolean()).isTrue();
        assertThat(replaceBody.get("newDependency").get("status").asText()).isEqualTo("pending");
        assertThat(replaceBody.get("newDependency").get("pendingReason").asText()).isEqualTo("endpoint_replacement");
        String newDepRef = replaceBody.get("newDependency").get("id").asText();
        // 旧依赖不存在
        assertThat(apiGet("/api/v1/knowledge/dependencies/" + depRef + "/history").getResponse().getStatus())
                .isEqualTo(404);
        // 新依赖确认生效
        JsonNode confirmedNew = body(apiPost("/api/v1/knowledge/dependencies/" + newDepRef + "/decision",
                Map.of("decision", "confirm", "reason", "确认替换后的依赖")));
        assertThat(confirmedNew.get("dependency").get("status").asText()).isEqualTo("active");

        // Q-06 撤销：删除当前依赖行后历史 dependency_id 由外键置空，历史其他字段完整保留；应用层无额外 UPDATE
        MvcResult revoked = apiDelete("/api/v1/knowledge/dependencies/" + newDepRef,
                Map.of("reason", "撤销替换后的依赖"));
        assertThat(revoked.getResponse().getStatus()).isEqualTo(200);
        JsonNode revokedBody = body(revoked);
        assertThat(revokedBody.get("revokedHistoryRef").asText()).isNotBlank();
        assertThat(revokedBody.get("historyDependencyIdNull").asBoolean()).isTrue();
        assertThat(revokedBody.get("impact")).isNotNull();
        // 历史行保留完整字段且 dependency_id 为 NULL
        assertThat(querySingle("SELECT COUNT(*) FROM dependency_history WHERE event_type = 'revoked' "
                + "AND dependency_id IS NULL AND prerequisite_public_id IS NOT NULL AND dependent_public_id IS NOT NULL "
                + "AND before_snapshot IS NOT NULL AND after_snapshot IS NULL AND decision_reason = '撤销替换后的依赖' "
                + "AND actor = 'owner' AND occurred_at IS NOT NULL")).isEqualTo("1");
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_dependency WHERE public_id = UNHEX(REPLACE('"
                + newDepRef + "', '-', ''))")).isEqualTo("0");
        // 历史快照中保留了原依赖 publicId、端点、状态等
        assertThat(querySingle("SELECT CAST(before_snapshot AS CHAR) FROM dependency_history WHERE decision_reason = "
                + "'撤销替换后的依赖'")).contains("publicId").contains("prerequisitePointRef")
                .contains("dependentPointRef").contains("status");
    }

    @Test
    void q01SameEndpointRebuildSixGroups() throws Exception {
        // Q-01 / T103：六组专项测试
        configureModel();
        JsonNode entry = ingest("Q01条目", "排序算法复杂度分析详解", "动态规划状态转移方程详解", "图论最短路径算法详解",
                "字符串匹配算法详解", "树形数据结构遍历详解");
        String branchRef = createBranch("Q01分支");
        assign(entry.get("id").asText(), branchRef);
        rejectPendingL1Candidates();
        String p1 = entry.get("points").get(0).get("id").asText();
        String p2 = entry.get("points").get(1).get("id").asText();
        String p3 = entry.get("points").get(2).get("id").asText();
        String p4 = entry.get("points").get(3).get("id").asText();
        String p5 = entry.get("points").get(4).get("id").asText();

        // ① 同端点对存在 revoked 历史 → L3 新建必须 pending，并展示命中历史与原因
        JsonNode first = createDependency(p1, p2, "hard", "初始依赖", "创建", 201);
        assertThat(first.get("status").asText()).isEqualTo("active");
        MvcResult firstRevoke = apiDelete("/api/v1/knowledge/dependencies/" + first.get("id").asText(),
                Map.of("reason", "第一次撤销"));
        assertThat(firstRevoke.getResponse().getStatus()).isEqualTo(200);
        String revokedRef = body(firstRevoke).get("revokedHistoryRef").asText();

        // ② 中间插入其他历史事件（同分支其他依赖的创建/确认/撤销）后仍能识别 revoked 历史
        JsonNode other = createDependency(p3, p4, "hard", "其他依赖", "创建", 201);
        apiPost("/api/v1/knowledge/dependencies/" + other.get("id").asText() + "/decision",
                Map.of("decision", "confirm", "reason", "确认其他依赖"));
        apiDelete("/api/v1/knowledge/dependencies/" + other.get("id").asText(), Map.of("reason", "撤销其他依赖"));
        JsonNode third = createDependency(p4, p5, "non_hard", "另一条", "创建", 201);
        apiPatch("/api/v1/knowledge/dependencies/" + third.get("id").asText(),
                Map.of("rationale", "文字修改", "reason", "改文字"));
        // 再次尝试创建 p1→p2：必须 pending，且命中最早的 revoked 历史
        JsonNode rebuild = createDependency(p1, p2, "hard", "重建依赖", "撤销后重建", 201);
        assertThat(rebuild.get("status").asText()).isEqualTo("pending");
        assertThat(rebuild.get("pendingReason").asText()).isEqualTo("same_endpoints_rebuild");
        assertThat(rebuild.get("matchedRevokedHistoryRef").asText()).isEqualTo(revokedRef);
        assertThat(rebuild.get("confirmedAt").isNull()).isTrue();
        String rebuildRef = rebuild.get("id").asText();

        // ⑤ pending 不参与排序/前置/解锁/计划强制约束（不进入 active 依赖图与影响分析）
        assertThat(body(apiGet("/api/v1/knowledge/dependencies?status=active")).toString()).doesNotContain(rebuildRef);
        JsonNode impact = body(apiPost("/api/v1/knowledge/dependencies/impact",
                Map.of("prerequisitePointId", p1)));
        assertThat(impact.get("impactedPointRefs").size()).isZero();

        // ③ 反向端点不命中：p2→p1 无 revoked 历史 → 按新建 active
        JsonNode reverse = createDependency(p2, p1, "hard", "反向依赖", "反向新建", 201);
        assertThat(reverse.get("status").asText()).isEqualTo("active");
        assertThat(reverse.get("pendingReason").isNull()).isTrue();
        assertThat(reverse.get("matchedRevokedHistoryRef").isNull()).isTrue();
        // 清理反向依赖，避免影响后续
        apiDelete("/api/v1/knowledge/dependencies/" + reverse.get("id").asText(), Map.of("reason", "清理"));

        // ④ 真正全新的 L3 依赖直接 active（在首次测试用例中已覆盖，这里再次验证 p5→p1 无历史）
        JsonNode fresh = createDependency(p5, p1, "hard", "全新依赖", "全新创建", 201);
        assertThat(fresh.get("status").asText()).isEqualTo("active");
        apiDelete("/api/v1/knowledge/dependencies/" + fresh.get("id").asText(), Map.of("reason", "清理"));

        // ⑥ 确认后生效并按规则执行影响分析
        JsonNode confirmed = body(apiPost("/api/v1/knowledge/dependencies/" + rebuildRef + "/decision",
                Map.of("decision", "confirm", "reason", "重新确认重建依赖")));
        assertThat(confirmed.get("dependency").get("status").asText()).isEqualTo("active");
        assertThat(confirmed.get("dependency").get("confirmedAt").isNull()).isFalse();
        assertThat(confirmed.get("impact")).isNotNull();
        // 已生效依赖不可直接 decision → 409
        assertThat(apiPost("/api/v1/knowledge/dependencies/" + rebuildRef + "/decision",
                Map.of("decision", "reject", "reason", "拒绝已确认依赖")).getResponse().getStatus()).isEqualTo(409);

        // 拒绝重建：p1→p3 创建→撤销→重建→拒绝
        JsonNode temp = createDependency(p1, p3, "hard", "临时依赖", "创建", 201);
        apiDelete("/api/v1/knowledge/dependencies/" + temp.get("id").asText(), Map.of("reason", "撤销临时依赖"));
        JsonNode rebuild2 = createDependency(p1, p3, "hard", "二次重建", "重建", 201);
        assertThat(rebuild2.get("status").asText()).isEqualTo("pending");
        JsonNode rejectResult = body(apiPost("/api/v1/knowledge/dependencies/" + rebuild2.get("id").asText()
                + "/decision", Map.of("decision", "reject", "reason", "拒绝重建")));
        assertThat(rejectResult.get("rejected").asBoolean()).isTrue();
        assertThat(rejectResult.get("rejectedHistoryRef").asText()).isNotBlank();
        // 当前依赖已移除，旧关系未自动恢复
        assertThat(body(apiGet("/api/v1/knowledge/dependencies")).toString()).doesNotContain(rebuild2.get("id").asText());
        assertThat(querySingle("SELECT COUNT(*) FROM dependency_history WHERE prerequisite_public_id = UNHEX(REPLACE('"
                + p1 + "', '-', '')) AND dependent_public_id = UNHEX(REPLACE('" + p3 + "', '-', '')) "
                + "AND event_type = 'rejected'")).isEqualTo("1");
        // 拒绝后再次创建同端点：仍因存在 revoked 历史 → pending（不会自动恢复）
        JsonNode rebuild3 = createDependency(p1, p3, "hard", "三次重建", "重建", 201);
        assertThat(rebuild3.get("status").asText()).isEqualTo("pending");
        assertThat(rebuild3.get("pendingReason").asText()).isEqualTo("same_endpoints_rebuild");
    }

    @Test
    void concurrentRevokeAndRebuildNeverProducesTwoActiveDependencies() throws Exception {
        // T104 并发验证：并发撤销与重建不会产生双 active；最终最多一条当前依赖且只能为 pending
        configureModel();
        JsonNode entry = ingest("并发条目", "排序算法复杂度分析详解", "动态规划状态转移方程详解", "图论最短路径算法详解",
                "字符串匹配算法详解", "树形数据结构遍历详解", "哈希表冲突处理详解");
        String branchRef = createBranch("并发分支");
        assign(entry.get("id").asText(), branchRef);
        rejectPendingL1Candidates();
        List<String> points = new ArrayList<>();
        entry.get("points").forEach(p -> points.add(p.get("id").asText()));
        String[][] pairs = {{points.get(0), points.get(5)}, {points.get(1), points.get(5)},
                {points.get(0), points.get(4)}};
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (String[] pair : pairs) {
                JsonNode dep = createDependency(pair[0], pair[1], "hard", "并发测试依赖", "创建", 201);
                String depRef = dep.get("id").asText();
                Callable<Integer> revokeTask = () -> {
                    try {
                        return apiDelete("/api/v1/knowledge/dependencies/" + depRef, Map.of("reason", "并发撤销"))
                                .getResponse().getStatus();
                    } catch (Exception ex) {
                        return -1;
                    }
                };
                Callable<Integer> rebuildTask = () -> {
                    try {
                        Map<String, Object> payload = new LinkedHashMap<>();
                        payload.put("prerequisitePointId", pair[0]);
                        payload.put("dependentPointId", pair[1]);
                        payload.put("kind", "hard");
                        payload.put("rationale", "并发重建");
                        payload.put("reason", "并发重建");
                        return apiPost("/api/v1/knowledge/dependencies", payload).getResponse().getStatus();
                    } catch (Exception ex) {
                        return -1;
                    }
                };
                Future<Integer> f1 = pool.submit(revokeTask);
                Future<Integer> f2 = pool.submit(rebuildTask);
                int revokeStatus = f1.get();
                int rebuildStatus = f2.get();
                assertThat(revokeStatus).isEqualTo(200);
                assertThat(rebuildStatus).isIn(201, 409);
                String count = querySingle("SELECT COUNT(*) FROM knowledge_dependency WHERE "
                        + "prerequisite_knowledge_point_id = (SELECT id FROM knowledge_point WHERE public_id = UNHEX(REPLACE('"
                        + pair[0] + "', '-', ''))) AND dependent_knowledge_point_id = "
                        + "(SELECT id FROM knowledge_point WHERE public_id = UNHEX(REPLACE('" + pair[1] + "', '-', '')))");
                assertThat(Integer.parseInt(count)).isLessThanOrEqualTo(1);
                String status = querySingle("SELECT status FROM knowledge_dependency WHERE "
                        + "prerequisite_knowledge_point_id = (SELECT id FROM knowledge_point WHERE public_id = UNHEX(REPLACE('"
                        + pair[0] + "', '-', ''))) AND dependent_knowledge_point_id = "
                        + "(SELECT id FROM knowledge_point WHERE public_id = UNHEX(REPLACE('" + pair[1] + "', '-', '')))");
                if (status != null) {
                    assertThat(status).isEqualTo("pending");
                }
            }
        } finally {
            pool.shutdownNow();
        }
        // 不产生双 active
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_dependency d JOIN knowledge_point p1 "
                + "ON p1.id = d.prerequisite_knowledge_point_id JOIN knowledge_point p2 ON p2.id = d.dependent_knowledge_point_id "
                + "WHERE d.status = 'active'")).isEqualTo("0");
    }
}
