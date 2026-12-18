package com.trellislearn.planning.application;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 学习计划中心对外视图（不暴露数据库内部主键）。
 */
public final class PlanningDtos {

    private PlanningDtos() {
    }

    public record GoalLinkView(String pointRef, String pointTitle, String linkStatus, BigDecimal relevanceLevel,
                               String targetLevel) {
    }

    public record GoalView(String id, String goalName, String goalDescription, String goalType, int userPriority,
                           String status, Instant startTime, Instant endTime, List<GoalLinkView> links,
                           Instant createdAt, Instant updatedAt) {
    }

    public record TaskView(String id, String planVersionRef, String knowledgePointRef, String pointTitle,
                           LocalDate taskDate, int taskOrder, int allocatedMinutes, Integer estimatedMinutes,
                           String primaryMode, String taskStatus, String executionMarker, Instant createdAt,
                           Instant updatedAt) {
    }

    public record DayView(LocalDate taskDate, int dailyBudgetMinutes, int allocatedMinutes,
                          List<TaskView> tasks) {
    }

    public record PlanView(String id, int versionNumber, String parentPlanRef, String status, String branchRef,
                           String branchName, int totalDays, LocalDate startDate, LocalDate endDate,
                           String adaptationProposalRef, Instant effectiveAt, Instant createdAt,
                           JsonNode planSnapshot, JsonNode goalSnapshot, JsonNode dependencySnapshot,
                           JsonNode estimateSnapshot, JsonNode dailyBudgetSnapshot, JsonNode generationBasis,
                           List<DayView> days) {
    }

    public record PlanComparison(String basePlanRef, String comparePlanRef, List<String> addedPointRefs,
                                 List<String> removedPointRefs, List<Map<String, Object>> movedTasks,
                                 List<Map<String, Object>> timeChanges, List<Map<String, Object>> orderChanges) {
    }

    public record CompletionView(String planVersionRef, Instant asOf, boolean historyReplay, int originalTotal,
                                 int rawNumerator, int rawDenominator, Double rawCompletionRatePercent,
                                 int effectiveNumerator, int effectiveDenominator,
                                 Double effectiveCompletionRatePercent, String effectiveRateDisplay,
                                 Map<String, Integer> statusCounts, Map<String, Integer> markerCounts,
                                 int completedFormal, int cancelled, int skipped, int delayed,
                                 int expiredIncomplete, int restricted, int partiallyCompleted) {
    }

    public record ProposalView(String id, String currentPlanVersionRef, String status, JsonNode reasonSnapshot,
                               JsonNode diffSnapshot, JsonNode basisSnapshot, JsonNode proposedPlanSnapshot,
                               String decisionReason, Instant createdAt, Instant decidedAt) {
    }

    public record ProposalDecisionResult(ProposalView proposal, String activePlanVersionRef, String decision,
                                         boolean activePlanChanged) {
    }

    public record TodoView(LocalDate date, String planVersionRef, String message, List<TaskView> tasks,
                           List<TaskView> overdueTasks) {
    }

    public record ModeExplanation(String taskId, String primaryMode, String reason, List<String> sourceRefs,
                                  JsonNode basis) {
    }

    public record DailyRecordResult(String taskId, String taskStatus, String executionMarker, String studyContent,
                                    boolean recorded, boolean contradictionDetected, boolean requiresDecision,
                                    boolean awaitingDecision, String message, Long historyId) {
    }

    public record TimeRecordView(String id, String taskId, String planVersionRef, String knowledgePointRef,
                                 Instant startedAt, Instant endedAt, int actualDurationSeconds, String recordStatus,
                                 String correctionOfRecordRef, String note, Instant recordedAt) {
    }

    public record ContentAccessView(String taskId, String knowledgePointRef, List<Map<String, Object>> records) {
    }
}
