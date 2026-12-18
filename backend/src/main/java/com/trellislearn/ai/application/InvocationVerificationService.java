package com.trellislearn.ai.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.ai.infrastructure.AiDbRows;
import com.trellislearn.ai.infrastructure.AiMapper;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ConflictException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.common.error.ResourceNotFoundException;
import com.trellislearn.common.id.UuidBinary16Codec;
import com.trellislearn.common.id.UuidV7;
import com.trellislearn.common.time.DbTime;
import com.trellislearn.identity.application.AuthModels;
import com.trellislearn.identity.application.OwnerIdentityService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Q-04：结果未知调用的 Owner 人工核查（T107/T109/T110，spec 8.12.3.1 / db-design 9.4～9.6 / plan 5.5.1）。
 * 单一事务：校验 → 幂等键/既有结论查询 → 按 A/B/C/D 更新调用/用量/账本 → 写 AuditEvent → 提交。
 */
@Service
public class InvocationVerificationService {

    private static final String OBJECT_TYPE = "AIInvocation";
    private static final String ACTION_MANUAL_VERIFICATION = "manual_verification";
    private static final Set<String> OUTCOMES = Set.of("A", "B", "C", "D");
    private static final Set<String> EXECUTION_OUTCOMES = Set.of("succeeded", "failed");

    public record VerificationCommand(String outcome, Long actualTokens, String evidenceRef, String reason,
                                      String confirmation, String executionOutcome) {
    }

    private record ValidatedCommand(String outcome, String executionOutcome) {
    }

    private final AiMapper mapper;
    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final OwnerIdentityService ownerIdentityService;

    public InvocationVerificationService(AiMapper mapper, Clock clock, ObjectMapper objectMapper,
                                         OwnerIdentityService ownerIdentityService) {
        this.mapper = mapper;
        this.clock = clock;
        this.objectMapper = objectMapper;
        this.ownerIdentityService = ownerIdentityService;
    }

    // ==================== 待核查列表 ====================

    public InvocationVerificationDtos.PendingVerificationPage listPending(String cursor, String modelConfigId,
                                                                          String purpose, String status, Integer limit,
                                                                          AuthModels.AuthenticatedSession session) {
        ownerIdentityService.requireCurrentOwner(session);
        int pageSize = limit == null ? 20 : limit;
        if (pageSize < 1 || pageSize > 100) {
            throw new ApiException(ErrorCode.INVALID_INPUT, "limit 必须在 1 到 100 之间");
        }
        Long cursorId = null;
        if (cursor != null && !cursor.isBlank()) {
            try {
                cursorId = Long.parseLong(cursor.trim());
            } catch (NumberFormatException ex) {
                throw new ApiException(ErrorCode.INVALID_INPUT, "cursor 格式不合法");
            }
        }
        Long modelId = null;
        if (modelConfigId != null && !modelConfigId.isBlank()) {
            byte[] publicId;
            try {
                publicId = UuidBinary16Codec.encode(UUID.fromString(modelConfigId.trim()));
            } catch (IllegalArgumentException ex) {
                throw new ApiException(ErrorCode.INVALID_INPUT, "modelConfigId 格式不合法");
            }
            AiDbRows.ModelConfigDb model = mapper.findModelByPublicId(publicId);
            if (model == null) {
                throw new ApiException(ErrorCode.INVALID_INPUT, "模型配置不存在");
            }
            modelId = model.id();
        }
        List<AiDbRows.PendingVerificationRowDb> rows = mapper.listPendingVerificationInvocations(
                blankToNull(status), blankToNull(purpose), modelId, cursorId, pageSize + 1);
        boolean hasMore = rows.size() > pageSize;
        List<AiDbRows.PendingVerificationRowDb> pageRows = hasMore ? rows.subList(0, pageSize) : rows;
        List<InvocationVerificationDtos.PendingInvocationItem> items = new ArrayList<>();
        for (AiDbRows.PendingVerificationRowDb row : pageRows) {
            List<AiDbRows.LedgerRowDb> ledgers = mapper.listLedgerRowsByInvocation(row.id());
            List<InvocationVerificationDtos.LedgerEventSummary> events = new ArrayList<>();
            long reservedTotal = 0;
            for (AiDbRows.LedgerRowDb ledger : ledgers) {
                events.add(new InvocationVerificationDtos.LedgerEventSummary(ledger.eventType(),
                        ledger.reservedTokens(), ledger.actualTokens(), ledger.deltaTokens(),
                        DbTime.fromUtc(ledger.occurredAt())));
                if ("reserve".equals(ledger.eventType())) {
                    reservedTotal += ledger.reservedTokens();
                }
            }
            items.add(new InvocationVerificationDtos.PendingInvocationItem(
                    UuidBinary16Codec.toCanonicalString(row.publicId()), row.requestId(), row.providerRequestId(),
                    row.status(), row.usageTruthStatus(), row.failureCategory(),
                    UuidBinary16Codec.toCanonicalString(row.aiTaskPublicId()), row.taskStatus(), row.purposeCode(),
                    UuidBinary16Codec.toCanonicalString(row.modelPublicId()), row.modelDisplayName(),
                    row.businessObjectType(), reservedTotal, events));
        }
        String nextCursor = hasMore && !pageRows.isEmpty()
                ? String.valueOf(pageRows.get(pageRows.size() - 1).id()) : null;
        return new InvocationVerificationDtos.PendingVerificationPage(items, nextCursor);
    }

