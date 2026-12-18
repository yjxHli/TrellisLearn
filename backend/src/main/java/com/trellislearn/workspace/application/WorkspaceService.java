package com.trellislearn.workspace.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.common.id.UuidBinary16Codec;
import com.trellislearn.common.time.DbTime;
import com.trellislearn.planning.application.PlanningService;
import com.trellislearn.workspace.infrastructure.WorkspaceDbRows;
import com.trellislearn.workspace.infrastructure.WorkspaceMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 学习工作台（T029）：只读聚合其他模块数据，提供六个一级业务入口与独立系统配置入口（共七个），
 * 不建立独立任务、掌握度或学习记录数据（AC-193～AC-199、AC-201）。
 */
@Service
public class WorkspaceService {

    private static final List<SectionDefinition> DEFAULT_SECTIONS = List.of(
            new SectionDefinition("today_tasks", "今日任务"),
            new SectionDefinition("reviews", "待复习"),
            new SectionDefinition("pending", "待处理事项"),
            new SectionDefinition("progress", "学习进度"),
            new SectionDefinition("recent_records", "最近学习记录"));

    private static final Map<String, String> SECTION_TITLES = new LinkedHashMap<>();

    static {
        for (SectionDefinition definition : DEFAULT_SECTIONS) {
            SECTION_TITLES.put(definition.moduleCode(), definition.title());
        }
    }

    private record SectionDefinition(String moduleCode, String title) {
    }

    public record SectionUpdate(String moduleCode, Boolean visible, Integer displayOrder, JsonNode layoutConfig) {
    }

    private final WorkspaceMapper mapper;
    private final PlanningService planningService;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    public WorkspaceService(WorkspaceMapper mapper, PlanningService planningService, Clock clock,
                            ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.planningService = planningService;
        this.clock = clock;
        this.objectMapper = objectMapper;
    }

    public WorkspaceDtos.SummaryResponse summary(LocalDate date) {
        LocalDate target = date == null ? LocalDate.now(clock) : date;
        WorkspaceDbRows.ActivePlanDb activePlan = mapper.findActivePlan();
        List<WorkspaceDtos.TaskSummary> todayTasks = List.of();
        List<WorkspaceDtos.TaskSummary> reviews = List.of();
        com.trellislearn.planning.application.PlanningDtos.CompletionView progress = null;
        if (activePlan != null) {
            String planRef = UuidBinary16Codec.toCanonicalString(activePlan.publicId());
            todayTasks = mapper.listTasksForDate(activePlan.id(), target).stream().map(this::toTaskSummary).toList();
            reviews = mapper.listDueReviews(activePlan.id(), target).stream().map(this::toTaskSummary).toList();
            progress = planningService.completion(planRef, null);
        }
        List<WorkspaceDtos.PendingItem> pendingItems = buildPendingItems();
        List<WorkspaceDtos.RecentRecord> recentRecords = mapper.listRecentRecords(10).stream()
                .map(this::toRecentRecord).toList();
        boolean emptyState = activePlan == null && mapper.countKnowledgeEntries() == 0
                && mapper.countOriginalFiles() == 0;
        List<WorkspaceDtos.GuidanceStep> guidance = emptyState ? List.of(
                new WorkspaceDtos.GuidanceStep(1, "上传学习资料", "上传 PNG 或 Markdown 资料，启动分析生成知识条目",
                        "/material"),
                new WorkspaceDtos.GuidanceStep(2, "整理知识库与分支", "确认聚类与分支提议，维护知识点与依赖关系",
                        "/knowledge"),
                new WorkspaceDtos.GuidanceStep(3, "生成学习计划", "设置学习目标与每日可投入时长，确认正式计划并查看 TodoList",
                        "/planning")) : List.of();
        return new WorkspaceDtos.SummaryResponse(target.toString(), todayTasks, reviews, pendingItems, progress,
                recentRecords, navigation(), quickEntries(), resolveSections(), emptyState, guidance);
    }

    public List<WorkspaceDtos.SectionPreference> sections() {
        return resolveSections();
    }

