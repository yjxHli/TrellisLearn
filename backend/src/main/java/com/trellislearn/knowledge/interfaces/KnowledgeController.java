package com.trellislearn.knowledge.interfaces;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.knowledge.application.ClusteringService;
import com.trellislearn.knowledge.application.DependencyService;
import com.trellislearn.knowledge.application.KnowledgeDtos;
import com.trellislearn.knowledge.application.KnowledgeService;
import com.trellislearn.identity.application.AuthModels;
import com.trellislearn.identity.interfaces.AuthCookies;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 知识库管理与依赖治理接口（plan.md 4.2 /knowledge/*）。
 */
@RestController
@RequestMapping("/api/v1/knowledge")
public class KnowledgeController {

    private final KnowledgeService knowledgeService;
    private final ClusteringService clusteringService;
    private final DependencyService dependencyService;

    public KnowledgeController(KnowledgeService knowledgeService, ClusteringService clusteringService,
                               DependencyService dependencyService) {
        this.knowledgeService = knowledgeService;
        this.clusteringService = clusteringService;
        this.dependencyService = dependencyService;
    }

    // ---- entries ----
    @GetMapping("/entries")
    public List<KnowledgeDtos.EntryView> listEntries(
            @RequestParam(required = false) String bufferStatus,
            @RequestParam(required = false) String branchId) {
        return knowledgeService.listEntries(bufferStatus, branchId);
    }

    @PostMapping("/entries/{entryId}/assign")
    public KnowledgeDtos.EntryView assignEntry(@PathVariable String entryId, @Valid @RequestBody AssignRequest request) {
        return knowledgeService.assignEntry(entryId, request.targetBranchId(), request.reason());
    }

    // ---- points & content units ----
    @GetMapping("/points/{pointId}")
    public KnowledgeDtos.PointDetail getPoint(@PathVariable String pointId) {
        return knowledgeService.getPoint(pointId);
    }

    // ---- lifecycle (AC-172~177, D-M1-03 方案 1) ----
    @PostMapping("/points/{pointId}/lifecycle/confirm")
    public KnowledgeDtos.LifecycleResult confirmPointEffective(
            @PathVariable String pointId, @Valid @RequestBody LifecycleTransitionRequest request,
            @RequestAttribute(AuthCookies.AUTH_ATTRIBUTE) AuthModels.AuthenticatedSession session) {
        return knowledgeService.confirmEffective(pointId, request.reason(), request.confirmed(),
                session.username(), "knowledge-lifecycle-api");
    }

    @PostMapping("/points/{pointId}/lifecycle/archive")
    public KnowledgeDtos.LifecycleResult archivePoint(
            @PathVariable String pointId, @Valid @RequestBody LifecycleTransitionRequest request,
            @RequestAttribute(AuthCookies.AUTH_ATTRIBUTE) AuthModels.AuthenticatedSession session) {
        return knowledgeService.archivePoint(pointId, request.reason(), request.confirmed(),
                session.username(), "knowledge-lifecycle-api");
    }

    @PostMapping("/points/{pointId}/lifecycle/deprecate")
    public KnowledgeDtos.LifecycleResult deprecatePoint(
            @PathVariable String pointId, @Valid @RequestBody LifecycleTransitionRequest request,
            @RequestAttribute(AuthCookies.AUTH_ATTRIBUTE) AuthModels.AuthenticatedSession session) {
        return knowledgeService.deprecatePoint(pointId, request.reason(), request.confirmed(),
                session.username(), "knowledge-lifecycle-api");
    }

    @PostMapping("/points/{pointId}/lifecycle/restore")
    public KnowledgeDtos.LifecycleResult restorePoint(
            @PathVariable String pointId, @Valid @RequestBody LifecycleTransitionRequest request,
            @RequestAttribute(AuthCookies.AUTH_ATTRIBUTE) AuthModels.AuthenticatedSession session) {
        return knowledgeService.restorePoint(pointId, request.reason(), request.reviewNote(), request.confirmed(),
                session.username(), "knowledge-lifecycle-api");
    }

    @GetMapping("/points/{pointId}/lifecycle-history")
    public List<KnowledgeDtos.LifecycleHistoryEntry> lifecycleHistory(@PathVariable String pointId) {
        return knowledgeService.lifecycleHistory(pointId);
    }

    @GetMapping("/dependency-reviews")
    public List<KnowledgeDtos.DependencyReviewView> listDependencyReviews(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String pointId) {
        return knowledgeService.listDependencyReviews(status, pointId);
    }

    @PostMapping("/dependency-reviews/{reviewId}/decision")
    public KnowledgeDtos.DependencyReviewView decideDependencyReview(
            @PathVariable String reviewId, @Valid @RequestBody DependencyReviewDecisionRequest request,
            @RequestAttribute(AuthCookies.AUTH_ATTRIBUTE) AuthModels.AuthenticatedSession session) {
        return knowledgeService.decideDependencyReview(reviewId, request.decision(), request.resolution(),
                request.reason(), session.username(), "dependency-review-api");
    }

