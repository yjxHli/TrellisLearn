package com.trellislearn.identity.application;

import java.time.Instant;
import java.util.UUID;

public record AuthSessionRow(
        long id,
        UUID publicId,
        String tokenHash,
        Instant createdAt,
        Instant lastSeenAt,
        Instant expiresAt,
        Instant revokedAt,
        String revocationReason) {
}
