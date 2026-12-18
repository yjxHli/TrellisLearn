package com.trellislearn.planning.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ConflictException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.common.error.ResourceNotFoundException;
import com.trellislearn.common.id.UuidBinary16Codec;
import com.trellislearn.common.id.UuidV7;
import com.trellislearn.common.time.DbTime;
import com.trellislearn.planning.domain.PlanCompletionCalculator;
import com.trellislearn.planning.domain.PlanScheduler;
import com.trellislearn.planning.infrastructure.PlanningDbRows;
import com.trellislearn.planning.infrastructure.PlanningMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 学习计划中心应用服务（T030/T031）：学习目标、计划草案/确认/手动调整、任务六态与执行标记、
 * 每日学习记录、双完成率、计划调整提议与 TodoList 查询。
 */
@Service
public class PlanningService {

    private static final String ACTOR_OWNER = "owner";
    private static final String ACTOR_SYSTEM = "system";
    private static final int CONSERVATIVE_ESTIMATE_MINUTES = 30;
    private static final Set<String> TASK_STATUSES = Set.of("待开始", "进行中", "已完成", "已延期", "已跳过", "已取消");
    private static final Set<String> TERMINAL_STATUSES = Set.of("已完成", "已跳过", "已取消");
    private static final Set<String> EXECUTION_MARKERS = Set.of("受限执行", "阶段性完成");
    private static final Set<String> TARGET_LEVELS = Set.of("了解", "理解", "掌握", "熟练应用");
    private static final List<String> COMPLETION_KEYWORDS = List.of(
            "已学完", "学完了", "学完", "已完成", "完成了", "已掌握", "掌握了", "已看完", "学懂了", "都学会了");

    public record GoalLinkCommand(String pointId, BigDecimal relevanceLevel, String targetLevel) {
    }

    public record GoalCommand(String goalName, String goalDescription, String goalType, Integer userPriority,
                              String status, Instant startTime, Instant endTime, List<GoalLinkCommand> links) {
    }

    public record GoalPatchCommand(String goalName, String goalDescription, String goalType, Integer userPriority,
                                   String status, Instant startTime, Instant endTime, List<GoalLinkCommand> links,
                                   String reason) {
    }

    public record GenerateCommand(String branchId, List<String> goalRefs, Integer dailyBudgetMinutes,
                                  LocalDate startDate, Integer totalDays) {
    }

    public record PlannedTask(long pointId, String pointRef, String pointTitle, LocalDate taskDate, int taskOrder,
                              int allocatedMinutes, Integer estimatedMinutesSnapshot, String primaryMode) {
    }

    public record CreateVersionSpec(int versionNumber, Long parentVersionId, String status,
                                    Map<String, Object> planSnapshot, Map<String, Object> goalSnapshot,
                                    Map<String, Object> dependencySnapshot, Map<String, Object> estimateSnapshot,
                                    Map<String, Object> dailyBudgetSnapshot, Map<String, Object> generationBasis,
                                    Long adaptationProposalId, List<PlannedTask> tasks, int dailyBudgetMinutes,
                                    LocalDate startDate, Map<Long, String[]> carryOver, Instant now) {
    }

    private final PlanningMapper mapper;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    public PlanningService(PlanningMapper mapper, Clock clock, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.clock = clock;
        this.objectMapper = objectMapper;
    }

    // ==================== 学习目标 ====================

