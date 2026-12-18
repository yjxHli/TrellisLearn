package com.trellislearn.ai.application;

import java.time.Instant;
import java.util.List;

/**
 * Q-04 待核查调用与人工核查结果视图（不返回 API Key、认证头、提示词或学习资料正文）。
 */
public final class InvocationVerificationDtos {

    private InvocationVerificationDtos() {
    }

    public record LedgerEventSummary(String eventType, long reservedTokens, Long actualTokens, Long deltaTokens,
                                     Instant occurredAt) {
    }

    public record PendingInvocationItem(String callId, String requestId, String providerRequestId, String status,
                                        String usageTruthStatus, String failureCategory, String aiTaskRef,
                                        String aiTaskStatus, String purposeCode, String modelConfigRef,
                                        String modelDisplayName, String businessObjectType, long reservedTokensTotal,
                                        List<LedgerEventSummary> ledgerEvents) {
    }

    public record PendingVerificationPage(List<PendingInvocationItem> items, String nextCursor) {
    }

    public record VerificationLedgerResult(String eventType, long tokens, Long deltaTokens, Instant occurredAt,
                                           String idempotencyKey) {
    }

    public record VerificationResult(String requestId, String status, String usageTruthStatus,
                                     List<VerificationLedgerResult> ledgerEvents, String auditEventRef,
                                     String usageRecordRef, boolean idempotentReplay) {
    }
}
