package com.trellislearn.knowledge.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ConflictException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.common.error.ResourceNotFoundException;
import com.trellislearn.common.id.UuidBinary16Codec;
import com.trellislearn.common.id.UuidV7;
import com.trellislearn.common.time.DbTime;
import com.trellislearn.knowledge.infrastructure.KnowledgeDbRows;
import com.trellislearn.knowledge.infrastructure.KnowledgeMapper;
import com.trellislearn.planning.application.PlanningDtos;
import com.trellislearn.planning.application.PlanningService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 通用知识依赖治理（T026/T027）与 Q-01 撤销后同端点重建（T104）。
 * 规则要点：待确认不约束学习；L3 用户创建即生效（除同端点重建/替换例外）；同分支约束；禁止循环；
 * 实质变化重新确认；文字修订保持状态；Q-01 采用历史存在性判断（不依赖紧邻记录，方向一致）；
 * 撤销使用 ON DELETE SET NULL 自动置空历史 dependency_id，应用层不做 UPDATE ... SET NULL。
 */
@Service
public class DependencyService {

    private static final String ACTOR_OWNER = "owner";

    public record CreateCommand(String prerequisitePointId, String dependentPointId, String dependencyKind,
                                String rationale, JsonNode evidence, String reason, String sourceLayer) {
    }

    public record PatchCommand(String dependencyKind, String rationale, String reason, String prerequisitePointId,
                               String dependentPointId, String sourceLayer) {
    }

    public record ReplaceCommand(String newPrerequisitePointId, String newDependentPointId, String dependencyKind,
                                 String rationale, String reason) {
    }

    public record DecisionResult(DependencyView dependency, boolean rejected, String rejectedHistoryRef,
                                 ImpactSummary impact, String planProposalRef) {
    }

    public record ReplaceResult(RevokeResult revoked, DependencyView newDependency, ImpactSummary impact) {
    }

    public record DependencyView(String id, String prerequisitePointRef, String dependentPointRef, String kind,
                                 String status, String sourceLayer, BigDecimal confidence, String rationale,
                                 JsonNode evidence, String pendingReason, String matchedRevokedHistoryRef,
                                 String branchRef, Instant confirmedAt, Instant createdAt, Instant updatedAt,
                                 ImpactSummary impact) {
    }

    public record RevokeResult(String dependencyId, String revokedHistoryRef, boolean historyDependencyIdNull,
                               ImpactSummary impact) {
    }

    public record HistoryEntry(String id, Long dependencyId, String prerequisitePointRef,
                               String dependentPointRef, String eventType, JsonNode beforeSnapshot,
                               JsonNode afterSnapshot, String reason, String actor, Instant occurredAt) {
    }

    public record HistoryView(String dependencyRef, List<HistoryEntry> entries, ImpactSummary impact) {
    }

    public record ImpactSummary(List<String> impactedPointRefs, List<String> impactedEntryRefs,
                                List<List<String>> paths, List<String> affectedPlanVersionRefs,
                                String planProposalRef) {
        public ImpactSummary(List<String> impactedPointRefs, List<String> impactedEntryRefs,
                             List<List<String>> paths) {
            this(impactedPointRefs, impactedEntryRefs, paths, List.of(), null);
        }
    }

    private final KnowledgeMapper mapper;
    private final KnowledgeService knowledgeService;
    private final PlanningService planningService;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    public DependencyService(KnowledgeMapper mapper, KnowledgeService knowledgeService,
                             PlanningService planningService, Clock clock, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.knowledgeService = knowledgeService;
        this.planningService = planningService;
        this.clock = clock;
        this.objectMapper = objectMapper;
    }

