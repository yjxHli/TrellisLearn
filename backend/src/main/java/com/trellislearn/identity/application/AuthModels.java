package com.trellislearn.identity.application;

import java.time.Instant;
import java.util.List;

/**
 * 认证应用服务命令与结果模型。
 */
public final class AuthModels {

    private AuthModels() {
    }

    public record InitializeCommand(String username, String password, boolean totpEnabled) {
    }

    public record InitializeResult(boolean initialized, String username, boolean totpEnabled,
                                   String totpSecret, String totpOtpauthUri, List<String> recoveryCodes) {
    }

    public record LoginCommand(String username, String password, String totpCode) {
    }

    public record LoginResult(boolean authenticated, String username, String sessionToken, String csrfToken,
                              Instant expiresAt, boolean totpEnabled) {
    }

    public record AuthenticatedSession(long sessionId, long ownerId, String username, boolean totpEnabled) {
    }

    public record RecoveryCommand(String username, String recoveryCode, String newPassword) {
    }

    public record RecoveryResult(boolean recovered, List<String> recoveryCodes) {
    }
}