    // ==================== 人工核查 ====================

    @Transactional
    public InvocationVerificationDtos.VerificationResult verify(String requestId, VerificationCommand command,
                                                               AuthModels.AuthenticatedSession session) {
        AuthModels.AuthenticatedSession verifiedSession = ownerIdentityService.requireCurrentOwner(session);
        ValidatedCommand valid = validateCommand(requestId, command);
        String outcome = valid.outcome();
        String actor = verifiedSession.username();
        AiDbRows.AiInvocationDb invocation = mapper.findInvocationByRequestIdForUpdate(requestId);
        if (invocation == null) {
            throw new ResourceNotFoundException("调用记录不存在或 requestId 不匹配");
        }
        AiDbRows.AuditEventDb prior = mapper.findLatestAuditEvent(OBJECT_TYPE, invocation.publicId(),
                ACTION_MANUAL_VERIFICATION);
        if (prior != null) {
            JsonNode priorAfter = parseJson(prior.afterSummary());
            String priorOutcome = priorAfter.path("outcome").asText(null);
            String priorExecutionOutcome = priorAfter.hasNonNull("executionOutcome")
                    ? priorAfter.get("executionOutcome").asText() : null;
            if (outcome.equals(priorOutcome)) {
                if (Objects.equals(valid.executionOutcome(), priorExecutionOutcome)) {
                    return buildReplay(invocation, prior, outcome);
                }
                throw new ConflictException("同一核查结论的执行结果证据冲突，不得改写既有核查结果");
            }
            throw new ConflictException("与既有核查结论冲突，不得改写既有核查结果");
        }
        if (!"pending_verification".equals(invocation.usageTruthStatus())) {
            throw new ConflictException("调用不处于待核查状态");
        }
        if ("succeeded".equals(invocation.status()) || "failed".equals(invocation.status())) {
            throw new ConflictException("调用已处于终态，不能执行人工核查");
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        String operationId = operationId(requestId, outcome);
        Map<String, Object> before = beforeSummary(invocation);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("outcome", outcome);
        if (valid.executionOutcome() != null) {
            after.put("executionOutcome", valid.executionOutcome());
        }
        after.put("evidenceRef", command.evidenceRef().trim());
        after.put("reason", command.reason().trim());
        after.put("verifier", actor);
        after.put("verifiedAt", now);
        after.put("operationId", operationId);
        Long usageRecordId = null;
        String resultStatus;
        switch (outcome) {
            case "A" -> {
                long actualTokens = command.actualTokens();
                long inputTokens = Math.min(invocation.inputTokens(), actualTokens);
                long outputTokens = actualTokens - inputTokens;
                BigDecimal cost = null;
                String currency = null;
                if (invocation.priceVersionId() != null) {
                    AiDbRows.PriceVersionDb price = mapper.findPriceById(invocation.priceVersionId());
                    if (price != null && price.inputPricePerMillion() != null
                            && price.outputPricePerMillion() != null) {
                        BigDecimal million = BigDecimal.valueOf(1_000_000);
                        cost = price.inputPricePerMillion().multiply(BigDecimal.valueOf(inputTokens))
                                .add(price.outputPricePerMillion().multiply(BigDecimal.valueOf(outputTokens)))
                                .divide(million, 8, RoundingMode.HALF_UP);
                        currency = price.currencyCode();
                    }
                }
                mapper.updateInvocationResult(invocation.id(), "succeeded", null, invocation.providerRequestId(),
                        inputTokens, outputTokens, actualTokens, "actual", cost, currency, nowUtc);
                if (mapper.countUsageRecord(invocation.id()) == 0) {
                    mapper.insertUsageRecord(invocation.id(), inputTokens, outputTokens, actualTokens, "actual",
                            nowUtc);
                } else {
                    mapper.updateUsageRecord(invocation.id(), inputTokens, outputTokens, actualTokens, "actual",
                            nowUtc);
                }
                usageRecordId = mapper.findUsageRecordIdByInvocation(invocation.id());
                for (AiDbRows.LedgerEventDb reserve : mapper.listReserveLedgers(invocation.id())) {
                    String key = operationId + ":" + reserve.policyId();
                    if (mapper.countLedgerByIdempotency(key) == 0) {
                        long delta = actualTokens - reserve.reservedTokens();
                        mapper.insertLedger(invocation.id(), reserve.policyId(), "settle",
                                reserve.reservedTokens(), actualTokens, delta, reserve.periodStart(),
                                reserve.periodEnd(), nowUtc, key);
                    }
                }
                mapper.updateAiTaskStatus(invocation.aiTaskId(), "succeeded", nowUtc);
                resultStatus = "succeeded";
                after.put("statusAfter", "succeeded");
                after.put("usageTruthStatusAfter", "actual");
                after.put("actualTokens", actualTokens);
            }
            case "B" -> {
                mapper.updateInvocationResult(invocation.id(), "failed", invocation.failureCategory(),
                        invocation.providerRequestId(), invocation.inputTokens(), invocation.outputTokens(),
                        invocation.totalTokens(), "unavailable", invocation.estimatedCost(),
                        invocation.currencyCode(), nowUtc);
                for (AiDbRows.LedgerEventDb reserve : mapper.listReserveLedgers(invocation.id())) {
                    String key = operationId + ":" + reserve.policyId();
                    if (mapper.countLedgerByIdempotency(key) == 0) {
                        mapper.insertLedger(invocation.id(), reserve.policyId(), "release",
                                reserve.reservedTokens(), null, -reserve.reservedTokens(), reserve.periodStart(),
                                reserve.periodEnd(), nowUtc, key);
                    }
                }
                mapper.updateAiTaskStatus(invocation.aiTaskId(), "failed", nowUtc);
                resultStatus = "failed";
                after.put("statusAfter", "failed");
                after.put("usageTruthStatusAfter", "unavailable");
                after.put("failureCategory", invocation.failureCategory());
            }
            case "C" -> {
                // 已确认服务商执行但用量不可得：不释放预留、不写 actual 用量；
                // C-2：仅在请求携带受控执行结果证据结论（succeeded/failed）时更新执行状态，否则保持原状态。
                String resultingStatus = valid.executionOutcome() != null
                        ? valid.executionOutcome() : invocation.status();
                LocalDateTime completedAt = valid.executionOutcome() != null
                        ? nowUtc : invocation.completedAt();
                mapper.updateInvocationResult(invocation.id(), resultingStatus, invocation.failureCategory(),
                        invocation.providerRequestId(), invocation.inputTokens(), invocation.outputTokens(),
                        invocation.totalTokens(), "unavailable", invocation.estimatedCost(),
                        invocation.currencyCode(), completedAt);
                resultStatus = valid.executionOutcome() != null ? valid.executionOutcome() : "succeeded";
                after.put("statusAfter", resultingStatus);
                after.put("usageTruthStatusAfter", "unavailable");
                after.put("note", valid.executionOutcome() != null
                        ? "依据结构化执行结果证据更新状态；不释放预留、不写实际用量、不写入 AIUsageRecord、不 settle/release；后续凭可核验账单追加 adjust"
                        : "未提供执行结果证据，保持原执行状态；不释放预留、不写实际用量；后续凭可核验账单追加 adjust");
            }
            default -> {
                // D 仍无法确定：状态、用量真实性、预留全部保持不变；不重发
                resultStatus = "failed";
                after.put("statusAfter", invocation.status());
                after.put("usageTruthStatusAfter", invocation.usageTruthStatus());
                after.put("note", "保持待核查并持续告警，不释放预留、不自动重发");
            }
        }
        List<Map<String, Object>> ledgerSnapshot = new ArrayList<>();
        List<InvocationVerificationDtos.VerificationLedgerResult> ledgerResults = new ArrayList<>();
        for (AiDbRows.LedgerRowDb row : mapper.listLedgerRowsByInvocation(invocation.id())) {
            if (row.idempotencyKey() != null && row.idempotencyKey().startsWith(operationId + ":")) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("eventType", row.eventType());
                item.put("policyId", row.policyId());
                item.put("reservedTokens", row.reservedTokens());
                item.put("actualTokens", row.actualTokens());
                item.put("deltaTokens", row.deltaTokens());
                item.put("idempotencyKey", row.idempotencyKey());
                ledgerSnapshot.add(item);
                long tokens = row.actualTokens() != null ? row.actualTokens() : row.reservedTokens();
                ledgerResults.add(new InvocationVerificationDtos.VerificationLedgerResult(row.eventType(), tokens,
                        row.deltaTokens(), DbTime.fromUtc(row.occurredAt()), row.idempotencyKey()));
            }
        }
        after.put("ledgerEvents", ledgerSnapshot);
        after.put("usageRecordRef", usageRecordId == null ? null : String.valueOf(usageRecordId));
        byte[] auditEventId = UuidBinary16Codec.encode(UuidV7.generate(now));
        mapper.insertAuditEvent(auditEventId, actor, OBJECT_TYPE, invocation.publicId(),
                ACTION_MANUAL_VERIFICATION, nowUtc, toJson(before), toJson(after), resultStatus, null, operationId);
        AiDbRows.AiInvocationDb updated = mapper.findInvocationById(invocation.id());
        return new InvocationVerificationDtos.VerificationResult(updated.requestId(), updated.status(),
                updated.usageTruthStatus(), ledgerResults, UuidBinary16Codec.toCanonicalString(auditEventId),
                usageRecordId == null ? null : String.valueOf(usageRecordId), false);
    }

