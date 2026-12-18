package com.trellislearn.identity.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * 失败类认证事件独立事务落库：业务异常回滚（如登录失败抛 401）后审计事实仍必须保留。
 */
@Component
public class AuthEventRecorder {

    private final IdentityStore store;

    public AuthEventRecorder(IdentityStore store) {
        this.store = store;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(String eventType, String failureCategory, Instant now, String metadataJson) {
        store.insertAuthEvent(eventType, "failed", failureCategory, now, null, metadataJson);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(String eventType, String failureCategory, Instant now, Long sessionId,
                              String metadataJson) {
        store.insertAuthEvent(eventType, "failed", failureCategory, now, sessionId, metadataJson);
    }
}
