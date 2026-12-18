package com.trellislearn.ai.application;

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
import com.trellislearn.identity.application.CredentialCipher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 统一模型网关（T021 / plan 3.5、5.3、5.5.1）。
 * 三阶段：调用前短事务（校验/创建 AITask+AIInvocation/配额预留）→ 事务外 HTTP 调用 → 调用后短事务（状态/用量/账本结算或释放）。
 */
@Service
public class ModelGateway {

    private static final ZoneId QUOTA_ZONE = ZoneId.of("Asia/Shanghai");
    private static final String STATUS_PENDING = "pending";
    private static final String STATUS_RUNNING = "running";
    private static final String STATUS_SUCCEEDED = "succeeded";
    private static final String STATUS_FAILED = "failed";

    public record PrepareRequest(String businessObjectType, long businessObjectId, String idempotencyKey,
                                 String taskType, String purposeCode, int estimatedInputTokens,
                                 int maxOutputTokens, String retryOfRequestId) {
    }

    public record PreparedInvocation(String taskRef, String requestId, String retryOfRequestId,
                                     String modelConfigRef, String purposeCode) {
    }

    public record Prompt(String systemPrompt, String userText, byte[] imageBytes, String imageMimeType,
                         int maxOutputTokens) {
    }

    public record ExecutionResult(String requestId, String aiTaskRef, String status, String failureCategory,
                                  String usageTruthStatus, String content, String providerRequestId) {
    }

    public record InvocationInfo(String requestId, String retryOfRequestId, String purposeCode, String status,
                                 String failureCategory, String providerRequestId, String usageTruthStatus,
                                 long inputTokens, long outputTokens, Long totalTokens) {
    }

    public record AiBusinessTaskInfo(String taskRef, String status, String purposeCode,
                                     List<InvocationInfo> invocations) {
    }

    private final AiMapper mapper;
    private final OpenAiCompatibleAdapter adapter;
    private final CredentialCipher cipher;
    private final AiProperties properties;
    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate tx;

    public ModelGateway(AiMapper mapper, OpenAiCompatibleAdapter adapter, CredentialCipher cipher,
                        AiProperties properties, Clock clock, ObjectMapper objectMapper,
                        PlatformTransactionManager transactionManager) {
        this.mapper = mapper;
        this.adapter = adapter;
        this.cipher = cipher;
        this.properties = properties;
        this.clock = clock;
        this.objectMapper = objectMapper;
        this.tx = new TransactionTemplate(transactionManager);
        // 配额检查在锁定策略行后必须看到其他事务已提交的账本，避免可重复读快照导致并发超卖
        this.tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    /**
     * 第一阶段短事务：选择用途主模型（不静默切换备用）→ 校验能力 → 新建/复用 AITask → 创建 pending AIInvocation
     * → 对全局/单模型/单次请求三层配额原子预留。
     */
    public PreparedInvocation prepare(PrepareRequest request) {
        if (!ModelPurposes.isKnownPurpose(request.purposeCode())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "未知的模型用途: " + request.purposeCode());
        }
        int maxOutput = request.maxOutputTokens() > 0 ? request.maxOutputTokens() : properties.defaultMaxOutputTokens();
        int estimatedInput = Math.max(1, request.estimatedInputTokens());
        long reserveTokens = (long) estimatedInput + maxOutput;
        return tx.execute(status -> prepareInTransaction(request, reserveTokens, maxOutput));
    }

