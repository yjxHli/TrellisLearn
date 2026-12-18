package com.trellislearn.identity.application;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 登录/恢复失败限速（按 账户+来源 固定窗口计数）。
 * 单实例模块化单体内部实现；不记录密码、验证码或恢复码原文。
 */
@Component
public class LoginAttemptLimiter {

    private static final class AttemptState {
        private Instant windowStart;
        private int failures;
    }

    private final ConcurrentMap<String, AttemptState> states = new ConcurrentHashMap<>();
    private final AuthProperties properties;
    private final Clock clock;

    public LoginAttemptLimiter(AuthProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public boolean isBlocked(String key) {
        AttemptState state = states.get(key);
        if (state == null) {
            return false;
        }
        synchronized (state) {
            if (windowExpired(state)) {
                states.remove(key, state);
                return false;
            }
            return state.failures >= properties.loginRateLimit().maxFailures();
        }
    }

    public long retryAfterSeconds(String key) {
        AttemptState state = states.get(key);
        if (state == null) {
            return 0;
        }
        synchronized (state) {
            Duration window = properties.loginRateLimit().window();
            long remaining = Duration.between(clock.instant(), state.windowStart.plus(window)).toSeconds();
            return Math.max(1, remaining);
        }
    }

    public void recordFailure(String key) {
        Instant now = clock.instant();
        states.compute(key, (k, state) -> {
            if (state == null || windowExpired(state, now)) {
                state = new AttemptState();
                state.windowStart = now;
                state.failures = 0;
            }
            state.failures++;
            return state;
        });
    }

    public void reset(String key) {
        states.remove(key);
    }

    private boolean windowExpired(AttemptState state) {
        return windowExpired(state, clock.instant());
    }

    private boolean windowExpired(AttemptState state, Instant now) {
        return !now.isBefore(state.windowStart.plus(properties.loginRateLimit().window()));
    }
}