    public List<DependencyView> list(String branchRef, String pointRef, String status, String sourceLayer) {
        Long branchId = null;
        if (branchRef != null && !branchRef.isBlank()) {
            KnowledgeDbRows.BranchDb branch = mapper.findBranchByPublicId(parseUuid(branchRef));
            if (branch == null) {
                throw new ResourceNotFoundException("分支不存在");
            }
            branchId = branch.id();
        }
        KnowledgeDbRows.PointDb pointFilter = null;
        if (pointRef != null && !pointRef.isBlank()) {
            pointFilter = knowledgeService.requirePoint(pointRef);
        }
        List<DependencyView> views = new ArrayList<>();
        for (KnowledgeDbRows.DependencyDb dependency : mapper.listDependencies()) {
            if (status != null && !status.isBlank() && !status.equals(dependency.status())) {
                continue;
            }
            if (sourceLayer != null && !sourceLayer.isBlank() && !sourceLayer.equals(dependency.sourceLayer())) {
                continue;
            }
            if (pointFilter != null && dependency.prerequisiteKnowledgePointId() != pointFilter.id()
                    && dependency.dependentKnowledgePointId() != pointFilter.id()) {
                continue;
            }
            KnowledgeDbRows.PointDb prereq = mapper.findPointById(dependency.prerequisiteKnowledgePointId());
            KnowledgeDbRows.PointDb dep = mapper.findPointById(dependency.dependentKnowledgePointId());
            if (branchId != null) {
                Long prereqBranch = branchOfPoint(prereq);
                Long depBranch = branchOfPoint(dep);
                if (prereqBranch == null || !prereqBranch.equals(branchId) || depBranch == null
                        || !depBranch.equals(branchId)) {
                    continue;
                }
            }
            views.add(toView(dependency, null, null, null));
        }
        return views;
    }