    private PreparedInvocation prepareInTransaction(PrepareRequest request, long reserveTokens, int maxOutput) {
        AiDbRows.PurposeMappingDb mapping = mapper.findPrimaryPurposeMapping(request.purposeCode());
        if (mapping == null) {
            throw new ConflictException("用途 " + request.purposeCode() + " 尚未配置可用模型，已阻止调用（不会自动切换备用模型）");
        }
        AiDbRows.ModelConfigDb model = mapper.findModelById(mapping.modelConfigId());
        if (model == null || !model.enabled()) {
            throw new ConflictException("用途 " + request.purposeCode() + " 映射的模型不可用或已禁用，已阻止调用（不会自动切换备用模型）");
        }
        String requiredCapability = ModelPurposes.requiredCapability(request.purposeCode());
        Map<String, String> validation = parseStringMap(model.capabilityValidationStatus());
        if (!ModelPurposes.STATUS_PASSED.equals(validation.get(requiredCapability))) {
            throw new ConflictException("模型能力 " + requiredCapability + " 未通过验证，不能用于用途 " + request.purposeCode());
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);

        AiDbRows.AiTaskDb aiTask = mapper.findAiTaskByBusinessObject(request.businessObjectType(),
                request.businessObjectId());
        String taskIdempotencyKey = request.businessObjectType() + ":" + request.idempotencyKey();
        if (aiTask == null) {
            UUID taskPublicId = UuidV7.generate(now);
            mapper.insertAiTask(UuidBinary16Codec.encode(taskPublicId), request.taskType(), request.purposeCode(),
                    request.businessObjectType(), request.businessObjectId(), STATUS_PENDING, taskIdempotencyKey,
                    nowUtc);
            aiTask = mapper.findAiTaskByBusinessObject(request.businessObjectType(), request.businessObjectId());
        }

        // 三层硬配额：锁定启用策略行串行化并发预留，逐层检查后再写入
        List<Long> enabledPolicyIds = mapper.lockEnabledPolicyIds();
        List<QuotaCheck> checks = new ArrayList<>();
        for (Long policyId : enabledPolicyIds) {
            AiDbRows.QuotaPolicyDb policy = mapper.findQuotaPolicyById(policyId);
            if (policy == null || !policy.enabled() || !isEffective(policy, nowUtc)) {
                continue;
            }
            if (!applies(policy, model.id())) {
                continue;
            }
            if ("daily".equals(policy.periodType()) || "monthly".equals(policy.periodType())) {
                ZonedDateTime zoned = now.atZone(QUOTA_ZONE);
                ZonedDateTime start;
                ZonedDateTime end;
                if ("daily".equals(policy.periodType())) {
                    start = zoned.toLocalDate().atStartOfDay(QUOTA_ZONE);
                    end = start.plusDays(1);
                } else {
                    start = zoned.toLocalDate().withDayOfMonth(1).atStartOfDay(QUOTA_ZONE);
                    end = start.plusMonths(1);
                }
                LocalDateTime periodStart = DbTime.toUtc(start.toInstant());
                LocalDateTime periodEnd = DbTime.toUtc(end.toInstant());
                long used = mapper.sumLedgerDelta(policy.id(), periodStart);
                if (used + reserveTokens > policy.tokenLimit()) {
                    throw new ConflictException("配额不足（" + policy.scopeType() + "/" + policy.periodType()
                            + "）：已用 " + used + "，本次预计 " + reserveTokens + "，上限 " + policy.tokenLimit());
                }
                checks.add(new QuotaCheck(policy.id(), policy.tokenLimit(), periodStart, periodEnd));
            } else if ("per_request".equals(policy.periodType())) {
                if (reserveTokens > policy.tokenLimit()) {
                    throw new ConflictException("单次请求配额不足：本次预计 " + reserveTokens + "，上限 " + policy.tokenLimit());
                }
                checks.add(new QuotaCheck(policy.id(), policy.tokenLimit(), nowUtc, nowUtc));
            }
        }

        AiDbRows.PriceVersionDb price = mapper.findActivePrice(model.id(), nowUtc);
        Long priceVersionId = price == null ? null : price.id();
        String requestId = UuidV7.generate(now).toString();
        UUID invocationPublicId = UuidV7.generate(now);
        mapper.insertInvocation(UuidBinary16Codec.encode(invocationPublicId), aiTask.id(), requestId,
                request.retryOfRequestId(), taskIdempotencyKey, model.id(), priceVersionId, request.purposeCode(),
                nowUtc);
        AiDbRows.AiInvocationDb invocation = mapper.findInvocationByRequestId(requestId);
        for (QuotaCheck check : checks) {
            mapper.insertLedger(invocation.id(), check.policyId(), "reserve", reserveTokens, null, reserveTokens,
                    check.periodStart(), check.periodEnd(), nowUtc,
                    "reserve:" + requestId + ":" + check.policyId());
        }
        return new PreparedInvocation(UuidBinary16Codec.toCanonicalString(aiTask.publicId()), requestId,
                request.retryOfRequestId(), UuidBinary16Codec.toCanonicalString(model.publicId()), request.purposeCode());
    }

