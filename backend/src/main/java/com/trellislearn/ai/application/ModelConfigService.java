package com.trellislearn.ai.application;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.ai.domain.ModelUrlValidator;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 模型配置、连接/能力测试、用途映射与配额策略（T021 / REQ-98～106 / 8.12）。
 */
@Service
public class ModelConfigService {

    private static final String MODEL_CREDENTIAL_GROUP = "model_credential";
    private static final String KEY_REFERENCE = "config:trellis.security.credential-key-base64";
    private static final String TINY_PNG_BASE64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";

    private final AiMapper mapper;
    private final OpenAiCompatibleAdapter adapter;
    private final CredentialCipher cipher;
    private final AiProperties properties;
    private final Clock clock;
    private final ObjectMapper objectMapper;
    private final List<AiTaskRetryHandler> retryHandlers;

    public ModelConfigService(AiMapper mapper, OpenAiCompatibleAdapter adapter, CredentialCipher cipher,
                              AiProperties properties, Clock clock, ObjectMapper objectMapper,
                              List<AiTaskRetryHandler> retryHandlers) {
        this.mapper = mapper;
        this.adapter = adapter;
        this.cipher = cipher;
        this.properties = properties;
        this.clock = clock;
        this.objectMapper = objectMapper;
        this.retryHandlers = retryHandlers;
    }

    public record ModelPriceCommand(BigDecimal inputPricePerMillion, BigDecimal outputPricePerMillion,
                                    String currencyCode) {
    }

    public record CreateModelCommand(String displayName, String providerName, String protocolType,
                                     String apiBaseUrl, String apiKey, String modelId, Boolean enabled,
                                     Integer contextLength, ModelPriceCommand price) {
    }

    public record UpdateModelCommand(String displayName, String providerName, String protocolType,
                                     String apiBaseUrl, String apiKey, String modelId, Boolean enabled,
                                     Integer contextLength) {
    }

    public record PurposeMappingCommand(String purposeCode, String modelConfigRef, Integer priorityOrder,
                                        Boolean enabled) {
    }

    public record QuotaPolicyCommand(String scopeType, String modelConfigRef, String periodType, Long tokenLimit,
                                     Boolean enabled) {
    }

    @Transactional
    public AiViews.ModelView create(CreateModelCommand command) {
        validateModelFields(command.displayName(), command.protocolType(), command.apiBaseUrl(), command.modelId());
        Instant now = clock.instant();
        UUID publicId = UuidV7.generate(now);
        Long keyGroupId = null;
        Long keyVersionId = null;
        String ciphertext = null;
        if (command.apiKey() != null && !command.apiKey().isBlank()) {
            ciphertext = cipher.encrypt(command.apiKey().trim());
            KeyIds keyIds = ensureModelCredentialKey(now);
            keyGroupId = keyIds.groupId();
            keyVersionId = keyIds.versionId();
        }
        mapper.insertModelConfig(UuidBinary16Codec.encode(publicId), command.displayName().trim(),
                command.providerName() == null ? "openai" : command.providerName().trim(),
                command.protocolType() == null ? "openai_compatible" : command.protocolType().trim(),
                command.apiBaseUrl().trim(), ciphertext, keyGroupId, keyVersionId, command.modelId().trim(),
                command.enabled() == null || command.enabled(), "untested", command.contextLength(),
                toJson(ModelPurposes.declaredCapabilities()), toJson(ModelPurposes.initialValidationStatus()),
                DbTime.toUtc(now));
        if (command.price() != null && command.price().inputPricePerMillion() != null
                && command.price().outputPricePerMillion() != null) {
            AiDbRows.ModelConfigDb created = requireModelByPublicId(publicId.toString());
            String currency = command.price().currencyCode() == null || command.price().currencyCode().isBlank()
                    ? "CNY" : command.price().currencyCode().trim();
            mapper.insertPriceVersion(created.id(), command.price().inputPricePerMillion(),
                    command.price().outputPricePerMillion(), currency, DbTime.toUtc(now), DbTime.toUtc(now));
        }
        return toView(requireModelByPublicId(publicId.toString()));
    }

    public List<AiViews.ModelView> list() {
        return mapper.listModels().stream().map(this::toView).toList();
    }