    @Transactional
    public List<WorkspaceDtos.SectionPreference> updateSections(List<SectionUpdate> updates, String reason) {
        if (updates == null || updates.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "模块配置不能为空");
        }
        if (reason == null || reason.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "调整工作台模块配置必须提供原因");
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        for (SectionUpdate update : updates) {
            if (update.moduleCode() == null || !SECTION_TITLES.containsKey(update.moduleCode())) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "未知的工作台模块: " + update.moduleCode());
            }
            int displayOrder = update.displayOrder() == null ? 1 : update.displayOrder();
            if (displayOrder < 0) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "显示顺序不得为负数");
            }
            boolean visible = update.visible() == null || update.visible();
            String layout = update.layoutConfig() == null || update.layoutConfig().isNull()
                    ? "{}" : update.layoutConfig().toString();
            mapper.deleteDashboardPreference(update.moduleCode());
            mapper.insertDashboardPreference(update.moduleCode(), visible, displayOrder, layout, nowUtc);
        }
        return resolveSections();
    }

    private List<WorkspaceDtos.SectionPreference> resolveSections() {
        Map<String, WorkspaceDbRows.DashboardPreferenceDb> stored = new LinkedHashMap<>();
        for (WorkspaceDbRows.DashboardPreferenceDb preference : mapper.listDashboardPreferences()) {
            stored.put(preference.moduleCode(), preference);
        }
        List<WorkspaceDtos.SectionPreference> sections = new ArrayList<>();
        int defaultOrder = 1;
        for (SectionDefinition definition : DEFAULT_SECTIONS) {
            WorkspaceDbRows.DashboardPreferenceDb preference = stored.get(definition.moduleCode());
            if (preference != null) {
                sections.add(new WorkspaceDtos.SectionPreference(definition.moduleCode(), definition.title(),
                        preference.visible(), preference.displayOrder(), parseJson(preference.layoutConfig())));
            } else {
                sections.add(new WorkspaceDtos.SectionPreference(definition.moduleCode(), definition.title(), true,
                        defaultOrder, parseJson("{}")));
            }
            defaultOrder++;
        }
        sections.sort(Comparator.comparingInt(WorkspaceDtos.SectionPreference::displayOrder));
        return sections;
    }

    private List<WorkspaceDtos.PendingItem> buildPendingItems() {
        List<WorkspaceDtos.PendingItem> items = new ArrayList<>();
        long dependencies = mapper.countPendingDependencies();
        if (dependencies > 0) {
            items.add(new WorkspaceDtos.PendingItem("dependency_review", "待确认知识依赖", dependencies,
                    "/knowledge/dependencies"));
        }
        long branchProposals = mapper.countPendingBranchProposals();
        if (branchProposals > 0) {
            items.add(new WorkspaceDtos.PendingItem("branch_proposal", "待确认分支提议", branchProposals,
                    "/knowledge/proposals"));
        }
        long planProposals = mapper.countPendingPlanProposals();
        if (planProposals > 0) {
            items.add(new WorkspaceDtos.PendingItem("plan_proposal", "待确认计划调整提议", planProposals,
                    "/planning/proposals"));
        }
        long aiVerifications = mapper.countPendingAiVerifications();
        if (aiVerifications > 0) {
            items.add(new WorkspaceDtos.PendingItem("ai_verification", "待核查模型调用", aiVerifications,
                    "/settings/ai-verification"));
        }
        return items;
    }

    private List<WorkspaceDtos.NavigationEntry> navigation() {
        return List.of(
                new WorkspaceDtos.NavigationEntry("workspace", "学习工作台", "/", "business", true),
                new WorkspaceDtos.NavigationEntry("material", "资料中心", "/material", "business", false),
                new WorkspaceDtos.NavigationEntry("knowledge", "知识库管理", "/knowledge", "business", false),
                new WorkspaceDtos.NavigationEntry("planning", "学习计划中心", "/planning", "business", false),
                new WorkspaceDtos.NavigationEntry("assessment", "知识评估中心", "/assessment", "business", false),
                new WorkspaceDtos.NavigationEntry("analytics", "学习分析中心", "/analytics", "business", false),
                new WorkspaceDtos.NavigationEntry("settings", "系统配置", "/settings", "settings", false));
    }

    private List<WorkspaceDtos.QuickEntry> quickEntries() {
        return List.of(
                new WorkspaceDtos.QuickEntry("knowledge", "知识库", "/knowledge"),
                new WorkspaceDtos.QuickEntry("planning", "学习计划", "/planning"),
                new WorkspaceDtos.QuickEntry("graph", "知识图谱", "/knowledge/graph"),
                new WorkspaceDtos.QuickEntry("analytics", "学习统计", "/analytics"),
                new WorkspaceDtos.QuickEntry("material", "资料中心", "/material"),
                new WorkspaceDtos.QuickEntry("settings", "系统设置", "/settings"));
    }

    private WorkspaceDtos.TaskSummary toTaskSummary(WorkspaceDbRows.TaskRowDb row) {
        return new WorkspaceDtos.TaskSummary(UuidBinary16Codec.toCanonicalString(row.taskPublicId()),
                UuidBinary16Codec.toCanonicalString(row.pointPublicId()), row.pointTitle(), row.taskDate(),
                row.taskOrder(), row.allocatedMinutes(), row.primaryMode(), row.taskStatus(), row.executionMarker());
    }

    private WorkspaceDtos.RecentRecord toRecentRecord(WorkspaceDbRows.RecentRecordDb row) {
        return new WorkspaceDtos.RecentRecord(String.valueOf(row.id()),
                UuidBinary16Codec.toCanonicalString(row.taskPublicId()),
                UuidBinary16Codec.toCanonicalString(row.pointPublicId()), row.pointTitle(), row.fromStatus(),
                row.toStatus(), row.executionMarkerAfter(), row.reason(), DbTime.fromUtc(row.occurredAt()));
    }

    private JsonNode parseJson(String value) {
        try {
            return value == null || value.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("解析工作台模块配置失败", ex);
        }
    }
}
