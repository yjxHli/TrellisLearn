package com.trellislearn.identity.infrastructure;

import java.time.LocalDateTime;

/**
 * MyBatis 查询行对象（数据库列直接映射，时间按 UTC DATETIME(6) 读入）。
 */
public final class IdentityDbRows {

    private IdentityDbRows() {
    }

    public record OwnerAccountDb(
            long id,
            String username,
            String passwordHash,
            LocalDateTime passwordChangedAt,
            boolean totpEnabled,
            String totpSecretCiphertext,
            Long totpSecretKeyGroupId,
            Long totpSecretKeyVersionId,
            LocalDateTime totpConfirmedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {
    }

    public record AuthSessionDb(
            long id,
            byte[] publicId,
            String tokenHash,
            LocalDateTime createdAt,
            LocalDateTime lastSeenAt,
            LocalDateTime expiresAt,
            LocalDateTime revokedAt,
            String revocationReason) {
    }

    public record RecoveryCodeDb(
            long id,
            long ownerAccountId,
            String codeHash,
            LocalDateTime usedAt,
            LocalDateTime createdAt) {
    }
}
