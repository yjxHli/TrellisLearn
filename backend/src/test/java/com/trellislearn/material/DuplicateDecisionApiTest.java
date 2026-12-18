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
 * AC-04 重复上传三选项裁决（合并到已有条目 / 仍作为新条目 / 取消；选择前不产生知识数据变更）。
 */
class DuplicateDecisionApiTest extends AuthenticatedApiTestBase {

    private static final String API_KEY = "sk-test-ac04-duplicate-123456";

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
        payload.put("displayName", "ac04-model");
        payload.put("providerName", "local");
        payload.put("protocolType", "openai_compatible");
        payload.put("apiBaseUrl", fakeServer.baseUrl());
        payload.put("apiKey", API_KEY);
        payload.put("modelId", "fake-model-1");
        payload.put("enabled", true);
        MvcResult created = apiPost("/api/v1/settings/models", payload);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        String modelId = body(created).get("id").asText();
        apiPost("/api/v1/settings/models/" + modelId + "/test", Map.of());
        apiPut("/api/v1/settings/model-purposes", Map.of("mappings",
                List.of(Map.of("purposeCode", "knowledge_extraction", "modelConfigRef", modelId))));
    }

    private String extractionJson(String title) throws Exception {
        List<Map<String, Object>> points = new ArrayList<>();
        points.add(Map.of("title", "知识点1", "content", "矩阵乘法与向量空间定义详解"));
        return JSON.writeValueAsString(Map.of("entryTitle", title, "points", points));
    }

    private String uploadAndProcess(String filename, String title) throws Exception {
        fakeServer.setExtractionContent(extractionJson(title));
        MvcResult upload = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", filename, "text/markdown",
                                ("# " + title).getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        assertThat(upload.getResponse().getStatus()).isEqualTo(202);
        assertThat(worker.processPending()).isEqualTo(1);
        return body(upload).get("tasks").get(0).get("taskId").asText();
    }

    @Test
    void duplicateDetectedNoKnowledgeChangeUntilDecisionAndMergeIsIdempotentWithConflict() throws Exception {
        configureModel();
        String firstTask = uploadAndProcess("a.md", "重复条目");
        assertThat(querySingle("SELECT task_status FROM analysis_task WHERE public_id = UNHEX(REPLACE('"
                + firstTask + "','-',''))")).isEqualTo("已完成");
        JsonNode entries = body(apiGet("/api/v1/knowledge/entries"));
        assertThat(entries.size()).isEqualTo(1);
        String targetEntryRef = entries.get(0).get("id").asText();
        int entriesBefore = countRows("knowledge_entry");
        int pointsBefore = countRows("knowledge_point");
        int versionsBefore = countRows("knowledge_version");

        // 第二次上传相同内容：分析成功后停在待重复裁决；选择前无任何知识数据变更
        fakeServer.setExtractionContent(extractionJson("重复条目"));
        MvcResult upload2 = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", "b.md", "text/markdown",
                                "# 重复条目".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        assertThat(upload2.getResponse().getStatus()).isEqualTo(202);
        String secondTask = body(upload2).get("tasks").get(0).get("taskId").asText();
        assertThat(worker.processPending()).isEqualTo(1);
        assertThat(querySingle("SELECT task_status FROM analysis_task WHERE public_id = UNHEX(REPLACE('"
                + secondTask + "','-',''))")).isEqualTo("部分完成");
        assertThat(querySingle("SELECT processing_stage FROM analysis_task WHERE public_id = UNHEX(REPLACE('"
                + secondTask + "','-',''))")).isEqualTo("duplicate_decision_pending");
        assertThat(countRows("knowledge_entry")).isEqualTo(entriesBefore);
        assertThat(countRows("knowledge_point")).isEqualTo(pointsBefore);
        assertThat(countRows("knowledge_version")).isEqualTo(versionsBefore);
        JsonNode taskDetail = body(apiGet("/api/v1/material/tasks/" + secondTask));
        assertThat(taskDetail.get("processingStage").asText()).isEqualTo("duplicate_decision_pending");
        assertThat(taskDetail.get("duplicateDecisionDetail").get("candidates").size()).isGreaterThanOrEqualTo(1);
        assertThat(taskDetail.get("duplicateDecisionDetail").get("candidates").get(0).get("entryRef").asText())
                .isEqualTo(targetEntryRef);

        // 合并缺少目标 → 422；非法裁决 → 422
        assertThat(apiPost("/api/v1/material/tasks/" + secondTask + "/duplicate-decision",
                Map.of("decision", "merge", "reason", "缺少目标")).getResponse().getStatus()).isEqualTo(422);
        assertThat(apiPost("/api/v1/material/tasks/" + secondTask + "/duplicate-decision",
                Map.of("decision", "unknown", "reason", "非法")).getResponse().getStatus()).isEqualTo(422);
        // 合并到已有条目：不新增条目，追加新版本，保留旧版本
        MvcResult merged = apiPost("/api/v1/material/tasks/" + secondTask + "/duplicate-decision",
                Map.of("decision", "merge", "targetEntryRef", targetEntryRef, "reason", "合并到已有条目"));
        assertThat(merged.getResponse().getStatus()).isEqualTo(200);
        JsonNode mergedBody = body(merged);
        assertThat(mergedBody.get("decision").asText()).isEqualTo("merge");
        assertThat(mergedBody.get("entryRef").asText()).isEqualTo(targetEntryRef);
        assertThat(mergedBody.get("idempotentReplay").asBoolean()).isFalse();
        assertThat(countRows("knowledge_entry")).isEqualTo(entriesBefore);
        assertThat(Integer.parseInt(querySingle("SELECT COUNT(*) FROM knowledge_version"))).isGreaterThan(versionsBefore);
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_version WHERE knowledge_point_id = "
                + "(SELECT id FROM knowledge_point LIMIT 1)")).isEqualTo("2");
        // 同裁决同目标幂等重放；不同裁决冲突 409
        MvcResult replay = apiPost("/api/v1/material/tasks/" + secondTask + "/duplicate-decision",
                Map.of("decision", "merge", "targetEntryRef", targetEntryRef, "reason", "重复合并"));
        assertThat(replay.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(replay).get("idempotentReplay").asBoolean()).isTrue();
        assertThat(apiPost("/api/v1/material/tasks/" + secondTask + "/duplicate-decision",
                Map.of("decision", "cancel", "reason", "冲突裁决")).getResponse().getStatus()).isEqualTo(409);
        assertThat(countRows("knowledge_entry")).isEqualTo(entriesBefore);

        // 仍作为新条目
        fakeServer.setExtractionContent(extractionJson("重复条目"));
        MvcResult upload3 = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", "c.md", "text/markdown",
                                "# 重复条目".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        String thirdTask = body(upload3).get("tasks").get(0).get("taskId").asText();
        assertThat(worker.processPending()).isEqualTo(1);
        MvcResult newEntry = apiPost("/api/v1/material/tasks/" + thirdTask + "/duplicate-decision",
                Map.of("decision", "new", "reason", "仍作为新条目"));
        assertThat(newEntry.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(newEntry).get("decision").asText()).isEqualTo("new");
        assertThat(body(newEntry).get("entryRef").asText()).isNotEqualTo(targetEntryRef);
        assertThat(countRows("knowledge_entry")).isEqualTo(entriesBefore + 1);
        assertThat(querySingle("SELECT task_status FROM analysis_task WHERE public_id = UNHEX(REPLACE('"
                + thirdTask + "','-',''))")).isEqualTo("已完成");

        // 取消：不产生知识变更，任务取消，重复取消幂等
        fakeServer.setExtractionContent(extractionJson("重复条目"));
        MvcResult upload4 = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", "d.md", "text/markdown",
                                "# 重复条目".getBytes(StandardCharsets.UTF_8)))))
                .andReturn();
        String fourthTask = body(upload4).get("tasks").get(0).get("taskId").asText();
        assertThat(worker.processPending()).isEqualTo(1);
        int entriesBeforeCancel = countRows("knowledge_entry");
        int versionsBeforeCancel = countRows("knowledge_version");
        MvcResult cancelled = apiPost("/api/v1/material/tasks/" + fourthTask + "/duplicate-decision",
                Map.of("decision", "cancel", "reason", "取消重复内容"));
        assertThat(cancelled.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(cancelled).get("taskStatus").asText()).isEqualTo("已取消");
        assertThat(countRows("knowledge_entry")).isEqualTo(entriesBeforeCancel);
        assertThat(countRows("knowledge_version")).isEqualTo(versionsBeforeCancel);
        MvcResult cancelReplay = apiPost("/api/v1/material/tasks/" + fourthTask + "/duplicate-decision",
                Map.of("decision", "cancel", "reason", "重复取消"));
        assertThat(cancelReplay.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(cancelReplay).get("idempotentReplay").asBoolean()).isTrue();
        assertThat(querySingle("SELECT task_status FROM analysis_task WHERE public_id = UNHEX(REPLACE('"
                + fourthTask + "','-',''))")).isEqualTo("已取消");
    }
}
