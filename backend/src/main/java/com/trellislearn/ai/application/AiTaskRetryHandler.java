package com.trellislearn.ai.application;

/**
 * 业务模块提供的 AI 任务重试入口（避免 AI 模块反向耦合具体业务模块）。
 */
public interface AiTaskRetryHandler {

    boolean supports(String businessObjectType);

    AiRetryResult retry(String aiTaskPublicId, long businessObjectId, String reason);

    record AiRetryResult(String aiTaskRef, String requestId, String retryOfRequestId) {
    }
}
