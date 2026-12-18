package com.trellislearn.ai.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * AI 模块对外视图（不包含 API Key 明文、密文或完整认证信息）。
 */
public final class AiViews {

    private AiViews() {
    }

    public record ModelView(
            String id,
            String displayName,
            String providerName,
            String protocolType,
            String apiBaseUrl,
            String modelId,
            boolean enabled,
            boolean apiKeyConfigured,
            String apiKeyMasked,
            String connectionStatus,
            Integer contextLength,
            Map<String, Boolean> capabilities,
            Map<String, String> capabilityValidation) {
    }

    public record PurposeMappingView(String purposeCode, String modelConfigRef, int priorityOrder, boolean enabled) {
    }

    public record QuotaPolicyView(String scopeType, String modelConfigRef, String periodType, long tokenLimit,
                                  boolean enabled) {
    }

    public record DeleteResult(boolean deleted, boolean disabled, String reason) {
    }

    public record InvocationView(
            String requestId,
            String retryOfRequestId,
            String purposeCode,
            String status,
            String failureCategory,
            String providerRequestId,
            long inputTokens,
            long outputTokens,
            Long totalTokens,
            String usageTruthStatus,
            BigDecimal estimatedCost,
            String currencyCode,
            Instant startedAt,
            Instant completedAt,
            Instant createdAt,
            String modelConfigRef) {
    }

    public record AiTaskView(
            String id,
            String taskType,
            String purposeCode,
            String businessObjectType,
            long businessObjectId,
            String status,
            Instant createdAt,
            Instant completedAt,
            List<InvocationView> invocations) {
    }

    public record UsageSummaryRow(String date, long modelConfigId, String purposeCode, long inputTokens,
                                  long outputTokens, long totalTokens, int invocationCount) {
    }
}