    @Transactional
    public AiViews.ModelView update(String modelPublicId, UpdateModelCommand command) {
        AiDbRows.ModelConfigDb existing = requireModelByPublicId(modelPublicId);
        String apiBaseUrl = command.apiBaseUrl() == null ? existing.apiBaseUrl() : command.apiBaseUrl().trim();
        String modelId = command.modelId() == null ? existing.modelId() : command.modelId().trim();
        String protocolType = command.protocolType() == null ? existing.protocolType() : command.protocolType().trim();
        String providerName = command.providerName() == null ? existing.providerName() : command.providerName().trim();
        String displayName = command.displayName() == null ? existing.displayName() : command.displayName().trim();
        if (command.apiBaseUrl() != null) {
            validateModelFields(displayName, protocolType, apiBaseUrl, modelId);
        }
        boolean connectionImpacted = !apiBaseUrl.equals(existing.apiBaseUrl())
                || !modelId.equals(existing.modelId())
                || !protocolType.equals(existing.protocolType())
                || !providerName.equals(existing.providerName())
                || (command.apiKey() != null && !command.apiKey().isBlank());
        String connectionStatus = connectionImpacted ? "untested" : existing.connectionStatus();
        String validationJson = connectionImpacted
                ? toJson(ModelPurposes.initialValidationStatus())
                : existing.capabilityValidationStatus();
        Instant now = clock.instant();
        mapper.updateModelConfig(existing.id(), displayName, providerName, protocolType, apiBaseUrl, modelId,
                command.enabled() == null ? existing.enabled() : command.enabled(), connectionStatus,
                command.contextLength() == null ? existing.contextLength() : command.contextLength(),
                existing.capabilitySnapshot(), validationJson, DbTime.toUtc(now));
        if (command.apiKey() != null && !command.apiKey().isBlank()) {
            String ciphertext = cipher.encrypt(command.apiKey().trim());
            KeyIds keyIds = ensureModelCredentialKey(now);
            mapper.updateModelApiKey(existing.id(), ciphertext, keyIds.groupId(), keyIds.versionId(), DbTime.toUtc(now));
        }
        return toView(requireModelByPublicId(modelPublicId));
    }

    @Transactional
    public AiViews.DeleteResult delete(String modelPublicId) {
        AiDbRows.ModelConfigDb existing = requireModelByPublicId(modelPublicId);
        if (mapper.countPurposeMappingsForModel(existing.id()) > 0) {
            throw new ConflictException("模型仍被用途映射引用，请先解除或替换映射后再删除");
        }
        if (mapper.countInvocationsForModel(existing.id()) > 0) {
            // 保留历史调用与用量记录：仅停用，不做物理删除
            mapper.updateModelConfig(existing.id(), existing.displayName(), existing.providerName(),
                    existing.protocolType(), existing.apiBaseUrl(), existing.modelId(), false, existing.connectionStatus(),
                    existing.contextLength(), existing.capabilitySnapshot(), existing.capabilityValidationStatus(),
                    DbTime.toUtc(clock.instant()));
            return new AiViews.DeleteResult(false, true, "模型存在历史调用记录，已停用以保留历史用量");
        }
        mapper.deleteModelConfig(existing.id());
        return new AiViews.DeleteResult(true, false, null);
    }

