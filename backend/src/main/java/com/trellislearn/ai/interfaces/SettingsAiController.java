package com.trellislearn.ai.interfaces;

import com.trellislearn.ai.application.AiTaskRetryHandler;
import com.trellislearn.ai.application.AiViews;
import com.trellislearn.ai.application.InvocationVerificationDtos;
import com.trellislearn.ai.application.InvocationVerificationService;
import com.trellislearn.ai.application.ModelConfigService;
import com.trellislearn.identity.application.AuthModels;
import com.trellislearn.identity.interfaces.AuthCookies;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 模型配置、用途映射、配额与 AI 调用查询接口（plan.md 4.2 /settings/*，T021）。
 */
@RestController
@RequestMapping("/api/v1/settings")
public class SettingsAiController {

    private final ModelConfigService service;
    private final InvocationVerificationService verificationService;

    public SettingsAiController(ModelConfigService service, InvocationVerificationService verificationService) {
        this.service = service;
        this.verificationService = verificationService;
    }

    @PostMapping("/models")
    @ResponseStatus(HttpStatus.CREATED)
    public AiViews.ModelView createModel(@Valid @RequestBody CreateModelRequest request) {
        return service.create(new ModelConfigService.CreateModelCommand(request.displayName(), request.providerName(),
                request.protocolType(), request.apiBaseUrl(), request.apiKey(), request.modelId(), request.enabled(),
                request.contextLength(), request.price() == null ? null
                : new ModelConfigService.ModelPriceCommand(request.price().inputPricePerMillion(),
                request.price().outputPricePerMillion(), request.price().currencyCode())));
    }

    @GetMapping("/models")
    public List<AiViews.ModelView> listModels() {
        return service.list();
    }

    @PatchMapping("/models/{modelId}")
    public AiViews.ModelView updateModel(@PathVariable String modelId, @RequestBody UpdateModelRequest request) {
        return service.update(modelId, new ModelConfigService.UpdateModelCommand(request.displayName(),
                request.providerName(), request.protocolType(), request.apiBaseUrl(), request.apiKey(),
                request.modelId(), request.enabled(), request.contextLength()));
    }

    @DeleteMapping("/models/{modelId}")
    public AiViews.DeleteResult deleteModel(@PathVariable String modelId) {
        return service.delete(modelId);
    }

    @PostMapping("/models/{modelId}/test")
    public AiViews.ModelView testModel(@PathVariable String modelId, @RequestBody(required = false) TestModelRequest request) {
        return service.testConnection(modelId, request == null ? null : request.capabilities());
    }

    @GetMapping("/model-purposes")
    public List<AiViews.PurposeMappingView> listPurposes() {
        return service.listPurposeMappings();
    }

    @PutMapping("/model-purposes")
    public List<AiViews.PurposeMappingView> replacePurposes(@Valid @RequestBody PurposeMappingsRequest request) {
        List<ModelConfigService.PurposeMappingCommand> commands = request.mappings().stream()
                .map(m -> new ModelConfigService.PurposeMappingCommand(m.purposeCode(), m.modelConfigRef(),
                        m.priorityOrder(), m.enabled()))
                .toList();
        return service.replacePurposeMappings(commands);
    }

    @GetMapping("/ai-quotas")
    public List<AiViews.QuotaPolicyView> listQuotas() {
        return service.listQuotas();
    }

    @PutMapping("/ai-quotas")
    public List<AiViews.QuotaPolicyView> replaceQuotas(@Valid @RequestBody QuotasRequest request) {
        List<ModelConfigService.QuotaPolicyCommand> commands = request.policies().stream()
                .map(p -> new ModelConfigService.QuotaPolicyCommand(p.scopeType(), p.modelConfigRef(),
                        p.periodType(), p.tokenLimit(), p.enabled()))
                .toList();
        return service.replaceQuotas(commands);
    }

