package com.trellislearn.material.infrastructure;

import java.time.LocalDateTime;

public final class MaterialDbRows {

    private MaterialDbRows() {
    }

    public record OriginalFileDb(long id, byte[] publicId, String originalName, String storagePath,
                                 String mimeType, long fileSizeBytes, byte[] checksumSha256,
                                 String uploadStatus, LocalDateTime uploadedAt, LocalDateTime deletedAt) {
    }

    public record AnalysisTaskDb(long id, byte[] publicId, long originalFileId, String userInstruction,
                                 String effectiveInstructionSnapshot, String taskStatus, String processingStage,
                                 String failureCategory, String failureReason, Long retryOfTaskId,
                                 String idempotencyKey, LocalDateTime startedAt, LocalDateTime completedAt,
                                 LocalDateTime createdAt) {
    }

    public record ParsingArtifactDb(long id, byte[] publicId, long originalFileId, long analysisTaskId,
                                    int versionNumber, String storagePath, String artifactFormat,
                                    String processingStatus, String qualityStatus, String failureReason,
                                    byte[] checksumSha256, LocalDateTime createdAt) {
    }

    public record TaskHistoryDb(long id, long analysisTaskId, String fromStatus, String toStatus, String stage,
                                String detail, LocalDateTime occurredAt) {
    }
}
