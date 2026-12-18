package com.trellislearn.identity.application;

import java.time.Instant;

public record OwnerAccountRow(
        long id,
        String username,
        String passwordHash,
        Instant passwordChangedAt,
        boolean totpEnabled,
        String totpSecretCiphertext,
        Long totpSecretKeyGroupId,
        Long totpSecretKeyVersionId,
        Instant totpConfirmedAt,
        Instant createdAt,
        Instant updatedAt) {
}
