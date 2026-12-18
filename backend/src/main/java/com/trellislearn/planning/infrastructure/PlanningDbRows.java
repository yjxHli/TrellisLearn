package com.trellislearn.planning.infrastructure;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 学习计划中心数据库行投影（映射 learning_goal / learning_plan_version / learning_task 等既有表）。
 */
public final class PlanningDbRows {

    private PlanningDbRows() {
    }

    public record GoalDb(long id, byte[] publicId, String goalName, String goalDescription, String goalType,
                         int userPriority, String status, LocalDateTime startTime, LocalDateTime endTime,
                         LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record GoalLinkDb(long id, long goalId, long knowledgePointId, String linkStatus,
                             BigDecimal relevanceLevel, String targetLevel) {
    }

    public record GoalHistoryDb(long id, long goalId, String eventType, String beforeSnapshot,
                                String afterSnapshot, String reason, LocalDateTime occurredAt) {
    }

    public record PlanVersionDb(long id, byte[] publicId, int versionNumber, Long parentVersionId, String status,
                                String planSnapshot, String goalSnapshot, String dependencySnapshot,
                                String estimateSnapshot, String dailyBudgetSnapshot, String generationBasis,
                                Long adaptationProposalId, LocalDateTime effectiveAt, LocalDateTime createdAt) {
    }

    public record DailyTaskGroupDb(long id, long planVersionId, LocalDate taskDate, int groupOrder,
                                   int dailyBudgetMinutes, int allocatedMinutes, LocalDateTime createdAt) {
    }

    public record LearningTaskDb(long id, byte[] publicId, long planVersionId, long dailyTaskGroupId,
                                 long knowledgePointId, LocalDate taskDate, int taskOrder, int allocatedMinutes,
                                 Integer estimatedMinutesSnapshot, String primaryMode, String taskStatus,
                                 String executionMarker, LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record TaskStatusHistoryDb(long id, long learningTaskId, String fromStatus, String toStatus,
                                      String executionMarkerBefore, String executionMarkerAfter, String reason,
                                      String actor, LocalDateTime occurredAt) {
    }

    public record ProposalDb(long id, byte[] publicId, long currentPlanVersionId, String proposedPlanSnapshot,
                             String diffSnapshot, String reasonSnapshot, String basisSnapshot, String status,
                             String decisionReason, LocalDateTime createdAt, LocalDateTime decidedAt) {
    }

    public record TimeRecordDb(long id, byte[] publicId, long learningTaskId, long planVersionId,
                               long knowledgePointId, LocalDateTime startedAt, LocalDateTime endedAt,
                               int actualDurationSeconds, String recordStatus, Long correctionOfRecordId,
                               String note, LocalDateTime recordedAt) {
    }

    public record ContentAccessDb(long id, long contentUnitId, long knowledgePointId, String accessMode,
                                  String accessStatus, String accessBasis, LocalDateTime openedAt,
                                  LocalDateTime updatedAt) {
    }

    public record BranchDb(long id, byte[] publicId, String branchName, String status) {
    }

    public record PointForPlanDb(long id, byte[] publicId, String title, String lifecycleStatus,
                                 Integer estimateMinutes, String estimateStatus) {
    }

    public record PointTitleDb(long id, byte[] publicId, String title) {
    }

    public record BranchDependencyDb(long id, long prerequisiteId, long dependentId, byte[] prerequisitePublicId,
                                     byte[] dependentPublicId, String dependencyKind, String status,
                                     Long prerequisiteBranchId, Long dependentBranchId) {
    }
}