    /**
     * 第二阶段（事务外 HTTP）与第三阶段（短事务结算/释放）。
     */
    public ExecutionResult executeByRequestId(String requestId, Prompt prompt) {
        AiDbRows.AiInvocationDb invocation = mapper.findInvocationByRequestId(requestId);
        if (invocation == null) {
            throw new ResourceNotFoundException("调用记录不存在");
        }
        return execute(invocation.id(), prompt);
    }

    public java.util.Optional<String> findPendingRequestId(String businessObjectType, long businessObjectId) {
        AiDbRows.AiTaskDb task = mapper.findAiTaskByBusinessObject(businessObjectType, businessObjectId);
        if (task == null) {
            return java.util.Optional.empty();
        }
        AiDbRows.AiInvocationDb pending = mapper.findPendingInvocationByTaskId(task.id());
        return pending == null ? java.util.Optional.empty() : java.util.Optional.of(pending.requestId());
    }

    public java.util.Optional<String> findLatestRequestId(String businessObjectType, long businessObjectId) {
        AiDbRows.AiTaskDb task = mapper.findAiTaskByBusinessObject(businessObjectType, businessObjectId);
        if (task == null) {
            return java.util.Optional.empty();
        }
        AiDbRows.AiInvocationDb latest = mapper.findLatestInvocationByTaskId(task.id());
        return latest == null ? java.util.Optional.empty() : java.util.Optional.of(latest.requestId());
    }

    public java.util.Optional<AiBusinessTaskInfo> findBusinessTask(String businessObjectType, long businessObjectId) {
        AiDbRows.AiTaskDb task = mapper.findAiTaskByBusinessObject(businessObjectType, businessObjectId);
        if (task == null) {
            return java.util.Optional.empty();
        }
        List<InvocationInfo> invocations = mapper.listInvocationsByTaskId(task.id()).stream()
                .map(inv -> new InvocationInfo(inv.requestId(), inv.retryOfRequestId(), inv.purposeCode(),
                        inv.status(), inv.failureCategory(), inv.providerRequestId(), inv.usageTruthStatus(),
                        inv.inputTokens(), inv.outputTokens(), inv.totalTokens()))
                .toList();
        return java.util.Optional.of(new AiBusinessTaskInfo(UuidBinary16Codec.toCanonicalString(task.publicId()),
                task.status(), task.purposeCode(), invocations));
    }