    private InvocationVerificationDtos.VerificationResult buildReplay(AiDbRows.AiInvocationDb invocation,
                                                                      AiDbRows.AuditEventDb prior, String outcome) {
        JsonNode after = parseJson(prior.afterSummary());
        String operationId = prior.operationId() != null ? prior.operationId() : operationId(invocation.requestId(),
                outcome);
        List<InvocationVerificationDtos.VerificationLedgerResult> ledgerResults = new ArrayList<>();
        for (AiDbRows.LedgerRowDb row : mapper.listLedgerRowsByInvocation(invocation.id())) {
            if (row.idempotencyKey() != null && row.idempotencyKey().startsWith(operationId + ":")) {
                long tokens = row.actualTokens() != null ? row.actualTokens() : row.reservedTokens();
                ledgerResults.add(new InvocationVerificationDtos.VerificationLedgerResult(row.eventType(), tokens,
                        row.deltaTokens(), DbTime.fromUtc(row.occurredAt()), row.idempotencyKey()));
            }
        }
        String usageRef = after.hasNonNull("usageRecordRef") ? after.get("usageRecordRef").asText() : null;
        return new InvocationVerificationDtos.VerificationResult(invocation.requestId(), invocation.status(),
                invocation.usageTruthStatus(), ledgerResults,
                UuidBinary16Codec.toCanonicalString(prior.eventId()), usageRef, true);
    }

