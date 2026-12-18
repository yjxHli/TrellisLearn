package com.trellislearn.knowledge.application;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * 知识域对外视图与请求模型（不暴露数据库内部主键）。
 */
public final class KnowledgeDtos {

    private KnowledgeDtos() {
    }

    public record PointSummary(String id, String title, String contentText, String lifecycleStatus,
                               String knowledgeType, String sourceVerificationStatus) {
    }

    public record EntryView(String id, String title, String bufferStatus, String branchRef, String branchName,
                            String branchAssignmentSource, Instant bufferEnteredAt, Instant createdAt,
                            List<PointSummary> points) {
    }

    public record ContentUnitView(String id, String pointRef, String title, String bodyText, int unitOrder,
                                  String candidateStatus) {
    }

    public record PointDetail(String id, String entryRef, String title, String contentText, String lifecycleStatus,
                              String knowledgeType, String sourceVerificationStatus,
                              List<ContentUnitView> contentUnits, int versionCount) {
    }

    public record BranchView(String id, String parentBranchRef, String branchName, String description, int depth,
                             int siblingOrder, String status, Instant createdAt) {
    }

    public record MarkdownPage(String entryRef, String title, String markdown) {
    }

    public record BranchExport(String branchRef, String branchName, String format, String checksumSha256,
                               String content, Instant snapshotAt) {
    }

    public record GraphNode(String type, String id, String title, String branchRef) {
    }

    public record GraphEdge(String id, String prerequisitePointRef, String dependentPointRef, String kind,
                            String status, String sourceLayer, BigDecimal confidence, String rationale,
                            JsonNode evidence, Instant createdAt, Instant confirmedAt) {
    }

    public record GraphView(List<GraphNode> nodes, List<GraphEdge> edges, boolean truncated, String truncationHint) {
    }

    public record ClusterView(String clusterKey, List<String> entryRefs, double similarityMin,
                              boolean autoCreated, String branchRef, String proposalRef) {
    }

    public record ClusterRunResult(String clusterRecordRef, String resultStatus, String algorithmName,
                                   String algorithmVersion, String parameterVersion, double threshold,
                                   List<ClusterView> clusters, List<BranchView> autoCreatedBranches,
                                   List<BranchProposalView> proposals, String unableReason) {
    }

    public record BranchProposalView(String id, String clusterRecordRef, String proposedName,
                                     String proposedDescription, String rationale, String proposalSource,
                                     String status, Instant decisionAt, Instant createdAt, List<String> memberEntryRefs) {
    }

    public record DependencyView(String id, String prerequisitePointRef, String dependentPointRef, String kind,
                                 String status, String sourceLayer, BigDecimal confidence, String rationale,
                                 JsonNode evidence, String pendingReason, String matchedRevokedHistoryRef,
                                 String branchRef, Instant confirmedAt, Instant createdAt, Instant updatedAt,
                                 ImpactSummary impact) {
    }

    public record ImpactSummary(List<String> impactedPointRefs, List<String> impactedEntryRefs,
                                List<List<String>> paths, List<String> affectedPlanVersionRefs) {
    }

    public record DependencyHistoryView(String id, Long dependencyId, String prerequisitePointRef,
                                        String dependentPointRef, String eventType, JsonNode beforeSnapshot,
                                        JsonNode afterSnapshot, String reason, String actor, Instant occurredAt) {
    }

    public record RevokeResult(String dependencyId, String revokedHistoryRef, boolean historyDependencyIdNull,
                               ImpactSummary impact) {
    }

    public record DependencyReviewView(String id, String pointRef, String dependencyRef, String triggerReason,
                                       JsonNode impactSnapshot, String status, String resolution,
                                       Instant createdAt, Instant resolvedAt, String pointDependencyReviewStatus) {
    }

    public record LifecycleResult(String pointRef, String lifecycleStatus, String dependencyReviewStatus,
                                  List<DependencyReviewView> triggeredReviews, String auditEventRef) {
    }

    public record LifecycleHistoryEntry(String auditEventRef, String actionType, String actor, String resultStatus,
                                        JsonNode beforeSummary, JsonNode afterSummary, Instant occurredAt) {
    }
}
