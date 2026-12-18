package com.trellislearn.material.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.ai.application.ModelGateway;

import java.time.Instant;
import java.util.List;

public final class MaterialModels {

    private MaterialModels() {
    }

    public record FileItem(String fileId, String originalName, String mimeType, long sizeBytes,
                           String checksumSha256) {
    }

    public record TaskItem(String taskId, String fileId, String status, String processingStage) {
    }

    public record UploadResult(boolean duplicate, List<FileItem> files, List<TaskItem> tasks) {
    }

    public record ArtifactItem(String artifactRef, int versionNumber, String artifactFormat,
                               String processingStatus, Instant createdAt) {
    }

    public record TaskDetail(
            String taskId,
            String fileId,
            String originalName,
            String mimeType,
            String taskStatus,
            String processingStage,
            String failureCategory,
            String failureReason,
            String userInstruction,
            String effectiveInstruction,
            Instant createdAt,
            Instant startedAt,
            Instant completedAt,
            ModelGateway.AiBusinessTaskInfo aiTask,
            List<ArtifactItem> artifacts,
            JsonNode duplicateDecisionDetail) {
    }

    public record DuplicateDecisionResult(String taskId, String decision, String targetEntryRef, String entryRef,
                                          String taskStatus, String processingStage, boolean idempotentReplay,
                                          String message) {
    }

    public record ReuploadResponse(String reuploadId, String analysisTaskRef, String matchStatus,
                                   String matchedEntryRef, List<DuplicateDecisionCandidate> candidateEntries,
                                   boolean requiresTargetSelection, String sourceFileRef) {
    }

    public record DuplicateDecisionCandidate(String entryRef, String entryTitle, String matchedPointTitle,
                                             double similarity, String matchReason) {
    }

    public record FileDetail(String fileId, String originalName, String mimeType, long sizeBytes,
                             String checksumSha256, String uploadStatus, Instant uploadedAt) {
    }

    public record RetryResult(String taskId, String fileId, String taskStatus, String processingStage,
                              String aiTaskRef, String requestId, String retryOfRequestId) {
    }
}
