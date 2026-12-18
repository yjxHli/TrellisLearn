package com.trellislearn.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.ai.application.InvocationVerificationService;
import com.trellislearn.ai.application.ModelGateway;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.identity.application.AuthModels;
import com.trellislearn.support.AbstractMySqlIntegrationTest;
import com.trellislearn.support.AuthenticatedApiTestBase;
import com.trellislearn.support.FakeOpenAiServer;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * T126/T127：ISS-07 O-3 Owner 身份权限与审计主体验证。
 * 默认用户名 owner 与自定义合法用户名唯一 Owner 均通过真实认证会话访问 Q-04；
 * 权限判定基于会话与当前唯一 Owner 账户身份关联，不依赖固定用户名；审计 actor 记录实际会话主体。
 */
class OwnerIdentityO3ApiTest extends AbstractMySqlIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PASSWORD = "Str0ng-Passw0rd!2026";
    private static final String API_KEY = "sk-test-o3-owner-identity-123456";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ModelGateway gateway;

    @Autowired
    private InvocationVerificationService verificationService;

    private FakeOpenAiServer fakeServer;

    @BeforeEach
    void setUp() throws Exception {
        AuthenticatedApiTestBase.resetAllTables();
        fakeServer = new FakeOpenAiServer();
    }

    @AfterEach
    void tearDown() {
        if (fakeServer != null) {
            fakeServer.close();
        }
    }

    private record OwnerSession(String username, String sessionToken, String csrfToken, long ownerId) {
    }

    private OwnerSession initializeAndLogin(String username) throws Exception {
        Map<String, Object> initBody = new LinkedHashMap<>();
        initBody.put("username", username);
        initBody.put("password", PASSWORD);
        initBody.put("totpEnabled", false);
        MvcResult init = mockMvc.perform(post("/api/v1/auth/initialize").with(AuthenticatedApiTestBase.addr("127.0.0.1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(initBody)))
                .andReturn();
        assertThat(init.getResponse().getStatus()).isEqualTo(201);
        Map<String, Object> loginBody = new LinkedHashMap<>();
        loginBody.put("username", username);
        loginBody.put("password", PASSWORD);
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login").with(AuthenticatedApiTestBase.addr("127.0.0.1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(loginBody)))
                .andReturn();
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        String sessionToken = AuthenticatedApiTestBase.cookie(login, "TRELLIS_SESSION");
        String csrfToken = AuthenticatedApiTestBase.cookie(login, "XSRF-TOKEN");
        long ownerId = Long.parseLong(querySingle("SELECT id FROM owner_account"));
        return new OwnerSession(username, sessionToken, csrfToken, ownerId);
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor authed(OwnerSession session) {
        return request -> {
            request.setRemoteAddr("127.0.0.1");
            request.setCookies(new Cookie("TRELLIS_SESSION", session.sessionToken()),
                    new Cookie("XSRF-TOKEN", session.csrfToken()));
            request.addHeader("X-CSRF-Token", session.csrfToken());
            return request;
        };
    }

    private MvcResult apiGet(OwnerSession session, String url) throws Exception {
        return mockMvc.perform(get(url).with(authed(session))).andReturn();
    }

    private MvcResult apiPost(OwnerSession session, String url, Object body) throws Exception {
        return mockMvc.perform(post(url).with(authed(session))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "{}" : JSON.writeValueAsString(body))).andReturn();
    }

    private MvcResult apiPut(OwnerSession session, String url, Object body) throws Exception {
        return mockMvc.perform(put(url).with(authed(session))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "{}" : JSON.writeValueAsString(body))).andReturn();
    }

    private JsonNode body(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString());
    }

    private String querySingle(String sql) throws Exception {
        try (var connection = com.trellislearn.persistence.MySqlTestSupport.openConnection();
             var statement = connection.createStatement();
             var rs = statement.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private ModelGateway.PreparedInvocation prepareUnknownInvocationForOwner(OwnerSession session, long businessId)
            throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("displayName", "o3-model");
        payload.put("providerName", "local");
        payload.put("protocolType", "openai_compatible");
        payload.put("apiBaseUrl", fakeServer.baseUrl());
        payload.put("apiKey", API_KEY);
        payload.put("modelId", "fake-model-1");
        payload.put("enabled", true);
        MvcResult created = apiPost(session, "/api/v1/settings/models", payload);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        String modelId = body(created).get("id").asText();
        assertThat(apiPost(session, "/api/v1/settings/models/" + modelId + "/test", Map.of())
                .getResponse().getStatus()).isEqualTo(200);
        assertThat(apiPut(session, "/api/v1/settings/model-purposes", Map.of("mappings",
                List.of(Map.of("purposeCode", "knowledge_extraction", "modelConfigRef", modelId,
                        "priorityOrder", 1)))).getResponse().getStatus()).isEqualTo(200);
        List<Map<String, Object>> policies = new ArrayList<>();
        policies.add(Map.of("scopeType", "global", "periodType", "daily", "tokenLimit", 5000, "enabled", true));
        policies.add(Map.of("scopeType", "request", "periodType", "per_request", "tokenLimit", 1000, "enabled", true));
        assertThat(apiPut(session, "/api/v1/settings/ai-quotas", Map.of("policies", policies))
                .getResponse().getStatus()).isEqualTo(200);
        fakeServer.setMode(FakeOpenAiServer.Mode.TIMEOUT);
        ModelGateway.PreparedInvocation prepared = gateway.prepare(new ModelGateway.PrepareRequest(
                "test", businessId, "o3-key-" + businessId, "test", "knowledge_extraction", 100, 100, null));
        ModelGateway.ExecutionResult result = gateway.executeByRequestId(prepared.requestId(),
                new ModelGateway.Prompt("系统提示词", "O3 测试资料", null, null, 100));
        assertThat(result.status()).isEqualTo("running");
        assertThat(result.usageTruthStatus()).isEqualTo("pending_verification");
        return prepared;
    }

    private void verifyOwnerAccessAndAuditActor(String username, long businessId) throws Exception {
        OwnerSession session = initializeAndLogin(username);
        ModelGateway.PreparedInvocation prepared = prepareUnknownInvocationForOwner(session, businessId);
        MvcResult pending = apiGet(session, "/api/v1/settings/ai-invocations/pending-verification");
        assertThat(pending.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(pending).get("items").toString()).contains(prepared.requestId())
                .doesNotContain(API_KEY);
        Map<String, Object> verifyBody = new LinkedHashMap<>();
        verifyBody.put("outcome", "C");
        verifyBody.put("executionOutcome", "succeeded");
        verifyBody.put("evidenceRef", "provider-console-success");
        verifyBody.put("reason", "证据支持执行成功但用量不可得");
        verifyBody.put("confirmation", "confirm");
        MvcResult verified = apiPost(session, "/api/v1/settings/ai-invocations/" + prepared.requestId()
                + "/verification", verifyBody);
        assertThat(verified.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(verified).get("status").asText()).isEqualTo("succeeded");
        assertThat(body(verified).get("usageTruthStatus").asText()).isEqualTo("unavailable");
        assertThat(querySingle("SELECT actor FROM audit_event ORDER BY id DESC LIMIT 1")).isEqualTo(username);
        assertThat(querySingle("SELECT action_type FROM audit_event ORDER BY id DESC LIMIT 1"))
                .isEqualTo("manual_verification");
        assertThat(querySingle("SELECT COUNT(*) FROM ai_usage_record")).isEqualTo("0");
    }

    @Test
    void defaultUsernameOwnerCanAccessPaperVerificationAndAuditActorIsOwner() throws Exception {
        verifyOwnerAccessAndAuditActor("owner", 9401L);
    }

    @Test
    void customUsernameOwnerCanAccessPaperVerificationAndAuditActorMatchesSession() throws Exception {
        verifyOwnerAccessAndAuditActor("custom-owner", 9402L);
    }

    @Test
    void unauthenticatedIs401AndMismatchedSessionOwnerIdentityIs403WithoutLeak() throws Exception {
        OwnerSession session = initializeAndLogin("owner");
        ModelGateway.PreparedInvocation prepared = prepareUnknownInvocationForOwner(session, 9403L);
        // 未认证 401
        assertThat(mockMvc.perform(get("/api/v1/settings/ai-invocations/pending-verification"))
                .andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(mockMvc.perform(post("/api/v1/settings/ai-invocations/" + prepared.requestId()
                + "/verification")).andReturn().getResponse().getStatus()).isEqualTo(401);
        // 防御性 403：会话 ownerId 与当前唯一 Owner 账户不匹配（服务层直接验证，不通过改用户名模拟）
        AuthModels.AuthenticatedSession mismatched = new AuthModels.AuthenticatedSession(1L,
                session.ownerId() + 999L, "owner", false);
        assertThatThrownBy(() -> verificationService.listPending(null, null, null, null, null, mismatched))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        assertThatThrownBy(() -> verificationService.verify(prepared.requestId(),
                new InvocationVerificationService.VerificationCommand("A", 50L, "ev", "越权", "confirm", null),
                mismatched))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        // 403 防御路径不改写状态、不产生审计/账本/用量
        assertThat(querySingle("SELECT status FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "'"))
                .isEqualTo("running");
        assertThat(querySingle("SELECT COUNT(*) FROM audit_event")).isEqualTo("0");
        assertThat(querySingle("SELECT COUNT(*) FROM ai_usage_record")).isEqualTo("0");
        // 真实自定义用户名 Owner 访问仍正常
        assertThat(apiGet(session, "/api/v1/settings/ai-invocations/pending-verification")
                .getResponse().getStatus()).isEqualTo(200);
    }
}
