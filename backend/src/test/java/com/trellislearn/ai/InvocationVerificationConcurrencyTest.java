package com.trellislearn.ai;

import com.trellislearn.ai.application.InvocationVerificationDtos;
import com.trellislearn.ai.application.InvocationVerificationService;
import com.trellislearn.ai.application.ModelGateway;
import com.trellislearn.common.error.ConflictException;
import com.trellislearn.identity.application.AuthModels;
import com.trellislearn.support.AuthenticatedApiTestBase;
import com.trellislearn.support.FakeOpenAiServer;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * D-M1-06 / T109：真实 MySQL 8.0.43 并发人工核查集成测试（方案 A 最低必要并发验证）。
 * 每个线程通过 Spring 事务代理进入独立事务；测试方法本身不使用 @Transactional。
 */
class InvocationVerificationConcurrencyTest extends AuthenticatedApiTestBase {

    private static final String API_KEY = "sk-test-q04-concurrency-987654";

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

    private void configureModelAndQuota() throws Exception {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("displayName", "q04-concurrency-model");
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
        policies.add(Map.of("scopeType", "global", "periodType", "daily", "tokenLimit", 100000, "enabled", true));
        policies.add(Map.of("scopeType", "request", "periodType", "per_request", "tokenLimit", 1000, "enabled", true));
        assertThat(apiPut("/api/v1/settings/ai-quotas", Map.of("policies", policies)).getResponse().getStatus())
                .isEqualTo(200);
    }

    private ModelGateway.PreparedInvocation createUnknownInvocation(long businessId) {
        fakeServer.setMode(FakeOpenAiServer.Mode.TIMEOUT);
        ModelGateway.PreparedInvocation prepared = gateway.prepare(new ModelGateway.PrepareRequest(
                "test", businessId, "q04-concurrency-key-" + businessId, "test", "knowledge_extraction",
                100, 100, null));
        ModelGateway.ExecutionResult result = gateway.executeByRequestId(prepared.requestId(),
                new ModelGateway.Prompt("系统提示词", "并发测试资料正文", null, null, 100));
        assertThat(result.status()).isEqualTo("running");
        assertThat(result.usageTruthStatus()).isEqualTo("pending_verification");
        return prepared;
    }

    private AuthModels.AuthenticatedSession ownerSession() throws Exception {
        long ownerId = Long.parseLong(querySingle("SELECT id FROM owner_account"));
        return new AuthModels.AuthenticatedSession(1L, ownerId, "owner", false);
    }

    private record Outcome(InvocationVerificationDtos.VerificationResult result, Throwable error) {
    }

