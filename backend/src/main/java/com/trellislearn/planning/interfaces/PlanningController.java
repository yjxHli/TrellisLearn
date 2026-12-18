package com.trellislearn.planning.interfaces;

import com.trellislearn.planning.application.PlanningDtos;
import com.trellislearn.planning.application.PlanningService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 学习计划中心接口（plan.md 4.2 /planning/*，T031）。
 */
@RestController
@RequestMapping("/api/v1/planning")
public class PlanningController {

    private final PlanningService planningService;

    public PlanningController(PlanningService planningService) {
        this.planningService = planningService;
    }

    // ---- goals ----
    @GetMapping("/goals")
    public List<PlanningDtos.GoalView> listGoals() {
        return planningService.listGoals();
    }

    @PostMapping("/goals")
    @ResponseStatus(HttpStatus.CREATED)
    public PlanningDtos.GoalView createGoal(@Valid @RequestBody GoalCreateRequest request) {
        return planningService.createGoal(new PlanningService.GoalCommand(request.goalName(),
                request.goalDescription(), request.goalType(), request.userPriority(), request.status(),
                request.startTime(), request.endTime(), toLinkCommands(request.links())));
    }

    @PatchMapping("/goals/{goalId}")
    public PlanningDtos.GoalView updateGoal(@PathVariable String goalId, @RequestBody GoalPatchRequest request) {
        return planningService.updateGoal(goalId, new PlanningService.GoalPatchCommand(request.goalName(),
                request.goalDescription(), request.goalType(), request.userPriority(), request.status(),
                request.startTime(), request.endTime(), toLinkCommands(request.links()), request.reason()));
    }

    // ---- plans ----
    @PostMapping("/plans/generate")
    @ResponseStatus(HttpStatus.CREATED)
    public PlanningDtos.PlanView generatePlan(@Valid @RequestBody GeneratePlanRequest request) {
        return planningService.generatePlan(new PlanningService.GenerateCommand(request.branchId(),
                request.goalRefs(), request.dailyBudgetMinutes(), request.startDate(), request.totalDays()));
    }

    @GetMapping("/plans/current")
    public PlanningDtos.PlanView currentPlan() {
        return planningService.currentPlan();
    }

    @GetMapping("/plans/{planId}")
    public PlanningDtos.PlanView getPlan(@PathVariable String planId) {
        return planningService.getPlan(planId);
    }

    @GetMapping("/plans/{planId}/compare")
    public PlanningDtos.PlanComparison comparePlans(@PathVariable String planId, @RequestParam String compareTo) {
        return planningService.comparePlans(planId, compareTo);
    }

    @PostMapping("/plans/{planId}/confirm")
    public PlanningDtos.PlanView confirmPlan(@PathVariable String planId) {
        return planningService.confirmPlan(planId);
    }

    @PostMapping("/plans/{planId}/adjust")
    public PlanningDtos.PlanView adjustPlan(@PathVariable String planId, @Valid @RequestBody AdjustPlanRequest request) {
        return planningService.adjustTotalDays(planId, request.totalDays(), request.reason());
    }

    @GetMapping("/plans/{planId}/completion")
    public PlanningDtos.CompletionView completion(@PathVariable String planId,
                                                  @RequestParam(required = false) String asOf) {
        return planningService.completion(planId, asOf);
    }

    // ---- proposals ----
    @PostMapping("/proposals")
    @ResponseStatus(HttpStatus.CREATED)
    public PlanningDtos.ProposalView createProposal(@Valid @RequestBody ProposalCreateRequest request) {
        return planningService.createReorderProposal(request.reason(), request.fromDate());
    }

    @GetMapping("/proposals")
    public List<PlanningDtos.ProposalView> listProposals() {
        return planningService.listProposals();
    }

    @PostMapping("/proposals/{proposalId}/decision")
    public PlanningDtos.ProposalDecisionResult decideProposal(@PathVariable String proposalId,
                                                              @Valid @RequestBody ProposalDecisionRequest request) {
        return planningService.decideProposal(proposalId, request.decision(), request.reason());
    }