    @Transactional
    public AiViews.ModelView testConnection(String modelPublicId, List<String> requestedCapabilities) {
        AiDbRows.ModelConfigDb model = requireModelByPublicId(modelPublicId);
        List<String> caps = requestedCapabilities == null || requestedCapabilities.isEmpty()
                ? ModelPurposes.ALL_CAPABILITIES : requestedCapabilities;
        Map<String, String> statuses = parseStringMap(model.capabilityValidationStatus());
        for (String capability : ModelPurposes.ALL_CAPABILITIES) {
            statuses.putIfAbsent(capability, ModelPurposes.STATUS_UNTESTED);
        }
        String apiKey = model.apiKeyCiphertext() == null ? null : cipher.decrypt(model.apiKeyCiphertext());
        Instant now = clock.instant();

        List<OpenAiCompatibleAdapter.ChatMessage> ping = List.of(
                new OpenAiCompatibleAdapter.ChatMessage("system", "ping", null),
                new OpenAiCompatibleAdapter.ChatMessage("user", "ping", null));
        OpenAiCompatibleAdapter.ProviderResult textResult = adapter.chat(model.apiBaseUrl(), apiKey,
                model.modelId(), ping, 8, false);
        String connectionStatus;
        if (!textResult.success()) {
            connectionStatus = mapConnectionStatus(textResult.failureCategory());
            if (caps.contains(ModelPurposes.CAP_TEXT)) {
                statuses.put(ModelPurposes.CAP_TEXT, ModelPurposes.STATUS_FAILED);
            }
        } else {
            connectionStatus = "connected";
            if (caps.contains(ModelPurposes.CAP_TEXT)) {
                statuses.put(ModelPurposes.CAP_TEXT, ModelPurposes.STATUS_PASSED);
            }
            if (caps.contains(ModelPurposes.CAP_USAGE_RETURN)) {
                statuses.put(ModelPurposes.CAP_USAGE_RETURN,
                        textResult.hasUsage() ? ModelPurposes.STATUS_PASSED : ModelPurposes.STATUS_FAILED);
            }
            if (caps.contains(ModelPurposes.CAP_VISION)) {
                List<OpenAiCompatibleAdapter.ChatMessage> visionMessages = List.of(
                        new OpenAiCompatibleAdapter.ChatMessage("user", "describe",
                                OpenAiCompatibleAdapter.imageDataUrl(
                                        java.util.Base64.getDecoder().decode(TINY_PNG_BASE64), "image/png")));
                OpenAiCompatibleAdapter.ProviderResult visionResult = adapter.chat(model.apiBaseUrl(), apiKey,
                        model.modelId(), visionMessages, 8, false);
                if (visionResult.success()) {
                    statuses.put(ModelPurposes.CAP_VISION, ModelPurposes.STATUS_PASSED);
                } else if ("incompatible".equals(visionResult.failureCategory())
                        || "model_not_found".equals(visionResult.failureCategory())) {
                    statuses.put(ModelPurposes.CAP_VISION, ModelPurposes.STATUS_UNSUPPORTED);
                } else {
                    statuses.put(ModelPurposes.CAP_VISION, ModelPurposes.STATUS_FAILED);
                }
            }
            if (caps.contains(ModelPurposes.CAP_STREAMING)) {
                OpenAiCompatibleAdapter.ProviderResult streamResult = adapter.chat(model.apiBaseUrl(), apiKey,
                        model.modelId(), ping, 8, true);
                statuses.put(ModelPurposes.CAP_STREAMING,
                        streamResult.success() && streamResult.streamObserved()
                                ? ModelPurposes.STATUS_PASSED : ModelPurposes.STATUS_FAILED);
            }
        }
        mapper.updateModelValidation(model.id(), connectionStatus, toJson(statuses), DbTime.toUtc(now));
        return toView(requireModelByPublicId(modelPublicId));
    }

    public List<AiViews.PurposeMappingView> listPurposeMappings() {
        Map<Long, String> modelRefs = new LinkedHashMap<>();
        for (AiDbRows.ModelConfigDb model : mapper.listModels()) {
            modelRefs.put(model.id(), UuidBinary16Codec.toCanonicalString(model.publicId()));
        }
        return mapper.listPurposeMappings().stream()
                .map(m -> new AiViews.PurposeMappingView(m.purposeCode(), modelRefs.get(m.modelConfigId()),
                        m.priorityOrder(), m.enabled()))
                .toList();
    }