    @GetMapping("/ai-usage")
    public List<AiViews.UsageSummaryRow> usage() {
        return service.usageSummary();
    }

    @GetMapping("/ai-tasks/{taskId}")
    public AiViews.AiTaskView getAiTask(@PathVariable String taskId) {
        return service.getAiTask(taskId);
    }

    @PostMapping("/ai-tasks/{taskId}/retry")
    public Map<String, Object> retryAiTask(@PathVariable String taskId, @Valid @RequestBody RetryRequest request) {
        AiTaskRetryHandler.AiRetryResult result = service.retryAiTask(taskId, request.reason());
        return Map.of("aiTaskRef", result.aiTaskRef(), "requestId", result.requestId(),
                "retryOfRequestId", result.retryOfRequestId());
    }

    // ---- Q-04 结果未知调用的 Owner 人工核查 ----
    @GetMapping("/ai-invocations/pending-verification")
    public InvocationVerificationDtos.PendingVerificationPage pendingVerification(
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) String modelConfigId,
            @RequestParam(required = false) String purpose,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer limit,
            @RequestAttribute(AuthCookies.AUTH_ATTRIBUTE) AuthModels.AuthenticatedSession session) {
        return verificationService.listPending(cursor, modelConfigId, purpose, status, limit, session);
    }

    @PostMapping("/ai-invocations/{requestId}/verification")
    public InvocationVerificationDtos.VerificationResult verifyInvocation(
            @PathVariable String requestId, @Valid @RequestBody VerificationRequest request,
            @RequestAttribute(AuthCookies.AUTH_ATTRIBUTE) AuthModels.AuthenticatedSession session) {
        return verificationService.verify(requestId, new InvocationVerificationService.VerificationCommand(
                request.outcome(), request.actualTokens(), request.evidenceRef(), request.reason(),
                request.confirmation(), request.executionOutcome()), session);
    }

    public record VerificationRequest(@NotBlank(message = "核查结论不能为空") String outcome, Long actualTokens,
                                      @NotBlank(message = "证据引用不能为空") String evidenceRef,
                                      @NotBlank(message = "核查原因不能为空") String reason, String confirmation,
                                      String executionOutcome) {
    }

    public record PriceRequest(BigDecimal inputPricePerMillion, BigDecimal outputPricePerMillion,
                               String currencyCode) {
    }

    public record CreateModelRequest(
            @NotBlank(message = "显示名称不能为空") String displayName,
            String providerName,
            String protocolType,
            @NotBlank(message = "API Base URL 不能为空") String apiBaseUrl,
            String apiKey,
            @NotBlank(message = "Model ID 不能为空") String modelId,
            Boolean enabled,
            Integer contextLength,
            PriceRequest price) {
    }

    public record UpdateModelRequest(String displayName, String providerName, String protocolType,
                                     String apiBaseUrl, String apiKey, String modelId, Boolean enabled,
                                     Integer contextLength) {
    }

    public record TestModelRequest(List<String> capabilities) {
    }

    public record PurposeMappingRequest(
            @NotBlank(message = "用途不能为空") String purposeCode,
            @NotBlank(message = "模型配置引用不能为空") String modelConfigRef,
            Integer priorityOrder,
            Boolean enabled) {
    }

    public record PurposeMappingsRequest(
            @NotNull(message = "用途映射列表不能为空") @Valid List<PurposeMappingRequest> mappings) {
    }

    public record QuotaPolicyRequest(
            @NotBlank(message = "配额范围不能为空") String scopeType,
            String modelConfigRef,
            @NotBlank(message = "配额周期不能为空") String periodType,
            @NotNull(message = "配额上限不能为空") Long tokenLimit,
            Boolean enabled) {
    }

    public record QuotasRequest(
            @NotNull(message = "配额策略列表不能为空") @Valid List<QuotaPolicyRequest> policies) {
    }

    public record RetryRequest(@NotBlank(message = "重试原因不能为空") String reason) {
    }
}
