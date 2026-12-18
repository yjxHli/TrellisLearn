package com.trellislearn.material.application;

import com.trellislearn.ai.application.AiTaskRetryHandler;
import org.springframework.stereotype.Component;

/**
 * 将 AI 任务重试请求转交给资料分析任务（复用 AnalysisTask/AITask、新建 AIInvocation）。
 */
@Component
public class AnalysisTaskRetryHandler implements AiTaskRetryHandler {

    private final MaterialService materialService;

    public AnalysisTaskRetryHandler(MaterialService materialService) {
        this.materialService = materialService;
    }

    @Override
    public boolean supports(String businessObjectType) {
        return MaterialService.BUSINESS_OBJECT_TYPE.equals(businessObjectType);
    }

    @Override
    public AiRetryResult retry(String aiTaskPublicId, long businessObjectId, String reason) {
        MaterialModels.RetryResult result = materialService.retryByTaskDbId(businessObjectId, reason);
        return new AiRetryResult(result.aiTaskRef(), result.requestId(), result.retryOfRequestId());
    }
}