    @Transactional
    public List<AiViews.PurposeMappingView> replacePurposeMappings(List<PurposeMappingCommand> commands) {
        if (commands == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "用途映射列表不能为空");
        }
        Instant now = clock.instant();
        for (PurposeMappingCommand command : commands) {
            if (!ModelPurposes.isKnownPurpose(command.purposeCode())) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "未知的模型用途: " + command.purposeCode());
            }
            AiDbRows.ModelConfigDb model = requireModelByPublicId(command.modelConfigRef());
            if (!model.enabled()) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "模型已禁用，不能用于用途映射");
            }
            String requiredCapability = ModelPurposes.requiredCapability(command.purposeCode());
            Map<String, String> statuses = parseStringMap(model.capabilityValidationStatus());
            if (!ModelPurposes.STATUS_PASSED.equals(statuses.get(requiredCapability))) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "模型能力 " + requiredCapability + " 尚未通过验证，不能映射到用途 " + command.purposeCode());
            }
        }
        mapper.deleteAllPurposeMappings();
        int order = 1;
        for (PurposeMappingCommand command : commands) {
            AiDbRows.ModelConfigDb model = requireModelByPublicId(command.modelConfigRef());
            mapper.insertPurposeMapping(command.purposeCode(), model.id(),
                    command.priorityOrder() == null ? order : command.priorityOrder(),
                    command.enabled() == null || command.enabled(), DbTime.toUtc(now));
            order++;
        }
        return listPurposeMappings();
    }

    public List<AiViews.QuotaPolicyView> listQuotas() {
        Map<Long, String> modelRefs = modelRefs();
        return mapper.listQuotaPolicies().stream()
                .map(p -> new AiViews.QuotaPolicyView(p.scopeType(),
                        p.modelConfigId() == null ? null : modelRefs.get(p.modelConfigId()),
                        p.periodType(), p.tokenLimit(), p.enabled()))
                .toList();
    }

    @Transactional
    public List<AiViews.QuotaPolicyView> replaceQuotas(List<QuotaPolicyCommand> commands) {
        if (commands == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "配额策略不能为空");
        }
        Instant now = clock.instant();
        List<Long> keepIds = new ArrayList<>();
        for (QuotaPolicyCommand command : commands) {
            if (!List.of("global", "model", "request").contains(command.scopeType())) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "非法的配额范围类型");
            }
            if (!List.of("daily", "monthly", "per_request").contains(command.periodType())) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "非法的配额周期类型");
            }
            if (command.tokenLimit() == null || command.tokenLimit() <= 0) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "配额上限必须为正整数");
            }
            Long modelId = null;
            if (command.modelConfigRef() != null && !command.modelConfigRef().isBlank()) {
                modelId = requireModelByPublicId(command.modelConfigRef()).id();
            }
            if ("model".equals(command.scopeType()) && modelId == null) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "单模型配额必须指定模型配置");
            }
            boolean enabled = command.enabled() == null || command.enabled();
            LocalDateTime nowUtc = DbTime.toUtc(now);
            AiDbRows.QuotaPolicyDb existing = mapper.findQuotaPolicy(command.scopeType(), modelId,
                    command.periodType());
            if (existing == null) {
                mapper.insertQuotaPolicy(command.scopeType(), modelId, command.periodType(), command.tokenLimit(),
                        enabled, nowUtc);
                AiDbRows.QuotaPolicyDb created = mapper.findQuotaPolicy(command.scopeType(), modelId,
                        command.periodType());
                keepIds.add(created.id());
            } else {
                mapper.updateQuotaPolicy(existing.id(), command.tokenLimit(), enabled, nowUtc);
                keepIds.add(existing.id());
            }
        }
        for (AiDbRows.QuotaPolicyDb policy : mapper.listQuotaPolicies()) {
            if (policy.enabled() && !keepIds.contains(policy.id())) {
                mapper.disableQuotaPolicy(policy.id());
            }
        }
        return listQuotas();
    }

    public List<AiViews.UsageSummaryRow> usageSummary() {
        return mapper.aggregateUsage().stream()
                .map(row -> new AiViews.UsageSummaryRow(row.dateLabel(), row.modelConfigId(), row.purposeCode(),
                        row.inputTokens() == null ? 0 : row.inputTokens(),
                        row.outputTokens() == null ? 0 : row.outputTokens(),
                        row.totalTokens() == null ? 0 : row.totalTokens(), row.invocationCount()))
                .toList();
    }

    public AiViews.AiTaskView getAiTask(String taskPublicId) {
        AiDbRows.AiTaskDb task = mapper.findAiTaskByPublicId(UuidBinary16Codec.encode(UUID.fromString(taskPublicId)));
        if (task == null) {
            throw new ResourceNotFoundException("AI 任务不存在");
        }
        return toTaskView(task);
    }

    public AiTaskRetryHandler.AiRetryResult retryAiTask(String taskPublicId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "重试原因不能为空");
        }
        AiDbRows.AiTaskDb task = mapper.findAiTaskByPublicId(UuidBinary16Codec.encode(UUID.fromString(taskPublicId)));
        if (task == null) {
            throw new ResourceNotFoundException("AI 任务不存在");
        }
        for (AiTaskRetryHandler handler : retryHandlers) {
            if (handler.supports(task.businessObjectType())) {
                return handler.retry(taskPublicId, task.businessObjectId(), reason);
            }
        }
        throw new ConflictException("该 AI 任务类型不支持在此重试");
    }

    private AiViews.AiTaskView toTaskView(AiDbRows.AiTaskDb task) {
        Map<Long, String> refs = modelRefs();
        List<AiViews.InvocationView> invocations = mapper.listInvocationsByTaskId(task.id()).stream()
                .map(inv -> new AiViews.InvocationView(inv.requestId(), inv.retryOfRequestId(), inv.purposeCode(),
                        inv.status(), inv.failureCategory(), inv.providerRequestId(), inv.inputTokens(),
                        inv.outputTokens(), inv.totalTokens(), inv.usageTruthStatus(), inv.estimatedCost(),
                        inv.currencyCode(), DbTime.fromUtc(inv.startedAt()), DbTime.fromUtc(inv.completedAt()),
                        DbTime.fromUtc(inv.createdAt()), refs.get(inv.modelConfigId())))
                .toList();
        return new AiViews.AiTaskView(UuidBinary16Codec.toCanonicalString(task.publicId()), task.taskType(),
                task.purposeCode(), task.businessObjectType(), task.businessObjectId(), task.status(),
                DbTime.fromUtc(task.createdAt()), DbTime.fromUtc(task.completedAt()), invocations);
    }

    private AiViews.ModelView toView(AiDbRows.ModelConfigDb model) {
        return new AiViews.ModelView(UuidBinary16Codec.toCanonicalString(model.publicId()), model.displayName(),
                model.providerName(), model.protocolType(), model.apiBaseUrl(), model.modelId(), model.enabled(),
                model.apiKeyCiphertext() != null, model.apiKeyCiphertext() == null ? null : "***",
                model.connectionStatus(), model.contextLength(), parseBooleanMap(model.capabilitySnapshot()),
                parseStringMap(model.capabilityValidationStatus()));
    }

    private void validateModelFields(String displayName, String protocolType, String apiBaseUrl, String modelId) {
        if (displayName == null || displayName.isBlank() || modelId == null || modelId.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "模型名称与 Model ID 不能为空");
        }
        if (protocolType != null && !protocolType.isBlank() && !"openai_compatible".equals(protocolType)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "首期仅支持 OpenAI 兼容协议适配器");
        }
        try {
            ModelUrlValidator.validate(apiBaseUrl, properties.allowInsecureLocal());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, ex.getMessage());
        }
    }

    private String mapConnectionStatus(String failureCategory) {
        return switch (failureCategory) {
            case "auth_failed" -> "auth_failed";
            case "model_not_found" -> "model_not_found";
            case "quota_exhausted", "rate_limited" -> "quota_exhausted";
            case "timeout" -> "timeout";
            case "incompatible" -> "incompatible";
            default -> "unknown_error";
        };
    }

    private AiDbRows.ModelConfigDb requireModelByPublicId(String modelPublicId) {
        if (modelPublicId == null || modelPublicId.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "模型配置引用不能为空");
        }
        byte[] publicId;
        try {
            publicId = UuidBinary16Codec.encode(UUID.fromString(modelPublicId));
        } catch (IllegalArgumentException ex) {
            throw new ResourceNotFoundException("模型配置不存在");
        }
        AiDbRows.ModelConfigDb model = mapper.findModelByPublicId(publicId);
        if (model == null) {
            throw new ResourceNotFoundException("模型配置不存在");
        }
        return model;
    }

    private KeyIds ensureModelCredentialKey(Instant now) {
        LocalDateTime nowUtc = DbTime.toUtc(now);
        Long groupId = mapper.findKeyGroupId(MODEL_CREDENTIAL_GROUP);
        if (groupId == null) {
            mapper.insertKeyGroup(MODEL_CREDENTIAL_GROUP, KEY_REFERENCE, nowUtc);
            groupId = mapper.findKeyGroupId(MODEL_CREDENTIAL_GROUP);
        }
        Long versionId = mapper.findKeyVersionId(groupId);
        if (versionId == null) {
            mapper.insertKeyVersion(groupId, KEY_REFERENCE, nowUtc);
            versionId = mapper.findKeyVersionId(groupId);
        }
        return new KeyIds(groupId, versionId);
    }

    private Map<Long, String> modelRefs() {
        Map<Long, String> refs = new LinkedHashMap<>();
        for (AiDbRows.ModelConfigDb model : mapper.listModels()) {
            refs.put(model.id(), UuidBinary16Codec.toCanonicalString(model.publicId()));
        }
        return refs;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }

    private Map<String, String> parseStringMap(String json) {
        try {
            return json == null || json.isBlank() ? new LinkedHashMap<>()
                    : objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, String>>() {
                    });
        } catch (Exception ex) {
            return new LinkedHashMap<>();
        }
    }

    private Map<String, Boolean> parseBooleanMap(String json) {
        try {
            return json == null || json.isBlank() ? new LinkedHashMap<>()
                    : objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Boolean>>() {
                    });
        } catch (Exception ex) {
            return new LinkedHashMap<>();
        }
    }

    private record KeyIds(long groupId, long versionId) {
    }
}
