package com.trellislearn.identity.application;

import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ErrorCode;
import org.springframework.stereotype.Service;

/**
 * 单一 Owner 身份判定（ISS-07 O-3）：基于已认证会话与当前唯一 Owner 账户的有效身份关联，
 * 不依赖固定用户名。审计主体使用会话中实际认证的 Owner 用户名。
 */
@Service
public class OwnerIdentityService {

    private final IdentityStore store;

    public OwnerIdentityService(IdentityStore store) {
        this.store = store;
    }

    public AuthModels.AuthenticatedSession requireCurrentOwner(AuthModels.AuthenticatedSession session) {
        if (session == null) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED, "未认证或会话已失效");
        }
        OwnerAccountRow owner = store.findOwner()
                .orElseThrow(() -> new ApiException(ErrorCode.FORBIDDEN, "仅 Owner 可访问"));
        if (session.ownerId() != owner.id()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "仅 Owner 可访问");
        }
        String username = session.username() == null || session.username().isBlank()
                ? owner.username() : session.username();
        return new AuthModels.AuthenticatedSession(session.sessionId(), owner.id(), username,
                session.totpEnabled());
    }
}
