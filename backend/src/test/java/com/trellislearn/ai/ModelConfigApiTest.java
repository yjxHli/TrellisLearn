package com.trellislearn.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.support.AuthenticatedApiTestBase;
import com.trellislearn.support.FakeOpenAiServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T020：模型配置、连接/能力分离、API Key 保护、用途映射与配额测试（AC-79/80/83/125/126/132/134）。
 */
class ModelConfigApiTest extends AuthenticatedApiTestBase {

    private static final String API_KEY = "sk-test-supersecret-key-1234567890";
    private FakeOpenAiServer fakeServer;

    @BeforeEach
    void startFakeServer() {
        fakeServer = new FakeOpenAiServer();
    }

    @AfterEach
    void stopFakeServer() {
        fakeServer.close();
    }

    private Map<String, Object> modelPayload(String displayName, String baseUrl, String apiKey) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("displayName", displayName);
        payload.put("providerName", "local-openai-compatible");
        payload.put("protocolType", "openai_compatible");
        payload.put("apiBaseUrl", baseUrl);
        payload.put("apiKey", apiKey);
        payload.put("modelId", "fake-model-1");
        payload.put("enabled", true);
        return payload;
    }

    private JsonNode createModel(String displayName, String baseUrl, String apiKey) throws Exception {
        MvcResult result = apiPost("/api/v1/settings/models", modelPayload(displayName, baseUrl, apiKey));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return body(result);
    }

    private JsonNode createTestedModel() throws Exception {
        JsonNode model = createModel("fake-model", fakeServer.baseUrl(), API_KEY);
        String id = model.get("id").asText();
        MvcResult tested = apiPost("/api/v1/settings/models/" + id + "/test", Map.of());
        assertThat(tested.getResponse().getStatus()).isEqualTo(200);
        return model;
    }

    private void putPurposes(List<Map<String, Object>> mappings, int expectedStatus) throws Exception {
        MvcResult result = apiPut("/api/v1/settings/model-purposes", Map.of("mappings", mappings));
        assertThat(result.getResponse().getStatus()).isEqualTo(expectedStatus);
    }

    @Test
    void modelConfigCrudMasksApiKeyAndNeverReturnsPlaintext() throws Exception {
        // AC-79 / AC-83 / AC-126：API Key 不得出现在响应、日志、浏览器；后端加密保存
        JsonNode created = createModel("文本模型", fakeServer.baseUrl(), API_KEY);
        String id = created.get("id").asText();
        assertThat(created.get("apiKeyConfigured").asBoolean()).isTrue();
        assertThat(created.get("apiKeyMasked").asText()).isEqualTo("***");
        assertThat(created.toString()).doesNotContain(API_KEY);

        MvcResult list = apiGet("/api/v1/settings/models");
        assertThat(list.getResponse().getContentAsString()).doesNotContain(API_KEY);
        assertThat(body(list).size()).isEqualTo(1);

        String ciphertext = querySingle("SELECT api_key_ciphertext FROM ai_model_config");
        assertThat(ciphertext).isNotBlank().isNotEqualTo(API_KEY).doesNotContain(API_KEY);
        assertThat(querySingle("SELECT api_key_key_version_id FROM ai_model_config")).isNotBlank();
        assertThat(querySingle("SELECT deletion_domain FROM key_group WHERE group_code = 'model_credential'"))
                .isEqualTo("model_credential");

        // 修改密钥：以新密钥替换，旧密钥不回显
        String newKey = "sk-test-rotated-key-0987654321";
        MvcResult patched = apiPatch("/api/v1/settings/models/" + id, Map.of("apiKey", newKey, "displayName", "新名称"));
        assertThat(patched.getResponse().getStatus()).isEqualTo(200);
        assertThat(patched.getResponse().getContentAsString()).doesNotContain(newKey).doesNotContain(API_KEY);
        assertThat(body(patched).get("displayName").asText()).isEqualTo("新名称");
        // 连接配置变更后能力状态失效，需重新验证
        assertThat(body(patched).get("connectionStatus").asText()).isEqualTo("untested");
    }

    @Test
    void modelUrlValidationRejectsUnsafeTargets() throws Exception {
        // AC-131：拒绝危险协议、嵌入式凭据、云元数据地址、未授权内部 HTTP
        assertThat(apiPost("/api/v1/settings/models",
                modelPayload("bad1", "file:///etc/passwd", API_KEY)).getResponse().getStatus()).isEqualTo(422);
        assertThat(apiPost("/api/v1/settings/models",
                modelPayload("bad2", "https://user:pass@example.com/v1", API_KEY)).getResponse().getStatus()).isEqualTo(422);
        assertThat(apiPost("/api/v1/settings/models",
                modelPayload("bad3", "http://169.254.169.254/latest", API_KEY)).getResponse().getStatus()).isEqualTo(422);
        assertThat(apiPost("/api/v1/settings/models",
                modelPayload("bad4", "http://example.com/v1", API_KEY)).getResponse().getStatus()).isEqualTo(422);
        assertThat(countRows("ai_model_config")).isZero();
    }

    @Test
    void connectionAndCapabilityValidationAreSeparated() throws Exception {
        // AC-125 / AC-132：连接状态与文本/视觉/流式/用量返回能力分别记录
        JsonNode created = createModel("cap-model", fakeServer.baseUrl(), API_KEY);
        String id = created.get("id").asText();
        assertThat(created.get("connectionStatus").asText()).isEqualTo("untested");
        assertThat(created.get("capabilityValidation").get("text").asText()).isEqualTo("untested");
        assertThat(created.get("capabilityValidation").get("vision").asText()).isEqualTo("untested");

        MvcResult tested = apiPost("/api/v1/settings/models/" + id + "/test", Map.of());
        JsonNode testedBody = body(tested);
        assertThat(testedBody.get("connectionStatus").asText()).isEqualTo("connected");
        assertThat(testedBody.get("capabilityValidation").get("text").asText()).isEqualTo("passed");
        assertThat(testedBody.get("capabilityValidation").get("vision").asText()).isEqualTo("passed");
        assertThat(testedBody.get("capabilityValidation").get("streaming").asText()).isEqualTo("passed");
        assertThat(testedBody.get("capabilityValidation").get("usage_return").asText()).isEqualTo("passed");
        assertThat(tested.getResponse().getContentAsString()).doesNotContain(API_KEY);
        assertThat(fakeServer.lastAuthorization()).isEqualTo("Bearer " + API_KEY);

        // 认证失败：连接失败且文本能力失败，不推导其他能力通过
        fakeServer.setMode(FakeOpenAiServer.Mode.ERROR_401);
        JsonNode failed = body(apiPost("/api/v1/settings/models/" + id + "/test", Map.of()));
        assertThat(failed.get("connectionStatus").asText()).isEqualTo("auth_failed");
        assertThat(failed.get("capabilityValidation").get("text").asText()).isEqualTo("failed");
        assertThat(failed.toString()).doesNotContain(API_KEY);
    }

    @Test
    void purposeMappingRequiresValidatedCapability() throws Exception {
        // AC-80 / AC-100：能力未验证或不满足时阻止用途映射
        JsonNode untested = createModel("untested-model", fakeServer.baseUrl(), API_KEY);
        String untestedId = untested.get("id").asText();
        putPurposes(List.of(Map.of("purposeCode", "knowledge_extraction", "modelConfigRef", untestedId)), 422);
        putPurposes(List.of(Map.of("purposeCode", "image_parse", "modelConfigRef", untestedId)), 422);
        putPurposes(List.of(Map.of("purposeCode", "unknown_purpose", "modelConfigRef", untestedId)), 422);

        // 仅验证文本能力：知识抽取可映射，图片解析（视觉）仍被阻止
        apiPost("/api/v1/settings/models/" + untestedId + "/test", Map.of("capabilities", List.of("text")));
        putPurposes(List.of(Map.of("purposeCode", "knowledge_extraction", "modelConfigRef", untestedId)), 200);
        putPurposes(List.of(Map.of("purposeCode", "knowledge_extraction", "modelConfigRef", untestedId),
                Map.of("purposeCode", "image_parse", "modelConfigRef", untestedId)), 422);

        // 验证视觉能力后可映射
        apiPost("/api/v1/settings/models/" + untestedId + "/test",
                Map.of("capabilities", List.of("text", "vision")));
        putPurposes(List.of(Map.of("purposeCode", "knowledge_extraction", "modelConfigRef", untestedId),
                Map.of("purposeCode", "image_parse", "modelConfigRef", untestedId, "priorityOrder", 1)), 200);
        JsonNode mappings = body(apiGet("/api/v1/settings/model-purposes"));
        assertThat(mappings.size()).isEqualTo(2);
        assertThat(mappings.toString()).contains("knowledge_extraction").contains("image_parse");
    }

    @Test
    void deleteModelBlockedWhenReferencedByPurposeMapping() throws Exception {
        // AC-84：仍被用途映射引用的模型不得直接删除
        JsonNode model = createTestedModel();
        String id = model.get("id").asText();
        putPurposes(List.of(Map.of("purposeCode", "knowledge_extraction", "modelConfigRef", id)), 200);

        MvcResult blocked = apiDelete("/api/v1/settings/models/" + id);
        assertThat(blocked.getResponse().getStatus()).isEqualTo(409);

        putPurposes(List.of(), 200);
        MvcResult deleted = apiDelete("/api/v1/settings/models/" + id);
        assertThat(deleted.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(deleted).get("deleted").asBoolean()).isTrue();
        assertThat(countRows("ai_model_config")).isZero();
    }

    @Test
    void missingModelForPurposeNeverFallsBackSilently() throws Exception {
        // AC-134 / REQ-106：未配置用途模型时显式失败，不调用其他模型
        createTestedModel();
        MvcResult mappings = apiPut("/api/v1/settings/model-purposes",
                Map.of("mappings", List.of(Map.of("purposeCode", "knowledge_extraction",
                        "modelConfigRef", body(apiGet("/api/v1/settings/models")).get(0).get("id").asText()))));
        assertThat(mappings.getResponse().getStatus()).isEqualTo(200);
        // 删除/禁用映射模型后，分析任务应显式失败且不调用任何模型
        String modelId = body(apiGet("/api/v1/settings/models")).get(0).get("id").asText();
        apiPatch("/api/v1/settings/models/" + modelId, Map.of("enabled", false));
        int before = fakeServer.requestCount();
        MvcResult upload = mockMvc.perform(authed(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/v1/material/files")
                        .file(new org.springframework.mock.web.MockMultipartFile("files", "a.md", "text/markdown",
                                "# 标题\n\n内容".getBytes()))))
                .andReturn();
        assertThat(upload.getResponse().getStatus()).isEqualTo(202);
        String taskId = body(upload).get("tasks").get(0).get("taskId").asText();
        analysisTaskWorker.processPending();
        JsonNode detail = body(apiGet("/api/v1/material/tasks/" + taskId));
        assertThat(detail.get("taskStatus").asText()).isEqualTo("失败");
        assertThat(detail.get("failureCategory").asText()).isEqualTo("model_or_quota_blocked");
        assertThat(fakeServer.requestCount()).isEqualTo(before);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.trellislearn.material.application.AnalysisTaskWorker analysisTaskWorker;
}
