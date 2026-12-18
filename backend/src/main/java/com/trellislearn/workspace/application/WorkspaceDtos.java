package com.trellislearn.workspace.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.planning.application.PlanningDtos;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 学习工作台聚合视图（AC-193～AC-199、AC-201）。
 */
public final class WorkspaceDtos {

    private WorkspaceDtos() {
    }

    public record NavigationEntry(String code, String label, String route, String entryType, boolean defaultHome) {
    }

    public record QuickEntry(String code, String label, String route) {
    }

    public record SectionPreference(String moduleCode, String title, boolean visible, int displayOrder,
                                    JsonNode layoutConfig) {
    }

    public record TaskSummary(String id, String knowledgePointRef, String pointTitle, LocalDate taskDate,
                              int taskOrder, int allocatedMinutes, String primaryMode, String taskStatus,
                              String executionMarker) {
    }

    public record PendingItem(String type, String label, long count, String route) {
    }

    public record RecentRecord(String id, String taskRef, String knowledgePointRef, String pointTitle,
                               String fromStatus, String toStatus, String executionMarkerAfter, String reason,
                               Instant occurredAt) {
    }

    public record GuidanceStep(int step, String title, String description, String route) {
    }

    public record SummaryResponse(String date, List<TaskSummary> todayTasks, List<TaskSummary> reviews,
                                  List<PendingItem> pendingItems, PlanningDtos.CompletionView progress,
                                  List<RecentRecord> recentRecords, List<NavigationEntry> navigation,
                                  List<QuickEntry> quickEntries, List<SectionPreference> sections,
                                  boolean emptyState, List<GuidanceStep> initializationGuidance) {
    }
}
