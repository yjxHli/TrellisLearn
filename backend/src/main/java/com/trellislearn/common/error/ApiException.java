package com.trellislearn.common.error;

/**
 * 可预期业务异常基类。消息面向调用方可读，不得携带堆栈、SQL、密钥或服务商完整响应。
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;

    public ApiException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