    private List<Outcome> runConcurrently(String requestId, List<InvocationVerificationService.VerificationCommand> commands)
            throws Exception {
        AuthModels.AuthenticatedSession session = ownerSession();
        ExecutorService pool = Executors.newFixedThreadPool(commands.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Outcome>> futures = new ArrayList<>();
        try {
            for (InvocationVerificationService.VerificationCommand command : commands) {
                futures.add(pool.submit(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    try {
                        return new Outcome(verificationService.verify(requestId, command, session), null);
                    } catch (Throwable ex) {
                        return new Outcome(null, ex);
                    }
                }));
            }
            start.countDown();
            List<Outcome> outcomes = new ArrayList<>();
            for (Future<Outcome> future : futures) {
                outcomes.add(future.get(20, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    private InvocationVerificationService.VerificationCommand command(String outcome, Long actualTokens,
                                                                      String executionOutcome) {
        return new InvocationVerificationService.VerificationCommand(outcome, actualTokens, "provider-bill-2026-12",
                "并发核查", "confirm", executionOutcome);
    }

    @Test
    void sameOutcomeConcurrentRequestsApplyOnceAndReplayOthers() throws Exception {
        configureModelAndQuota();
        for (int round = 0; round < 3; round++) {
            ModelGateway.PreparedInvocation prepared = createUnknownInvocation(9100L + round);
            List<Outcome> outcomes = runConcurrently(prepared.requestId(),
                    List.of(command("A", 150L, null), command("A", 150L, null)));
            long applied = outcomes.stream().filter(o -> o.error == null && !o.result().idempotentReplay()).count();
            long replayed = outcomes.stream().filter(o -> o.error == null && o.result().idempotentReplay()).count();
            assertThat(outcomes).allSatisfy(o -> assertThat(o.error()).isNull());
            assertThat(applied).isEqualTo(1);
            assertThat(replayed).isEqualTo(1);
            String invocationId = "(SELECT id FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "')";
            assertThat(querySingle("SELECT status FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "'"))
                    .isEqualTo("succeeded");
            assertThat(querySingle("SELECT usage_truth_status FROM ai_invocation WHERE request_id = '"
                    + prepared.requestId() + "'")).isEqualTo("actual");
            assertThat(querySingle("SELECT COUNT(*) FROM ai_usage_record WHERE invocation_id = " + invocationId))
                    .isEqualTo("1");
            assertThat(querySingle("SELECT COUNT(*) FROM audit_event WHERE action_type = 'manual_verification' "
                    + "AND object_public_id = (SELECT public_id FROM ai_invocation WHERE request_id = '"
                    + prepared.requestId() + "')")).isEqualTo("1");
            assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE event_type = 'settle' "
                    + "AND invocation_id = " + invocationId)).isEqualTo("2");
            assertThat(querySingle("SELECT COUNT(*) FROM (SELECT policy_id FROM ai_quota_ledger "
                    + "WHERE invocation_id = " + invocationId + " AND event_type = 'settle' "
                    + "GROUP BY policy_id HAVING COUNT(*) = 1) t")).isEqualTo("2");
        }
    }

    @Test
    void differentOutcomeConcurrentRequestsAllowExactlyOneWinnerAndConflictOthers() throws Exception {
        configureModelAndQuota();
        for (int round = 0; round < 3; round++) {
            ModelGateway.PreparedInvocation prepared = createUnknownInvocation(9200L + round);
            List<Outcome> outcomes = runConcurrently(prepared.requestId(),
                    List.of(command("A", 150L, null), command("B", null, null)));
            long successes = outcomes.stream().filter(o -> o.error == null).count();
            long conflicts = outcomes.stream().filter(o -> o.error instanceof ConflictException).count();
            assertThat(successes).isEqualTo(1);
            assertThat(conflicts).isEqualTo(1);
            String invocationId = "(SELECT id FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "')";
            String status = querySingle("SELECT status FROM ai_invocation WHERE request_id = '" + prepared.requestId() + "'");
            long auditCount = Long.parseLong(querySingle("SELECT COUNT(*) FROM audit_event WHERE action_type = "
                    + "'manual_verification' AND object_public_id = (SELECT public_id FROM ai_invocation "
                    + "WHERE request_id = '" + prepared.requestId() + "')"));
            assertThat(auditCount).isEqualTo(1);
            assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE invocation_id = " + invocationId
                    + " AND event_type IN ('settle','release')")).isEqualTo("2");
            if ("succeeded".equals(status)) {
                assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE invocation_id = " + invocationId
                        + " AND event_type = 'settle'")).isEqualTo("2");
                assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE invocation_id = " + invocationId
                        + " AND event_type = 'release'")).isEqualTo("0");
                assertThat(querySingle("SELECT COUNT(*) FROM ai_usage_record WHERE invocation_id = " + invocationId))
                        .isEqualTo("1");
            } else {
                assertThat(status).isEqualTo("failed");
                assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE invocation_id = " + invocationId
                        + " AND event_type = 'release'")).isEqualTo("2");
                assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE invocation_id = " + invocationId
                        + " AND event_type = 'settle'")).isEqualTo("0");
                assertThat(querySingle("SELECT COUNT(*) FROM ai_usage_record WHERE invocation_id = " + invocationId))
                        .isEqualTo("0");
            }
        }
    }

    @Test
    void outcomeDAndCOutcomesProduceNoUsageOrLedgerAndSingleAudit() throws Exception {
        configureModelAndQuota();
        // 同结论 D 并发：均 200，一个真实执行其余重放，仅 1 条审计，无账本/用量写入
        ModelGateway.PreparedInvocation callD = createUnknownInvocation(9300L);
        int ledgerBeforeD = countRows("ai_quota_ledger");
        int usageBeforeD = countRows("ai_usage_record");
        List<Outcome> dOutcomes = runConcurrently(callD.requestId(),
                List.of(command("D", null, null), command("D", null, null)));
        assertThat(dOutcomes).allSatisfy(o -> assertThat(o.error()).isNull());
        assertThat(dOutcomes.stream().filter(o -> !o.result().idempotentReplay()).count()).isEqualTo(1);
        assertThat(dOutcomes.stream().filter(o -> o.result().idempotentReplay()).count()).isEqualTo(1);
        String invocationD = "(SELECT id FROM ai_invocation WHERE request_id = '" + callD.requestId() + "')";
        assertThat(querySingle("SELECT status FROM ai_invocation WHERE request_id = '" + callD.requestId() + "'"))
                .isEqualTo("running");
        assertThat(querySingle("SELECT usage_truth_status FROM ai_invocation WHERE request_id = '"
                + callD.requestId() + "'")).isEqualTo("pending_verification");
        assertThat(querySingle("SELECT COUNT(*) FROM audit_event WHERE action_type = 'manual_verification' "
                + "AND object_public_id = (SELECT public_id FROM ai_invocation WHERE request_id = '"
                + callD.requestId() + "')")).isEqualTo("1");
        assertThat(countRows("ai_quota_ledger")).isEqualTo(ledgerBeforeD);
        assertThat(countRows("ai_usage_record")).isEqualTo(usageBeforeD);
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE invocation_id = " + invocationD
                + " AND event_type IN ('settle','release','adjust')")).isEqualTo("0");

        // C（带失败证据）与 D 并发：一个成功、一个 409；仅 1 条审计，无用量/账本写入
        ModelGateway.PreparedInvocation callCD = createUnknownInvocation(9301L);
        int ledgerBeforeCD = countRows("ai_quota_ledger");
        List<Outcome> cdOutcomes = runConcurrently(callCD.requestId(),
                List.of(command("C", null, "failed"), command("D", null, null)));
        assertThat(cdOutcomes.stream().filter(o -> o.error == null).count()).isEqualTo(1);
        assertThat(cdOutcomes.stream().filter(o -> o.error instanceof ConflictException).count()).isEqualTo(1);
        String invocationCD = "(SELECT id FROM ai_invocation WHERE request_id = '" + callCD.requestId() + "')";
        assertThat(querySingle("SELECT COUNT(*) FROM audit_event WHERE action_type = 'manual_verification' "
                + "AND object_public_id = (SELECT public_id FROM ai_invocation WHERE request_id = '"
                + callCD.requestId() + "')")).isEqualTo("1");
        assertThat(countRows("ai_quota_ledger")).isEqualTo(ledgerBeforeCD);
        assertThat(querySingle("SELECT COUNT(*) FROM ai_quota_ledger WHERE invocation_id = " + invocationCD
                + " AND event_type IN ('settle','release','adjust')")).isEqualTo("0");
        assertThat(querySingle("SELECT COUNT(*) FROM ai_usage_record WHERE invocation_id = " + invocationCD))
                .isEqualTo("0");
        String finalStatus = querySingle("SELECT status FROM ai_invocation WHERE request_id = '"
                + callCD.requestId() + "'");
        assertThat(finalStatus).isIn("failed", "running");
    }
}