    @PostMapping("/points/{pointId}/content-units")
    @ResponseStatus(HttpStatus.CREATED)
    public KnowledgeDtos.ContentUnitView addContentUnit(@PathVariable String pointId,
                                                        @Valid @RequestBody ContentUnitCreateRequest request) {
        return knowledgeService.addContentUnit(pointId, request.title(), request.body(), request.reason());
    }

    @PatchMapping("/content-units/{unitId}")
    public KnowledgeDtos.ContentUnitView editContentUnit(@PathVariable String unitId,
                                                         @RequestBody ContentUnitEditRequest request) {
        return knowledgeService.editContentUnit(unitId, request.title(), request.body(), request.reason());
    }

    @PostMapping("/content-units/{unitId}/decision")
    public KnowledgeDtos.ContentUnitView decideContentUnit(@PathVariable String unitId,
                                                           @Valid @RequestBody ContentUnitDecisionRequest request) {
        return knowledgeService.decideContentUnit(unitId, request.decision(), request.reason());
    }

    @DeleteMapping("/content-units/{unitId}")
    public KnowledgeDtos.ContentUnitView deleteContentUnit(@PathVariable String unitId,
                                                           @RequestBody(required = false) ReasonRequest request) {
        return knowledgeService.deleteContentUnit(unitId, request == null ? null : request.reason());
    }

    @PostMapping("/points/{pointId}/content-units/reorder")
    public List<KnowledgeDtos.ContentUnitView> reorderContentUnits(@PathVariable String pointId,
                                                                    @Valid @RequestBody ReorderRequest request) {
        return knowledgeService.reorderContentUnits(pointId, request.unitIds(), request.reason());
    }

    @PostMapping("/content-units/{unitId}/merge")
    public KnowledgeDtos.ContentUnitView mergeContentUnits(@PathVariable String unitId,
                                                            @Valid @RequestBody MergeRequest request) {
        return knowledgeService.mergeContentUnits(unitId, request.targetUnitId(), request.reason());
    }

    // ---- branches / pages / export / graph ----
    @GetMapping("/branches")
    public List<KnowledgeDtos.BranchView> listBranches() {
        return knowledgeService.listBranches();
    }

    @PostMapping("/branches")
    @ResponseStatus(HttpStatus.CREATED)
    public KnowledgeDtos.BranchView createBranch(@Valid @RequestBody BranchCreateRequest request) {
        return knowledgeService.createBranch(request.branchName(), request.description(), request.parentBranchId());
    }

    @PatchMapping("/branches/{branchId}")
    public KnowledgeDtos.BranchView updateBranch(@PathVariable String branchId,
                                                  @RequestBody BranchUpdateRequest request) {
        return knowledgeService.updateBranch(branchId, request.branchName(), request.description(),
                request.siblingOrder());
    }

    @DeleteMapping("/branches/{branchId}")
    public Map<String, Object> deleteBranch(@PathVariable String branchId) {
        knowledgeService.deleteBranch(branchId);
        return Map.of("deleted", true);
    }

    @GetMapping("/branches/{branchId}/pages")
    public List<KnowledgeDtos.MarkdownPage> branchPages(@PathVariable String branchId) {
        return knowledgeService.branchPages(branchId);
    }

    @GetMapping("/branches/{branchId}/export")
    public KnowledgeDtos.BranchExport exportBranch(@PathVariable String branchId) {
        return knowledgeService.exportBranch(branchId);
    }

    @GetMapping("/graph")
    public KnowledgeDtos.GraphView graph(@RequestParam(required = false) String branchId) {
        return knowledgeService.graph(branchId);
    }

    // ---- clustering & proposals ----
    @PostMapping("/clusters/run")
    public KnowledgeDtos.ClusterRunResult runClustering() {
        return clusteringService.runClustering();
    }

    @GetMapping("/clusters")
    public List<KnowledgeDtos.ClusterRunResult> listClusters() {
        return clusteringService.listClusterRuns();
    }

    @GetMapping("/branch-proposals")
    public List<KnowledgeDtos.BranchProposalView> listProposals() {
        return clusteringService.listProposals();
    }

    @PostMapping("/branch-proposals/{proposalId}/decision")
    public Map<String, Object> decideProposal(@PathVariable String proposalId,
                                               @Valid @RequestBody ProposalDecisionRequest request) {
        return clusteringService.decideProposal(proposalId, request.decision(), request.newName(), request.reason());
    }

    // ---- dependencies ----
    @GetMapping("/dependencies")
    public List<DependencyService.DependencyView> listDependencies(
            @RequestParam(required = false) String branchId,
            @RequestParam(required = false) String pointId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sourceLayer) {
        return dependencyService.list(branchId, pointId, status, sourceLayer);
    }

    @PostMapping("/dependencies")
    @ResponseStatus(HttpStatus.CREATED)
    public DependencyService.DependencyView createDependency(@Valid @RequestBody DependencyCreateRequest request) {
        return dependencyService.create(new DependencyService.CreateCommand(request.prerequisitePointId(),
                request.dependentPointId(), request.kind(), request.rationale(), request.evidence(), request.reason(),
                request.sourceLayer()));
    }

