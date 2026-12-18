package com.trellislearn.identity.infrastructure;

import com.trellislearn.common.id.UuidBinary16Codec;
import com.trellislearn.common.time.DbTime;
import com.trellislearn.identity.application.AuthSessionRow;
import com.trellislearn.identity.application.IdentityStore;
import com.trellislearn.identity.application.KeyVersionRef;
import com.trellislearn.identity.application.OwnerAccountRow;
import com.trellislearn.identity.application.RecoveryCodeRow;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class MyBatisIdentityStore implements IdentityStore {

    private static final String OWNER_CREDENTIAL_GROUP = "owner_credential";

    private final IdentityMapper mapper;

    public MyBatisIdentityStore(IdentityMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<OwnerAccountRow> findOwner() {
        return Optional.ofNullable(mapper.findFirstOwner()).map(this::toOwner);
    }

    @Override
    public Optional<OwnerAccountRow> findOwnerByUsername(String username) {
        return Optional.ofNullable(mapper.findOwnerByUsername(username)).map(this::toOwner);
    }

    @Override
    public void insertOwner(String username, String passwordHash, boolean totpEnabled, String totpSecretCiphertext,
                            Long keyGroupId, Long keyVersionId, Instant totpConfirmedAt, Instant now) {
        mapper.insertOwner(username, passwordHash, totpEnabled, totpSecretCiphertext, keyGroupId, keyVersionId,
                DbTime.toUtc(totpConfirmedAt), DbTime.toUtc(now));
    }

    @Override
    public void updateOwnerPassword(long ownerId, String passwordHash, Instant now) {
        mapper.updateOwnerPassword(ownerId, passwordHash, DbTime.toUtc(now));
    }

    @Override
    public void disableTotp(long ownerId, Instant now) {
        mapper.disableTotp(ownerId, DbTime.toUtc(now));
    }

    @Override
    public void insertAuthSession(UUID publicId, String tokenHash, Instant createdAt, Instant lastSeenAt,
                                  Instant expiresAt) {
        mapper.insertSession(UuidBinary16Codec.encode(publicId), tokenHash, DbTime.toUtc(createdAt),
                DbTime.toUtc(lastSeenAt), DbTime.toUtc(expiresAt));
    }

    @Override
    public Optional<AuthSessionRow> findSessionByTokenHash(String tokenHash) {
        IdentityDbRows.AuthSessionDb row = mapper.findSessionByTokenHash(tokenHash);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.of(new AuthSessionRow(row.id(), UuidBinary16Codec.decode(row.publicId()), row.tokenHash(),
                DbTime.fromUtc(row.createdAt()), DbTime.fromUtc(row.lastSeenAt()), DbTime.fromUtc(row.expiresAt()),
                DbTime.fromUtc(row.revokedAt()), row.revocationReason()));
    }

    @Override
    public void updateSessionLastSeen(long sessionId, Instant lastSeenAt) {
        mapper.updateSessionLastSeen(sessionId, DbTime.toUtc(lastSeenAt));
    }

    @Override
    public void revokeSession(long sessionId, Instant revokedAt, String reason) {
        mapper.revokeSession(sessionId, DbTime.toUtc(revokedAt), reason);
    }

    @Override
    public void revokeAllSessions(Instant revokedAt, String reason) {
        mapper.revokeAllSessions(DbTime.toUtc(revokedAt), reason);
    }

    @Override
    public void insertAuthEvent(String eventType, String resultStatus, String failureCategory, Instant occurredAt,
                                Long sessionId, String metadataJson) {
        mapper.insertAuthEvent(eventType, resultStatus, failureCategory, DbTime.toUtc(occurredAt), sessionId,
                metadataJson);
    }

    @Override
    public KeyVersionRef ensureOwnerCredentialKey(String keyReference, Instant now) {
        LocalDateTime utcNow = DbTime.toUtc(now);
        Long groupId = mapper.findKeyGroupId(OWNER_CREDENTIAL_GROUP);
        if (groupId == null) {
            mapper.insertKeyGroup(OWNER_CREDENTIAL_GROUP, keyReference, utcNow);
            groupId = mapper.findKeyGroupId(OWNER_CREDENTIAL_GROUP);
        }
        Long versionId = mapper.findKeyVersionId(groupId);
        if (versionId == null) {
            mapper.insertKeyVersion(groupId, keyReference, utcNow);
            versionId = mapper.findKeyVersionId(groupId);
        }
        return new KeyVersionRef(groupId, versionId);
    }

    @Override
    public void insertRecoveryCodes(long ownerId, List<String> codeHashes, Instant now) {
        LocalDateTime utcNow = DbTime.toUtc(now);
        for (String codeHash : codeHashes) {
            mapper.insertRecoveryCode(ownerId, codeHash, utcNow);
        }
    }

    @Override
    public List<RecoveryCodeRow> findRecoveryCodes(long ownerId) {
        return mapper.findRecoveryCodes(ownerId).stream()
                .map(row -> new RecoveryCodeRow(row.id(), row.ownerAccountId(), row.codeHash(),
                        DbTime.fromUtc(row.usedAt()), DbTime.fromUtc(row.createdAt())))
                .toList();
    }

    @Override
    public void markRecoveryCodeUsed(long codeId, Instant now) {
        mapper.markRecoveryCodeUsed(codeId, DbTime.toUtc(now));
    }

    @Override
    public void markAllRecoveryCodesUsed(long ownerId, Instant now) {
        mapper.markAllRecoveryCodesUsed(ownerId, DbTime.toUtc(now));
    }

    private OwnerAccountRow toOwner(IdentityDbRows.OwnerAccountDb row) {
        return new OwnerAccountRow(row.id(), row.username(), row.passwordHash(),
                DbTime.fromUtc(row.passwordChangedAt()), row.totpEnabled(), row.totpSecretCiphertext(),
                row.totpSecretKeyGroupId(), row.totpSecretKeyVersionId(),
                DbTime.fromUtc(row.totpConfirmedAt()), DbTime.fromUtc(row.createdAt()),
                DbTime.fromUtc(row.updatedAt()));
    }
}
