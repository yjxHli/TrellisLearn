package com.trellislearn.identity.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 认证域持久化端口（实现见 infrastructure.MyBatisIdentityStore）。
 */
public interface IdentityStore {

    Optional<OwnerAccountRow> findOwner();

    Optional<OwnerAccountRow> findOwnerByUsername(String username);

    void insertOwner(String username, String passwordHash, boolean totpEnabled, String totpSecretCiphertext,
                     Long keyGroupId, Long keyVersionId, Instant totpConfirmedAt, Instant now);

    void updateOwnerPassword(long ownerId, String passwordHash, Instant now);

    void disableTotp(long ownerId, Instant now);

    void insertAuthSession(UUID publicId, String tokenHash, Instant createdAt, Instant lastSeenAt, Instant expiresAt);

    Optional<AuthSessionRow> findSessionByTokenHash(String tokenHash);

    void updateSessionLastSeen(long sessionId, Instant lastSeenAt);

    void revokeSession(long sessionId, Instant revokedAt, String reason);

    void revokeAllSessions(Instant revokedAt, String reason);

    void insertAuthEvent(String eventType, String resultStatus, String failureCategory, Instant occurredAt,
                         Long sessionId, String metadataJson);

    KeyVersionRef ensureOwnerCredentialKey(String keyReference, Instant now);

    void insertRecoveryCodes(long ownerId, List<String> codeHashes, Instant now);

    List<RecoveryCodeRow> findRecoveryCodes(long ownerId);

    void markRecoveryCodeUsed(long codeId, Instant now);

    void markAllRecoveryCodesUsed(long ownerId, Instant now);
}
