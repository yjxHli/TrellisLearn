package com.trellislearn.common.error;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * 统一错误响应：code、message、traceId 必含，details 仅在需要时出现。
 * 严禁携带堆栈、SQL、内部网络拓扑、密钥或服务商完整响应。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(String code, String message, String traceId, List<FieldViolation> details) {

    public static ApiErrorResponse of(String code, String message, String traceId) {
        return new ApiErrorResponse(code, message, traceId, null);
    }

    public record FieldViolation(String field, String message) {
    }
}
