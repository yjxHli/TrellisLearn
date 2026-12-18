package com.trellislearn.identity.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 认证安全配置（4.6.7 中会话时长/空闲超时/限速数值经安全验证后确定，此处集中可配置）。
 */
@ConfigurationProperties(prefix = "trellis.auth")
public record AuthProperties(Session session, LoginRateLimit loginRateLimit, Cookie cookie, String accessBoundary) {

    public record Session(Duration absoluteTimeout, Duration idleTimeout) {
    }

    public record LoginRateLimit(int maxFailures, Duration window) {
    }

    public record Cookie(boolean secure) {
    }

    public boolean publicBoundary() {
        return "public".equalsIgnoreCase(accessBoundary);
    }
}
