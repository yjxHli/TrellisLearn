package com.trellislearn.material;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/**
 * T116：AC-25 导出后外部修改与重新上传（spec 8.1.6 / plan 4.6.2）测试先行用例。
 * 说明：T117 实现开工前置（匹配算法与持久化关联设计确认）尚未满足，本用例当前为红；实现启动后转绿。
 * 用例标识：TC-AC-25-1（导出仅快照不回写）、TC-AC-25-2（重新上传匹配/目标选择/版本历史/依赖仍待确认）、
 * TC-AC-25-3（分析失败不覆盖既有知识）。
 */
class ReuploadCorrectionTest extends AuthenticatedApiTestBase {

    private static final String API_KEY = "sk-test-ac25-reupload-123456";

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

    private void configureModel() throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("displayName", "ac25-model");
        payload.put("providerName", "local");
        payload.put("protocolType", "openai_compatible");
        payload.put("apiBaseUrl", fakeServer.baseUrl());
        payload.put("apiKey", API_KEY);
        payload.put("modelId", "fake-model-1");
        payload.put("enabled", true);
        MvcResult created = apiPost("/api/v1/settings/models", payload);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        String modelId = body(created).get("id").asText();
        assertThat(apiPost("/api/v1/settings/models/" + modelId + "/test", Map.of()).getResponse().getStatus())
                .isEqualTo(200);
        assertThat(apiPut("/api/v1/settings/model-purposes", Map.of("mappings",
                List.of(Map.of("purposeCode", "knowledge_extraction", "modelConfigRef", modelId,
                        "priorityOrder", 1)))).getResponse().getStatus()).isEqualTo(200);
    }

    private String extractionJson(String title, String... pointContents) throws Exception {
        List<Map<String, Object>> points = new ArrayList<>();
        for (int i = 0; i < pointContents.length; i++) {
            points.add(Map.of("title", "知识点" + (i + 1), "content", pointContents[i]));
        }
        return JSON.writeValueAsString(Map.of("entryTitle", title, "points", points));
    }

    private String ingestAssignedEntry(String branchRef) throws Exception {
        configureModel();
        fakeServer.setExtractionContent(extractionJson("原始条目", "矩阵乘法与向量空间定义详解"));
        MvcResult upload = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", "note.md", "text/markdown",
                                "# 原始资料内容".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        assertThat(upload.getResponse().getStatus()).isEqualTo(202);
        assertThat(worker.processPending()).isEqualTo(1);
        JsonNode entry = body(apiGet("/api/v1/knowledge/entries")).get(0);
        String entryRef = entry.get("id").asText();
        assertThat(apiPost("/api/v1/knowledge/entries/" + entryRef + "/assign",
                Map.of("targetBranchId", branchRef, "reason", "归类")).getResponse().getStatus()).isEqualTo(200);
        return entryRef;
    }

    @Test
    void tcAc25_1_exportIsSnapshotOnlyAndExternalEditDoesNotWriteBack() throws Exception {
        String branchRef = body(apiPost("/api/v1/knowledge/branches", Map.of("branchName", "导出分支")))
                .get("id").asText();
        ingestAssignedEntry(branchRef);
        JsonNode exportBefore = body(apiGet("/api/v1/knowledge/branches/" + branchRef + "/export"));
        String exportedContent = exportBefore.get("content").asText();
        assertThat(exportedContent).contains("原始条目").contains("知识点1");
        // 外部修改导出文件（仅本地快照修改）不应改变系统内知识
        String externallyModified = exportedContent + "\n\n## 外部修改内容\n新增一段说明";
        assertThat(externallyModified).isNotEqualTo(exportedContent);
        JsonNode exportAfter = body(apiGet("/api/v1/knowledge/branches/" + branchRef + "/export"));
        assertThat(exportAfter.get("content").asText()).isEqualTo(exportedContent);
        assertThat(exportAfter.get("checksumSha256").asText())
                .isEqualTo(exportBefore.get("checksumSha256").asText());
        assertThat(body(apiGet("/api/v1/knowledge/entries")).toString()).doesNotContain("外部修改内容");
    }

    @Test
    void tcAc25_2_reuploadContractTargetSelectionVersionHistoryAndPendingDependencies() throws Exception {
        String branchRef = body(apiPost("/api/v1/knowledge/branches", Map.of("branchName", "重传分支")))
                .get("id").asText();
        String entryRef = ingestAssignedEntry(branchRef);
        int versionsBefore = Integer.parseInt(querySingle("SELECT COUNT(*) FROM knowledge_version"));
        int plansBefore = Integer.parseInt(querySingle("SELECT COUNT(*) FROM learning_plan_version"));
        // 重新上传外部修改后的 Markdown（导出文件仅作为普通上传输入）
        MvcResult reupload = mockMvc.perform(authed(multipart("/api/v1/material/reuploads")
                        .file(new MockMultipartFile("files", "note-updated.md", "text/markdown",
                                "# 外部修改后的资料内容".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        assertThat(reupload.getResponse().getStatus()).isBetween(200, 202);
        JsonNode created = body(reupload);
        assertThat(created.get("reuploadId").asText()).isNotBlank();
        assertThat(created.get("analysisTaskRef").asText()).isNotBlank();
        assertThat(created.get("matchStatus").asText()).isIn("matched", "ambiguous", "unmatched");
        assertThat(created.has("candidateEntries")).isTrue();
        assertThat(created.has("requiresTargetSelection")).isTrue();
        if (created.get("requiresTargetSelection").asBoolean() || created.get("matchedEntryRef").isNull()) {
            // 匹配不确定时用户选择目标条目；选择前不得静默更新既有知识
            assertThat(apiPost("/api/v1/material/reuploads/" + created.get("reuploadId").asText() + "/target",
                    Map.of("targetEntryId", entryRef, "reason", "指定更新原条目")).getResponse().getStatus())
                    .isEqualTo(200);
        }
        fakeServer.setExtractionContent(extractionJson("更新后的条目",
                "矩阵乘法与向量空间定义详解（修订）", "向量空间基与维数定义详解（新增）"));
        assertThat(worker.processPending()).isEqualTo(1);
        // 新版本追加、旧版本永久保留
        int versionsAfter = Integer.parseInt(querySingle("SELECT COUNT(*) FROM knowledge_version"));
        assertThat(versionsAfter).isGreaterThan(versionsBefore);
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_point WHERE title = '知识点1'")).isNotEqualTo("0");
        // 新增依赖仍须用户确认（pending，不直接生效）
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_dependency WHERE status = 'pending'"))
                .isNotEqualTo("0");
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_dependency WHERE status = 'active'")).isEqualTo("0");
        // 学习计划只提出调整提议，不自动创建/修改正式计划版本
        assertThat(querySingle("SELECT COUNT(*) FROM learning_plan_version")).isEqualTo(String.valueOf(plansBefore));
    }

    @Test
    void reuploadEmbeddedEntryRefMatchIdempotencyTargetConflictAndOldAssessmentPreserved() throws Exception {
        String branchRef = body(apiPost("/api/v1/knowledge/branches", Map.of("branchName", "嵌入标识分支")))
                .get("id").asText();
        String entryRef = ingestAssignedEntry(branchRef);
        String pointRef = null;
        for (JsonNode item : body(apiGet("/api/v1/knowledge/entries"))) {
            if (entryRef.equals(item.get("id").asText())) {
                pointRef = item.get("points").get(0).get("id").asText();
            }
        }
        assertThat(pointRef).isNotBlank();
        long pointId = pointInternalId(pointRef);
        // 准备旧版本与旧评估记录，验证重新上传后保留
        executeSql("INSERT INTO knowledge_version (public_id, knowledge_point_id, version_number, content_snapshot, "
                + "change_summary, created_at) VALUES (UNHEX(REPLACE(UUID(),'-','')), " + pointId + ", 2, "
                + "JSON_OBJECT('text','旧评估版本'), '历史版本', UTC_TIMESTAMP(6))");
        long versionId = Long.parseLong(querySingle("SELECT id FROM knowledge_version WHERE knowledge_point_id = "
                + pointId + " ORDER BY version_number DESC LIMIT 1"));
        executeSql("INSERT INTO assessment_record (public_id, knowledge_point_id, knowledge_version_id, mastery_value, "
                + "assessment_status, confidence_value, confidence_status, evidence_coverage, calculation_basis, "
                + "assessed_at, created_at) VALUES (UNHEX(REPLACE(UUID(),'-','')), " + pointId + ", " + versionId
                + ", 77.00, '已评估', 60.00, '已评估', JSON_OBJECT('covered',1), JSON_OBJECT('basis','old'), "
                + "UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))");
        int assessmentsBefore = countRows("assessment_record");
        // 激活计划，验证重新上传只生成 pending 提议，不修改 active 计划
        Map<String, Object> planPayload = new LinkedHashMap<>();
        planPayload.put("branchId", branchRef);
        planPayload.put("goalRefs", List.of());
        planPayload.put("dailyBudgetMinutes", 60);
        MvcResult planCreated = apiPost("/api/v1/planning/plans/generate", planPayload);
        assertThat(planCreated.getResponse().getStatus()).isEqualTo(201);
        String planRef = body(planCreated).get("id").asText();
        assertThat(apiPost("/api/v1/planning/plans/" + planRef + "/confirm", Map.of()).getResponse().getStatus())
                .isEqualTo(200);

        // 导出内容内嵌条目标识 → 重新上传自动匹配原条目；幂等键重复提交返回同一任务
        JsonNode export = body(apiGet("/api/v1/knowledge/branches/" + branchRef + "/export"));
        String exported = export.get("content").asText();
        assertThat(exported).contains("条目标识").contains(entryRef);
        String modified = exported.replace("原始条目", "原始条目外部修改版");
        MvcResult reupload = mockMvc.perform(authed(multipart("/api/v1/material/reuploads")
                        .file(new MockMultipartFile("files", "updated.md", "text/markdown",
                                modified.getBytes(StandardCharsets.UTF_8)))
                        .header("Idempotency-Key", "reupload-key-1")))
                .andReturn();
        assertThat(reupload.getResponse().getStatus()).isEqualTo(202);
        JsonNode created = body(reupload);
        assertThat(created.get("matchStatus").asText()).isEqualTo("matched");
        assertThat(created.get("matchedEntryRef").asText()).isEqualTo(entryRef);
        assertThat(created.get("requiresTargetSelection").asBoolean()).isFalse();
        String reuploadId = created.get("reuploadId").asText();
        int tasksBefore = countRows("analysis_task");
        MvcResult duplicateSubmission = mockMvc.perform(authed(multipart("/api/v1/material/reuploads")
                        .file(new MockMultipartFile("files", "updated.md", "text/markdown",
                                modified.getBytes(StandardCharsets.UTF_8)))
                        .header("Idempotency-Key", "reupload-key-1")))
                .andReturn();
        assertThat(duplicateSubmission.getResponse().getStatus()).isEqualTo(202);
        assertThat(body(duplicateSubmission).get("reuploadId").asText()).isEqualTo(reuploadId);
        assertThat(countRows("analysis_task")).isEqualTo(tasksBefore);

        fakeServer.setExtractionContent(extractionJson("更新后的条目",
                "矩阵乘法与向量空间定义详解（修订版）"));
        assertThat(worker.processPending()).isEqualTo(1);
        int versionsAfter = Integer.parseInt(querySingle("SELECT COUNT(*) FROM knowledge_version WHERE "
                + "knowledge_point_id = " + pointId));
        assertThat(versionsAfter).isGreaterThan(2);
        assertThat(countRows("assessment_record")).isEqualTo(assessmentsBefore);
        assertThat(querySingle("SELECT mastery_value FROM assessment_record WHERE knowledge_point_id = " + pointId))
                .isEqualTo("77.00");
        // active 计划不变，仅产生 pending 依赖影响提议
        assertThat(querySingle("SELECT status FROM learning_plan_version WHERE public_id = UNHEX(REPLACE('"
                + planRef + "','-',''))")).isEqualTo("active");
        assertThat(querySingle("SELECT COUNT(*) FROM learning_plan_version")).isEqualTo("1");
        assertThat(querySingle("SELECT COUNT(*) FROM adaptation_proposal WHERE status = 'pending' "
                + "AND JSON_UNQUOTE(JSON_EXTRACT(basis_snapshot, '$.triggerSource')) = 'dependency_change'"))
                .isEqualTo("1");

        // 目标绑定：同目标幂等；异目标 409
        String branch2 = body(apiPost("/api/v1/knowledge/branches", Map.of("branchName", "第二个分支")))
                .get("id").asText();
        insertAssignedPoint(branch2, "另一个独立知识点", "有效", 30);
        String entry2 = null;
        for (JsonNode item : body(apiGet("/api/v1/knowledge/entries"))) {
            if ("另一个独立知识点".equals(item.get("title").asText())) {
                entry2 = item.get("id").asText();
            }
        }
        assertThat(entry2).isNotBlank();
        MvcResult ambiguous = mockMvc.perform(authed(multipart("/api/v1/material/reuploads")
                        .file(new MockMultipartFile("files", "unknown.md", "text/markdown",
                                "# 完全无关的新资料".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        JsonNode ambiguousBody = body(ambiguous);
        assertThat(ambiguousBody.get("requiresTargetSelection").asBoolean()).isTrue();
        String pendingReuploadId = ambiguousBody.get("reuploadId").asText();
        assertThat(apiPost("/api/v1/material/reuploads/" + pendingReuploadId + "/target",
                Map.of("targetEntryId", entryRef, "reason", "第一次选择")).getResponse().getStatus()).isEqualTo(200);
        assertThat(apiPost("/api/v1/material/reuploads/" + pendingReuploadId + "/target",
                Map.of("targetEntryId", entryRef, "reason", "同目标幂等")).getResponse().getStatus()).isEqualTo(200);
        assertThat(apiPost("/api/v1/material/reuploads/" + pendingReuploadId + "/target",
                Map.of("targetEntryId", entry2, "reason", "改用其他目标")).getResponse().getStatus()).isEqualTo(409);
    }

    @Test
    void tcAc25_3_failedReuploadAnalysisKeepsExistingKnowledgeUnchanged() throws Exception {
        String branchRef = body(apiPost("/api/v1/knowledge/branches", Map.of("branchName", "失败重传分支")))
                .get("id").asText();
        String entryRef = ingestAssignedEntry(branchRef);
        String entriesBefore = querySingle("SELECT COUNT(*) FROM knowledge_entry");
        String versionsBefore = querySingle("SELECT COUNT(*) FROM knowledge_version");
        String pointContentBefore = querySingle("SELECT CAST(content AS CHAR) FROM knowledge_point LIMIT 1");
        MvcResult reupload = mockMvc.perform(authed(multipart("/api/v1/material/reuploads")
                        .file(new MockMultipartFile("files", "note-bad.md", "text/markdown",
                                "# 无法识别的内容".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        assertThat(reupload.getResponse().getStatus()).isBetween(200, 202);
        JsonNode created = body(reupload);
        if (created.get("requiresTargetSelection").asBoolean() || created.get("matchedEntryRef").isNull()) {
            apiPost("/api/v1/material/reuploads/" + created.get("reuploadId").asText() + "/target",
                    Map.of("targetEntryId", entryRef, "reason", "指定目标"));
        }
        fakeServer.setExtractionContent(JSON.writeValueAsString(Map.of("entryTitle", "无法判定",
                "points", List.of(Map.of("title", "???", "content", "……")))));
        assertThat(worker.processPending()).isEqualTo(1);
        // 分析失败保留任务/失败记录，不覆盖既有知识
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_entry")).isEqualTo(entriesBefore);
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_version")).isEqualTo(versionsBefore);
        assertThat(querySingle("SELECT CAST(content AS CHAR) FROM knowledge_point LIMIT 1"))
                .isEqualTo(pointContentBefore);
        assertThat(querySingle("SELECT COUNT(*) FROM analysis_task WHERE task_status = '失败'")).isNotEqualTo("0");
    }
}