    @Transactional
    public DependencyView create(CreateCommand command) {
        if (command.sourceLayer() != null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "sourceLayer 由后端确定，不接受客户端提交");
        }
        String kind = validateKind(command.dependencyKind());
        requireText(command.rationale(), "依赖依据 rationale 不能为空");
        requireText(command.reason(), "操作原因 reason 不能为空");
        KnowledgeDbRows.PointDb prereq = knowledgeService.requirePoint(command.prerequisitePointId());
        KnowledgeDbRows.PointDb dep = knowledgeService.requirePoint(command.dependentPointId());
        if (prereq.id() == dep.id()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "前置与后置知识点不能相同");
        }
        long branchId = requireSameBranch(prereq, dep);
        mapper.lockBranch(branchId);
        if (mapper.findDependencyByEndpoints(prereq.id(), dep.id()) != null) {
            throw new ConflictException("相同端点的依赖关系已存在");
        }
        if (wouldCreateCycle(prereq.id(), dep.id(), null)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "存在循环依赖，禁止生效");
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        // Q-01：方向一致的端点对存在 revoked 历史 → 必须进入待确认（历史存在性判断，不受中间事件影响）
        KnowledgeDbRows.DependencyHistoryDb revoked = mapper.findEarliestRevokedHistory(prereq.publicId(),
                dep.publicId());
        boolean rebuild = revoked != null;
        String status = rebuild ? "pending" : "active";
        LocalDateTime confirmedAt = rebuild ? null : nowUtc;
        String pendingReason = rebuild ? "same_endpoints_rebuild" : null;
        String matchedRef = rebuild ? "dependency-history:" + revoked.id() : null;
        UUID publicId = UuidV7.generate(now);
        String evidenceJson = serializeEvidence(command.evidence());
        mapper.insertDependency(UuidBinary16Codec.encode(publicId), prereq.id(), dep.id(), "L3", kind, status,
                null, command.rationale().trim(), evidenceJson, confirmedAt, nowUtc);
        KnowledgeDbRows.DependencyDb created = mapper.findDependencyByPublicId(UuidBinary16Codec.encode(publicId));
        String after = snapshot(created, prereq, dep);
        String eventType = rebuild ? "proposed" : "confirmed";
        String reason = rebuild ? command.reason().trim() + "（撤销后同端点重建，需重新确认）" : command.reason().trim();
        mapper.insertDependencyHistory(created.id(), prereq.publicId(), dep.publicId(), eventType, null, after,
                reason, ACTOR_OWNER, nowUtc);
        ImpactSummary impact = computeImpact(List.of(dep.publicId()));
        if ("active".equals(created.status())) {
            impact = attachPlanImpact(impact, List.of(prereq.publicId(), dep.publicId()), command.reason().trim(),
                    "dependency:create:" + UuidBinary16Codec.toCanonicalString(created.publicId()));
        }
        return toView(created, pendingReason, matchedRef, impact);
    }

    @Transactional
    public DependencyView revise(String dependencyRef, PatchCommand command) {
        if (command.prerequisitePointId() != null || command.dependentPointId() != null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "修订依赖不允许直接变更端点，请使用替换接口");
        }
        if (command.sourceLayer() != null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "sourceLayer 由后端确定，不接受客户端提交");
        }
        requireText(command.reason(), "操作原因 reason 不能为空");
        KnowledgeDbRows.DependencyDb dependency = requireDependency(dependencyRef);
        KnowledgeDbRows.PointDb prereq = mapper.findPointById(dependency.prerequisiteKnowledgePointId());
        KnowledgeDbRows.PointDb dep = mapper.findPointById(dependency.dependentKnowledgePointId());
        long branchId = requireSameBranch(prereq, dep);
        mapper.lockBranch(branchId);
        String newKind = dependency.dependencyKind();
        if (command.dependencyKind() != null) {
            newKind = validateKind(command.dependencyKind());
        }
        String newRationale = command.rationale() == null || command.rationale().isBlank()
                ? dependency.rationale() : command.rationale().trim();
        boolean substantive = !newKind.equals(dependency.dependencyKind());
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        String newStatus = dependency.status();
        LocalDateTime confirmedAt = dependency.confirmedAt();
        String pendingReason = null;
        if (substantive) {
            newStatus = "pending";
            confirmedAt = null;
            pendingReason = "substantive_change";
        }
        String before = snapshot(dependency, prereq, dep);
        mapper.updateDependency(dependency.id(), newKind, newRationale, newStatus, confirmedAt, nowUtc);
        KnowledgeDbRows.DependencyDb updated = mapper.findDependencyById(dependency.id());
        String after = snapshot(updated, prereq, dep);
        String reason = command.reason().trim() + (substantive ? "（实质变更，重新进入待确认）" : "（文字修订，保持既有状态）");
        mapper.insertDependencyHistory(dependency.id(), prereq.publicId(), dep.publicId(), "changed", before, after,
                reason, ACTOR_OWNER, nowUtc);
        ImpactSummary impact = computeImpact(List.of(dep.publicId()));
        if (substantive && "active".equals(dependency.status())) {
            impact = attachPlanImpact(impact, List.of(prereq.publicId(), dep.publicId()), command.reason().trim(),
                    "dependency:revise:" + dependencyRef);
        }
        String matchedRef = null;
        if ("pending".equals(updated.status())) {
            KnowledgeDbRows.DependencyHistoryDb revoked = mapper.findEarliestRevokedHistory(prereq.publicId(),
                    dep.publicId());
            if (revoked != null) {
                matchedRef = "dependency-history:" + revoked.id();
            }
        }
        return toView(updated, pendingReason, matchedRef, impact);
    }

    @Transactional
    public RevokeResult revoke(String dependencyRef, String reason) {
        requireText(reason, "撤销原因 reason 不能为空");
        KnowledgeDbRows.DependencyDb dependency = requireDependency(dependencyRef);
        KnowledgeDbRows.PointDb prereq = mapper.findPointById(dependency.prerequisiteKnowledgePointId());
        KnowledgeDbRows.PointDb dep = mapper.findPointById(dependency.dependentKnowledgePointId());
        Long branchId = branchOfPoint(prereq);
        if (branchId != null) {
            mapper.lockBranch(branchId);
        }
        mapper.lockDependency(dependency.id());
        KnowledgeDbRows.DependencyDb locked = mapper.findDependencyById(dependency.id());
        if (locked == null) {
            throw new ResourceNotFoundException("依赖关系不存在");
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        ImpactSummary impact = computeImpact(List.of(dep.publicId()));
        String before = snapshot(locked, prereq, dep);
        // 撤销事务：追加 revoked 历史 → 删除当前依赖行 → 由外键 ON DELETE SET NULL 自动置空历史 dependency_id
        mapper.insertDependencyHistory(locked.id(), prereq.publicId(), dep.publicId(), "revoked", before, null,
                reason.trim(), ACTOR_OWNER, nowUtc);
        mapper.deleteDependency(locked.id());
        List<KnowledgeDbRows.DependencyHistoryDb> histories =
                mapper.listHistoryByEndpoints(prereq.publicId(), dep.publicId());
        KnowledgeDbRows.DependencyHistoryDb revokedHistory = histories.get(histories.size() - 1);
        boolean nullNow = revokedHistory.dependencyId() == null;
        impact = attachPlanImpact(impact, List.of(prereq.publicId(), dep.publicId()), reason.trim(),
                "dependency:revoke:" + dependencyRef);
        return new RevokeResult(dependencyRef, "dependency-history:" + revokedHistory.id(), nullNow, impact);
    }

    @Transactional
    public ReplaceResult replace(String dependencyRef, ReplaceCommand command) {
        requireText(command.reason(), "替换原因 reason 不能为空");
        requireText(command.rationale(), "替换依据 rationale 不能为空");
        String kind = validateKind(command.dependencyKind());
        KnowledgeDbRows.DependencyDb oldDependency = requireDependency(dependencyRef);
        KnowledgeDbRows.PointDb oldPrereq = mapper.findPointById(oldDependency.prerequisiteKnowledgePointId());
        KnowledgeDbRows.PointDb oldDep = mapper.findPointById(oldDependency.dependentKnowledgePointId());
        KnowledgeDbRows.PointDb newPrereq = knowledgeService.requirePoint(command.newPrerequisitePointId());
        KnowledgeDbRows.PointDb newDep = knowledgeService.requirePoint(command.newDependentPointId());
        if (newPrereq.id() == newDep.id()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "前置与后置知识点不能相同");
        }
        if (newPrereq.id() == oldPrereq.id() && newDep.id() == oldDep.id()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "替换端点必须发生变化");
        }
        long branchId = requireSameBranch(newPrereq, newDep);
        requireSameBranch(oldPrereq, oldDep);
        mapper.lockBranch(branchId);
        mapper.lockDependency(oldDependency.id());
        KnowledgeDbRows.DependencyDb existingNew = mapper.findDependencyByEndpoints(newPrereq.id(), newDep.id());
        if (existingNew != null) {
            throw new ConflictException("目标端点已存在依赖关系");
        }
        if (wouldCreateCycle(newPrereq.id(), newDep.id(), oldDependency.id())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "存在循环依赖，禁止生效");
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        String beforeOld = snapshot(oldDependency, oldPrereq, oldDep);
        mapper.insertDependencyHistory(oldDependency.id(), oldPrereq.publicId(), oldDep.publicId(), "revoked",
                beforeOld, null, command.reason().trim() + "（端点替换撤销旧关系）", ACTOR_OWNER, nowUtc);
        mapper.deleteDependency(oldDependency.id());
        List<KnowledgeDbRows.DependencyHistoryDb> oldHistories =
                mapper.listHistoryByEndpoints(oldPrereq.publicId(), oldDep.publicId());
        String oldRevokedRef = "dependency-history:" + oldHistories.get(oldHistories.size() - 1).id();

        UUID newPublicId = UuidV7.generate(now);
        mapper.insertDependency(UuidBinary16Codec.encode(newPublicId), newPrereq.id(), newDep.id(), "L3", kind,
                "pending", null, command.rationale().trim(), null, null, nowUtc);
        KnowledgeDbRows.DependencyDb created = mapper.findDependencyByPublicId(UuidBinary16Codec.encode(newPublicId));
        mapper.insertDependencyHistory(created.id(), newPrereq.publicId(), newDep.publicId(), "proposed", null,
                snapshot(created, newPrereq, newDep), command.reason().trim() + "（替换端点，新关系待确认）",
                ACTOR_OWNER, nowUtc);
        ImpactSummary impact = computeImpact(List.of(newDep.publicId()));
        impact = attachPlanImpact(impact,
                List.of(oldPrereq.publicId(), oldDep.publicId(), newPrereq.publicId(), newDep.publicId()),
                command.reason().trim(), "dependency:replace:" + dependencyRef);
        DependencyView newView = toView(created, "endpoint_replacement", null, impact);
        RevokeResult revoked = new RevokeResult(dependencyRef, oldRevokedRef, true, impact);
        return new ReplaceResult(revoked, newView, impact);
    }

    @Transactional
    public DecisionResult decide(String dependencyRef, String decision, String reason) {
        requireText(reason, "裁决原因 reason 不能为空");
        KnowledgeDbRows.DependencyDb dependency = requireDependency(dependencyRef);
        if (!"pending".equals(dependency.status())) {
            throw new ConflictException("仅待确认的依赖关系可以裁决");
        }
        KnowledgeDbRows.PointDb prereq = mapper.findPointById(dependency.prerequisiteKnowledgePointId());
        KnowledgeDbRows.PointDb dep = mapper.findPointById(dependency.dependentKnowledgePointId());
        long branchId = requireSameBranch(prereq, dep);
        mapper.lockBranch(branchId);
        mapper.lockDependency(dependency.id());
        KnowledgeDbRows.DependencyDb locked = mapper.findDependencyById(dependency.id());
        if (locked == null || !"pending".equals(locked.status())) {
            throw new ConflictException("依赖关系状态已变化");
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        String before = snapshot(locked, prereq, dep);
        if ("confirm".equals(decision)) {
            if (wouldCreateCycle(locked.prerequisiteKnowledgePointId(), locked.dependentKnowledgePointId(),
                    locked.id())) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "存在循环依赖，禁止生效");
            }
            mapper.updateDependency(locked.id(), locked.dependencyKind(), locked.rationale(), "active", nowUtc,
                    nowUtc);
            KnowledgeDbRows.DependencyDb active = mapper.findDependencyById(locked.id());
            mapper.insertDependencyHistory(locked.id(), prereq.publicId(), dep.publicId(), "confirmed", before,
                    snapshot(active, prereq, dep), reason.trim(), ACTOR_OWNER, nowUtc);
            ImpactSummary impact = computeImpact(List.of(dep.publicId()));
            impact = attachPlanImpact(impact, List.of(prereq.publicId(), dep.publicId()), reason.trim(),
                    "dependency:confirm:" + dependencyRef);
            return new DecisionResult(toView(active, null, null, impact), false, null, impact,
                    impact.planProposalRef());
        }
        if ("reject".equals(decision)) {
            ImpactSummary impact = computeImpact(List.of(dep.publicId()));
            mapper.insertDependencyHistory(locked.id(), prereq.publicId(), dep.publicId(), "rejected", before, null,
                    reason.trim(), ACTOR_OWNER, nowUtc);
            mapper.deleteDependency(locked.id());
            List<KnowledgeDbRows.DependencyHistoryDb> histories =
                    mapper.listHistoryByEndpoints(prereq.publicId(), dep.publicId());
            String historyRef = "dependency-history:" + histories.get(histories.size() - 1).id();
            return new DecisionResult(null, true, historyRef, impact, null);
        }
        throw new ApiException(ErrorCode.VALIDATION_FAILED, "裁决必须为 confirm 或 reject");
    }

    public HistoryView history(String dependencyRef) {
        KnowledgeDbRows.DependencyDb dependency = requireDependency(dependencyRef);
        KnowledgeDbRows.PointDb prereq = mapper.findPointById(dependency.prerequisiteKnowledgePointId());
        KnowledgeDbRows.PointDb dep = mapper.findPointById(dependency.dependentKnowledgePointId());
        List<HistoryEntry> entries = mapper.listHistoryByDependency(dependency.id()).stream()
                .map(h -> new HistoryEntry(String.valueOf(h.id()), h.dependencyId(),
                        UuidBinary16Codec.toCanonicalString(h.prerequisitePublicId()),
                        UuidBinary16Codec.toCanonicalString(h.dependentPublicId()), h.eventType(),
                        parseJson(h.beforeSnapshot()), parseJson(h.afterSnapshot()), h.decisionReason(), h.actor(),
                        DbTime.fromUtc(h.occurredAt())))
                .toList();
        return new HistoryView(dependencyRef, entries, computeImpact(List.of(dep.publicId())));
    }

    public ImpactSummary impact(List<String> pointRefs) {
        List<byte[]> ids = new ArrayList<>();
        if (pointRefs != null) {
            for (String ref : pointRefs) {
                ids.add(knowledgeService.requirePoint(ref).publicId());
            }
        }
        return computeImpact(ids);
    }

    // ---- helpers ----
    private ImpactSummary computeImpact(List<byte[]> startPointPublicIds) {
        Map<Long, List<KnowledgeDbRows.DependencyDb>> adjacency = activeAdjacency(null);
        Map<Long, String> refs = new HashMap<>();
        for (KnowledgeDbRows.PointDb point : mapper.listAssignedPoints()) {
            refs.put(point.id(), UuidBinary16Codec.toCanonicalString(point.publicId()));
        }
        Set<String> impactedRefs = new LinkedHashSet<>();
        Set<String> impactedEntries = new LinkedHashSet<>();
        List<List<String>> paths = new ArrayList<>();
        for (byte[] startBytes : startPointPublicIds) {
            KnowledgeDbRows.PointDb start = mapper.findPointByPublicId(startBytes);
            if (start == null) {
                continue;
            }
            String startRef = refs.getOrDefault(start.id(), UuidBinary16Codec.toCanonicalString(start.publicId()));
            Deque<List<Long>> queue = new ArrayDeque<>();
            Set<Long> visited = new LinkedHashSet<>();
            visited.add(start.id());
            queue.add(List.of(start.id()));
            while (!queue.isEmpty()) {
                List<Long> path = queue.poll();
                Long current = path.get(path.size() - 1);
                for (KnowledgeDbRows.DependencyDb edge : adjacency.getOrDefault(current, List.of())) {
                    Long next = edge.dependentKnowledgePointId();
                    if (visited.add(next)) {
                        List<Long> nextPath = new ArrayList<>(path);
                        nextPath.add(next);
                        List<String> refPath = new ArrayList<>();
                        refPath.add(startRef);
                        for (int i = 1; i < nextPath.size(); i++) {
                            refPath.add(refs.getOrDefault(nextPath.get(i), ""));
                        }
                        impactedRefs.add(refs.getOrDefault(next, ""));
                        paths.add(refPath);
                        KnowledgeDbRows.PointDb point = mapper.findPointById(next);
                        if (point != null) {
                            KnowledgeDbRows.EntryDb entry = mapper.findEntryById(point.entryId());
                            if (entry != null) {
                                impactedEntries.add(UuidBinary16Codec.toCanonicalString(entry.publicId()));
                            }
                        }
                        queue.add(nextPath);
                    }
                }
            }
        }
        return new ImpactSummary(new ArrayList<>(impactedRefs), new ArrayList<>(impactedEntries), paths);
    }

    private ImpactSummary attachPlanImpact(ImpactSummary impact, List<byte[]> extraPointPublicIds,
                                           String reason, String triggerRef) {
        List<String> affectedRefs = new ArrayList<>(impact.impactedPointRefs());
        for (byte[] publicId : extraPointPublicIds) {
            String ref = UuidBinary16Codec.toCanonicalString(publicId);
            if (!affectedRefs.contains(ref)) {
                affectedRefs.add(ref);
            }
        }
        PlanningDtos.ProposalView proposal =
                planningService.createDependencyImpactProposal(affectedRefs, reason, triggerRef);
        if (proposal == null) {
            return new ImpactSummary(impact.impactedPointRefs(), impact.impactedEntryRefs(), impact.paths(),
                    List.of(), null);
        }
        return new ImpactSummary(impact.impactedPointRefs(), impact.impactedEntryRefs(), impact.paths(),
                List.of(proposal.currentPlanVersionRef()), proposal.id());
    }

    private Map<Long, List<KnowledgeDbRows.DependencyDb>> activeAdjacency(Long excludeDependencyId) {
        Map<Long, List<KnowledgeDbRows.DependencyDb>> adjacency = new HashMap<>();
        for (KnowledgeDbRows.DependencyDb edge : mapper.listActiveDependencies()) {
            if (excludeDependencyId != null && edge.id() == excludeDependencyId) {
                continue;
            }
            adjacency.computeIfAbsent(edge.prerequisiteKnowledgePointId(), k -> new ArrayList<>()).add(edge);
        }
        return adjacency;
    }

    private boolean wouldCreateCycle(long prereqId, long depId, Long excludeDependencyId) {
        Map<Long, List<KnowledgeDbRows.DependencyDb>> adjacency = activeAdjacency(excludeDependencyId);
        Deque<Long> queue = new ArrayDeque<>();
        Set<Long> visited = new LinkedHashSet<>();
        queue.add(depId);
        visited.add(depId);
        while (!queue.isEmpty()) {
            Long current = queue.poll();
            if (current == prereqId) {
                return true;
            }
            for (KnowledgeDbRows.DependencyDb edge : adjacency.getOrDefault(current, List.of())) {
                if (visited.add(edge.dependentKnowledgePointId())) {
                    queue.add(edge.dependentKnowledgePointId());
                }
            }
        }
        return false;
    }

    private long requireSameBranch(KnowledgeDbRows.PointDb prereq, KnowledgeDbRows.PointDb dep) {
        Long prereqBranch = branchOfPoint(prereq);
        Long depBranch = branchOfPoint(dep);
        if (prereqBranch == null || depBranch == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "依赖关系仅允许在同一分支内的已归类知识点之间建立");
        }
        if (!prereqBranch.equals(depBranch)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "依赖关系仅允许在同一分支内建立，不允许跨分支");
        }
        return prereqBranch;
    }

    private Long branchOfPoint(KnowledgeDbRows.PointDb point) {
        if (point == null) {
            return null;
        }
        KnowledgeDbRows.EntryDb entry = mapper.findEntryById(point.entryId());
        if (entry == null || !"assigned".equals(entry.bufferStatus())) {
            return null;
        }
        return entry.branchId();
    }

    private KnowledgeDbRows.DependencyDb requireDependency(String ref) {
        KnowledgeDbRows.DependencyDb dependency = mapper.findDependencyByPublicId(parseUuid(ref));
        if (dependency == null) {
            throw new ResourceNotFoundException("依赖关系不存在");
        }
        return dependency;
    }

    private String validateKind(String kind) {
        if (kind == null || !(kind.equals("hard") || kind.equals("non_hard"))) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "依赖类型必须为 hard 或 non_hard");
        }
        return kind;
    }

    private void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, message);
        }
    }

    private byte[] parseUuid(String value) {
        try {
            return UuidBinary16Codec.encode(UUID.fromString(value));
        } catch (IllegalArgumentException ex) {
            throw new ResourceNotFoundException("资源不存在");
        }
    }

    private String serializeEvidence(JsonNode evidence) {
        if (evidence == null || evidence.isNull()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(evidence);
        } catch (Exception ex) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "evidence 格式非法");
        }
    }

    private String snapshot(KnowledgeDbRows.DependencyDb dependency, KnowledgeDbRows.PointDb prereq,
                            KnowledgeDbRows.PointDb dep) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("publicId", UuidBinary16Codec.toCanonicalString(dependency.publicId()));
        snapshot.put("prerequisitePointRef", UuidBinary16Codec.toCanonicalString(prereq.publicId()));
        snapshot.put("dependentPointRef", UuidBinary16Codec.toCanonicalString(dep.publicId()));
        snapshot.put("sourceLayer", dependency.sourceLayer());
        snapshot.put("kind", dependency.dependencyKind());
        snapshot.put("status", dependency.status());
        snapshot.put("confidence", dependency.confidence());
        snapshot.put("rationale", dependency.rationale());
        snapshot.put("evidence", parseJson(dependency.evidenceSnapshot()));
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (Exception ex) {
            throw new IllegalStateException("快照序列化失败", ex);
        }
    }

    private DependencyView toView(KnowledgeDbRows.DependencyDb dependency, String pendingReasonOverride,
                                  String matchedRefOverride, ImpactSummary impact) {
        KnowledgeDbRows.PointDb prereq = mapper.findPointById(dependency.prerequisiteKnowledgePointId());
        KnowledgeDbRows.PointDb dep = mapper.findPointById(dependency.dependentKnowledgePointId());
        String prereqRef = UuidBinary16Codec.toCanonicalString(prereq.publicId());
        String depRef = UuidBinary16Codec.toCanonicalString(dep.publicId());
        Long branchId = branchOfPoint(prereq);
        String branchRef = branchId == null ? null
                : UuidBinary16Codec.toCanonicalString(mapper.findBranchById(branchId).publicId());
        String pendingReason = pendingReasonOverride;
        String matchedRef = matchedRefOverride;
        if ("pending".equals(dependency.status())) {
            KnowledgeDbRows.DependencyHistoryDb revoked = mapper.findEarliestRevokedHistory(prereq.publicId(),
                    dep.publicId());
            if (revoked != null) {
                if (pendingReason == null) {
                    pendingReason = "same_endpoints_rebuild";
                }
                if (matchedRef == null) {
                    matchedRef = "dependency-history:" + revoked.id();
                }
            }
        }
        return new DependencyView(UuidBinary16Codec.toCanonicalString(dependency.publicId()), prereqRef, depRef,
                dependency.dependencyKind(), dependency.status(), dependency.sourceLayer(), dependency.confidence(),
                dependency.rationale(), parseJson(dependency.evidenceSnapshot()), pendingReason, matchedRef,
                branchRef, DbTime.fromUtc(dependency.confirmedAt()), DbTime.fromUtc(dependency.createdAt()),
                DbTime.fromUtc(dependency.updatedAt()), impact);
    }

    private JsonNode parseJson(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(value);
        } catch (Exception ex) {
            return null;
        }
    }
}