    private Map<String, Object> beforeSummary(AiDbRows.AiInvocationDb invocation) {
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", invocation.status());
        before.put("usageTruthStatus", invocation.usageTruthStatus());
        before.put("failureCategory", invocation.failureCategory());
        before.put("inputTokens", invocation.inputTokens());
        before.put("outputTokens", invocation.outputTokens());
        before.put("totalTokens", invocation.totalTokens());
        before.put("requestId", invocation.requestId());
        return before;
    }

    private ValidatedCommand validateCommand(String requestId, VerificationCommand command) {
        if (command == null || command.outcome() == null || command.outcome().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "核查结论 outcome 必填且仅允许 A/B/C/D");
        }
        String outcome = command.outcome().trim().toUpperCase();
        if (!OUTCOMES.contains(outcome)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "核查结论 outcome 仅允许 A/B/C/D");
        }
        if (command.evidenceRef() == null || command.evidenceRef().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "核查证据引用 evidenceRef 必填");
        }
        if (command.reason() == null || command.reason().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "核查原因 reason 必填");
        }
        if ("A".equals(outcome)) {
            if (command.actualTokens() == null) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "结论 A 必须提供可核验的 actualTokens");
            }
            if (command.actualTokens() < 0) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "actualTokens 不得为负数");
            }
        } else if (command.actualTokens() != null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "仅结论 A 允许携带 actualTokens");
        }
        String executionOutcome = null;
        if (command.executionOutcome() != null && !command.executionOutcome().isBlank()) {
            if (!"C".equals(outcome)) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "仅结论 C 允许携带执行结果证据结论");
            }
            executionOutcome = command.executionOutcome().trim().toLowerCase(Locale.ROOT);
            if (!EXECUTION_OUTCOMES.contains(executionOutcome)) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "执行结果证据结论仅允许 succeeded 或 failed");
            }
        }
        return new ValidatedCommand(outcome, executionOutcome);
    }

    private String operationId(String requestId, String outcome) {
        return "mv:" + requestId + ":" + outcome;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化核查摘要失败", ex);
        }
    }

    private JsonNode parseJson(String value) {
        if (value == null || value.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            return objectMapper.readTree(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("解析核查摘要失败", ex);
        }
    }
}