    // ---- todo & tasks ----
    @GetMapping("/todo")
    public PlanningDtos.TodoView todo(@RequestParam(required = false) LocalDate date) {
        return planningService.todo(date);
    }

    @PatchMapping("/tasks/{taskId}/status")
    public PlanningDtos.TaskView updateTaskStatus(@PathVariable String taskId,
                                                  @Valid @RequestBody TaskStatusRequest request) {
        return planningService.updateTaskStatus(taskId, request.taskStatus(), request.executionMarker(),
                request.reason());
    }

    @GetMapping("/tasks/{taskId}/mode-explanation")
    public PlanningDtos.ModeExplanation modeExplanation(@PathVariable String taskId) {
        return planningService.modeExplanation(taskId);
    }

    @PostMapping("/tasks/{taskId}/daily-record")
    public PlanningDtos.DailyRecordResult dailyRecord(@PathVariable String taskId,
                                                      @RequestBody DailyRecordRequest request) {
        return planningService.recordDailyStudy(taskId, request.completed(), request.studyContent(), request.reason(),
                request.contradictionDecision());
    }

    @PostMapping("/tasks/{taskId}/time-records")
    @ResponseStatus(HttpStatus.CREATED)
    public PlanningDtos.TimeRecordView addTimeRecord(@PathVariable String taskId,
                                                     @Valid @RequestBody TimeRecordRequest request) {
        return planningService.addTimeRecord(taskId, request.startedAt(), request.endedAt(),
                request.actualDurationSeconds(), request.note());
    }

    @PostMapping("/time-records/{recordId}/correction")
    @ResponseStatus(HttpStatus.CREATED)
    public PlanningDtos.TimeRecordView correctTimeRecord(@PathVariable String recordId,
                                                         @Valid @RequestBody TimeRecordCorrectionRequest request) {
        return planningService.correctTimeRecord(recordId, request.actualDurationSeconds(), request.reason());
    }

    @GetMapping("/tasks/{taskId}/content-access")
    public PlanningDtos.ContentAccessView contentAccess(@PathVariable String taskId) {
        return planningService.contentAccess(taskId);
    }

    private static List<PlanningService.GoalLinkCommand> toLinkCommands(List<GoalLinkRequest> links) {
        if (links == null) {
            return null;
        }
        return links.stream().map(link -> new PlanningService.GoalLinkCommand(link.pointId(),
                link.relevanceLevel(), link.targetLevel())).toList();
    }

    // ---- request DTOs ----
    public record GoalLinkRequest(String pointId, BigDecimal relevanceLevel, String targetLevel) {
    }

    public record GoalCreateRequest(@NotBlank(message = "目标名称不能为空") String goalName, String goalDescription,
                                    String goalType, Integer userPriority, String status, Instant startTime,
                                    Instant endTime, List<GoalLinkRequest> links) {
    }

    public record GoalPatchRequest(String goalName, String goalDescription, String goalType, Integer userPriority,
                                   String status, Instant startTime, Instant endTime, List<GoalLinkRequest> links,
                                   String reason) {
    }

    public record GeneratePlanRequest(@NotBlank(message = "分支不能为空") String branchId, List<String> goalRefs,
                                      Integer dailyBudgetMinutes, LocalDate startDate, Integer totalDays) {
    }

    public record AdjustPlanRequest(Integer totalDays, String reason) {
    }

    public record ProposalCreateRequest(String reason, LocalDate fromDate) {
    }

    public record ProposalDecisionRequest(@NotBlank(message = "裁决不能为空") String decision,
                                          @NotBlank(message = "裁决原因不能为空") String reason) {
    }

    public record TaskStatusRequest(String taskStatus, String executionMarker, String reason) {
    }

    public record DailyRecordRequest(Boolean completed, String studyContent, String reason,
                                     String contradictionDecision) {
    }

    public record TimeRecordRequest(Instant startedAt, Instant endedAt, Integer actualDurationSeconds, String note) {
    }

    public record TimeRecordCorrectionRequest(Integer actualDurationSeconds, String reason) {
    }
}
