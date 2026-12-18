package com.trellislearn.identity.application;

import java.time.Instant;

public record RecoveryCodeRow(long id, long ownerAccountId, String codeHash, Instant usedAt, Instant createdAt) {
}