    public ExecutionResult execute(long invocationDbId, Prompt prompt) {
        AiDbRows.AiInvocationDb invocation = mapper.findInvocationById(invocationDbId);
        if (invocation == null) {
            throw new ResourceNotFoundException("调用记录不存在");
        }
        if (!STATUS_PENDING.equals(invocation.status())) {
            throw new ConflictException("调用记录不处于 pending 状态，不能执行");
        }
        AiDbRows.ModelConfigDb model = mapper.findModelById(invocation.modelConfigId());
        if (model == null) {
            throw new ConflictException("模型配置不存在");
        }
        Instant started = clock.instant();
        tx.executeWithoutResult(status ->
                mapper.markInvocationRunning(invocationDbId, DbTime.toUtc(started)));
        mapper.updateAiTaskStatus(invocation.aiTaskId(), STATUS_RUNNING, null);

        String apiKey = model.apiKeyCiphertext() == null ? null : cipher.decrypt(model.apiKeyCiphertext());
        List<OpenAiCompatibleAdapter.ChatMessage> messages = new ArrayList<>();
        if (prompt.systemPrompt() != null && !prompt.systemPrompt().isBlank()) {
            messages.add(new OpenAiCompatibleAdapter.ChatMessage("system", prompt.systemPrompt(), null));
        }
        String userText = prompt.userText() == null ? "" : prompt.userText();
        String imageDataUrl = prompt.imageBytes() == null ? null
                : OpenAiCompatibleAdapter.imageDataUrl(prompt.imageBytes(), prompt.imageMimeType());
        messages.add(new OpenAiCompatibleAdapter.ChatMessage("user", userText, imageDataUrl));
        int maxOutput = prompt.maxOutputTokens() > 0 ? prompt.maxOutputTokens() : properties.defaultMaxOutputTokens();
        OpenAiCompatibleAdapter.ProviderResult providerResult = adapter.chat(model.apiBaseUrl(), apiKey,
                model.modelId(), messages, maxOutput, false);

        Instant completed = clock.instant();
        if (providerResult.success()) {
            return finalizeSuccess(invocation, model, prompt, providerResult, completed);
        }
        String category = providerResult.failureCategory();
        boolean uncertain = "timeout".equals(category) || "connection_error".equals(category)
                || "connection_interrupted".equals(category) || "unparseable_response".equals(category);
        if (uncertain) {
            // 结果未知：保持 running，不释放预留，不自动重发（等待 Owner 人工核查）
            return tx.execute(status -> {
                mapper.updateInvocationResult(invocation.id(), STATUS_RUNNING, category, null, 0, 0, null,
                        "pending_verification", null, null, null);
                return new ExecutionResult(invocation.requestId(), taskRef(invocation.aiTaskId()), STATUS_RUNNING,
                        category, "pending_verification", null, null);
            });
        }
        return tx.execute(status -> {
            mapper.updateInvocationResult(invocation.id(), STATUS_FAILED, category, null, 0, 0, null,
                    "unavailable", null, null, DbTime.toUtc(completed));
            releaseReservations(invocation, completed);
            mapper.updateAiTaskStatus(invocation.aiTaskId(), STATUS_FAILED, DbTime.toUtc(completed));
            return new ExecutionResult(invocation.requestId(), taskRef(invocation.aiTaskId()), STATUS_FAILED,
                    category, "unavailable", null, null);
        });
    }

    private ExecutionResult finalizeSuccess(AiDbRows.AiInvocationDb invocation, AiDbRows.ModelConfigDb model,
                                            Prompt prompt, OpenAiCompatibleAdapter.ProviderResult result,
                                            Instant completed) {
        long estimatedInput = Math.max(1, estimateInputTokens(prompt));
        long inputTokens;
        long outputTokens;
        long totalTokens;
        String usageTruth;
        boolean actual;
        if (result.hasUsage()) {
            inputTokens = result.inputTokens() == null ? estimatedInput : result.inputTokens();
            outputTokens = result.outputTokens() == null ? 0 : result.outputTokens();
            totalTokens = result.totalTokens() == null ? inputTokens + outputTokens : result.totalTokens();
            usageTruth = "actual";
            actual = true;
        } else {
            inputTokens = estimatedInput;
            outputTokens = Math.max(1, estimateTokens(result.content() == null ? "" : result.content()));
            totalTokens = inputTokens + outputTokens;
            usageTruth = "estimated";
            actual = false;
        }
        AiDbRows.PriceVersionDb price = invocation.priceVersionId() == null ? null
                : mapper.findPriceById(invocation.priceVersionId());
        BigDecimal estimatedCost = null;
        String currency = null;
        if (price != null && price.inputPricePerMillion() != null && price.outputPricePerMillion() != null) {
            BigDecimal million = BigDecimal.valueOf(1_000_000);
            estimatedCost = price.inputPricePerMillion().multiply(BigDecimal.valueOf(inputTokens))
                    .add(price.outputPricePerMillion().multiply(BigDecimal.valueOf(outputTokens)))
                    .divide(million, 8, RoundingMode.HALF_UP);
            currency = price.currencyCode();
        }
        long finalInput = inputTokens;
        long finalOutput = outputTokens;
        long finalTotal = totalTokens;
        BigDecimal finalCost = estimatedCost;
        String finalCurrency = currency;
        return tx.execute(status -> {
            mapper.updateInvocationResult(invocation.id(), STATUS_SUCCEEDED, null,
                    result.providerRequestId(), finalInput, finalOutput, finalTotal, usageTruth,
                    finalCost, finalCurrency, DbTime.toUtc(completed));
            if (actual && mapper.countUsageRecord(invocation.id()) == 0) {
                mapper.insertUsageRecord(invocation.id(), finalInput, finalOutput, finalTotal, "actual",
                        DbTime.toUtc(completed));
            }
            settleReservations(invocation, finalTotal, actual, completed);
            mapper.updateAiTaskStatus(invocation.aiTaskId(), STATUS_SUCCEEDED, DbTime.toUtc(completed));
            return new ExecutionResult(invocation.requestId(), taskRef(invocation.aiTaskId()), STATUS_SUCCEEDED,
                    null, usageTruth, result.content(), result.providerRequestId());
        });
    }

