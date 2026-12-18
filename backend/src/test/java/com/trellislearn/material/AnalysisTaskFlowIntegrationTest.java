package com.trellislearn.material;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.material.application.AnalysisTaskWorker;
import com.trellislearn.material.application.FileStorage;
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
 * T018/T019/T021：资料异步分析全链路（任务状态、AITask/AIInvocation 追踪、失败保留、合法重试、未知结果、无静默切换）。
 */
class AnalysisTaskFlowIntegrationTest extends AuthenticatedApiTestBase {

    private static final String API_KEY = "sk-test-analysis-key-123456";

    @Autowired
    private AnalysisTaskWorker worker;
    @Autowired
    private FileStorage fileStorage;

    private FakeOpenAiServer fakeServer;

    @BeforeEach
    void startFakeServer() {
        fakeServer = new FakeOpenAiServer();
    }

    @AfterEach
    void stopFakeServer() {
        fakeServer.close();
    }

    private void configureModelAndPurposes(List<String> purposes) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("displayName", "analysis-model");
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
        List<Map<String, Object>> mappings = new ArrayList<>();
        int order = 1;
        for (String purpose : purposes) {
            mappings.add(Map.of("purposeCode", purpose, "modelConfigRef", modelId, "priorityOrder", order++));
        }
        assertThat(apiPut("/api/v1/settings/model-purposes", Map.of("mappings", mappings)).getResponse().getStatus())
                .isEqualTo(200);
    }

    private String uploadMarkdown(String content) throws Exception {
        MvcResult result = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", "note.md", "text/markdown",
                                content.getBytes(StandardCharsets.UTF_8)))
                        .param("instruction", "提取知识点")))
                .andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(202);
        return body(result).get("tasks").get(0).get("taskId").asText();
    }

    @Test
    void markdownAnalysisSucceedsWithArtifactAndCallTrace() throws Exception {
        // AC-75 / AC-81 / REQ-02 / NFR-18：Markdown 走知识抽取用途，不调用视觉模型
        configureModelAndPurposes(List.of("knowledge_extraction", "image_parse"));
        String taskId = uploadMarkdown("# 线性代数\n\n矩阵乘法与向量空间。");

        assertThat(worker.processPending()).isEqualTo(1);

        JsonNode detail = body(apiGet("/api/v1/material/tasks/" + taskId));
        assertThat(detail.get("taskStatus").asText()).isEqualTo("已完成");
        assertThat(detail.get("processingStage").asText()).isEqualTo("completed");
        assertThat(detail.get("failureCategory").isNull()).isTrue();
        assertThat(detail.get("aiTask").get("taskRef").asText()).isNotBlank();
        assertThat(detail.get("aiTask").get("invocations").size()).isEqualTo(1);
        JsonNode invocation = detail.get("aiTask").get("invocations").get(0);
        assertThat(invocation.get("status").asText()).isEqualTo("succeeded");
        assertThat(invocation.get("usageTruthStatus").asText()).isEqualTo("actual");
        assertThat(invocation.get("purposeCode").asText()).isEqualTo("knowledge_extraction");
        assertThat(invocation.get("requestId").asText()).isNotBlank();
        assertThat(invocation.get("retryOfRequestId").isNull()).isTrue();
        assertThat(invocation.get("providerRequestId").asText()).isNotBlank();
        assertThat(detail.get("artifacts").size()).isEqualTo(1);
        assertThat(detail.get("artifacts").get(0).get("versionNumber").asInt()).isEqualTo(1);
        assertThat(detail.get("artifacts").get(0).get("processingStatus").asText()).isEqualTo("completed");

        // 解析产物已落盘且与来源文件关联
        String artifactPath = querySingle("SELECT storage_path FROM parsing_artifact");
        assertThat(fileStorage.read(artifactPath)).isNotEmpty();
        assertThat(querySingle("SELECT COUNT(*) FROM parsing_artifact WHERE original_file_id = "
                + "(SELECT id FROM original_file LIMIT 1)")).isEqualTo("1");
        // 状态历史追加保存
        assertThat(querySingle("SELECT COUNT(*) FROM analysis_task_history")).isEqualTo("3");
        // 三层标识：AnalysisTask -> AITask -> AIInvocation
        assertThat(countRows("analysis_task")).isEqualTo(1);
        assertThat(countRows("ai_task")).isEqualTo(1);
        assertThat(countRows("ai_invocation")).isEqualTo(1);
        assertThat(countRows("ai_usage_record")).isEqualTo(1);
        // Markdown 调用不携带图片，不触发视觉链路
        assertThat(fakeServer.lastRequestBody()).doesNotContain("image_url");
        // 响应与产物不泄露 API Key
        assertThat(detail.toString()).doesNotContain(API_KEY);
        String artifactContent = new String(fileStorage.read(artifactPath), StandardCharsets.UTF_8);
        assertThat(artifactContent).contains("entryTitle").doesNotContain(API_KEY);
    }

    @Test
    void pngAnalysisUsesImageParseVisionPurpose() throws Exception {
        // SCN-01：PNG 进入视觉解析用途
        configureModelAndPurposes(List.of("knowledge_extraction", "image_parse"));
        MvcResult upload = mockMvc.perform(authed(multipart("/api/v1/material/files")
                        .file(new MockMultipartFile("files", "image.png", "image/png",
                                MaterialUploadApiTest.validPng(64, 64)))))
                .andReturn();
        assertThat(upload.getResponse().getStatus()).isEqualTo(202);
        String taskId = body(upload).get("tasks").get(0).get("taskId").asText();

        assertThat(worker.processPending()).isEqualTo(1);
        JsonNode detail = body(apiGet("/api/v1/material/tasks/" + taskId));
        assertThat(detail.get("taskStatus").asText()).isEqualTo("已完成");
        assertThat(detail.get("aiTask").get("invocations").get(0).get("purposeCode").asText())
                .isEqualTo("image_parse");
        assertThat(fakeServer.lastRequestBody()).contains("image_url").contains("data:image/png;base64,");
    }

    @Test
    void failureRetainsOriginalFileAndRetryReusesBusinessTaskWithNewInvocation() throws Exception {
        // AC-75 / AC-105 / plan 5.5.1：失败显式记录且保留原文件；重试复用 AITask、新建 AIInvocation 并追溯 retryOfRequestId
        configureModelAndPurposes(List.of("knowledge_extraction"));
        fakeServer.setMode(FakeOpenAiServer.Mode.ERROR_500);
        String taskId = uploadMarkdown("# 失败重试示例\n\n内容若干。");
        int afterSetup = fakeServer.requestCount();
        assertThat(worker.processPending()).isEqualTo(1);

        JsonNode failed = body(apiGet("/api/v1/material/tasks/" + taskId));
        assertThat(failed.get("taskStatus").asText()).isEqualTo("失败");
        assertThat(failed.get("failureCategory").asText()).isEqualTo("server_error");
        assertThat(failed.get("failureReason").asText()).isNotBlank();
        assertThat(countRows("original_file")).isEqualTo(1);
        assertThat(countRows("parsing_artifact")).isZero();
        assertThat(fakeServer.requestCount()).isEqualTo(afterSetup + 1);
        String originalPath = querySingle("SELECT storage_path FROM original_file");
        assertThat(fileStorage.read(originalPath)).isNotEmpty();
        String aiTaskRef = failed.get("aiTask").get("taskRef").asText();
        String firstRequestId = failed.get("aiTask").get("invocations").get(0).get("requestId").asText();
        assertThat(failed.get("aiTask").get("invocations").get(0).get("status").asText()).isEqualTo("failed");

        fakeServer.setMode(FakeOpenAiServer.Mode.SUCCESS_WITH_USAGE);
        MvcResult retry = apiPost("/api/v1/material/tasks/" + taskId + "/retry", Map.of("reason", "服务商临时故障后重试"));
        assertThat(retry.getResponse().getStatus()).isEqualTo(200);
        JsonNode retryBody = body(retry);
        assertThat(retryBody.get("aiTaskRef").asText()).isEqualTo(aiTaskRef);
        assertThat(retryBody.get("retryOfRequestId").asText()).isEqualTo(firstRequestId);
        assertThat(retryBody.get("requestId").asText()).isNotBlank().isNotEqualTo(firstRequestId);
        assertThat(retryBody.get("taskStatus").asText()).isEqualTo("待执行");
        String newRequestId = retryBody.get("requestId").asText();

        assertThat(worker.processPending()).isEqualTo(1);
        JsonNode detail = body(apiGet("/api/v1/material/tasks/" + taskId));
        assertThat(detail.get("taskStatus").asText()).isEqualTo("已完成");
        assertThat(detail.get("aiTask").get("invocations").size()).isEqualTo(2);
        JsonNode latest = detail.get("aiTask").get("invocations").get(0);
        assertThat(latest.get("requestId").asText()).isEqualTo(newRequestId);
        assertThat(latest.get("retryOfRequestId").asText()).isEqualTo(firstRequestId);
        assertThat(latest.get("status").asText()).isEqualTo("succeeded");
        JsonNode first = detail.get("aiTask").get("invocations").get(1);
        assertThat(first.get("requestId").asText()).isEqualTo(firstRequestId);
        assertThat(first.get("status").asText()).isEqualTo("failed");

        // 复用 AITask、新建调用、不重复写入用量与知识产物
        assertThat(countRows("ai_task")).isEqualTo(1);
        assertThat(countRows("ai_invocation")).isEqualTo(2);
        assertThat(countRows("ai_usage_record")).isEqualTo(1);
        assertThat(countRows("parsing_artifact")).isEqualTo(1);
        String lastHistory = querySingle("SELECT stage FROM analysis_task_history ORDER BY id DESC LIMIT 1");
        assertThat(lastHistory).isEqualTo("completed");
    }

    @Test
    void unknownProviderResultStaysPendingVerificationWithoutAutoRetry() throws Exception {
        // Q-04 触发边界 / AC-105：超时结果未知不置成功、不释放、不自动重发
        configureModelAndPurposes(List.of("knowledge_extraction"));
        fakeServer.setMode(FakeOpenAiServer.Mode.TIMEOUT);
        String taskId = uploadMarkdown("# 超时示例\n\n内容若干。");
        int before = fakeServer.requestCount();
        assertThat(worker.processPending()).isEqualTo(1);

        JsonNode detail = body(apiGet("/api/v1/material/tasks/" + taskId));
        assertThat(detail.get("taskStatus").asText()).isEqualTo("失败");
        assertThat(detail.get("processingStage").asText()).isEqualTo("awaiting_verification");
        assertThat(detail.get("failureCategory").asText()).isEqualTo("timeout");
        JsonNode invocation = detail.get("aiTask").get("invocations").get(0);
        assertThat(invocation.get("status").asText()).isEqualTo("running");
        assertThat(invocation.get("usageTruthStatus").asText()).isEqualTo("pending_verification");
        assertThat(fakeServer.requestCount()).isEqualTo(before + 1);
        // 不自动重试：再次轮询没有待执行任务
        assertThat(worker.processPending()).isZero();
        assertThat(fakeServer.requestCount()).isEqualTo(before + 1);
    }

    @Test
    void invalidExtractionOutputFailsExplicitlyWithoutFakeEntry() throws Exception {
        // SCN-01 异常：无法提取有效内容必须失败，不得生成伪造/空白成功条目
        configureModelAndPurposes(List.of("knowledge_extraction"));
        fakeServer.setMode(FakeOpenAiServer.Mode.SUCCESS_INVALID_EXTRACTION_JSON);
        String taskId = uploadMarkdown("# 无效输出示例\n\n内容。");
        assertThat(worker.processPending()).isEqualTo(1);
        JsonNode detail = body(apiGet("/api/v1/material/tasks/" + taskId));
        assertThat(detail.get("taskStatus").asText()).isEqualTo("失败");
        assertThat(detail.get("failureCategory").asText()).isEqualTo("invalid_extraction_result");
        assertThat(detail.get("processingStage").asText()).isEqualTo("extraction_failed");
        assertThat(detail.get("artifacts").size()).isZero();
        assertThat(countRows("parsing_artifact")).isZero();
    }

    @Test
    void missingModelConfigurationFailsExplicitlyWithoutCallingProvider() throws Exception {
        // AC-85 / REQ-106：无可用模型时明确失败，不调用未配置模型
        String taskId = uploadMarkdown("# 无模型示例\n\n内容。");
        assertThat(worker.processPending()).isEqualTo(1);
        JsonNode detail = body(apiGet("/api/v1/material/tasks/" + taskId));
        assertThat(detail.get("taskStatus").asText()).isEqualTo("失败");
        assertThat(detail.get("failureCategory").asText()).isEqualTo("model_or_quota_blocked");
        assertThat(detail.get("failureReason").asText()).contains("不会自动切换");
        assertThat(countRows("ai_invocation")).isZero();
    }
}
