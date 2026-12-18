package com.trellislearn.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.ai.application.ModelGateway;
import com.trellislearn.common.error.ConflictException;
import com.trellislearn.support.AuthenticatedApiTestBase;
import com.trellislearn.support.FakeOpenAiServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T020/T021：配额预留/结算/释放、用量真实性、结果未知与短事务边界（AC-81/82/83/133）。
 */
class ModelGatewayQuotaTest extends AuthenticatedApiTestBase {

    private static final String API_KEY = "sk-test-gateway-key-123456";

    @Autowired
    private ModelGateway gateway;

    private FakeOpenAiServer fakeServer;

    @BeforeEach
    void startFakeServer() {
        fakeServer = new FakeOpenAiServer();
    }

    @AfterEach
    void stopFakeServer() {
        fakeServer.close();
    }

    private JsonNode configureModelAndPurpose(String purpose) throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("displayName", "gateway-model");
        payload.put("providerName", "local");
        payload.put("protocolType", "openai_compatible");
        payload.put("apiBaseUrl", fakeServer.baseUrl());
        payload.put("apiKey", API_KEY);
        payload.put("modelId", "fake-model-1");
        payload.put("enabled", true);
        Map<String, Object> price = new LinkedHashMap<>();
        price.put("inputPricePerMillion", 1);
        price.put("outputPricePerMillion", 2);
        price.put("currencyCode", "CNY");
        payload.put("price", price);
        MvcResult created = apiPost("/api/v1/settings/models", payload);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        String modelId = body(created).get("id").asText();
        MvcResult tested = apiPost("/api/v1/settings/models/" + modelId + "/test", Map.of());
        assertThat(tested.getResponse().getStatus()).isEqualTo(200);
        MvcResult mapped = apiPut("/api/v1/settings/model-purposes",
                Map.of("mappings", List.of(Map.of("purposeCode", purpose, "modelConfigRef", modelId))));
        assertThat(mapped.getResponse().getStatus()).isEqualTo(200);
        return body(created);
    }

    private void putGlobalAndModelQuota(String modelId, long globalDaily, long perRequest) throws Exception {
        List<Map<String, Object>> policies = new ArrayList<>();
        if (globalDaily > 0) {
            policies.add(Map.of("scopeType", "global", "periodType", "daily", "tokenLimit", globalDaily,
                    "enabled", true));
        }
        if (perRequest > 0) {
            policies.add(Map.of("scopeType", "request", "periodType", "per_request", "tokenLimit", perRequest,
                    "enabled", true));
        }
        MvcResult result = apiPut("/api/v1/settings/ai-quotas", Map.of("policies", policies));
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void prepareAndExecuteSettlesActualUsageWithCostAndLedger() throws Exception {
        // AC-81 / AC-133：调用前预留，真实用量结算并释放差额，费用仅在单价配置时计算
        JsonNode model = configureModelAndPurpose("knowledge_extraction");
        putGlobalAndModelQuota(model.get("id").asText(), 5000, 2000);

        ModelGateway.PreparedInvocation prepared = gateway.prepare(new ModelGateway.PrepareRequest(
                "test", 1001L, "key-1", "test", "knowledge_extraction", 100, 200, null));
        assertThat(prepared.requestId()).isNotBlank();
        assertThat(prepared.retryOfRequestId()).isNull();

        // 预留已落账
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE event_type = 'reserve'"))
                .isEqualTo("2");
        assertThat(querySingle("SELECT status FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "'"))
                .isEqualTo("pending");

        ModelGateway.ExecutionResult result = gateway.executeByRequestId(prepared.requestId(),
                new ModelGateway.Prompt("system", "用户资料内容", null, null, 200));
        assertThat(result.status()).isEqualTo("succeeded");
        assertThat(result.usageTruthStatus()).isEqualTo("actual");

        JsonNode task = body(apiGet("/api/v1/settings/ai-tasks/" + prepared.taskRef()));
        JsonNode invocation = task.get("invocations").get(0);
        assertThat(invocation.get("status").asText()).isEqualTo("succeeded");
        assertThat(invocation.get("usageTruthStatus").asText()).isEqualTo("actual");
        assertThat(invocation.get("inputTokens").asLong()).isEqualTo(10);
        assertThat(invocation.get("outputTokens").asLong()).isEqualTo(20);
        assertThat(invocation.get("totalTokens").asLong()).isEqualTo(30);
        // (10 * 1 + 20 * 2) / 1,000,000 = 0.00005
        assertThat(invocation.get("estimatedCost").decimalValue()).isEqualByComparingTo("0.00005000");
        assertThat(invocation.get("currencyCode").asText()).isEqualTo("CNY");
        assertThat(fakeServer.lastAuthorization()).isEqualTo("Bearer " + API_KEY);

        // 用量记录与账本：reserve + settle，每条策略净消耗=真实用量 30
        assertThat(querySingle("SELECT usage_status FROM ai_usage_record")).isEqualTo("actual");
        assertThat(querySingle("SELECT COUNT(*) FROM (SELECT policy_id FROM ai_quota_ledger "
                + "GROUP BY policy_id HAVING SUM(delta_tokens) = 30) t")).isEqualTo("2");
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE event_type = 'settle'"))
                .isEqualTo("2");

        JsonNode usage = body(apiGet("/api/v1/settings/ai-usage"));
        assertThat(usage.size()).isEqualTo(1);
        assertThat(usage.get(0).get("totalTokens").asLong()).isEqualTo(30);
    }

    @Test
    void successWithoutUsageIsMarkedEstimatedAndNeverFakeActual() throws Exception {
        // AC-81：无法获取真实用量时标记估算，不伪造真实用量记录
        JsonNode model = configureModelAndPurpose("knowledge_extraction");
        putGlobalAndModelQuota(model.get("id").asText(), 5000, 0);
        fakeServer.setMode(FakeOpenAiServer.Mode.SUCCESS_NO_USAGE);
        ModelGateway.PreparedInvocation prepared = gateway.prepare(new ModelGateway.PrepareRequest(
                "test", 1002L, "key-2", "test", "knowledge_extraction", 50, 100, null));
        ModelGateway.ExecutionResult result = gateway.executeByRequestId(prepared.requestId(),
                new ModelGateway.Prompt("system", "资料内容若干", null, null, 100));
        assertThat(result.status()).isEqualTo("succeeded");
        assertThat(result.usageTruthStatus()).isEqualTo("estimated");
        assertThat(querySingle("SELECT usage_truth_status FROM ai_invocation WHERE request_id = '"
                + prepared.requestId() + "'")).isEqualTo("estimated");
        assertThat(countRows("ai_usage_record")).isZero();
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE event_type = 'settle'"))
                .isEqualTo("1");
    }

    @Test
    void quotaPrecheckBlocksBeforeCallingProvider() throws Exception {
        // AC-82：剩余额度不足时在调用前阻止，不得先调用后告知超额
        JsonNode model = configureModelAndPurpose("knowledge_extraction");
        putGlobalAndModelQuota(model.get("id").asText(), 120, 1000);
        int before = fakeServer.requestCount();
        assertThatThrownBy(() -> gateway.prepare(new ModelGateway.PrepareRequest(
                "test", 1003L, "key-3", "test", "knowledge_extraction", 100, 200, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("配额不足");
        assertThat(fakeServer.requestCount()).isEqualTo(before);
        assertThat(countRows("ai_invocation")).isZero();
        assertThat(countRows("ai_quota_ledger")).isZero();
    }

    @Test
    void concurrentReservationsNeverOversellGlobalQuota() throws Exception {
        // NFR-16 / AC-133：并发争用最后额度不超卖
        JsonNode model = configureModelAndPurpose("knowledge_extraction");
        // 每次预留 200 tokens，全局上限 300 → 仅允许 1 个成功
        putGlobalAndModelQuota(model.get("id").asText(), 300, 2000);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<String>> tasks = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                long id = 2000 + i;
                tasks.add(() -> {
                    try {
                        gateway.prepare(new ModelGateway.PrepareRequest("test", id, "c-" + id, "test",
                                "knowledge_extraction", 100, 100, null));
                        return "ok";
                    } catch (ConflictException ex) {
                        return "blocked";
                    }
                });
            }
            List<Future<String>> futures = pool.invokeAll(tasks);
            int ok = 0;
            int blocked = 0;
            for (Future<String> future : futures) {
                if ("ok".equals(future.get())) {
                    ok++;
                } else {
                    blocked++;
                }
            }
            assertThat(ok).isEqualTo(1);
            assertThat(blocked).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        // 单条策略的账本净预留不超过上限 300
        long net = Long.parseLong(querySingle("SELECT COALESCE(MAX(s), 0) FROM "
                + "(SELECT SUM(delta_tokens) s FROM ai_quota_ledger GROUP BY policy_id) t"));
        assertThat(net).isLessThanOrEqualTo(300L).isGreaterThan(0L);
    }

    @Test
    void failedCallReleasesReservationAndUnknownCallStaysPendingVerification() throws Exception {
        // AC-81 / Q-04 边界：明确失败释放预留；结果未知保持 running+pending_verification 且不自动重发
        JsonNode model = configureModelAndPurpose("knowledge_extraction");
        putGlobalAndModelQuota(model.get("id").asText(), 5000, 0);
        fakeServer.setMode(FakeOpenAiServer.Mode.ERROR_500);
        ModelGateway.PreparedInvocation failed = gateway.prepare(new ModelGateway.PrepareRequest(
                "test", 1004L, "key-4", "test", "knowledge_extraction", 100, 100, null));
        ModelGateway.ExecutionResult failedResult = gateway.executeByRequestId(failed.requestId(),
                new ModelGateway.Prompt("system", "资料", null, null, 100));
        assertThat(failedResult.status()).isEqualTo("failed");
        assertThat(failedResult.usageTruthStatus()).isEqualTo("unavailable");
        assertThat(querySingle("SELECT status FROM ai_invocation WHERE request_id = '" + failed.requestId() + "'"))
                .isEqualTo("failed");
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE event_type = 'release'"))
                .isEqualTo("1");
        assertThat(querySingle("SELECT COALESCE(SUM(delta_tokens),0) FROM ai_quota_ledger")).isEqualTo("0");

        // 超时：结果未知
        fakeServer.setMode(FakeOpenAiServer.Mode.TIMEOUT);
        int before = fakeServer.requestCount();
        ModelGateway.PreparedInvocation unknown = gateway.prepare(new ModelGateway.PrepareRequest(
                "test", 1005L, "key-5", "test", "knowledge_extraction", 100, 100, null));
        ModelGateway.ExecutionResult unknownResult = gateway.executeByRequestId(unknown.requestId(),
                new ModelGateway.Prompt("system", "资料", null, null, 100));
        assertThat(unknownResult.status()).isEqualTo("running");
        assertThat(unknownResult.usageTruthStatus()).isEqualTo("pending_verification");
        assertThat(querySingle("SELECT status FROM ai_invocation WHERE request_id = '" + unknown.requestId() + "'"))
                .isEqualTo("running");
        assertThat(querySingle("SELECT usage_truth_status FROM ai_invocation WHERE request_id = '"
                + unknown.requestId() + "'")).isEqualTo("pending_verification");
        // 不释放预留，不自动重发
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE invocation_id = "
                + "(SELECT id FROM ai_invocation WHERE request_id = '" + unknown.requestId() + "') "
                + "AND event_type IN ('settle','release')")).isEqualTo("0");
        assertThat(fakeServer.requestCount()).isEqualTo(before + 1);
    }

    @Test
    void unconfiguredPurposeIsBlockedWithoutCallingAnyModel() throws Exception {
        // AC-134 / REQ-106：无映射/模型不可用时不静默切换备用
        configureModelAndPurpose("knowledge_extraction");
        int before = fakeServer.requestCount();
        assertThatThrownBy(() -> gateway.prepare(new ModelGateway.PrepareRequest("test", 1006L, "key-6", "test",
                "image_parse", 100, 100, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("尚未配置可用模型");
        assertThat(fakeServer.requestCount()).isEqualTo(before);
    }
}
