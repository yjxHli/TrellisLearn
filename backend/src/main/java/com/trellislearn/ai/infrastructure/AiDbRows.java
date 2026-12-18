package com.trellislearn.ai.infrastructure;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class AiDbRows {

    private AiDbRows() {
    }

    public record ModelConfigDb(
            long id, byte[] publicId, String displayName, String providerName, String protocolType,
            String apiBaseUrl, String apiKeyCiphertext, Long apiKeyKeyGroupId, Long apiKeyKeyVersionId,
            String modelId, boolean enabled, String connectionStatus, Integer contextLength,
            String capabilitySnapshot, String capabilityValidationStatus,
            LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record PurposeMappingDb(long id, String purposeCode, long modelConfigId, int priorityOrder,
                                   boolean enabled) {
    }

    public record PriceVersionDb(long id, long modelConfigId, BigDecimal inputPricePerMillion,
                                 BigDecimal outputPricePerMillion, String currencyCode,
                                 LocalDateTime effectiveFrom, LocalDateTime effectiveTo) {
    }

    public record QuotaPolicyDb(long id, String scopeType, Long modelConfigId, String periodType,
                                long tokenLimit, boolean enabled, LocalDateTime effectiveFrom,
                                LocalDateTime effectiveTo) {
    }

    public record AiTaskDb(long id, byte[] publicId, String taskType, String purposeCode,
                           String businessObjectType, long businessObjectId, String status,
                           String idempotencyKey, LocalDateTime createdAt, LocalDateTime completedAt) {
    }

    public record AiInvocationDb(
            long id, byte[] publicId, long aiTaskId, String requestId, String retryOfRequestId,
            String idempotencyKey, long modelConfigId, Long priceVersionId, String purposeCode,
            String status, String failureCategory, String providerRequestId,
            long inputTokens, long outputTokens, Long totalTokens, String usageTruthStatus,
            BigDecimal estimatedCost, String currencyCode, LocalDateTime startedAt, LocalDateTime completedAt,
            LocalDateTime createdAt) {
    }

    public record UsageAggregateDb(long modelConfigId, String purposeCode, String dateLabel,
                                   Long inputTokens, Long outputTokens, Long totalTokens, int invocationCount) {
    }

    public record LedgerEventDb(long id, long invocationId, long policyId, String eventType,
                                long reservedTokens, Long actualTokens, Long deltaTokens,
                                LocalDateTime periodStart, LocalDateTime periodEnd) {
    }

    public record LedgerRowDb(long id, long invocationId, long policyId, String eventType,
                              long reservedTokens, Long actualTokens, Long deltaTokens,
                              LocalDateTime periodStart, LocalDateTime periodEnd, LocalDateTime occurredAt,
                              String idempotencyKey) {
    }

    public record AuditEventDb(long id, byte[] eventId, String actor, String objectType, byte[] objectPublicId,
                               String actionType, LocalDateTime occurredAt, String beforeSummary,
                               String afterSummary, String resultStatus, String failureReason, String operationId) {
    }

    public record PendingVerificationRowDb(long id, byte[] publicId, String requestId, String providerRequestId,
                                           String status, String failureCategory, String usageTruthStatus,
                                           String purposeCode, long inputTokens, long outputTokens,
                                           Long totalTokens, LocalDateTime createdAt, byte[] aiTaskPublicId,
                                           String taskStatus, String businessObjectType, byte[] modelPublicId,
                                           String modelDisplayName) {
    }
}
