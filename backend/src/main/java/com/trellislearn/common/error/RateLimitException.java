package com.trellislearn.common.error;

/**
 * 触发限速/失败保护时抛出；retryAfterSeconds 用于 Retry-After 响应头。
 */
public class RateLimitException extends ApiException {

    private final long retryAfterSeconds;

    public RateLimitException(long retryAfterSeconds, String message) {
        super(ErrorCode.TOO_MANY_REQUESTS, message);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
