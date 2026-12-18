package com.trellislearn.knowledge.infrastructure;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class KnowledgeDbRows {

    private KnowledgeDbRows() {
    }

    public record BranchDb(long id, byte[] publicId, Long parentBranchId, String branchName, String description,
                           int depth, int siblingOrder, String status, LocalDateTime createdAt,
                           LocalDateTime updatedAt) {
    }

    public record EntryDb(long id, byte[] publicId, Long branchId, String branchAssignmentSource,
                          LocalDateTime branchAssignedAt, String title, String bufferStatus,
                          LocalDateTime bufferEnteredAt, String organizationNote, Long sourceAnalysisTaskId,
                          LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record PointDb(long id, byte[] publicId, long entryId, String title, String content,
                          String knowledgeType, String lifecycleStatus, String dependencyReviewStatus,
                          String sourceVerificationStatus, LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record ContentUnitDb(long id, byte[] publicId, long knowledgePointId, String title, String body,
                                int unitOrder, String candidateStatus, String prerequisiteSpec,
                                LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record DependencyDb(long id, byte[] publicId, long prerequisiteKnowledgePointId,
                               long dependentKnowledgePointId, String sourceLayer, String dependencyKind,
                               String status, BigDecimal confidence, String rationale, String evidenceSnapshot,
                               LocalDateTime confirmedAt, LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record DependencyHistoryDb(long id, Long dependencyId, byte[] prerequisitePublicId,
                                      byte[] dependentPublicId, String eventType, String beforeSnapshot,
                                      String afterSnapshot, String decisionReason, String actor,
                                      LocalDateTime occurredAt) {
    }

    public record ClusterRecordDb(long id, byte[] publicId, String algorithmName, String algorithmVersion,
                                  String parameterVersion, BigDecimal threshold, String resultStatus,
                                  String inputSnapshot, String resultSnapshot, LocalDateTime startedAt,
                                  LocalDateTime completedAt) {
    }

    public record ClusterMemberDb(long clusterRecordId, String clusterKey, long entryId, BigDecimal similarityMin,
                                  String featureVersion) {
    }

    public record BranchProposalDb(long id, byte[] publicId, Long clusterRecordId, String proposedName,
                                   String proposedDescription, String rationale, String proposalSource,
                                   String status, LocalDateTime decisionAt, LocalDateTime createdAt) {
    }

    public record DependencyReviewDb(long id, long knowledgePointId, Long dependencyId, String triggerReason,
                                     String impactSnapshot, String status, String resolution,
                                     LocalDateTime createdAt, LocalDateTime resolvedAt) {
    }

    public record PointAuditEventDb(long id, byte[] eventId, String actor, String objectType,
                                    byte[] objectPublicId, String actionType, LocalDateTime occurredAt,
                                    String beforeSummary, String afterSummary, String resultStatus,
                                    String failureReason, String operationId) {
    }
}