    private void settleReservations(AiDbRows.AiInvocationDb invocation, long actualTotal, boolean actual,
                                    Instant completed) {
        for (AiDbRows.LedgerEventDb reserve : mapper.listReserveLedgers(invocation.id())) {
            String key = "settle:" + invocation.requestId() + ":" + reserve.policyId();
            if (mapper.countLedgerByIdempotency(key) > 0) {
                continue;
            }
            long delta = actualTotal - reserve.reservedTokens();
            mapper.insertLedger(invocation.id(), reserve.policyId(), "settle", reserve.reservedTokens(),
                    actual ? actualTotal : null, delta, reserve.periodStart(), reserve.periodEnd(),
                    DbTime.toUtc(completed), key);
        }
    }

    private void releaseReservations(AiDbRows.AiInvocationDb invocation, Instant completed) {
        for (AiDbRows.LedgerEventDb reserve : mapper.listReserveLedgers(invocation.id())) {
            String key = "release:" + invocation.requestId() + ":" + reserve.policyId();
            if (mapper.countLedgerByIdempotency(key) > 0) {
                continue;
            }
            mapper.insertLedger(invocation.id(), reserve.policyId(), "release", reserve.reservedTokens(), null,
                    -reserve.reservedTokens(), reserve.periodStart(), reserve.periodEnd(),
                    DbTime.toUtc(completed), key);
        }
    }

    private String taskRef(long aiTaskDbId) {
        AiDbRows.AiTaskDb task = mapper.findAiTaskById(aiTaskDbId);
        return task == null ? null : UuidBinary16Codec.toCanonicalString(task.publicId());
    }

    private boolean isEffective(AiDbRows.QuotaPolicyDb policy, LocalDateTime now) {
        if (policy.effectiveFrom() != null && policy.effectiveFrom().isAfter(now)) {
            return false;
        }
        return policy.effectiveTo() == null || policy.effectiveTo().isAfter(now);
    }

    private boolean applies(AiDbRows.QuotaPolicyDb policy, long modelConfigId) {
        return switch (policy.scopeType()) {
            case "global" -> policy.modelConfigId() == null;
            case "model" -> policy.modelConfigId() != null && policy.modelConfigId() == modelConfigId;
            case "request" -> policy.modelConfigId() == null || policy.modelConfigId() == modelConfigId;
            default -> false;
        };
    }

    public static int estimateTokens(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        return Math.max(1, (text.length() + 3) / 4);
    }

    public static int estimateInputTokens(Prompt prompt) {
        int total = estimateTokens(prompt.userText()) + estimateTokens(prompt.systemPrompt());
        if (prompt.imageBytes() != null) {
            total += 1000;
        }
        return Math.max(1, total);
    }

    private Map<String, String> parseStringMap(String json) {
        try {
            return json == null || json.isBlank() ? Map.of()
                    : objectMapper.readValue(json, objectMapper.getTypeFactory()
                    .constructMapType(java.util.LinkedHashMap.class, String.class, String.class));
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private record QuotaCheck(long policyId, long limit, LocalDateTime periodStart, LocalDateTime periodEnd) {
    }
}
