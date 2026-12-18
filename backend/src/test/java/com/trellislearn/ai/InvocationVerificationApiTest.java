package com.trellislearn.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.ai.application.InvocationVerificationService;
import com.trellislearn.ai.application.ModelGateway;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.identity.application.AuthModels;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * T105/T109/T110：Q-04 结果未知调用的 Owner 人工核查（TC-Q04-01～TC-Q04-13，spec 8.12.3.1）。
 */
class InvocationVerificationApiTest extends AuthenticatedApiTestBase {

    private static final String API_KEY = "sk-test-q04-credential-987654";
    private static final String PROMPT_SECRET = "用户学习资料正文敏感内容-不得进入审计";

    @Autowired
    private ModelGateway gateway;

    @Autowired
    private InvocationVerificationService verificationService;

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

    private JsonNode configureModelAndQuota() throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("displayName", "q04-model");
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
        List<Map<String, Object>> policies = new ArrayList<>();
        policies.add(Map.of("scopeType", "global", "periodType", "daily", "tokenLimit", 5000, "enabled", true));
        policies.add(Map.of("scopeType", "request", "periodType", "per_request", "tokenLimit", 1000, "enabled", true));
        assertThat(apiPut("/api/v1/settings/ai-quotas", Map.of("policies", policies)).getResponse().getStatus())
                .isEqualTo(200);
        return body(created);
    }

    /** 构造一个结果未知的调用：超时后保持 running + pending_verification，预留 2 条（全局+单次各 200 tokens）。 */
    private ModelGateway.PreparedInvocation createUnknownInvocation(long businessId) throws Exception {
        fakeServer.setMode(FakeOpenAiServer.Mode.TIMEOUT);
        ModelGateway.PreparedInvocation prepared = gateway.prepare(new ModelGateway.PrepareRequest(
                "test", businessId, "q04-key-" + businessId, "test", "knowledge_extraction", 100, 100, null));
        ModelGateway.ExecutionResult result = gateway.executeByRequestId(prepared.requestId(),
                new ModelGateway.Prompt("系统提示词", PROMPT_SECRET, null, null, 100));
        assertThat(result.status()).isEqualTo("running");
        assertThat(result.usageTruthStatus()).isEqualTo("pending_verification");
        return prepared;
    }

    private MvcResult verify(String requestId, Map<String, Object> body) throws Exception {
        return apiPost("/api/v1/settings/ai-invocations/" + requestId + "/verification", body);
    }

    private Map<String, Object> verificationBody(String outcome, Long actualTokens, String evidenceRef, String reason) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("outcome", outcome);
        if (actualTokens != null) {
            body.put("actualTokens", actualTokens);
        }
        if (evidenceRef != null) {
            body.put("evidenceRef", evidenceRef);
        }
        if (reason != null) {
            body.put("reason", reason);
        }
        body.put("confirmation", "confirm");
        return body;
    }

    private String invocationColumn(String requestId, String column) throws Exception {
        return querySingle("SELECT " + column + " FROM ai_invocation WHERE request_id = '" + requestId + "'");
    }

    @Test
    void unknownCallEntersPendingListAndOutcomeASettlesWithUsageRecordAndAudit() throws Exception {
        // TC-Q04-01/02/06/12/13
        configureModelAndQuota();
        ModelGateway.PreparedInvocation prepared = createUnknownInvocation(9001L);
        int requestsAfterUnknown = fakeServer.requestCount();
        // TC-Q04-01：结果未知不入成功、用量真实性待核查、不自动重发、进入待核查列表
        assertThat(invocationColumn(prepared.requestId(), "status")).isEqualTo("running");
        assertThat(invocationColumn(prepared.requestId(), "usage_truth_status")).isEqualTo("pending_verification");
        assertThat(fakeServer.requestCount()).isEqualTo(requestsAfterUnknown);
        JsonNode page = body(apiGet("/api/v1/settings/ai-invocations/pending-verification"));
        assertThat(page.get("items").size()).isEqualTo(1);
        JsonNode item = page.get("items").get(0);
        assertThat(item.get("requestId").asText()).isEqualTo(prepared.requestId());
        assertThat(item.get("status").asText()).isEqualTo("running");
        assertThat(item.get("usageTruthStatus").asText()).isEqualTo("pending_verification");
        assertThat(item.get("failureCategory").asText()).isEqualTo("timeout");
        assertThat(item.get("callId").asText()).isNotBlank();
        assertThat(item.get("aiTaskRef").asText()).isEqualTo(prepared.taskRef());
        assertThat(item.get("reservedTokensTotal").asLong()).isEqualTo(400);
        assertThat(item.get("ledgerEvents").size()).isEqualTo(2);
        assertThat(page.toString()).doesNotContain(API_KEY).doesNotContain(PROMPT_SECRET);

        // 结论 A：状态成功、用量 actual、写用量记录、每个策略 1 条 settle 并释放差额（150-200=-50）
        MvcResult result = verify(prepared.requestId(), verificationBody("A", 150L, "provider-bill-2026-12",
                "服务商账单确认成功并给出实际 Token"));
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode verified = body(result);
        assertThat(verified.get("idempotentReplay").asBoolean()).isFalse();
        assertThat(verified.get("status").asText()).isEqualTo("succeeded");
        assertThat(verified.get("usageTruthStatus").asText()).isEqualTo("actual");
        assertThat(verified.get("usageRecordRef").asText()).isNotBlank();
        assertThat(verified.get("auditEventRef").asText()).isNotBlank();
        assertThat(verified.get("ledgerEvents").size()).isEqualTo(2);
        for (JsonNode ledgerEvent : verified.get("ledgerEvents")) {
            assertThat(ledgerEvent.get("eventType").asText()).isEqualTo("settle");
            assertThat(ledgerEvent.get("tokens").asLong()).isEqualTo(150);
            assertThat(ledgerEvent.get("deltaTokens").asLong()).isEqualTo(-50);
            assertThat(ledgerEvent.get("idempotencyKey").asText()).contains(prepared.requestId()).contains(":A:");
        }
        assertThat(invocationColumn(prepared.requestId(), "status")).isEqualTo("succeeded");
        assertThat(invocationColumn(prepared.requestId(), "usage_truth_status")).isEqualTo("actual");
        assertThat(invocationColumn(prepared.requestId(), "total_tokens")).isEqualTo("150");
        assertThat(querySingle("SELECT usage_status FROM ai_usage_record WHERE invocation_id = "
                + "(SELECT id FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "')"))
                .isEqualTo("actual");
        assertThat(querySingle("SELECT total_tokens FROM ai_usage_record WHERE invocation_id = "
                + "(SELECT id FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "')"))
                .isEqualTo("150");
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE event_type = 'settle' AND invocation_id = "
                + "(SELECT id FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "')"))
                .isEqualTo("2");
        assertThat(querySingle("SELECT COUNT(*) FROM (SELECT policy_id FROM ai_quota_ledger WHERE invocation_id = "
                + "(SELECT id FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "') "
                + "GROUP BY policy_id HAVING SUM(delta_tokens) = 150) t")).isEqualTo("2");
        assertThat(querySingle("SELECT status FROM ai_task WHERE public_id = UNHEX('"
                + hexUuid(prepared.taskRef()) + "')")).isEqualTo("succeeded");
        // TC-Q04-12：审计字段齐全且不含密钥/提示词/资料正文
        assertThat(countRows("audit_event")).isEqualTo(1);
        String afterSummary = querySingle("SELECT CAST(after_summary AS CHAR) FROM audit_event");
        String beforeSummary = querySingle("SELECT CAST(before_summary AS CHAR) FROM audit_event");
        assertThat(querySingle("SELECT action_type FROM audit_event")).isEqualTo("manual_verification");
        assertThat(querySingle("SELECT object_type FROM audit_event")).isEqualTo("AIInvocation");
        assertThat(querySingle("SELECT result_status FROM audit_event")).isEqualTo("succeeded");
        assertThat(querySingle("SELECT actor FROM audit_event")).isEqualTo("owner");
        assertThat(querySingle("SELECT operation_id FROM audit_event")).contains(prepared.requestId()).contains(":A");
        assertThat(beforeSummary).contains("\"status\": \"running\"").contains("pending_verification");
        JsonNode afterNode = JSON.readTree(afterSummary);
        assertThat(afterNode.get("outcome").asText()).isEqualTo("A");
        assertThat(afterNode.get("evidenceRef").asText()).isEqualTo("provider-bill-2026-12");
        assertThat(afterNode.get("reason").asText()).isEqualTo("服务商账单确认成功并给出实际 Token");
        assertThat(afterNode.get("statusAfter").asText()).isEqualTo("succeeded");
        assertThat(afterNode.get("usageTruthStatusAfter").asText()).isEqualTo("actual");
        assertThat(afterNode.get("ledgerEvents").size()).isEqualTo(2);
        assertThat(afterNode.get("ledgerEvents").get(0).get("eventType").asText()).isEqualTo("settle");
        String allAudit = querySingle("SELECT CONCAT(CAST(before_summary AS CHAR), CAST(after_summary AS CHAR)) "
                + "FROM audit_event");
        assertThat(allAudit).doesNotContain(API_KEY).doesNotContain(PROMPT_SECRET).doesNotContain("Bearer");
        // 已离开待核查列表
        assertThat(body(apiGet("/api/v1/settings/ai-invocations/pending-verification")).get("items").size()).isZero();
        // TC-Q04-06：同结论重复核查幂等重放，不重复结算/释放/审计
        int ledgerCountBeforeReplay = countRows("ai_quota_ledger");
        int auditCountBeforeReplay = countRows("audit_event");
        MvcResult replay = verify(prepared.requestId(), verificationBody("A", 150L, "provider-bill-2026-12",
                "重复提交同一核查"));
        assertThat(replay.getResponse().getStatus()).isEqualTo(200);
        JsonNode replayed = body(replay);
        assertThat(replayed.get("idempotentReplay").asBoolean()).isTrue();
        assertThat(replayed.get("auditEventRef").asText()).isEqualTo(verified.get("auditEventRef").asText());
        assertThat(replayed.get("status").asText()).isEqualTo("succeeded");
        assertThat(replayed.get("ledgerEvents").size()).isEqualTo(2);
        assertThat(countRows("ai_quota_ledger")).isEqualTo(ledgerCountBeforeReplay);
        assertThat(countRows("audit_event")).isEqualTo(auditCountBeforeReplay);
        // 结论冲突 409，不改写终态
        MvcResult conflict = verify(prepared.requestId(), verificationBody("B", null, "other-evidence", "结论冲突"));
        assertThat(conflict.getResponse().getStatus()).isEqualTo(409);
        assertThat(invocationColumn(prepared.requestId(), "status")).isEqualTo("succeeded");
        assertThat(invocationColumn(prepared.requestId(), "usage_truth_status")).isEqualTo("actual");
    }

    @Test
    void outcomeBReleasesReservationWithoutUsageRecordAndIsIdempotent() throws Exception {
        // TC-Q04-03/06/07
        configureModelAndQuota();
        ModelGateway.PreparedInvocation prepared = createUnknownInvocation(9002L);
        MvcResult result = verify(prepared.requestId(), verificationBody("B", null, "provider-ticket-123",
                "服务商确认未执行且无费用"));
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode verified = body(result);
        assertThat(verified.get("status").asText()).isEqualTo("failed");
        assertThat(verified.get("usageTruthStatus").asText()).isEqualTo("unavailable");
        assertThat(verified.get("usageRecordRef").isNull()).isTrue();
        assertThat(verified.get("ledgerEvents").size()).isEqualTo(2);
        for (JsonNode ledgerEvent : verified.get("ledgerEvents")) {
            assertThat(ledgerEvent.get("eventType").asText()).isEqualTo("release");
            assertThat(ledgerEvent.get("deltaTokens").asLong()).isEqualTo(-200);
        }
        assertThat(invocationColumn(prepared.requestId(), "status")).isEqualTo("failed");
        assertThat(invocationColumn(prepared.requestId(), "usage_truth_status")).isEqualTo("unavailable");
        assertThat(invocationColumn(prepared.requestId(), "failure_category")).isEqualTo("timeout");
        assertThat(countRows("ai_usage_record")).isZero();
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE event_type = 'release' AND invocation_id = "
                + "(SELECT id FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "')"))
                .isEqualTo("2");
        assertThat(querySingle("SELECT COALESCE(SUM(delta_tokens),0) FROM ai_quota_ledger WHERE invocation_id = "
                + "(SELECT id FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "')"))
                .isEqualTo("0");
        assertThat(querySingle("SELECT result_status FROM audit_event")).isEqualTo("failed");
        JsonNode afterB = JSON.readTree(querySingle("SELECT CAST(after_summary AS CHAR) FROM audit_event"));
        assertThat(afterB.get("outcome").asText()).isEqualTo("B");
        assertThat(afterB.get("evidenceRef").asText()).isEqualTo("provider-ticket-123");
        // 幂等重放
        int ledgerBefore = countRows("ai_quota_ledger");
        MvcResult replay = verify(prepared.requestId(), verificationBody("B", null, "provider-ticket-123", "重复"));
        assertThat(replay.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(replay).get("idempotentReplay").asBoolean()).isTrue();
        assertThat(body(replay).get("ledgerEvents").size()).isEqualTo(2);
        assertThat(countRows("ai_quota_ledger")).isEqualTo(ledgerBefore);
        // 冲突 409
        assertThat(verify(prepared.requestId(), verificationBody("A", 100L, "bill", "冲突")).getResponse().getStatus())
                .isEqualTo(409);
        assertThat(invocationColumn(prepared.requestId(), "status")).isEqualTo("failed");
    }

    @Test
    void outcomeCKeepsReservationAndOutcomeDStaysPendingVerification() throws Exception {
        // TC-Q04-04/05/06
        configureModelAndQuota();
        ModelGateway.PreparedInvocation callC = createUnknownInvocation(9003L);
        MvcResult cResult = verify(callC.requestId(), verificationBody("C", null, "provider-console-screenshot",
                "已确认执行但账单未出"));
        assertThat(cResult.getResponse().getStatus()).isEqualTo(200);
        JsonNode verifiedC = body(cResult);
        assertThat(verifiedC.get("usageTruthStatus").asText()).isEqualTo("unavailable");
        assertThat(verifiedC.get("status").asText()).isEqualTo("running");
        assertThat(verifiedC.get("usageRecordRef").isNull()).isTrue();
        assertThat(verifiedC.get("ledgerEvents").size()).isZero();
        assertThat(invocationColumn(callC.requestId(), "usage_truth_status")).isEqualTo("unavailable");
        assertThat(invocationColumn(callC.requestId(), "status")).isEqualTo("running");
        assertThat(countRows("ai_usage_record")).isZero();
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE invocation_id = "
                + "(SELECT id FROM ai_invocation WHERE request_id = '" + callC.requestId() + "') "
                + "AND event_type IN ('settle','release','adjust')")).isEqualTo("0");
        JsonNode afterC = JSON.readTree(querySingle(
                "SELECT CAST(after_summary AS CHAR) FROM audit_event ORDER BY id DESC LIMIT 1"));
        assertThat(afterC.get("outcome").asText()).isEqualTo("C");
        // C 重放
        MvcResult cReplay = verify(callC.requestId(), verificationBody("C", null, "provider-console-screenshot",
                "重复核查"));
        assertThat(cReplay.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(cReplay).get("idempotentReplay").asBoolean()).isTrue();

        // 结论 D：保持 running + pending_verification，不释放、不重发、仍在待核查列表
        ModelGateway.PreparedInvocation callD = createUnknownInvocation(9004L);
        int requestsBeforeD = fakeServer.requestCount();
        int ledgerBeforeD = countRows("ai_quota_ledger");
        MvcResult dResult = verify(callD.requestId(), verificationBody("D", null, "provider-no-response",
                "仍无法确定结果"));
        assertThat(dResult.getResponse().getStatus()).isEqualTo(200);
        JsonNode verifiedD = body(dResult);
        assertThat(verifiedD.get("status").asText()).isEqualTo("running");
        assertThat(verifiedD.get("usageTruthStatus").asText()).isEqualTo("pending_verification");
        assertThat(verifiedD.get("ledgerEvents").size()).isZero();
        assertThat(invocationColumn(callD.requestId(), "status")).isEqualTo("running");
        assertThat(invocationColumn(callD.requestId(), "usage_truth_status")).isEqualTo("pending_verification");
        assertThat(countRows("ai_quota_ledger")).isEqualTo(ledgerBeforeD);
        assertThat(fakeServer.requestCount()).isEqualTo(requestsBeforeD);
        assertThat(countRows("ai_usage_record")).isZero();
        assertThat(querySingle("SELECT result_status FROM audit_event ORDER BY id DESC LIMIT 1")).isEqualTo("failed");
        JsonNode afterD = JSON.readTree(querySingle(
                "SELECT CAST(after_summary AS CHAR) FROM audit_event ORDER BY id DESC LIMIT 1"));
        assertThat(afterD.get("outcome").asText()).isEqualTo("D");
        JsonNode pendingAfterD = body(apiGet("/api/v1/settings/ai-invocations/pending-verification"));
        assertThat(pendingAfterD.get("items").toString()).contains(callD.requestId())
                .doesNotContain(callC.requestId());
        // D 重放 200 幂等；D 之后不同结论仍冲突 409
        MvcResult dReplay = verify(callD.requestId(), verificationBody("D", null, "provider-no-response",
                "重复提交 D"));
        assertThat(dReplay.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(dReplay).get("idempotentReplay").asBoolean()).isTrue();
        assertThat(verify(callD.requestId(), verificationBody("A", 50L, "late-bill", "尝试改写"))
                .getResponse().getStatus()).isEqualTo(409);
        assertThat(invocationColumn(callD.requestId(), "usage_truth_status")).isEqualTo("pending_verification");
    }

    @Test
    void verificationContractValidationProducesNoWrites() throws Exception {
        // TC-Q04-08/09 + 调用不存在 404：非法组合 422 且不产生任何写入
        configureModelAndQuota();
        ModelGateway.PreparedInvocation prepared = createUnknownInvocation(9005L);
        int auditBefore = countRows("audit_event");
        int usageBefore = countRows("ai_usage_record");
        int ledgerBefore = countRows("ai_quota_ledger");
        // 非法 outcome
        assertThat(verify(prepared.requestId(), verificationBody("E", null, "ev", "reason")).getResponse().getStatus())
                .isEqualTo(422);
        // outcome != A 携带 actualTokens
        assertThat(verify(prepared.requestId(), verificationBody("B", 100L, "ev", "reason")).getResponse().getStatus())
                .isEqualTo(422);
        assertThat(verify(prepared.requestId(), verificationBody("C", 100L, "ev", "reason")).getResponse().getStatus())
                .isEqualTo(422);
        // A 缺失 actualTokens
        assertThat(verify(prepared.requestId(), verificationBody("A", null, "ev", "reason")).getResponse().getStatus())
                .isEqualTo(422);
        // 缺 evidenceRef / reason（缺失与空白）
        assertThat(verify(prepared.requestId(), verificationBody("A", 100L, null, "reason")).getResponse().getStatus())
                .isEqualTo(422);
        assertThat(verify(prepared.requestId(), verificationBody("A", 100L, "  ", "reason")).getResponse().getStatus())
                .isEqualTo(422);
        assertThat(verify(prepared.requestId(), verificationBody("A", 100L, "ev", null)).getResponse().getStatus())
                .isEqualTo(422);
        assertThat(verify(prepared.requestId(), verificationBody("A", 100L, "ev", "")).getResponse().getStatus())
                .isEqualTo(422);
        assertThat(countRows("audit_event")).isEqualTo(auditBefore);
        assertThat(countRows("ai_usage_record")).isEqualTo(usageBefore);
        assertThat(countRows("ai_quota_ledger")).isEqualTo(ledgerBefore);
        assertThat(invocationColumn(prepared.requestId(), "status")).isEqualTo("running");
        assertThat(invocationColumn(prepared.requestId(), "usage_truth_status")).isEqualTo("pending_verification");
        // 调用不存在 404
        assertThat(verify("not-exists-request-id", verificationBody("A", 100L, "ev", "reason"))
                .getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void verificationAndPendingListRequireOwnerAndAuthentication() throws Exception {
        // TC-Q04-10：未认证 401；Owner 身份不匹配/非法身份 403 且不泄露调用详情（O-3，不依赖固定用户名）
        configureModelAndQuota();
        ModelGateway.PreparedInvocation prepared = createUnknownInvocation(9006L);
        // 未认证 401
        int unauthGet = mockMvc.perform(get("/api/v1/settings/ai-invocations/pending-verification"))
                .andReturn().getResponse().getStatus();
        assertThat(unauthGet).isEqualTo(401);
        int unauthPost = mockMvc.perform(post("/api/v1/settings/ai-invocations/" + prepared.requestId()
                + "/verification")).andReturn().getResponse().getStatus();
        assertThat(unauthPost).isEqualTo(401);
        // 防御性 403：构造与当前唯一 Owner 账户不匹配的会话身份（服务层防御路径）
        long ownerId = Long.parseLong(querySingle("SELECT id FROM owner_account"));
        AuthModels.AuthenticatedSession mismatched = new AuthModels.AuthenticatedSession(999L,
                ownerId + 1000L, "owner", false);
        assertThatThrownBy(() -> verificationService.listPending(null, null, null, null, null, mismatched))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        assertThatThrownBy(() -> verificationService.verify(prepared.requestId(),
                new InvocationVerificationService.VerificationCommand("A", 120L, "ev", "越权核查", "confirm", null),
                mismatched))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        // 未产生写入：调用仍待核查、无审计、无用量、无结算
        assertThat(invocationColumn(prepared.requestId(), "status")).isEqualTo("running");
        assertThat(invocationColumn(prepared.requestId(), "usage_truth_status")).isEqualTo("pending_verification");
        assertThat(countRows("audit_event")).isZero();
        assertThat(countRows("ai_usage_record")).isZero();
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE event_type IN ('settle','release')"))
                .isEqualTo("0");
    }

    @Test
    void outcomeCWithExecutionEvidenceUpdatesStatusWithoutUsageRecordOrLedgerRelease() throws Exception {
        // D-M1-05 C-2：C + 受控执行结果证据（succeeded/failed）才更新执行状态；不写用量、不释放、不 settle/release
        configureModelAndQuota();
        ModelGateway.PreparedInvocation callSuccess = createUnknownInvocation(9008L);
        String aiTaskStatusBefore = querySingle("SELECT status FROM ai_task WHERE public_id = UNHEX('"
                + hexUuid(callSuccess.taskRef()) + "')");
        Map<String, Object> cSuccessBody = verificationBody("C", null, "provider-evidence-success",
                "证据支持执行成功但用量不可得");
        cSuccessBody.put("executionOutcome", "succeeded");
        MvcResult successResult = verify(callSuccess.requestId(), cSuccessBody);
        assertThat(successResult.getResponse().getStatus()).isEqualTo(200);
        JsonNode successJson = body(successResult);
        assertThat(successJson.get("status").asText()).isEqualTo("succeeded");
        assertThat(successJson.get("usageTruthStatus").asText()).isEqualTo("unavailable");
        assertThat(successJson.get("usageRecordRef").isNull()).isTrue();
        assertThat(successJson.get("ledgerEvents").size()).isZero();
        assertThat(countRows("ai_usage_record")).isZero();
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE invocation_id = "
                + "(SELECT id FROM ai_invocation WHERE request_id = '" + callSuccess.requestId() + "') "
                + "AND event_type IN ('settle','release','adjust')")).isEqualTo("0");
        assertThat(invocationColumn(callSuccess.requestId(), "status")).isEqualTo("succeeded");
        assertThat(invocationColumn(callSuccess.requestId(), "usage_truth_status")).isEqualTo("unavailable");
        assertThat(querySingle("SELECT status FROM ai_task WHERE public_id = UNHEX('"
                + hexUuid(callSuccess.taskRef()) + "')")).isEqualTo(aiTaskStatusBefore);
        JsonNode auditAfterSuccess = JSON.readTree(querySingle(
                "SELECT CAST(after_summary AS CHAR) FROM audit_event ORDER BY id DESC LIMIT 1"));
        assertThat(auditAfterSuccess.get("outcome").asText()).isEqualTo("C");
        assertThat(auditAfterSuccess.get("executionOutcome").asText()).isEqualTo("succeeded");
        assertThat(auditAfterSuccess.get("statusAfter").asText()).isEqualTo("succeeded");
        assertThat(querySingle("SELECT result_status FROM audit_event ORDER BY id DESC LIMIT 1")).isEqualTo("succeeded");
        // 同结论同证据重放 200；同结论不同证据结果 409
        MvcResult replay = verify(callSuccess.requestId(), cSuccessBody);
        assertThat(replay.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(replay).get("idempotentReplay").asBoolean()).isTrue();
        Map<String, Object> conflictingEvidence = verificationBody("C", null, "provider-evidence-success",
                "证据改为失败");
        conflictingEvidence.put("executionOutcome", "failed");
        assertThat(verify(callSuccess.requestId(), conflictingEvidence).getResponse().getStatus()).isEqualTo(409);
        assertThat(invocationColumn(callSuccess.requestId(), "status")).isEqualTo("succeeded");

        // C + failed：失败状态、用量不可得、不释放、不写用量、AITask 不被无依据修改
        ModelGateway.PreparedInvocation callFail = createUnknownInvocation(9009L);
        String failAiTaskBefore = querySingle("SELECT status FROM ai_task WHERE public_id = UNHEX('"
                + hexUuid(callFail.taskRef()) + "')");
        Map<String, Object> cFailBody = verificationBody("C", null, "provider-evidence-fail",
                "证据支持执行失败但用量不可得");
        cFailBody.put("executionOutcome", "failed");
        MvcResult failResult = verify(callFail.requestId(), cFailBody);
        assertThat(failResult.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(failResult).get("status").asText()).isEqualTo("failed");
        assertThat(body(failResult).get("usageTruthStatus").asText()).isEqualTo("unavailable");
        assertThat(invocationColumn(callFail.requestId(), "status")).isEqualTo("failed");
        assertThat(countRows("ai_usage_record")).isZero();
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE invocation_id = "
                + "(SELECT id FROM ai_invocation WHERE request_id = '" + callFail.requestId() + "') "
                + "AND event_type IN ('settle','release','adjust')")).isEqualTo("0");
        assertThat(querySingle("SELECT status FROM ai_task WHERE public_id = UNHEX('"
                + hexUuid(callFail.taskRef()) + "')")).isEqualTo(failAiTaskBefore);
        assertThat(querySingle("SELECT result_status FROM audit_event ORDER BY id DESC LIMIT 1")).isEqualTo("failed");
    }

    @Test
    void outcomeCExecutionOutcomeValidationRejectsIllegalCombinationsWithoutWrites() throws Exception {
        configureModelAndQuota();
        ModelGateway.PreparedInvocation prepared = createUnknownInvocation(9010L);
        int auditBefore = countRows("audit_event");
        Map<String, Object> nonC = verificationBody("B", null, "ev", "reason");
        nonC.put("executionOutcome", "succeeded");
        assertThat(verify(prepared.requestId(), nonC).getResponse().getStatus()).isEqualTo(422);
        Map<String, Object> illegalValue = verificationBody("C", null, "ev", "reason");
        illegalValue.put("executionOutcome", "unknown");
        assertThat(verify(prepared.requestId(), illegalValue).getResponse().getStatus()).isEqualTo(422);
        assertThat(verify(prepared.requestId(), verificationBody("C", 100L, "ev", "reason"))
                .getResponse().getStatus()).isEqualTo(422);
        assertThat(countRows("audit_event")).isEqualTo(auditBefore);
        assertThat(invocationColumn(prepared.requestId(), "status")).isEqualTo("running");
        assertThat(invocationColumn(prepared.requestId(), "usage_truth_status")).isEqualTo("pending_verification");
    }

    @Test
    void verificationTransactionRollsBackAtomicallyOnMidFailure() throws Exception {
        // TC-Q04-11：核查事务中途失败整体回滚，状态/用量/账本/审计均不落地
        configureModelAndQuota();
        ModelGateway.PreparedInvocation prepared = createUnknownInvocation(9007L);
        int ledgerBefore = countRows("ai_quota_ledger");
        MvcResult result;
        executeSql("RENAME TABLE audit_event TO audit_event_fault_injection");
        try {
            result = verify(prepared.requestId(),
                    verificationBody("A", 150L, "provider-bill-rollback", "触发审计写入失败"));
        } finally {
            executeSql("RENAME TABLE audit_event_fault_injection TO audit_event");
        }
        assertThat(result.getResponse().getStatus()).isEqualTo(500);
        assertThat(invocationColumn(prepared.requestId(), "status")).isEqualTo("running");
        assertThat(invocationColumn(prepared.requestId(), "usage_truth_status")).isEqualTo("pending_verification");
        assertThat(invocationColumn(prepared.requestId(), "total_tokens")).isNull();
        assertThat(countRows("ai_usage_record")).isZero();
        assertThat(countRows("ai_quota_ledger")).isEqualTo(ledgerBefore);
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE event_type IN ('settle','release')"))
                .isEqualTo("0");
        assertThat(countRows("audit_event")).isZero();
        assertThat(querySingle("SELECT status FROM ai_task WHERE public_id = UNHEX('"
                + hexUuid(prepared.taskRef()) + "')")).isEqualTo("running");
    }
}