    @PatchMapping("/dependencies/{dependencyId}")
    public DependencyService.DependencyView reviseDependency(@PathVariable String dependencyId,
                                                              @RequestBody DependencyPatchRequest request) {
        return dependencyService.revise(dependencyId, new DependencyService.PatchCommand(request.kind(),
                request.rationale(), request.reason(), request.prerequisitePointId(), request.dependentPointId(),
                request.sourceLayer()));
    }

    @DeleteMapping("/dependencies/{dependencyId}")
    public DependencyService.RevokeResult revokeDependency(@PathVariable String dependencyId,
                                                            @RequestBody(required = false) ReasonRequest request) {
        return dependencyService.revoke(dependencyId, request == null ? null : request.reason());
    }

    @PostMapping("/dependencies/{dependencyId}/replace")
    public DependencyService.ReplaceResult replaceDependency(@PathVariable String dependencyId,
                                                              @Valid @RequestBody DependencyReplaceRequest request) {
        return dependencyService.replace(dependencyId, new DependencyService.ReplaceCommand(
                request.newPrerequisitePointId(), request.newDependentPointId(), request.kind(), request.rationale(),
                request.reason()));
    }

    @GetMapping("/dependencies/{dependencyId}/history")
    public DependencyService.HistoryView dependencyHistory(@PathVariable String dependencyId) {
        return dependencyService.history(dependencyId);
    }

    @PostMapping("/dependencies/{dependencyId}/decision")
    public DependencyService.DecisionResult decideDependency(@PathVariable String dependencyId,
                                                              @Valid @RequestBody DependencyDecisionRequest request) {
        return dependencyService.decide(dependencyId, request.decision(), request.reason());
    }

    @PostMapping("/dependencies/impact")
    public DependencyService.ImpactSummary dependencyImpact(@RequestBody ImpactRequest request) {
        List<String> pointRefs = new ArrayList<>();
        if (request.pointIds() != null) {
            pointRefs.addAll(request.pointIds());
        }
        if (request.prerequisitePointId() != null) {
            pointRefs.add(request.prerequisitePointId());
        }
        return dependencyService.impact(pointRefs);
    }

    // ---- request DTOs ----
    public record AssignRequest(@NotBlank(message = "目标分支不能为空") String targetBranchId, String reason) {
    }

    public record LifecycleTransitionRequest(@NotBlank(message = "状态变更原因不能为空") String reason,
                                              String reviewNote, Boolean confirmed) {
    }

    public record DependencyReviewDecisionRequest(@NotBlank(message = "裁决不能为空") String decision,
                                                   String resolution,
                                                   @NotBlank(message = "裁决原因不能为空") String reason) {
    }

    public record ContentUnitCreateRequest(@NotBlank(message = "标题不能为空") String title,
                                           @NotBlank(message = "内容不能为空") String body, String reason) {
    }

    public record ContentUnitEditRequest(String title, String body, String reason) {
    }

    public record ContentUnitDecisionRequest(@NotBlank(message = "裁决不能为空") String decision, String reason) {
    }

    public record ReasonRequest(String reason) {
    }

    public record ReorderRequest(@NotNull(message = "排序列表不能为空") List<String> unitIds, String reason) {
    }

    public record MergeRequest(@NotBlank(message = "目标内容单元不能为空") String targetUnitId, String reason) {
    }

    public record BranchCreateRequest(@NotBlank(message = "分支名称不能为空") String branchName, String description,
                                      String parentBranchId) {
    }

    public record BranchUpdateRequest(String branchName, String description, Integer siblingOrder) {
    }

    public record ProposalDecisionRequest(@NotBlank(message = "裁决不能为空") String decision, String newName,
                                          String reason) {
    }

    public record DependencyCreateRequest(@NotBlank(message = "前置知识点不能为空") String prerequisitePointId,
                                          @NotBlank(message = "后置知识点不能为空") String dependentPointId,
                                          @NotBlank(message = "依赖类型不能为空") String kind,
                                          @NotBlank(message = "依赖依据不能为空") String rationale,
                                          JsonNode evidence, @NotBlank(message = "操作原因不能为空") String reason,
                                          String sourceLayer) {
    }

    public record DependencyPatchRequest(String kind, String rationale, String reason, String prerequisitePointId,
                                         String dependentPointId, String sourceLayer) {
    }

    public record DependencyReplaceRequest(@NotBlank(message = "新前置知识点不能为空") String newPrerequisitePointId,
                                           @NotBlank(message = "新后置知识点不能为空") String newDependentPointId,
                                           @NotBlank(message = "依赖类型不能为空") String kind,
                                           @NotBlank(message = "依赖依据不能为空") String rationale,
                                           @NotBlank(message = "替换原因不能为空") String reason) {
    }

    public record DependencyDecisionRequest(@NotBlank(message = "裁决不能为空") String decision,
                                            @NotBlank(message = "裁决原因不能为空") String reason) {
    }

    public record ImpactRequest(List<String> pointIds, String prerequisitePointId) {
    }
}