    @Transactional
    public PlanningDtos.GoalView createGoal(GoalCommand command) {
        if (command.goalName() == null || command.goalName().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "目标名称不能为空");
        }
        Instant now = clock.instant();
        Instant start = command.startTime() == null ? now : command.startTime();
        Instant end = command.endTime();
        if (end != null && end.isBefore(start)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "目标结束时间不得早于开始时间");
        }
        String goalType = command.goalType() == null || command.goalType().isBlank() ? "自定义" : command.goalType();
        String status = command.status() == null || command.status().isBlank() ? "active" : command.status();
        int priority = command.userPriority() == null ? 0 : command.userPriority();
        UUID publicId = UuidV7.generate(now);
        byte[] publicIdBytes = UuidBinary16Codec.encode(publicId);
        mapper.insertGoal(publicIdBytes, command.goalName().trim(), command.goalDescription(), goalType, priority,
                status, DbTime.toUtc(start), DbTime.toUtc(end), DbTime.toUtc(now));
        PlanningDbRows.GoalDb goal = mapper.findGoalByPublicId(publicIdBytes);
        insertGoalLinks(goal.id(), command.links(), DbTime.toUtc(now));
        String after = toJson(goalSnapshot(goal));
        mapper.insertGoalHistory(goal.id(), "created", null, after, "创建学习目标", DbTime.toUtc(now));
        return toGoalView(goal);
    }

    public List<PlanningDtos.GoalView> listGoals() {
        return mapper.listGoals().stream().map(this::toGoalView).toList();
    }

    @Transactional
    public PlanningDtos.GoalView updateGoal(String goalRef, GoalPatchCommand command) {
        PlanningDbRows.GoalDb existing = requireGoal(goalRef);
        if (command.reason() == null || command.reason().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "目标变更必须提供原因");
        }
        Map<String, Object> before = goalSnapshot(existing);
        String name = command.goalName() == null ? existing.goalName() : command.goalName().trim();
        if (name.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "目标名称不能为空");
        }
        String desc = command.goalDescription() == null ? existing.goalDescription() : command.goalDescription();
        String type = command.goalType() == null ? existing.goalType() : command.goalType();
        int priority = command.userPriority() == null ? existing.userPriority() : command.userPriority();
        String status = command.status() == null ? existing.status() : command.status();
        Instant start = command.startTime() == null ? DbTime.fromUtc(existing.startTime()) : command.startTime();
        Instant end = command.endTime() == null ? DbTime.fromUtc(existing.endTime()) : command.endTime();
        if (end != null && end.isBefore(start)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "目标结束时间不得早于开始时间");
        }
        Instant now = clock.instant();
        mapper.updateGoal(existing.id(), name, desc, type, priority, status, DbTime.toUtc(start), DbTime.toUtc(end),
                DbTime.toUtc(now));
        if (command.links() != null) {
            mapper.deactivateGoalLinks(existing.id(), DbTime.toUtc(now));
            insertGoalLinks(existing.id(), command.links(), DbTime.toUtc(now));
        }
        PlanningDbRows.GoalDb updated = mapper.findGoalById(existing.id());
        mapper.insertGoalHistory(existing.id(), "updated", toJson(before), toJson(goalSnapshot(updated)),
                command.reason().trim(), DbTime.toUtc(now));
        return toGoalView(updated);
    }

    private void insertGoalLinks(long goalId, List<GoalLinkCommand> links, LocalDateTime now) {
        if (links == null) {
            return;
        }
        for (GoalLinkCommand link : links) {
            if (link.pointId() == null || link.pointId().isBlank()) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "关联知识点不能为空");
            }
            if (link.targetLevel() == null || !TARGET_LEVELS.contains(link.targetLevel())) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "目标层级仅允许：了解、理解、掌握、熟练应用");
            }
            byte[] pointPublicId = parseUuid(link.pointId());
            PlanningDbRows.PointTitleDb point = mapper.findPointTitleByPublicId(pointPublicId);
            if (point == null) {
                throw new ResourceNotFoundException("知识点不存在");
            }
            mapper.insertGoalLink(goalId, point.id(), "active", link.relevanceLevel(), link.targetLevel(), now);
        }
    }

    private Map<String, Object> goalSnapshot(PlanningDbRows.GoalDb goal) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("goalRef", UuidBinary16Codec.toCanonicalString(goal.publicId()));
        snapshot.put("goalName", goal.goalName());
        snapshot.put("goalDescription", goal.goalDescription());
        snapshot.put("goalType", goal.goalType());
        snapshot.put("userPriority", goal.userPriority());
        snapshot.put("status", goal.status());
        snapshot.put("startTime", DbTime.fromUtc(goal.startTime()));
        snapshot.put("endTime", DbTime.fromUtc(goal.endTime()));
        List<Map<String, Object>> links = new ArrayList<>();
        for (PlanningDbRows.GoalLinkDb link : mapper.listGoalLinks(goal.id())) {
            if (!"active".equals(link.linkStatus())) {
                continue;
            }
            PlanningDbRows.PointTitleDb point = mapper.findPointById(link.knowledgePointId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("pointRef", point == null ? null : UuidBinary16Codec.toCanonicalString(point.publicId()));
            item.put("targetLevel", link.targetLevel());
            item.put("linkStatus", link.linkStatus());
            links.add(item);
        }
        snapshot.put("links", links);
        return snapshot;
    }

    private PlanningDtos.GoalView toGoalView(PlanningDbRows.GoalDb goal) {
        List<PlanningDtos.GoalLinkView> links = new ArrayList<>();
        for (PlanningDbRows.GoalLinkDb link : mapper.listGoalLinks(goal.id())) {
            if (!"active".equals(link.linkStatus())) {
                continue;
            }
            PlanningDbRows.PointTitleDb point = mapper.findPointById(link.knowledgePointId());
            links.add(new PlanningDtos.GoalLinkView(
                    point == null ? null : UuidBinary16Codec.toCanonicalString(point.publicId()),
                    point == null ? null : point.title(), link.linkStatus(), link.relevanceLevel(),
                    link.targetLevel()));
        }
        return new PlanningDtos.GoalView(UuidBinary16Codec.toCanonicalString(goal.publicId()), goal.goalName(),
                goal.goalDescription(), goal.goalType(), goal.userPriority(), goal.status(),
                DbTime.fromUtc(goal.startTime()), DbTime.fromUtc(goal.endTime()), links,
                DbTime.fromUtc(goal.createdAt()), DbTime.fromUtc(goal.updatedAt()));
    }

    private PlanningDbRows.GoalDb requireGoal(String goalRef) {
        PlanningDbRows.GoalDb goal = mapper.findGoalByPublicId(parseUuid(goalRef));
        if (goal == null) {
            throw new ResourceNotFoundException("学习目标不存在");
        }
        return goal;
    }

    // ==================== 计划生成与确认 ====================

    @Transactional
    public PlanningDtos.PlanView generatePlan(GenerateCommand command) {
        if (command.branchId() == null || command.branchId().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "分支不能为空");
        }
        if (command.dailyBudgetMinutes() == null || command.dailyBudgetMinutes() <= 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "每日可投入时长必须大于 0");
        }
        PlanningDbRows.BranchDb branch = requireBranch(command.branchId());
        if (!"active".equals(branch.status())) {
            throw new ConflictException("目标分支不可用");
        }
        List<PlanningDbRows.PointForPlanDb> points = mapper.listPointsForPlan(branch.id());
        if (points.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "该分支没有可安排的有效知识点");
        }
        List<PlanningDbRows.BranchDependencyDb> allDependencies = mapper.listBranchDependencies(branch.id());
        Map<Long, PlanningDbRows.PointForPlanDb> pointMap = new LinkedHashMap<>();
        for (PlanningDbRows.PointForPlanDb point : points) {
            pointMap.put(point.id(), point);
        }
        List<PlanScheduler.Dependency> activeHard = new ArrayList<>();
        List<Map<String, Object>> ignoredDependencies = new ArrayList<>();
        List<Map<String, Object>> usedDependencySnapshot = new ArrayList<>();
        for (PlanningDbRows.BranchDependencyDb dep : allDependencies) {
            boolean bothInBranch = dep.prerequisiteBranchId() != null && dep.dependentBranchId() != null
                    && dep.prerequisiteBranchId() == branch.id() && dep.dependentBranchId() == branch.id()
                    && pointMap.containsKey(dep.prerequisiteId()) && pointMap.containsKey(dep.dependentId());
            boolean used = bothInBranch && "hard".equals(dep.dependencyKind()) && "active".equals(dep.status());
            if (used) {
                activeHard.add(new PlanScheduler.Dependency(dep.prerequisiteId(), dep.dependentId()));
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("prerequisitePointRef", UuidBinary16Codec.toCanonicalString(dep.prerequisitePublicId()));
                item.put("dependentPointRef", UuidBinary16Codec.toCanonicalString(dep.dependentPublicId()));
                item.put("kind", dep.dependencyKind());
                item.put("status", dep.status());
                usedDependencySnapshot.add(item);
            } else {
                String reason;
                if (!bothInBranch) {
                    reason = "cross_branch";
                } else if (!"hard".equals(dep.dependencyKind())) {
                    reason = "non_hard";
                } else {
                    reason = "pending_not_effective";
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("prerequisitePointRef", UuidBinary16Codec.toCanonicalString(dep.prerequisitePublicId()));
                item.put("dependentPointRef", UuidBinary16Codec.toCanonicalString(dep.dependentPublicId()));
                item.put("kind", dep.dependencyKind());
                item.put("status", dep.status());
                item.put("ignoredReason", reason);
                ignoredDependencies.add(item);
            }
        }
        List<PlanScheduler.Point> schedulerPoints = new ArrayList<>();
        Map<String, Object> estimateSnapshot = new LinkedHashMap<>();
        List<Map<String, Object>> estimatePoints = new ArrayList<>();
        for (PlanningDbRows.PointForPlanDb point : points) {
            int minutes;
            String estimateStatus;
            String basis;
            if (point.estimateMinutes() != null && point.estimateMinutes() > 0) {
                minutes = point.estimateMinutes();
                estimateStatus = point.estimateStatus() == null ? "complete" : point.estimateStatus();
                basis = "采用知识点现有预计耗时设置";
            } else {
                minutes = CONSERVATIVE_ESTIMATE_MINUTES;
                estimateStatus = "conservative";
                basis = "缺少有效预计耗时，采用明确标识的保守估算 " + CONSERVATIVE_ESTIMATE_MINUTES + " 分钟";
            }
            String pointRef = UuidBinary16Codec.toCanonicalString(point.publicId());
            schedulerPoints.add(new PlanScheduler.Point(point.id(), pointRef, point.title(), minutes, estimateStatus));
            Map<String, Object> est = new LinkedHashMap<>();
            est.put("pointRef", pointRef);
            est.put("title", point.title());
            est.put("estimatedMinutes", minutes);
            est.put("estimateStatus", estimateStatus);
            est.put("basis", basis);
            estimatePoints.add(est);
        }
        estimateSnapshot.put("points", estimatePoints);
        estimateSnapshot.put("formulaNote", "M1 基础计划使用既有预计耗时；缺失时使用明确标识的保守估算，不冒充完整估算");

        LocalDate startDate = command.startDate() == null ? LocalDate.now(clock) : command.startDate();
        PlanScheduler.Schedule schedule;
        try {
            schedule = PlanScheduler.schedule(schedulerPoints, activeHard, command.dailyBudgetMinutes(), startDate,
                    command.totalDays());
        } catch (PlanScheduler.InfeasibleException ex) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, ex.getMessage());
        }

        Instant now = clock.instant();
        List<PlanningDtos.GoalView> selectedGoals = resolveGoalSnapshot(command.goalRefs());
        Map<String, Object> goalSnapshot = new LinkedHashMap<>();
        goalSnapshot.put("goals", selectedGoals);
        Map<String, Object> dependencySnapshot = new LinkedHashMap<>();
        dependencySnapshot.put("usedActiveHardDependencies", usedDependencySnapshot);
        dependencySnapshot.put("ignoredDependencies", ignoredDependencies);
        dependencySnapshot.put("rule", "仅同分支已生效硬依赖约束学习顺序；待确认/非硬/跨分支依赖不参与");
        Map<String, Object> dailyBudgetSnapshot = new LinkedHashMap<>();
        dailyBudgetSnapshot.put("dailyBudgetMinutes", command.dailyBudgetMinutes());
        dailyBudgetSnapshot.put("requestedTotalDays", command.totalDays());
        dailyBudgetSnapshot.put("effectiveDailyCapMinutes", schedule.effectiveDailyCapMinutes());
        dailyBudgetSnapshot.put("totalDays", schedule.totalDays());
        dailyBudgetSnapshot.put("startDate", schedule.startDate().toString());
        dailyBudgetSnapshot.put("endDate", schedule.endDate().toString());
        Map<String, Object> planSnapshot = buildPlanSnapshot(branch, schedule, pointMap);
        Map<String, Object> generationBasis = new LinkedHashMap<>();
        generationBasis.put("source", "generate");
        generationBasis.put("algorithm", "basic-greedy-topo-v1");
        generationBasis.put("branchRef", UuidBinary16Codec.toCanonicalString(branch.publicId()));
        generationBasis.put("branchName", branch.branchName());
        generationBasis.put("requestedTotalDays", command.totalDays());
        generationBasis.put("dailyBudgetMinutes", command.dailyBudgetMinutes());
        generationBasis.put("generatedAt", now);
        generationBasis.put("primaryModeRule", "尚无有效评估证据的知识点归为新知识学习（spec 8.4.5）");
        generationBasis.put("goalRefs", command.goalRefs() == null ? List.of() : command.goalRefs());

        List<PlannedTask> plannedTasks = toPlannedTasks(schedule);
        PlanningDbRows.PlanVersionDb created = createVersion(new CreateVersionSpec(
                mapper.maxVersionNumber() + 1, null, "draft", planSnapshot, goalSnapshot, dependencySnapshot,
                estimateSnapshot, dailyBudgetSnapshot, generationBasis, null, plannedTasks,
                command.dailyBudgetMinutes(), schedule.startDate(), Map.of(), now));
        return toPlanView(created);
    }

    public PlanningDtos.PlanView currentPlan() {
        PlanningDbRows.PlanVersionDb active = mapper.findActivePlan();
        if (active == null) {
            throw new ResourceNotFoundException("当前没有生效中的学习计划");
        }
        return toPlanView(active);
    }

    public PlanningDtos.PlanView getPlan(String planRef) {
        return toPlanView(requirePlan(planRef));
    }

    @Transactional
    public PlanningDtos.PlanView confirmPlan(String planRef) {
        PlanningDbRows.PlanVersionDb target = requirePlan(planRef);
        if (!"draft".equals(target.status())) {
            throw new ConflictException("只能确认草稿状态的学习计划");
        }
        activatePlanVersion(target);
        return toPlanView(mapper.findPlanById(target.id()));
    }

    private void activatePlanVersion(PlanningDbRows.PlanVersionDb target) {
        Long activeId = mapper.lockActivePlan();
        if (activeId == null) {
            mapper.lockLatestSuperseded();
        }
        if (activeId != null && activeId == target.id()) {
            throw new ConflictException("该计划版本已是当前有效版本");
        }
        if (target.planSnapshot() == null || target.goalSnapshot() == null || target.dependencySnapshot() == null
                || target.estimateSnapshot() == null || target.dailyBudgetSnapshot() == null
                || target.generationBasis() == null || mapper.countTasksByPlan(target.id()) == 0) {
            throw new ConflictException("计划版本不完整，不能激活");
        }
        Instant now = clock.instant();
        if (activeId != null) {
            mapper.markPlanSuperseded(activeId);
        }
        int updated = mapper.activatePlan(target.id(), DbTime.toUtc(now));
        if (updated != 1) {
            throw new ConflictException("计划版本状态已变化，无法确认");
        }
    }

    @Transactional
    public PlanningDtos.PlanView adjustTotalDays(String planRef, Integer totalDays, String reason) {
        if (totalDays == null || totalDays < 1) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "总天数必须大于 0");
        }
        if (reason == null || reason.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "手动调整必须提供原因");
        }
        PlanningDbRows.PlanVersionDb source = requirePlan(planRef);
        if (!"draft".equals(source.status()) && !"active".equals(source.status())) {
            throw new ConflictException("仅草稿或当前有效计划可调整");
        }
        JsonNode basis = parseJson(source.generationBasis());
        JsonNode budget = parseJson(source.dailyBudgetSnapshot());
        JsonNode sourcePlanSnapshot = parseJson(source.planSnapshot());
        String branchRef = sourcePlanSnapshot.path("branchRef").asText(basis.path("branchRef").asText(null));
        int dailyBudgetMinutes = budget.path("dailyBudgetMinutes").asInt(
                sourcePlanSnapshot.path("dailyBudgetMinutes").asInt(0));
        String startDateText = budget.path("startDate").asText(
                sourcePlanSnapshot.path("startDate").asText(null));
        if (branchRef == null || dailyBudgetMinutes <= 0 || startDateText == null) {
            throw new ConflictException("原计划缺少分支或每日预算信息，无法调整");
        }
        LocalDate startDate = LocalDate.parse(startDateText);
        PlanningDbRows.BranchDb branch = requireBranch(branchRef);
        List<PlanningDbRows.PointForPlanDb> points = mapper.listPointsForPlan(branch.id());
        List<PlanScheduler.Point> schedulerPoints = new ArrayList<>();
        Map<Long, PlanningDbRows.PointForPlanDb> pointMap = new LinkedHashMap<>();
        for (PlanningDbRows.PointForPlanDb point : points) {
            pointMap.put(point.id(), point);
            int minutes = point.estimateMinutes() != null && point.estimateMinutes() > 0
                    ? point.estimateMinutes() : CONSERVATIVE_ESTIMATE_MINUTES;
            String estimateStatus = point.estimateMinutes() != null && point.estimateMinutes() > 0
                    ? (point.estimateStatus() == null ? "complete" : point.estimateStatus()) : "conservative";
            schedulerPoints.add(new PlanScheduler.Point(point.id(),
                    UuidBinary16Codec.toCanonicalString(point.publicId()), point.title(), minutes, estimateStatus));
        }
        List<PlanScheduler.Dependency> activeHard = activeHardDependencies(branch.id(), pointMap);
        PlanScheduler.Schedule schedule;
        try {
            schedule = PlanScheduler.schedule(schedulerPoints, activeHard, dailyBudgetMinutes, startDate, totalDays);
        } catch (PlanScheduler.InfeasibleException ex) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, ex.getMessage());
        }
        Instant now = clock.instant();
        Map<String, Object> planSnapshot = buildPlanSnapshot(branch, schedule, pointMap);
        Map<String, Object> dailyBudgetSnapshot = new LinkedHashMap<>();
        dailyBudgetSnapshot.put("dailyBudgetMinutes", dailyBudgetMinutes);
        dailyBudgetSnapshot.put("requestedTotalDays", totalDays);
        dailyBudgetSnapshot.put("effectiveDailyCapMinutes", schedule.effectiveDailyCapMinutes());
        dailyBudgetSnapshot.put("totalDays", schedule.totalDays());
        dailyBudgetSnapshot.put("startDate", schedule.startDate().toString());
        dailyBudgetSnapshot.put("endDate", schedule.endDate().toString());
        Map<String, Object> generationBasis = new LinkedHashMap<>();
        generationBasis.put("source", "manual_adjustment");
        generationBasis.put("algorithm", "basic-greedy-topo-v1");
        generationBasis.put("reason", reason.trim());
        generationBasis.put("branchRef", UuidBinary16Codec.toCanonicalString(branch.publicId()));
        generationBasis.put("branchName", branch.branchName());
        generationBasis.put("previousPlanRef", UuidBinary16Codec.toCanonicalString(source.publicId()));
        generationBasis.put("requestedTotalDays", totalDays);
        generationBasis.put("dailyBudgetMinutes", dailyBudgetMinutes);
        generationBasis.put("generatedAt", now);
        Map<Long, String[]> carryOver = carryOverStatuses(mapper.listTasksByPlan(source.id()));
        PlanningDbRows.PlanVersionDb created = createVersion(new CreateVersionSpec(
                mapper.maxVersionNumber() + 1, source.id(), "draft", planSnapshot, copyJson(source.goalSnapshot()),
                copyJson(source.dependencySnapshot()), copyJson(source.estimateSnapshot()), dailyBudgetSnapshot,
                generationBasis, null, toPlannedTasks(schedule), dailyBudgetMinutes, schedule.startDate(), carryOver,
                now));
        if ("active".equals(source.status())) {
            activatePlanVersion(created);
        } else {
            mapper.markPlanSuperseded(source.id());
        }
        return toPlanView(mapper.findPlanById(created.id()));
    }

    public PlanningDtos.PlanComparison comparePlans(String planRef, String compareToRef) {
        PlanningDbRows.PlanVersionDb base = requirePlan(planRef);
        PlanningDbRows.PlanVersionDb compare = requirePlan(compareToRef);
        List<PlanningDbRows.LearningTaskDb> baseTasks = mapper.listTasksByPlan(base.id());
        List<PlanningDbRows.LearningTaskDb> compareTasks = mapper.listTasksByPlan(compare.id());
        Map<Long, PlanningDbRows.LearningTaskDb> baseByPoint = firstTaskByPoint(baseTasks);
        Map<Long, PlanningDbRows.LearningTaskDb> compareByPoint = firstTaskByPoint(compareTasks);
        List<String> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        List<Map<String, Object>> moved = new ArrayList<>();
        List<Map<String, Object>> timeChanges = new ArrayList<>();
        List<Map<String, Object>> orderChanges = new ArrayList<>();
        for (Map.Entry<Long, PlanningDbRows.LearningTaskDb> entry : compareByPoint.entrySet()) {
            if (!baseByPoint.containsKey(entry.getKey())) {
                PlanningDbRows.PointTitleDb point = mapper.findPointById(entry.getKey());
                added.add(point == null ? String.valueOf(entry.getKey())
                        : UuidBinary16Codec.toCanonicalString(point.publicId()));
            }
        }
        for (Map.Entry<Long, PlanningDbRows.LearningTaskDb> entry : baseByPoint.entrySet()) {
            PlanningDbRows.LearningTaskDb other = compareByPoint.get(entry.getKey());
            PlanningDbRows.LearningTaskDb original = entry.getValue();
            String pointRef = UuidBinary16Codec.toCanonicalString(mapper.findPointById(entry.getKey()).publicId());
            if (other == null) {
                removed.add(pointRef);
                continue;
            }
            if (!original.taskDate().equals(other.taskDate())) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("pointRef", pointRef);
                item.put("fromDate", original.taskDate());
                item.put("toDate", other.taskDate());
                moved.add(item);
            }
            if (original.allocatedMinutes() != other.allocatedMinutes()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("pointRef", pointRef);
                item.put("fromAllocatedMinutes", original.allocatedMinutes());
                item.put("toAllocatedMinutes", other.allocatedMinutes());
                timeChanges.add(item);
            }
            if (original.taskOrder() != other.taskOrder()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("pointRef", pointRef);
                item.put("fromOrder", original.taskOrder());
                item.put("toOrder", other.taskOrder());
                orderChanges.add(item);
            }
        }
        return new PlanningDtos.PlanComparison(UuidBinary16Codec.toCanonicalString(base.publicId()),
                UuidBinary16Codec.toCanonicalString(compare.publicId()), added, removed, moved, timeChanges,
                orderChanges);
    }

    // ==================== 完成率统计（含历史快照回放） ====================

    public PlanningDtos.CompletionView completion(String planRef, String asOfText) {
        PlanningDbRows.PlanVersionDb plan = requirePlan(planRef);
        List<PlanningDbRows.LearningTaskDb> tasks = mapper.listTasksByPlan(plan.id());
        List<PlanCompletionCalculator.TaskState> states = new ArrayList<>();
        Instant asOf = null;
        if (asOfText != null && !asOfText.isBlank()) {
            try {
                asOf = Instant.parse(asOfText.trim());
            } catch (RuntimeException ex) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "asOf 必须为 ISO-8601 时间戳");
            }
        }
        boolean replay = asOf != null;
        Map<Long, List<PlanningDbRows.TaskStatusHistoryDb>> historyByTask = new HashMap<>();
        if (replay) {
            LocalDateTime cutoff = DbTime.toUtc(asOf);
            for (PlanningDbRows.TaskStatusHistoryDb history : mapper.listHistoryByPlan(plan.id())) {
                historyByTask.computeIfAbsent(history.learningTaskId(), key -> new ArrayList<>()).add(history);
            }
            for (PlanningDbRows.LearningTaskDb task : tasks) {
                String status = "待开始";
                String marker = null;
                for (PlanningDbRows.TaskStatusHistoryDb history : historyByTask.getOrDefault(task.id(), List.of())) {
                    if (!history.occurredAt().isAfter(cutoff)) {
                        status = history.toStatus();
                        marker = history.executionMarkerAfter();
                    }
                }
                states.add(new PlanCompletionCalculator.TaskState(task.id(), task.taskDate().toString(), status, marker));
            }
        } else {
            for (PlanningDbRows.LearningTaskDb task : tasks) {
                states.add(new PlanCompletionCalculator.TaskState(task.id(), task.taskDate().toString(),
                        task.taskStatus(), task.executionMarker()));
            }
        }
        PlanCompletionCalculator.Result result = PlanCompletionCalculator.calculate(states);
        return new PlanningDtos.CompletionView(UuidBinary16Codec.toCanonicalString(plan.publicId()), asOf, replay,
                result.originalTotal(), result.rawNumerator(), result.rawDenominator(), result.rawCompletionRatePercent(),
                result.effectiveNumerator(), result.effectiveDenominator(), result.effectiveCompletionRatePercent(),
                result.effectiveRateDisplay(), result.statusCounts(), result.markerCounts(),
                result.completedFormal(), result.cancelled(), result.skipped(), result.delayed(),
                result.expiredIncomplete(), result.restricted(), result.partiallyCompleted());
    }

    // ==================== TodoList 与任务执行 ====================

    public PlanningDtos.TodoView todo(LocalDate date) {
        LocalDate target = date == null ? LocalDate.now(clock) : date;
        PlanningDbRows.PlanVersionDb active = mapper.findActivePlan();
        if (active == null) {
            return new PlanningDtos.TodoView(target, null, "暂无生效中的学习计划", List.of(), List.of());
        }
        String planRef = UuidBinary16Codec.toCanonicalString(active.publicId());
        List<PlanningDtos.TaskView> tasks = mapper.listTasksByPlanAndDate(active.id(), target).stream()
                .map(task -> toTaskView(task, planRef)).toList();
        List<PlanningDtos.TaskView> overdue = mapper.listOverdueTasks(active.id(), target).stream()
                .map(task -> toTaskView(task, planRef)).toList();
        return new PlanningDtos.TodoView(target, planRef, null, tasks, overdue);
    }

    @Transactional
    public PlanningDtos.TaskView updateTaskStatus(String taskRef, String taskStatus, String executionMarker,
                                                  String reason) {
        PlanningDbRows.LearningTaskDb task = requireTask(taskRef);
        if (reason == null || reason.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "任务状态变更必须提供原因");
        }
        String newStatus = taskStatus == null || taskStatus.isBlank() ? task.taskStatus() : taskStatus;
        if (!TASK_STATUSES.contains(newStatus)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "任务状态不合法：" + newStatus);
        }
        String newMarker;
        if (executionMarker == null) {
            newMarker = task.executionMarker();
        } else if (executionMarker.isBlank()) {
            newMarker = null;
        } else if (EXECUTION_MARKERS.contains(executionMarker)) {
            newMarker = executionMarker;
        } else {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "执行标记仅允许：受限执行、阶段性完成");
        }
        if (TERMINAL_STATUSES.contains(task.taskStatus()) && !task.taskStatus().equals(newStatus)) {
            throw new ConflictException("终态任务默认保持，不得静默改写旧状态；请通过明确的历史修正操作处理");
        }
        Instant now = clock.instant();
        mapper.updateTaskStatus(task.id(), newStatus, newMarker, DbTime.toUtc(now));
        mapper.insertTaskStatusHistory(task.id(), task.taskStatus(), newStatus, task.executionMarker(), newMarker,
                reason.trim(), ACTOR_OWNER, DbTime.toUtc(now));
        PlanningDbRows.LearningTaskDb updated = mapper.findTaskById(task.id());
        PlanningDbRows.PlanVersionDb plan = mapper.findPlanById(updated.planVersionId());
        return toTaskView(updated, UuidBinary16Codec.toCanonicalString(plan.publicId()));
    }

    public PlanningDtos.ModeExplanation modeExplanation(String taskRef) {
        PlanningDbRows.LearningTaskDb task = requireTask(taskRef);
        PlanningDbRows.PlanVersionDb plan = mapper.findPlanById(task.planVersionId());
        Map<String, Object> basis = new LinkedHashMap<>();
        basis.put("planVersionRef", UuidBinary16Codec.toCanonicalString(plan.publicId()));
        basis.put("generationBasis", parseJson(plan.generationBasis()));
        basis.put("planSnapshot", parseJson(plan.planSnapshot()));
        String reason = "尚无有效评估证据，按新知识学习安排（spec 8.4.5）";
        return new PlanningDtos.ModeExplanation(UuidBinary16Codec.toCanonicalString(task.publicId()), task.primaryMode(),
                reason, List.of(UuidBinary16Codec.toCanonicalString(plan.publicId())), toJsonNode(basis));
    }

    @Transactional
    public PlanningDtos.DailyRecordResult recordDailyStudy(String taskRef, Boolean completed, String studyContent,
                                                           String reason, String contradictionDecision) {
        if (completed == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "必须明确勾选状态");
        }
        PlanningDbRows.LearningTaskDb task = requireTask(taskRef);
        String content = studyContent == null ? "" : studyContent.trim();
        boolean indicatesCompletion = !content.isEmpty() && contentIndicatesCompletion(content);
        if (!completed && indicatesCompletion && contradictionDecision == null) {
            // AC-20：检测到矛盾后提示用户并等待裁决；裁决前不修改任何状态、不写入变更记录
            return new PlanningDtos.DailyRecordResult(UuidBinary16Codec.toCanonicalString(task.publicId()),
                    task.taskStatus(), task.executionMarker(), content, false, true, true, true,
                    "未勾选完成但学习内容表明任务可能已学完，请裁决后再更新状态；裁决前系统不修改任何状态", null);
        }
        boolean effectiveCompleted = completed;
        if (!completed && contradictionDecision != null) {
            if ("mark_completed".equals(contradictionDecision)) {
                effectiveCompleted = true;
            } else if ("keep_uncompleted".equals(contradictionDecision)) {
                effectiveCompleted = false;
            } else {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "矛盾裁决仅允许 mark_completed 或 keep_uncompleted");
            }
        }
        String newStatus = effectiveCompleted ? "已完成" : task.taskStatus();
        if (TERMINAL_STATUSES.contains(task.taskStatus()) && !task.taskStatus().equals(newStatus)) {
            throw new ConflictException("终态任务默认保持，不得静默改写旧状态；请通过明确的历史修正操作处理");
        }
        String historyReason = buildStudyReason(content, reason, contradictionDecision);
        Instant now = clock.instant();
        if (!newStatus.equals(task.taskStatus())) {
            mapper.updateTaskStatus(task.id(), newStatus, task.executionMarker(), DbTime.toUtc(now));
        }
        mapper.insertTaskStatusHistory(task.id(), task.taskStatus(), newStatus, task.executionMarker(),
                task.executionMarker(), historyReason, ACTOR_OWNER, DbTime.toUtc(now));
        long historyId = mapper.maxHistoryIdForTask(task.id());
        PlanningDbRows.LearningTaskDb updated = mapper.findTaskById(task.id());
        return new PlanningDtos.DailyRecordResult(UuidBinary16Codec.toCanonicalString(task.publicId()),
                updated.taskStatus(), updated.executionMarker(), content, true, indicatesCompletion && !completed,
                false, false, "已记录勾选状态与今日学习内容", historyId);
    }

    private boolean contentIndicatesCompletion(String content) {
        for (String keyword : COMPLETION_KEYWORDS) {
            if (content.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private String buildStudyReason(String content, String reason, String contradictionDecision) {
        StringBuilder builder = new StringBuilder();
        if (content.isEmpty()) {
            builder.append("今日学习记录");
        } else {
            builder.append(content);
        }
        if (reason != null && !reason.isBlank()) {
            builder.append(" | 备注：").append(reason.trim());
        }
        if (contradictionDecision != null) {
            builder.append(" | 矛盾裁决：").append(contradictionDecision);
        }
        return builder.toString();
    }

    // ==================== 计划调整提议 ====================

    @Transactional
    public PlanningDtos.ProposalView createReorderProposal(String reason, LocalDate fromDate) {
        if (reason == null || reason.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "调整提议必须提供原因");
        }
        PlanningDbRows.PlanVersionDb active = mapper.findActivePlan();
        if (active == null) {
            throw new ConflictException("当前没有生效中的学习计划，无法生成调整提议");
        }
        JsonNode planSnapshot = parseJson(active.planSnapshot());
        JsonNode budgetSnapshot = parseJson(active.dailyBudgetSnapshot());
        String branchRef = planSnapshot.path("branchRef").asText(null);
        String branchName = planSnapshot.path("branchName").asText(null);
        LocalDate startDate = LocalDate.parse(budgetSnapshot.path("startDate").asText(planSnapshot.path("startDate")
                .asText(LocalDate.now(clock).toString())));
        int dailyBudgetMinutes = budgetSnapshot.path("dailyBudgetMinutes").asInt(0);
        if (dailyBudgetMinutes <= 0) {
            dailyBudgetMinutes = 60;
        }
        LocalDate from = fromDate == null ? LocalDate.now(clock) : fromDate;
        List<PlanningDbRows.LearningTaskDb> tasks = mapper.listTasksByPlan(active.id());
        Map<LocalDate, Integer> fixedAllocatedByDate = new HashMap<>();
        List<PlanningDbRows.LearningTaskDb> movable = new ArrayList<>();
        List<PlannedTask> proposed = new ArrayList<>();
        Map<LocalDate, Integer> orderPerDate = new HashMap<>();
        for (PlanningDbRows.LearningTaskDb task : tasks) {
            boolean fixed = TERMINAL_STATUSES.contains(task.taskStatus()) || task.taskDate().isBefore(from);
            if (fixed) {
                fixedAllocatedByDate.merge(task.taskDate(), task.allocatedMinutes(), Integer::sum);
                orderPerDate.merge(task.taskDate(), task.taskOrder(), Math::max);
                PlanningDbRows.PointTitleDb point = mapper.findPointById(task.knowledgePointId());
                proposed.add(new PlannedTask(task.knowledgePointId(),
                        UuidBinary16Codec.toCanonicalString(point.publicId()), point.title(), task.taskDate(),
                        task.taskOrder(), task.allocatedMinutes(), task.estimatedMinutesSnapshot(), task.primaryMode()));
            } else {
                movable.add(task);
            }
        }
        Map<LocalDate, Integer> movableAllocatedByDate = new HashMap<>();
        for (PlanningDbRows.LearningTaskDb task : movable) {
            LocalDate date = from;
            while (true) {
                int used = fixedAllocatedByDate.getOrDefault(date, 0) + movableAllocatedByDate.getOrDefault(date, 0);
                if (dailyBudgetMinutes - used >= task.allocatedMinutes()) {
                    break;
                }
                date = date.plusDays(1);
            }
            movableAllocatedByDate.merge(date, task.allocatedMinutes(), Integer::sum);
            int order = orderPerDate.merge(date, 1, Integer::sum);
            PlanningDbRows.PointTitleDb point = mapper.findPointById(task.knowledgePointId());
            proposed.add(new PlannedTask(task.knowledgePointId(),
                    UuidBinary16Codec.toCanonicalString(point.publicId()), point.title(), date, order,
                    task.allocatedMinutes(), task.estimatedMinutesSnapshot(), task.primaryMode()));
        }
        proposed.sort(Comparator.comparing(PlannedTask::taskDate).thenComparingInt(PlannedTask::taskOrder));
        // 重新编号每日顺序，保持 1..n 连续
        Map<LocalDate, Integer> renumber = new HashMap<>();
        List<PlannedTask> renumbered = new ArrayList<>();
        for (PlannedTask task : proposed) {
            int order = renumber.merge(task.taskDate(), 1, Integer::sum);
            renumbered.add(new PlannedTask(task.pointId(), task.pointRef(), task.pointTitle(), task.taskDate(), order,
                    task.allocatedMinutes(), task.estimatedMinutesSnapshot(), task.primaryMode()));
        }
        int totalDays = renumbered.stream().map(PlannedTask::taskDate).max(LocalDate::compareTo)
                .map(last -> (int) (Duration.between(startDate.atStartOfDay(), last.atStartOfDay()).toDays() + 1))
                .orElse(0);
        LocalDate endDate = startDate.plusDays(Math.max(totalDays - 1, 0));
        Map<String, Object> proposedPlanSnapshot = new LinkedHashMap<>();
        proposedPlanSnapshot.put("branchRef", branchRef);
        proposedPlanSnapshot.put("branchName", branchName);
        proposedPlanSnapshot.put("totalDays", totalDays);
        proposedPlanSnapshot.put("startDate", startDate.toString());
        proposedPlanSnapshot.put("endDate", endDate.toString());
        proposedPlanSnapshot.put("dailyBudgetMinutes", dailyBudgetMinutes);
        proposedPlanSnapshot.put("tasks", plannedTaskMaps(renumbered));

        List<Map<String, Object>> moved = new ArrayList<>();
        List<Map<String, Object>> orderChanges = new ArrayList<>();
        Map<Long, List<PlanningDbRows.LearningTaskDb>> oldByPoint = new HashMap<>();
        for (PlanningDbRows.LearningTaskDb task : tasks) {
            oldByPoint.computeIfAbsent(task.knowledgePointId(), key -> new ArrayList<>()).add(task);
        }
        Map<Long, List<PlannedTask>> newByPoint = new HashMap<>();
        for (PlannedTask task : renumbered) {
            newByPoint.computeIfAbsent(task.pointId(), key -> new ArrayList<>()).add(task);
        }
        for (Map.Entry<Long, List<PlannedTask>> entry : newByPoint.entrySet()) {
            List<PlanningDbRows.LearningTaskDb> oldTasks = oldByPoint.getOrDefault(entry.getKey(), List.of());
            List<PlannedTask> newTasks = entry.getValue();
            String pointRef = entry.getValue().get(0).pointRef();
            List<String> oldDates = oldTasks.stream().map(t -> t.taskDate().toString()).toList();
            List<String> newDates = newTasks.stream().map(t -> t.taskDate().toString()).toList();
            if (!oldDates.equals(newDates)) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("pointRef", pointRef);
                item.put("fromDates", oldDates);
                item.put("toDates", newDates);
                moved.add(item);
            }
            List<Integer> oldOrders = oldTasks.stream().map(PlanningDbRows.LearningTaskDb::taskOrder).toList();
            List<Integer> newOrders = newTasks.stream().map(PlannedTask::taskOrder).toList();
            if (!oldOrders.equals(newOrders)) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("pointRef", pointRef);
                item.put("fromOrders", oldOrders);
                item.put("toOrders", newOrders);
                orderChanges.add(item);
            }
        }
        Map<String, Object> diffSnapshot = new LinkedHashMap<>();
        diffSnapshot.put("fromDate", from.toString());
        diffSnapshot.put("addedTasks", List.of());
        diffSnapshot.put("removedTasks", List.of());
        diffSnapshot.put("movedTasks", moved);
        diffSnapshot.put("orderChanges", orderChanges);
        diffSnapshot.put("estimatedTimeChangeMinutes", 0);
        diffSnapshot.put("timeChanges", List.of());
        Map<String, Object> reasonSnapshot = new LinkedHashMap<>();
        reasonSnapshot.put("reason", reason.trim());
        reasonSnapshot.put("fromDate", from.toString());
        reasonSnapshot.put("source", "today_learning_records");
        Map<String, Object> basisSnapshot = new LinkedHashMap<>();
        basisSnapshot.put("currentPlanVersionRef", UuidBinary16Codec.toCanonicalString(active.publicId()));
        basisSnapshot.put("generatedAt", clock.instant());
        basisSnapshot.put("derivedFromGenerationBasis", parseJson(active.generationBasis()));
        basisSnapshot.put("manualAdjustmentPreserved", true);
        Instant now = clock.instant();
        UUID publicId = UuidV7.generate(now);
        byte[] publicIdBytes = UuidBinary16Codec.encode(publicId);
        mapper.insertProposal(publicIdBytes, active.id(), toJson(proposedPlanSnapshot), toJson(diffSnapshot),
                toJson(reasonSnapshot), toJson(basisSnapshot), DbTime.toUtc(now));
        return toProposalView(mapper.findProposalByPublicId(publicIdBytes));
    }

    /**
     * D-M1-04 A 类：依赖关系变化或失效后，针对当前 active 计划生成 pending 调整提议。
     * 仅生成 pending 提议；不修改 active 计划版本与 TodoList；同一 active 版本复用/刷新既有 pending
     * dependency_change 提议，避免重复创建；失败在调用方事务中整体回滚。
     */
    @Transactional
    public PlanningDtos.ProposalView createDependencyImpactProposal(List<String> affectedPointRefs, String reason,
                                                                    String triggerRef) {
        if (reason == null || reason.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "依赖影响计划提议必须提供原因");
        }
        Long activeId = mapper.lockActivePlan();
        if (activeId == null) {
            return null;
        }
        PlanningDbRows.PlanVersionDb active = mapper.findPlanById(activeId);
        if (active == null) {
            return null;
        }
        Set<Long> affectedIds = new HashSet<>();
        if (affectedPointRefs != null) {
            for (String ref : affectedPointRefs) {
                if (ref == null || ref.isBlank()) {
                    continue;
                }
                try {
                    Long pointId = mapper.findPointIdByPublicId(UuidBinary16Codec.fromCanonicalString(ref));
                    if (pointId != null) {
                        affectedIds.add(pointId);
                    }
                } catch (IllegalArgumentException ignored) {
                    // 非法引用不参与受影响计划判断
                }
            }
        }
        List<PlanningDbRows.LearningTaskDb> tasks = mapper.listTasksByPlan(active.id());
        boolean planAffected = tasks.stream().anyMatch(t -> affectedIds.contains(t.knowledgePointId()));
        if (!planAffected || affectedIds.isEmpty()) {
            return null;
        }
        JsonNode planSnapshot = parseJson(active.planSnapshot());
        JsonNode budgetSnapshot = parseJson(active.dailyBudgetSnapshot());
        String branchRef = planSnapshot.path("branchRef").asText(null);
        String branchName = planSnapshot.path("branchName").asText(null);
        if (branchRef == null || branchRef.isBlank()) {
            return null;
        }
        PlanningDbRows.BranchDb branch = requireBranch(branchRef);
        LocalDate startDate = LocalDate.parse(budgetSnapshot.path("startDate").asText(
                planSnapshot.path("startDate").asText(LocalDate.now(clock).toString())));
        int dailyBudgetMinutes = budgetSnapshot.path("dailyBudgetMinutes").asInt(
                planSnapshot.path("dailyBudgetMinutes").asInt(60));
        if (dailyBudgetMinutes <= 0) {
            dailyBudgetMinutes = 60;
        }
        Map<Long, PlanningDbRows.LearningTaskDb> taskByPoint = firstTaskByPoint(tasks);
        Map<Long, PlanningDbRows.PointForPlanDb> pointMap = new LinkedHashMap<>();
        List<PlanScheduler.Point> schedulerPoints = new ArrayList<>();
        for (Map.Entry<Long, PlanningDbRows.LearningTaskDb> entry : taskByPoint.entrySet()) {
            PlanningDbRows.PointTitleDb point = mapper.findPointById(entry.getKey());
            if (point == null) {
                continue;
            }
            PlanningDbRows.LearningTaskDb task = entry.getValue();
            int minutes = task.allocatedMinutes() > 0 ? task.allocatedMinutes() : CONSERVATIVE_ESTIMATE_MINUTES;
            pointMap.put(point.id(), new PlanningDbRows.PointForPlanDb(point.id(), point.publicId(), point.title(),
                    "有效", minutes, "plan_snapshot"));
            schedulerPoints.add(new PlanScheduler.Point(point.id(),
                    UuidBinary16Codec.toCanonicalString(point.publicId()), point.title(), minutes, "plan_snapshot"));
        }
        if (schedulerPoints.isEmpty()) {
            return null;
        }
        List<PlanScheduler.Dependency> activeHard = activeHardDependencies(branch.id(), pointMap);
        PlanScheduler.Schedule schedule;
        try {
            schedule = PlanScheduler.schedule(schedulerPoints, activeHard, dailyBudgetMinutes, startDate, null);
        } catch (PlanScheduler.InfeasibleException ex) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, ex.getMessage());
        }
        List<PlannedTask> proposed = new ArrayList<>();
        for (PlanScheduler.ScheduledTask scheduled : schedule.tasks()) {
            PlanningDbRows.LearningTaskDb original = taskByPoint.get(scheduled.pointId());
            proposed.add(new PlannedTask(scheduled.pointId(), scheduled.pointPublicId(), scheduled.pointTitle(),
                    scheduled.taskDate(), scheduled.taskOrder(), scheduled.allocatedMinutes(),
                    original == null ? scheduled.allocatedMinutes() : original.estimatedMinutesSnapshot(),
                    original == null ? scheduled.primaryMode() : original.primaryMode()));
        }
        proposed.sort(Comparator.comparing(PlannedTask::taskDate).thenComparingInt(PlannedTask::taskOrder));
        Map<LocalDate, Integer> renumber = new HashMap<>();
        List<PlannedTask> renumbered = new ArrayList<>();
        for (PlannedTask task : proposed) {
            int order = renumber.merge(task.taskDate(), 1, Integer::sum);
            renumbered.add(new PlannedTask(task.pointId(), task.pointRef(), task.pointTitle(), task.taskDate(), order,
                    task.allocatedMinutes(), task.estimatedMinutesSnapshot(), task.primaryMode()));
        }
        int totalDays = renumbered.stream().map(PlannedTask::taskDate).max(LocalDate::compareTo)
                .map(last -> (int) (Duration.between(startDate.atStartOfDay(), last.atStartOfDay()).toDays() + 1))
                .orElse(0);
        LocalDate endDate = startDate.plusDays(Math.max(totalDays - 1, 0));
        Map<String, Object> proposedPlanSnapshot = new LinkedHashMap<>();
        proposedPlanSnapshot.put("branchRef", branchRef);
        proposedPlanSnapshot.put("branchName", branchName);
        proposedPlanSnapshot.put("totalDays", totalDays);
        proposedPlanSnapshot.put("startDate", startDate.toString());
        proposedPlanSnapshot.put("endDate", endDate.toString());
        proposedPlanSnapshot.put("dailyBudgetMinutes", dailyBudgetMinutes);
        proposedPlanSnapshot.put("tasks", plannedTaskMaps(renumbered));
        proposedPlanSnapshot.put("orderedPointRefs", renumbered.stream().map(PlannedTask::pointRef).toList());

        List<Map<String, Object>> moved = new ArrayList<>();
        List<Map<String, Object>> orderChanges = new ArrayList<>();
        List<Map<String, Object>> timeChanges = new ArrayList<>();
        Map<Long, List<PlanningDbRows.LearningTaskDb>> oldByPoint = new HashMap<>();
        for (PlanningDbRows.LearningTaskDb task : tasks) {
            oldByPoint.computeIfAbsent(task.knowledgePointId(), key -> new ArrayList<>()).add(task);
        }
        Map<Long, List<PlannedTask>> newByPoint = new HashMap<>();
        for (PlannedTask task : renumbered) {
            newByPoint.computeIfAbsent(task.pointId(), key -> new ArrayList<>()).add(task);
        }
        for (Map.Entry<Long, List<PlannedTask>> entry : newByPoint.entrySet()) {
            List<PlanningDbRows.LearningTaskDb> oldTasks = oldByPoint.getOrDefault(entry.getKey(), List.of());
            List<PlannedTask> newTasks = entry.getValue();
            String pointRef = entry.getValue().get(0).pointRef();
            List<String> oldDates = oldTasks.stream().map(t -> t.taskDate().toString()).toList();
            List<String> newDates = newTasks.stream().map(PlannedTask::taskDate).map(LocalDate::toString).toList();
            if (!oldDates.equals(newDates)) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("pointRef", pointRef);
                item.put("fromDates", oldDates);
                item.put("toDates", newDates);
                moved.add(item);
            }
            List<Integer> oldOrders = oldTasks.stream().map(PlanningDbRows.LearningTaskDb::taskOrder).toList();
            List<Integer> newOrders = newTasks.stream().map(PlannedTask::taskOrder).toList();
            if (!oldOrders.equals(newOrders)) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("pointRef", pointRef);
                item.put("fromOrders", oldOrders);
                item.put("toOrders", newOrders);
                orderChanges.add(item);
            }
            int oldMinutes = oldTasks.stream().mapToInt(PlanningDbRows.LearningTaskDb::allocatedMinutes).sum();
            int newMinutes = newTasks.stream().mapToInt(PlannedTask::allocatedMinutes).sum();
            if (oldMinutes != newMinutes) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("pointRef", pointRef);
                item.put("fromAllocatedMinutes", oldMinutes);
                item.put("toAllocatedMinutes", newMinutes);
                timeChanges.add(item);
            }
        }
        Map<String, Object> diffSnapshot = new LinkedHashMap<>();
        diffSnapshot.put("triggerSource", "dependency_change");
        diffSnapshot.put("addedTasks", List.of());
        diffSnapshot.put("removedTasks", List.of());
        diffSnapshot.put("movedTasks", moved);
        diffSnapshot.put("orderChanges", orderChanges);
        diffSnapshot.put("estimatedTimeChangeMinutes", 0);
        diffSnapshot.put("timeChanges", timeChanges);
        Map<String, Object> reasonSnapshot = new LinkedHashMap<>();
        reasonSnapshot.put("reason", reason.trim());
        reasonSnapshot.put("triggerSource", "dependency_change");
        reasonSnapshot.put("triggerRef", triggerRef == null ? "" : triggerRef);
        reasonSnapshot.put("affectedPointRefs", new ArrayList<>(affectedPointRefs));
        Map<String, Object> basisSnapshot = new LinkedHashMap<>();
        basisSnapshot.put("currentPlanVersionRef", UuidBinary16Codec.toCanonicalString(active.publicId()));
        basisSnapshot.put("generatedAt", clock.instant());
        basisSnapshot.put("triggerSource", "dependency_change");
        basisSnapshot.put("triggerRef", triggerRef == null ? "" : triggerRef);
        basisSnapshot.put("affectedPointRefs", new ArrayList<>(affectedPointRefs));
        basisSnapshot.put("derivedFromGenerationBasis", parseJson(active.generationBasis()));
        basisSnapshot.put("manualAdjustmentPreserved", true);
        basisSnapshot.put("coexistenceRule", "同一 active 计划版本仅保留一个 pending dependency_change 提议，后续依赖变化刷新该提议");
        Instant now = clock.instant();
        PlanningDbRows.ProposalDb existing =
                mapper.findPendingProposalByTriggerSource(active.id(), "dependency_change");
        if (existing != null) {
            if (mapper.updateProposalSnapshots(existing.id(), toJson(proposedPlanSnapshot), toJson(diffSnapshot),
                    toJson(reasonSnapshot), toJson(basisSnapshot)) != 1) {
                throw new ConflictException("依赖影响计划提议状态已变化");
            }
            return toProposalView(mapper.findProposalById(existing.id()));
        }
        UUID publicId = UuidV7.generate(now);
        byte[] publicIdBytes = UuidBinary16Codec.encode(publicId);
        mapper.insertProposal(publicIdBytes, active.id(), toJson(proposedPlanSnapshot), toJson(diffSnapshot),
                toJson(reasonSnapshot), toJson(basisSnapshot), DbTime.toUtc(now));
        return toProposalView(mapper.findProposalByPublicId(publicIdBytes));
    }

    public List<PlanningDtos.ProposalView> listProposals() {
        return mapper.listProposals().stream().map(this::toProposalView).toList();
    }

    @Transactional
    public PlanningDtos.ProposalDecisionResult decideProposal(String proposalRef, String decision, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "提议裁决必须提供原因");
        }
        PlanningDbRows.ProposalDb proposal = mapper.findProposalByPublicId(parseUuid(proposalRef));
        if (proposal == null) {
            throw new ResourceNotFoundException("计划调整提议不存在");
        }
        if (!"pending".equals(proposal.status())) {
            throw new ConflictException("提议已处理，不能重复裁决");
        }
        String normalized = decision == null ? "" : decision.trim();
        Instant now = clock.instant();
        if ("reject".equals(normalized) || "defer".equals(normalized)) {
            String targetStatus = "reject".equals(normalized) ? "rejected" : "deferred";
            if (mapper.decideProposal(proposal.id(), targetStatus, reason.trim(), DbTime.toUtc(now)) != 1) {
                throw new ConflictException("提议状态已变化");
            }
            PlanningDbRows.PlanVersionDb active = mapper.findActivePlan();
            PlanningDtos.ProposalView view = toProposalView(mapper.findProposalById(proposal.id()));
            return new PlanningDtos.ProposalDecisionResult(view,
                    active == null ? null : UuidBinary16Codec.toCanonicalString(active.publicId()), normalized, false);
        }
        if (!"accept".equals(normalized)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "裁决仅允许 accept、reject、defer");
        }
        PlanningDbRows.PlanVersionDb active = mapper.findActivePlan();
        if (active == null) {
            throw new ConflictException("当前没有生效中的学习计划");
        }
        if (active.id() != proposal.currentPlanVersionId()) {
            throw new ConflictException("当前有效计划已变更（可能存在手动调整），不得静默覆盖；请基于最新计划重新生成提议");
        }
        JsonNode proposed = parseJson(proposal.proposedPlanSnapshot());
        LocalDate startDate = LocalDate.parse(proposed.path("startDate").asText());
        int dailyBudgetMinutes = proposed.path("dailyBudgetMinutes").asInt(60);
        List<PlannedTask> plannedTasks = new ArrayList<>();
        for (JsonNode taskNode : proposed.path("tasks")) {
            String pointRef = taskNode.path("pointRef").asText();
            byte[] pointPublicId = parseUuid(pointRef);
            Long pointId = mapper.findPointIdByPublicId(pointPublicId);
            if (pointId == null) {
                throw new ConflictException("提议引用的知识点已不存在，无法应用提议");
            }
            plannedTasks.add(new PlannedTask(pointId, pointRef, taskNode.path("pointTitle").asText(),
                    LocalDate.parse(taskNode.path("taskDate").asText()), taskNode.path("taskOrder").asInt(),
                    taskNode.path("allocatedMinutes").asInt(),
                    taskNode.hasNonNull("estimatedMinutesSnapshot")
                            ? taskNode.get("estimatedMinutesSnapshot").asInt() : null,
                    taskNode.path("primaryMode").asText("新知识学习")));
        }
        Map<String, Object> generationBasis = new LinkedHashMap<>();
        generationBasis.put("source", "adaptation_proposal_accepted");
        generationBasis.put("proposalRef", UuidBinary16Codec.toCanonicalString(proposal.publicId()));
        generationBasis.put("previousPlanRef", UuidBinary16Codec.toCanonicalString(active.publicId()));
        generationBasis.put("branchRef", proposed.path("branchRef").asText(null));
        generationBasis.put("dailyBudgetMinutes", dailyBudgetMinutes);
        generationBasis.put("reason", reason.trim());
        generationBasis.put("acceptedAt", now);
        Map<Long, String[]> carryOver = carryOverStatuses(mapper.listTasksByPlan(active.id()));
        PlanningDbRows.PlanVersionDb created = createVersion(new CreateVersionSpec(
                mapper.maxVersionNumber() + 1, active.id(), "draft", copyJson(toJson(proposed)),
                copyJson(active.goalSnapshot()), copyJson(active.dependencySnapshot()),
                copyJson(active.estimateSnapshot()), copyJson(active.dailyBudgetSnapshot()), generationBasis,
                proposal.id(), plannedTasks, dailyBudgetMinutes, startDate, carryOver, now));
        activatePlanVersion(created);
        if (mapper.decideProposal(proposal.id(), "accepted", reason.trim(), DbTime.toUtc(now)) != 1) {
            throw new ConflictException("提议状态已变化");
        }
        PlanningDtos.ProposalView view = toProposalView(mapper.findProposalById(proposal.id()));
        return new PlanningDtos.ProposalDecisionResult(view,
                UuidBinary16Codec.toCanonicalString(created.publicId()), normalized, true);
    }

    // ==================== 学习时长与内容访问 ====================

    @Transactional
    public PlanningDtos.TimeRecordView addTimeRecord(String taskRef, Instant startedAt, Instant endedAt,
                                                     Integer actualDurationSeconds, String note) {
        if (startedAt == null || endedAt == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "开始时间与结束时间不能为空");
        }
        if (endedAt.isBefore(startedAt)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "结束时间不得早于开始时间");
        }
        int seconds = actualDurationSeconds == null
                ? (int) Duration.between(startedAt, endedAt).getSeconds()
                : actualDurationSeconds;
        if (seconds <= 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "实际学习时长必须大于 0");
        }
        PlanningDbRows.LearningTaskDb task = requireTask(taskRef);
        Instant now = clock.instant();
        UUID publicId = UuidV7.generate(now);
        byte[] publicIdBytes = UuidBinary16Codec.encode(publicId);
        mapper.insertTimeRecord(publicIdBytes, task.id(), task.planVersionId(), task.knowledgePointId(),
                DbTime.toUtc(startedAt), DbTime.toUtc(endedAt), seconds, "valid", null, note, DbTime.toUtc(now));
        return toTimeRecordView(mapper.findTimeRecordByPublicId(publicIdBytes));
    }

    @Transactional
    public PlanningDtos.TimeRecordView correctTimeRecord(String recordRef, Integer correctedSeconds, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "耗时更正必须提供原因");
        }
        if (correctedSeconds == null || correctedSeconds <= 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "更正后的时长必须大于 0");
        }
        PlanningDbRows.TimeRecordDb original = mapper.findTimeRecordByPublicId(parseUuid(recordRef));
        if (original == null) {
            throw new ResourceNotFoundException("学习时长记录不存在");
        }
        Instant now = clock.instant();
        UUID publicId = UuidV7.generate(now);
        byte[] publicIdBytes = UuidBinary16Codec.encode(publicId);
        mapper.insertTimeRecord(publicIdBytes, original.learningTaskId(), original.planVersionId(),
                original.knowledgePointId(), original.startedAt(), original.endedAt(), correctedSeconds,
                "correction", original.id(), reason.trim(), DbTime.toUtc(now));
        return toTimeRecordView(mapper.findTimeRecordByPublicId(publicIdBytes));
    }

    public PlanningDtos.ContentAccessView contentAccess(String taskRef) {
        PlanningDbRows.LearningTaskDb task = requireTask(taskRef);
        PlanningDbRows.PointTitleDb point = mapper.findPointById(task.knowledgePointId());
        List<Map<String, Object>> records = new ArrayList<>();
        for (PlanningDbRows.ContentAccessDb row : mapper.listContentAccess(task.id())) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id());
            item.put("contentUnitId", row.contentUnitId());
            item.put("accessMode", row.accessMode());
            item.put("accessStatus", row.accessStatus());
            item.put("accessBasis", parseJson(row.accessBasis()));
            item.put("openedAt", DbTime.fromUtc(row.openedAt()));
            records.add(item);
        }
        return new PlanningDtos.ContentAccessView(UuidBinary16Codec.toCanonicalString(task.publicId()),
                UuidBinary16Codec.toCanonicalString(point.publicId()), records);
    }

    // ==================== 内部构建与转换 ====================

    private PlanningDbRows.PlanVersionDb createVersion(CreateVersionSpec spec) {
        UUID publicId = UuidV7.generate(spec.now());
        byte[] publicIdBytes = UuidBinary16Codec.encode(publicId);
        mapper.insertPlanVersion(publicIdBytes, spec.versionNumber(), spec.parentVersionId(), spec.status(),
                toJson(spec.planSnapshot()), toJson(spec.goalSnapshot()), toJson(spec.dependencySnapshot()),
                toJson(spec.estimateSnapshot()), toJson(spec.dailyBudgetSnapshot()), toJson(spec.generationBasis()),
                spec.adaptationProposalId(), null, DbTime.toUtc(spec.now()));
        PlanningDbRows.PlanVersionDb version = mapper.findPlanByPublicId(publicIdBytes);
        Map<LocalDate, List<PlannedTask>> byDate = new LinkedHashMap<>();
        for (PlannedTask task : spec.tasks()) {
            byDate.computeIfAbsent(task.taskDate(), key -> new ArrayList<>()).add(task);
        }
        for (Map.Entry<LocalDate, List<PlannedTask>> entry : byDate.entrySet()) {
            LocalDate date = entry.getKey();
            List<PlannedTask> dayTasks = entry.getValue();
            dayTasks.sort(Comparator.comparingInt(PlannedTask::taskOrder));
            int allocated = dayTasks.stream().mapToInt(PlannedTask::allocatedMinutes).sum();
            mapper.insertDailyTaskGroup(version.id(), date, 1, spec.dailyBudgetMinutes(), allocated,
                    DbTime.toUtc(spec.now()));
            PlanningDbRows.DailyTaskGroupDb group = mapper.findDailyTaskGroup(version.id(), date, 1);
            for (PlannedTask task : dayTasks) {
                byte[] taskPublicId = UuidBinary16Codec.encode(UuidV7.generate(spec.now()));
                String[] carry = spec.carryOver().get(task.pointId());
                String status = carry == null ? "待开始" : carry[0];
                String marker = carry == null ? null : carry[1];
                mapper.insertLearningTask(taskPublicId, version.id(), group.id(), task.pointId(), task.taskDate(),
                        task.taskOrder(), task.allocatedMinutes(), task.estimatedMinutesSnapshot(), task.primaryMode(),
                        status, marker, DbTime.toUtc(spec.now()));
                PlanningDbRows.LearningTaskDb inserted = mapper.findTaskByPublicId(taskPublicId);
                mapper.insertTaskStatusHistory(inserted.id(), null, status, null, marker,
                        carry == null ? "计划生成" : "继承上一版本执行状态", ACTOR_SYSTEM, DbTime.toUtc(spec.now()));
            }
        }
        return version;
    }

    private List<PlannedTask> toPlannedTasks(PlanScheduler.Schedule schedule) {
        List<PlannedTask> tasks = new ArrayList<>();
        for (PlanScheduler.ScheduledTask task : schedule.tasks()) {
            tasks.add(new PlannedTask(task.pointId(), task.pointPublicId(), task.pointTitle(), task.taskDate(),
                    task.taskOrder(), task.allocatedMinutes(), task.allocatedMinutes(), task.primaryMode()));
        }
        return tasks;
    }

    private List<Map<String, Object>> plannedTaskMaps(List<PlannedTask> tasks) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (PlannedTask task : tasks) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("pointRef", task.pointRef());
            item.put("pointTitle", task.pointTitle());
            item.put("taskDate", task.taskDate().toString());
            item.put("taskOrder", task.taskOrder());
            item.put("allocatedMinutes", task.allocatedMinutes());
            item.put("estimatedMinutesSnapshot", task.estimatedMinutesSnapshot());
            item.put("primaryMode", task.primaryMode());
            list.add(item);
        }
        return list;
    }

    private Map<String, Object> buildPlanSnapshot(PlanningDbRows.BranchDb branch, PlanScheduler.Schedule schedule,
                                                   Map<Long, PlanningDbRows.PointForPlanDb> pointMap) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("branchRef", UuidBinary16Codec.toCanonicalString(branch.publicId()));
        snapshot.put("branchName", branch.branchName());
        snapshot.put("totalDays", schedule.totalDays());
        snapshot.put("startDate", schedule.startDate().toString());
        snapshot.put("endDate", schedule.endDate().toString());
        snapshot.put("dailyBudgetMinutes", schedule.dailyBudgetMinutes());
        snapshot.put("effectiveDailyCapMinutes", schedule.effectiveDailyCapMinutes());
        List<Map<String, Object>> taskList = new ArrayList<>();
        for (PlanScheduler.ScheduledTask task : schedule.tasks()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("pointRef", task.pointPublicId());
            item.put("pointTitle", task.pointTitle());
            item.put("taskDate", task.taskDate().toString());
            item.put("taskOrder", task.taskOrder());
            item.put("allocatedMinutes", task.allocatedMinutes());
            item.put("estimatedMinutesSnapshot", task.allocatedMinutes());
            item.put("pointEstimatedMinutes", task.pointEstimatedMinutes());
            item.put("primaryMode", task.primaryMode());
            taskList.add(item);
        }
        snapshot.put("tasks", taskList);
        snapshot.put("orderedPointRefs", schedule.orderedPointRefs());
        snapshot.put("pointCount", pointMap.size());
        return snapshot;
    }

    private List<PlanningDtos.GoalView> resolveGoalSnapshot(List<String> goalRefs) {
        if (goalRefs == null || goalRefs.isEmpty()) {
            return List.of();
        }
        List<PlanningDtos.GoalView> result = new ArrayList<>();
        for (String goalRef : goalRefs) {
            if (goalRef == null || goalRef.isBlank()) {
                continue;
            }
            result.add(toGoalView(requireGoal(goalRef)));
        }
        return result;
    }

    private List<PlanScheduler.Dependency> activeHardDependencies(long branchId,
                                                                  Map<Long, PlanningDbRows.PointForPlanDb> pointMap) {
        List<PlanScheduler.Dependency> result = new ArrayList<>();
        for (PlanningDbRows.BranchDependencyDb dep : mapper.listBranchDependencies(branchId)) {
            boolean both = dep.prerequisiteBranchId() != null && dep.dependentBranchId() != null
                    && dep.prerequisiteBranchId() == branchId && dep.dependentBranchId() == branchId
                    && pointMap.containsKey(dep.prerequisiteId()) && pointMap.containsKey(dep.dependentId());
            if (both && "hard".equals(dep.dependencyKind()) && "active".equals(dep.status())) {
                result.add(new PlanScheduler.Dependency(dep.prerequisiteId(), dep.dependentId()));
            }
        }
        return result;
    }

    private Map<Long, String[]> carryOverStatuses(List<PlanningDbRows.LearningTaskDb> tasks) {
        Map<Long, String[]> result = new LinkedHashMap<>();
        for (PlanningDbRows.LearningTaskDb task : tasks) {
            boolean hasProgress = !"待开始".equals(task.taskStatus()) || task.executionMarker() != null;
            if (hasProgress && !result.containsKey(task.knowledgePointId())) {
                result.put(task.knowledgePointId(), new String[]{task.taskStatus(), task.executionMarker()});
            }
        }
        return result;
    }

    private Map<Long, PlanningDbRows.LearningTaskDb> firstTaskByPoint(List<PlanningDbRows.LearningTaskDb> tasks) {
        Map<Long, PlanningDbRows.LearningTaskDb> result = new LinkedHashMap<>();
        for (PlanningDbRows.LearningTaskDb task : tasks) {
            result.putIfAbsent(task.knowledgePointId(), task);
        }
        return result;
    }

    private PlanningDbRows.PlanVersionDb requirePlan(String planRef) {
        PlanningDbRows.PlanVersionDb plan = mapper.findPlanByPublicId(parseUuid(planRef));
        if (plan == null) {
            throw new ResourceNotFoundException("学习计划版本不存在");
        }
        return plan;
    }

    private PlanningDbRows.LearningTaskDb requireTask(String taskRef) {
        PlanningDbRows.LearningTaskDb task = mapper.findTaskByPublicId(parseUuid(taskRef));
        if (task == null) {
            throw new ResourceNotFoundException("学习任务不存在");
        }
        return task;
    }

    private PlanningDbRows.BranchDb requireBranch(String branchRef) {
        PlanningDbRows.BranchDb branch = mapper.findBranchByPublicId(parseUuid(branchRef));
        if (branch == null) {
            throw new ResourceNotFoundException("分支不存在");
        }
        return branch;
    }

    private PlanningDtos.PlanView toPlanView(PlanningDbRows.PlanVersionDb plan) {
        JsonNode planSnapshot = parseJson(plan.planSnapshot());
        String planRef = UuidBinary16Codec.toCanonicalString(plan.publicId());
        List<PlanningDtos.DayView> days = new ArrayList<>();
        for (PlanningDbRows.DailyTaskGroupDb group : mapper.listDailyTaskGroups(plan.id())) {
            List<PlanningDtos.TaskView> dayTasks = mapper.listTasksByPlanAndDate(plan.id(), group.taskDate()).stream()
                    .map(task -> toTaskView(task, planRef)).toList();
            days.add(new PlanningDtos.DayView(group.taskDate(), group.dailyBudgetMinutes(), group.allocatedMinutes(),
                    dayTasks));
        }
        return new PlanningDtos.PlanView(planRef, plan.versionNumber(),
                plan.parentVersionId() == null ? null
                        : UuidBinary16Codec.toCanonicalString(mapper.findPlanById(plan.parentVersionId()).publicId()),
                plan.status(), planSnapshot.path("branchRef").asText(null),
                planSnapshot.path("branchName").asText(null), planSnapshot.path("totalDays").asInt(0),
                LocalDate.parse(planSnapshot.path("startDate").asText()),
                LocalDate.parse(planSnapshot.path("endDate").asText()),
                plan.adaptationProposalId() == null ? null
                        : UuidBinary16Codec.toCanonicalString(mapper.findProposalById(plan.adaptationProposalId())
                        .publicId()),
                DbTime.fromUtc(plan.effectiveAt()), DbTime.fromUtc(plan.createdAt()), planSnapshot,
                parseJson(plan.goalSnapshot()), parseJson(plan.dependencySnapshot()),
                parseJson(plan.estimateSnapshot()), parseJson(plan.dailyBudgetSnapshot()),
                parseJson(plan.generationBasis()), days);
    }

    private PlanningDtos.TaskView toTaskView(PlanningDbRows.LearningTaskDb task, String planRef) {
        PlanningDbRows.PointTitleDb point = mapper.findPointById(task.knowledgePointId());
        return new PlanningDtos.TaskView(UuidBinary16Codec.toCanonicalString(task.publicId()), planRef,
                point == null ? null : UuidBinary16Codec.toCanonicalString(point.publicId()),
                point == null ? null : point.title(), task.taskDate(), task.taskOrder(), task.allocatedMinutes(),
                task.estimatedMinutesSnapshot(), task.primaryMode(), task.taskStatus(), task.executionMarker(),
                DbTime.fromUtc(task.createdAt()), DbTime.fromUtc(task.updatedAt()));
    }

    private PlanningDtos.ProposalView toProposalView(PlanningDbRows.ProposalDb proposal) {
        PlanningDbRows.PlanVersionDb current = mapper.findPlanById(proposal.currentPlanVersionId());
        return new PlanningDtos.ProposalView(UuidBinary16Codec.toCanonicalString(proposal.publicId()),
                UuidBinary16Codec.toCanonicalString(current.publicId()), proposal.status(),
                parseJson(proposal.reasonSnapshot()), parseJson(proposal.diffSnapshot()),
                parseJson(proposal.basisSnapshot()), parseJson(proposal.proposedPlanSnapshot()),
                proposal.decisionReason(), DbTime.fromUtc(proposal.createdAt()), DbTime.fromUtc(proposal.decidedAt()));
    }

    private PlanningDtos.TimeRecordView toTimeRecordView(PlanningDbRows.TimeRecordDb record) {
        PlanningDbRows.LearningTaskDb task = mapper.findTaskById(record.learningTaskId());
        PlanningDbRows.PlanVersionDb plan = mapper.findPlanById(record.planVersionId());
        PlanningDbRows.PointTitleDb point = mapper.findPointById(record.knowledgePointId());
        return new PlanningDtos.TimeRecordView(UuidBinary16Codec.toCanonicalString(record.publicId()),
                UuidBinary16Codec.toCanonicalString(task.publicId()),
                UuidBinary16Codec.toCanonicalString(plan.publicId()),
                UuidBinary16Codec.toCanonicalString(point.publicId()), DbTime.fromUtc(record.startedAt()),
                DbTime.fromUtc(record.endedAt()), record.actualDurationSeconds(), record.recordStatus(),
                record.correctionOfRecordId() == null ? null : String.valueOf(record.correctionOfRecordId()),
                record.note(), DbTime.fromUtc(record.recordedAt()));
    }

    private byte[] parseUuid(String value) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "标识不能为空");
        }
        try {
            return UuidBinary16Codec.fromCanonicalString(value.trim());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "标识格式不合法");
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化计划快照失败", ex);
        }
    }

    private JsonNode parseJson(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("解析计划快照失败", ex);
        }
    }

    private JsonNode toJsonNode(Object value) {
        return parseJson(toJson(value));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> copyJson(String json) {
        JsonNode node = parseJson(json);
        if (node == null) {
            return new LinkedHashMap<>();
        }
        return objectMapper.convertValue(node, LinkedHashMap.class);
    }
}
