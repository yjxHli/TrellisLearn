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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 知识条目/知识点查询、分支树、Markdown 页面、主图谱隔离、分支导出快照与内容单元维护（T023/T025/AC-223/224）。
 */
@Service
public class KnowledgeService {

    private static final String ACTOR_USER = "user";
    private static final int MAX_GRAPH_NODES = 1000;
    private static final int MAX_BRANCH_DEPTH = 5;

    private final KnowledgeMapper mapper;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    public KnowledgeService(KnowledgeMapper mapper, Clock clock, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.clock = clock;
        this.objectMapper = objectMapper;
    }

    public List<KnowledgeDtos.EntryView> listEntries(String bufferStatus, String branchRef) {
        Long branchId = null;
        if (branchRef != null && !branchRef.isBlank()) {
            branchId = requireBranch(branchRef).id();
        }
        List<KnowledgeDtos.EntryView> views = new ArrayList<>();
        for (KnowledgeDbRows.EntryDb entry : mapper.listEntries()) {
            if (bufferStatus != null && !bufferStatus.isBlank() && !bufferStatus.equals(entry.bufferStatus())) {
                continue;
            }
            if (branchId != null && (entry.branchId() == null || !entry.branchId().equals(branchId))) {
                continue;
            }
            views.add(toEntryView(entry));
        }
        return views;
    }

    public KnowledgeDtos.PointDetail getPoint(String pointRef) {
        KnowledgeDbRows.PointDb point = requirePoint(pointRef);
        KnowledgeDbRows.EntryDb entry = mapper.findEntryById(point.entryId());
        List<KnowledgeDtos.ContentUnitView> units = mapper.listUnitsByPoint(point.id()).stream()
                .map(u -> new KnowledgeDtos.ContentUnitView(UuidBinary16Codec.toCanonicalString(u.publicId()),
                        pointRef, u.title(), bodyText(u.body()), u.unitOrder(), u.candidateStatus()))
                .toList();
        return new KnowledgeDtos.PointDetail(pointRef, entry == null ? null
                : UuidBinary16Codec.toCanonicalString(entry.publicId()), point.title(), contentText(point.content()),
                point.lifecycleStatus(), point.knowledgeType(), point.sourceVerificationStatus(), units,
                mapper.maxVersion(point.id()));
    }

    @Transactional
    public KnowledgeDtos.EntryView assignEntry(String entryRef, String targetBranchRef, String reason) {
        KnowledgeDbRows.EntryDb entry = requireEntry(entryRef);
        KnowledgeDbRows.BranchDb branch = requireBranch(targetBranchRef);
        if (!"active".equals(branch.status())) {
            throw new ConflictException("目标分支不可用");
        }
        Instant now = clock.instant();
        mapper.assignEntry(entry.id(), branch.id(), "user_manual", DbTime.toUtc(now), DbTime.toUtc(now));
        return toEntryView(mapper.findEntryById(entry.id()));
    }

    public List<KnowledgeDtos.BranchView> listBranches() {
        return mapper.listBranches().stream().map(this::toBranchView).toList();
    }

    @Transactional
    public KnowledgeDtos.BranchView createBranch(String branchName, String description, String parentBranchRef) {
        if (branchName == null || branchName.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "分支名称不能为空");
        }
        Long parentId = null;
        int depth = 1;
        if (parentBranchRef != null && !parentBranchRef.isBlank()) {
            KnowledgeDbRows.BranchDb parent = requireBranch(parentBranchRef);
            if (!"active".equals(parent.status())) {
                throw new ConflictException("父分支不可用");
            }
            parentId = parent.id();
            depth = parent.depth() + 1;
        }
        if (depth > MAX_BRANCH_DEPTH) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "分支层级最多 5 层");
        }
        String name = branchName.trim();
        if (mapper.findBranchByName(parentId, name) != null) {
            throw new ConflictException("同级分支名称已存在");
        }
        Instant now = clock.instant();
        UUID publicId = UuidV7.generate(now);
        mapper.insertBranch(UuidBinary16Codec.encode(publicId), parentId, name, description, depth,
                mapper.maxSiblingOrder(parentId) + 1, "active", DbTime.toUtc(now));
        return toBranchView(mapper.findBranchByPublicId(UuidBinary16Codec.encode(publicId)));
    }

    @Transactional
    public KnowledgeDtos.BranchView updateBranch(String branchRef, String branchName, String description,
                                                 Integer siblingOrder) {
        KnowledgeDbRows.BranchDb branch = requireBranch(branchRef);
        String newName = branchName == null ? branch.branchName() : branchName.trim();
        if (newName.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "分支名称不能为空");
        }
        if (!newName.equals(branch.branchName())) {
            KnowledgeDbRows.BranchDb conflict = mapper.findBranchByName(branch.parentBranchId(), newName);
            if (conflict != null && conflict.id() != branch.id()) {
                throw new ConflictException("同级分支名称已存在");
            }
        }
        String newDescription = description == null ? branch.description() : description;
        int newOrder = siblingOrder == null ? branch.siblingOrder() : siblingOrder;
        Instant now = clock.instant();
        mapper.updateBranch(branch.id(), newName, newDescription, newOrder, branch.status(), DbTime.toUtc(now));
        return toBranchView(mapper.findBranchById(branch.id()));
    }

    @Transactional
    public void deleteBranch(String branchRef) {
        KnowledgeDbRows.BranchDb branch = requireBranch(branchRef);
        if (mapper.countChildBranches(branch.id()) > 0 || mapper.countAssignedEntries(branch.id()) > 0) {
            throw new ConflictException("分支下仍存在子分支或条目，不能删除");
        }
        mapper.deleteBranch(branch.id());
    }

    public List<KnowledgeDtos.MarkdownPage> branchPages(String branchRef) {
        KnowledgeDbRows.BranchDb branch = requireBranch(branchRef);
        List<KnowledgeDbRows.EntryDb> entries = assignedEntriesOf(branch.id());
        List<KnowledgeDtos.MarkdownPage> pages = new ArrayList<>();
        for (KnowledgeDbRows.EntryDb entry : entries) {
            pages.add(new KnowledgeDtos.MarkdownPage(UuidBinary16Codec.toCanonicalString(entry.publicId()),
                    entry.title(), renderEntryMarkdown(entry, entries)));
        }
        return pages;
    }

    public KnowledgeDtos.BranchExport exportBranch(String branchRef) {
        KnowledgeDbRows.BranchDb branch = requireBranch(branchRef);
        List<KnowledgeDbRows.EntryDb> entries = assignedEntriesOf(branch.id());
        StringBuilder builder = new StringBuilder();
        builder.append("# ").append(branch.branchName()).append("\n\n");
        builder.append("> 导出快照（只读，不回写系统）\n\n");
        for (KnowledgeDbRows.EntryDb entry : entries) {
            builder.append(renderEntryMarkdown(entry, entries)).append("\n---\n\n");
        }
        String content = builder.toString();
        String checksum = sha256Hex(content.getBytes(StandardCharsets.UTF_8));
        return new KnowledgeDtos.BranchExport(branchRef, branch.branchName(), "markdown", checksum, content,
                clock.instant());
    }

    public KnowledgeDtos.GraphView graph(String branchRef) {
        Long branchId = branchRef == null || branchRef.isBlank() ? null : requireBranch(branchRef).id();
        List<KnowledgeDbRows.EntryDb> assignedEntries = mapper.listEntries().stream()
                .filter(e -> "assigned".equals(e.bufferStatus()) && e.branchId() != null)
                .filter(e -> branchId == null || e.branchId().equals(branchId))
                .sorted(Comparator.comparingLong(KnowledgeDbRows.EntryDb::id))
                .toList();
        List<KnowledgeDtos.GraphNode> nodes = new ArrayList<>();
        Map<Long, String> branchRefs = new LinkedHashMap<>();
        List<Long> includedPointIds = new ArrayList<>();
        Map<Long, String> pointRefs = new LinkedHashMap<>();
        for (KnowledgeDbRows.EntryDb entry : assignedEntries) {
            String branchRefValue = branchRefs.computeIfAbsent(entry.branchId(),
                    id -> UuidBinary16Codec.toCanonicalString(mapper.findBranchById(id).publicId()));
            nodes.add(new KnowledgeDtos.GraphNode("entry", UuidBinary16Codec.toCanonicalString(entry.publicId()),
                    entry.title(), branchRefValue));
            for (KnowledgeDbRows.PointDb point : mapper.listPointsByEntry(entry.id())) {
                includedPointIds.add(point.id());
                pointRefs.put(point.id(), UuidBinary16Codec.toCanonicalString(point.publicId()));
                nodes.add(new KnowledgeDtos.GraphNode("point", pointRefs.get(point.id()), point.title(),
                        branchRefValue));
            }
        }
        boolean truncated = nodes.size() > MAX_GRAPH_NODES;
        List<KnowledgeDtos.GraphNode> limitedNodes = truncated ? nodes.subList(0, MAX_GRAPH_NODES) : nodes;
        List<KnowledgeDtos.GraphEdge> edges = new ArrayList<>();
        for (KnowledgeDbRows.DependencyDb dep : mapper.listDependencies()) {
            if (!includedPointIds.contains(dep.prerequisiteKnowledgePointId())
                    || !includedPointIds.contains(dep.dependentKnowledgePointId())) {
                continue;
            }
            edges.add(new KnowledgeDtos.GraphEdge(UuidBinary16Codec.toCanonicalString(dep.publicId()),
                    pointRefs.get(dep.prerequisiteKnowledgePointId()),
                    pointRefs.get(dep.dependentKnowledgePointId()), dep.dependencyKind(), dep.status(),
                    dep.sourceLayer(), dep.confidence(), dep.rationale(), parseJson(dep.evidenceSnapshot()),
                    DbTime.fromUtc(dep.createdAt()), DbTime.fromUtc(dep.confirmedAt())));
        }
        return new KnowledgeDtos.GraphView(limitedNodes, edges, truncated,
                truncated ? "节点数超过 1000 软上限，请缩小分支范围查看；底层数据未被截断" : null);
    }

    // ---- content units (AC-223/AC-224) ----
    @Transactional
    public KnowledgeDtos.ContentUnitView addContentUnit(String pointRef, String title, String body, String reason) {
        KnowledgeDbRows.PointDb point = requirePoint(pointRef);
        requireText(title, "内容单元标题不能为空");
        requireText(body, "内容单元内容不能为空");
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        int order = mapper.maxUnitOrder(point.id()) + 1;
        UUID unitPublicId = UuidV7.generate(now);
        String bodyJson = json(Map.of("text", body.trim()));
        mapper.insertContentUnit(UuidBinary16Codec.encode(unitPublicId), point.id(), title.trim(), bodyJson, order,
                "confirmed", "{}", nowUtc);
        KnowledgeDbRows.ContentUnitDb unit = mapper.findUnitByPublicId(UuidBinary16Codec.encode(unitPublicId));
        mapper.insertUnitHistory(unit.id(), point.id(), "create", null,
                json(Map.of("title", unit.title(), "body", body.trim(), "candidateStatus", "confirmed")),
                ACTOR_USER, reason == null || reason.isBlank() ? "用户新增内容单元" : reason, nowUtc);
        return new KnowledgeDtos.ContentUnitView(unitPublicId.toString(), pointRef, unit.title(), body, order,
                unit.candidateStatus());
    }

    @Transactional
    public KnowledgeDtos.ContentUnitView editContentUnit(String unitRef, String title, String body, String reason) {
        KnowledgeDbRows.ContentUnitDb unit = requireUnit(unitRef);
        if ((title == null || title.isBlank()) && (body == null || body.isBlank())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "至少提供标题或内容修改");
        }
        Instant now = clock.instant();
        String newTitle = title == null ? unit.title() : title.trim();
        String newBodyText = body == null ? bodyText(unit.body()) : body.trim();
        String before = json(Map.of("title", unit.title(), "body", bodyText(unit.body()),
                "candidateStatus", unit.candidateStatus()));
        mapper.updateUnit(unit.id(), newTitle, json(Map.of("text", newBodyText)), unit.candidateStatus(),
                DbTime.toUtc(now));
        mapper.insertUnitHistory(unit.id(), unit.knowledgePointId(), "edit", before,
                json(Map.of("title", newTitle, "body", newBodyText, "candidateStatus", unit.candidateStatus())),
                ACTOR_USER, reason == null || reason.isBlank() ? "用户编辑内容单元" : reason, DbTime.toUtc(now));
        return new KnowledgeDtos.ContentUnitView(unitRef, uuidStr(unit.knowledgePointId()), newTitle, newBodyText,
                unit.unitOrder(), unit.candidateStatus());
    }

    @Transactional
    public KnowledgeDtos.ContentUnitView decideContentUnit(String unitRef, String decision, String reason) {
        KnowledgeDbRows.ContentUnitDb unit = requireUnit(unitRef);
        String targetStatus;
        String action;
        if ("confirm".equals(decision)) {
            targetStatus = "confirmed";
            action = "confirm";
        } else if ("reject".equals(decision)) {
            targetStatus = "rejected";
            action = "reject";
        } else {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "内容单元裁决必须为 confirm 或 reject");
        }
        if ("candidate".equals(unit.candidateStatus())) {
            Instant now = clock.instant();
            String before = json(Map.of("candidateStatus", unit.candidateStatus()));
            mapper.updateUnit(unit.id(), unit.title(), unit.body(), targetStatus, DbTime.toUtc(now));
            mapper.insertUnitHistory(unit.id(), unit.knowledgePointId(), action, before,
                    json(Map.of("candidateStatus", targetStatus)), ACTOR_USER,
                    reason == null || reason.isBlank() ? "用户裁决内容单元" : reason, DbTime.toUtc(now));
        }
        KnowledgeDbRows.ContentUnitDb updated = mapper.findUnitById(unit.id());
        return new KnowledgeDtos.ContentUnitView(unitRef, uuidStr(updated.knowledgePointId()), updated.title(),
                bodyText(updated.body()), updated.unitOrder(), updated.candidateStatus());
    }

    @Transactional
    public KnowledgeDtos.ContentUnitView deleteContentUnit(String unitRef, String reason) {
        KnowledgeDbRows.ContentUnitDb unit = requireUnit(unitRef);
        Instant now = clock.instant();
        String before = json(Map.of("candidateStatus", unit.candidateStatus(), "title", unit.title()));
        mapper.updateUnit(unit.id(), unit.title(), unit.body(), "rejected", DbTime.toUtc(now));
        mapper.insertUnitHistory(unit.id(), unit.knowledgePointId(), "delete", before,
                json(Map.of("candidateStatus", "rejected")), ACTOR_USER,
                reason == null || reason.isBlank() ? "用户删除内容单元" : reason, DbTime.toUtc(now));
        return new KnowledgeDtos.ContentUnitView(unitRef, uuidStr(unit.knowledgePointId()), unit.title(),
                bodyText(unit.body()), unit.unitOrder(), "rejected");
    }

    @Transactional
    public List<KnowledgeDtos.ContentUnitView> reorderContentUnits(String pointRef, List<String> unitRefs,
                                                                   String reason) {
        KnowledgeDbRows.PointDb point = requirePoint(pointRef);
        List<KnowledgeDbRows.ContentUnitDb> units = mapper.listUnitsByPoint(point.id());
        if (unitRefs == null || unitRefs.size() != units.size()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "排序列表必须包含该知识点的全部内容单元");
        }
        Map<String, KnowledgeDbRows.ContentUnitDb> byRef = new LinkedHashMap<>();
        for (KnowledgeDbRows.ContentUnitDb unit : units) {
            byRef.put(UuidBinary16Codec.toCanonicalString(unit.publicId()), unit);
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        // 两阶段更新避免唯一约束 (point_id, unit_order) 冲突
        int offset = 1000;
        for (int i = 0; i < unitRefs.size(); i++) {
            KnowledgeDbRows.ContentUnitDb unit = byRef.get(unitRefs.get(i));
            if (unit == null) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "排序列表包含非法或重复的内容单元");
            }
            mapper.updateUnitOrder(unit.id(), offset + i, nowUtc);
        }
        List<KnowledgeDtos.ContentUnitView> result = new ArrayList<>();
        for (int i = 0; i < unitRefs.size(); i++) {
            KnowledgeDbRows.ContentUnitDb unit = byRef.get(unitRefs.get(i));
            mapper.updateUnitOrder(unit.id(), i + 1, nowUtc);
            mapper.insertUnitHistory(unit.id(), point.id(), "reorder", json(Map.of("unitOrder", unit.unitOrder())),
                    json(Map.of("unitOrder", i + 1)), ACTOR_USER,
                    reason == null || reason.isBlank() ? "用户调整内容单元顺序" : reason, nowUtc);
            result.add(new KnowledgeDtos.ContentUnitView(unitRefs.get(i), pointRef, unit.title(),
                    bodyText(unit.body()), i + 1, unit.candidateStatus()));
        }
        return result;
    }

    @Transactional
    public KnowledgeDtos.ContentUnitView mergeContentUnits(String sourceUnitRef, String targetUnitRef, String reason) {
        KnowledgeDbRows.ContentUnitDb source = requireUnit(sourceUnitRef);
        KnowledgeDbRows.ContentUnitDb target = requireUnit(targetUnitRef);
        if (source.id() == target.id()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "不能合并到自身");
        }
        if (source.knowledgePointId() != target.knowledgePointId()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "仅支持同一知识点内的内容单元合并");
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        String mergedTitle = target.title() + " / " + source.title();
        String mergedBody = bodyText(target.body()) + "\n" + bodyText(source.body());
        String sourceBefore = json(Map.of("title", source.title(), "body", bodyText(source.body()),
                "candidateStatus", source.candidateStatus()));
        String targetBefore = json(Map.of("title", target.title(), "body", bodyText(target.body()),
                "candidateStatus", target.candidateStatus()));
        mapper.updateUnit(target.id(), mergedTitle, json(Map.of("text", mergedBody)), target.candidateStatus(),
                nowUtc);
        mapper.updateUnit(source.id(), source.title(), source.body(), "rejected", nowUtc);
        mapper.insertUnitHistory(source.id(), source.knowledgePointId(), "merge", sourceBefore,
                json(Map.of("mergedInto", targetUnitRef, "candidateStatus", "rejected")), ACTOR_USER,
                reason == null || reason.isBlank() ? "用户合并内容单元" : reason, nowUtc);
        mapper.insertUnitHistory(target.id(), target.knowledgePointId(), "merge", targetBefore,
                json(Map.of("mergedFrom", sourceUnitRef, "title", mergedTitle, "body", mergedBody)), ACTOR_USER,
                reason == null || reason.isBlank() ? "用户合并内容单元" : reason, nowUtc);
        return new KnowledgeDtos.ContentUnitView(targetUnitRef, uuidStr(target.knowledgePointId()), mergedTitle,
                mergedBody, target.unitOrder(), target.candidateStatus());
    }

    // ---- lifecycle governance (AC-172～AC-177, D-M1-03 方案 1) ----
    @Transactional
    public KnowledgeDtos.LifecycleResult confirmEffective(String pointRef, String reason, Boolean confirmed,
                                                           String actor, String operationSource) {
        requireText(reason, "确认生效原因 reason 不能为空");
        if (!Boolean.TRUE.equals(confirmed)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "知识点确认生效必须经过用户确认");
        }
        KnowledgeDbRows.PointDb point = requirePoint(pointRef);
        mapper.lockPoint(point.id());
        point = mapper.findPointById(point.id());
        if (!"待整理".equals(point.lifecycleStatus()) && !"待确认".equals(point.lifecycleStatus())) {
            throw new ConflictException("仅待整理或待确认知识点可以确认生效，当前状态：" + point.lifecycleStatus());
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        Map<String, Object> before = lifecycleSnapshot(point);
        mapper.updatePointLifecycle(point.id(), "有效", nowUtc);
        KnowledgeDbRows.PointDb updated = mapper.findPointById(point.id());
        Map<String, Object> after = lifecycleSnapshot(updated);
        after.put("reason", reason.trim());
        after.put("operationSource", operationSource);
        String auditRef = writeLifecycleAudit(point.publicId(), actionRef(point.publicId()), actor, "confirm",
                before, after, nowUtc);
        return new KnowledgeDtos.LifecycleResult(pointRef, updated.lifecycleStatus(),
                updated.dependencyReviewStatus(), List.of(), auditRef);
    }

    @Transactional
    public KnowledgeDtos.LifecycleResult archivePoint(String pointRef, String reason, Boolean confirmed,
                                                      String actor, String operationSource) {
        return transitionToInactive(pointRef, "已归档", "archive", reason, confirmed, actor, operationSource);
    }

    @Transactional
    public KnowledgeDtos.LifecycleResult deprecatePoint(String pointRef, String reason, Boolean confirmed,
                                                        String actor, String operationSource) {
        return transitionToInactive(pointRef, "已废弃", "update", reason, confirmed, actor, operationSource);
    }

    private KnowledgeDtos.LifecycleResult transitionToInactive(String pointRef, String targetStatus,
                                                              String actionType, String reason, Boolean confirmed,
                                                              String actor, String operationSource) {
        requireText(reason, "状态变更原因 reason 不能为空");
        if (!Boolean.TRUE.equals(confirmed)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "归档或废弃必须经过用户确认");
        }
        KnowledgeDbRows.PointDb point = requirePoint(pointRef);
        mapper.lockPoint(point.id());
        point = mapper.findPointById(point.id());
        if (!"有效".equals(point.lifecycleStatus())) {
            throw new ConflictException("仅有效状态知识点可以归档或废弃，当前状态：" + point.lifecycleStatus());
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        Map<String, Object> before = lifecycleSnapshot(point);
        mapper.updatePointLifecycle(point.id(), targetStatus, nowUtc);
        List<KnowledgeDbRows.DependencyReviewDb> createdReviews =
                triggerDependencyReviews(point, targetStatus, reason.trim(), nowUtc);
        KnowledgeDbRows.PointDb updated = mapper.findPointById(point.id());
        Map<String, Object> after = lifecycleSnapshot(updated);
        after.put("reason", reason.trim());
        after.put("operationSource", operationSource);
        String auditRef = writeLifecycleAudit(point.publicId(), actionRef(point.publicId()), actor, actionType,
                before, after, nowUtc);
        return new KnowledgeDtos.LifecycleResult(pointRef, updated.lifecycleStatus(),
                updated.dependencyReviewStatus(), toReviewViews(createdReviews), auditRef);
    }

    @Transactional
    public KnowledgeDtos.LifecycleResult restorePoint(String pointRef, String reason, String reviewNote,
                                                      Boolean confirmed, String actor, String operationSource) {
        requireText(reason, "恢复原因 reason 不能为空");
        requireText(reviewNote, "恢复前审核说明 reviewNote 不能为空");
        if (!Boolean.TRUE.equals(confirmed)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "恢复为有效必须经过用户确认");
        }
        KnowledgeDbRows.PointDb point = requirePoint(pointRef);
        mapper.lockPoint(point.id());
        point = mapper.findPointById(point.id());
        if (!"已归档".equals(point.lifecycleStatus()) && !"已废弃".equals(point.lifecycleStatus())) {
            throw new ConflictException("仅已归档或已废弃知识点可以审核恢复，当前状态：" + point.lifecycleStatus());
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        Map<String, Object> before = lifecycleSnapshot(point);
        mapper.updatePointLifecycle(point.id(), "有效", nowUtc);
        KnowledgeDbRows.PointDb updated = mapper.findPointById(point.id());
        Map<String, Object> after = lifecycleSnapshot(updated);
        after.put("reason", reason.trim());
        after.put("reviewNote", reviewNote.trim());
        after.put("operationSource", operationSource);
        after.put("previousLifecycleStatus", point.lifecycleStatus());
        String auditRef = writeLifecycleAudit(point.publicId(), actionRef(point.publicId()), actor, "restore",
                before, after, nowUtc);
        return new KnowledgeDtos.LifecycleResult(pointRef, updated.lifecycleStatus(),
                updated.dependencyReviewStatus(), List.of(), auditRef);
    }

    public List<KnowledgeDtos.LifecycleHistoryEntry> lifecycleHistory(String pointRef) {
        KnowledgeDbRows.PointDb point = requirePoint(pointRef);
        return mapper.listAuditEvents("KnowledgePoint", point.publicId()).stream()
                .map(e -> new KnowledgeDtos.LifecycleHistoryEntry(
                        UuidBinary16Codec.toCanonicalString(e.eventId()), e.actionType(), e.actor(),
                        e.resultStatus(), parseJson(e.beforeSummary()), parseJson(e.afterSummary()),
                        DbTime.fromUtc(e.occurredAt())))
                .toList();
    }

    public List<KnowledgeDtos.DependencyReviewView> listDependencyReviews(String status, String pointRef) {
        Long pointId = null;
        if (pointRef != null && !pointRef.isBlank()) {
            pointId = requirePoint(pointRef).id();
        }
        String filterStatus = status == null || status.isBlank() ? null : status.trim();
        return mapper.listDependencyReviews(filterStatus, pointId).stream().map(this::toReviewView).toList();
    }

    @Transactional
    public KnowledgeDtos.DependencyReviewView decideDependencyReview(String reviewIdText, String decision,
                                                                     String resolution, String reason,
                                                                     String actor, String operationSource) {
        long reviewId;
        try {
            reviewId = Long.parseLong(reviewIdText.trim());
        } catch (RuntimeException ex) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "依赖复核标识不合法");
        }
        requireText(reason, "依赖复核裁决原因 reason 不能为空");
        String targetStatus;
        if ("resolve".equals(decision)) {
            targetStatus = "resolved";
        } else if ("dismiss".equals(decision)) {
            targetStatus = "dismissed";
        } else {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "依赖复核裁决仅允许 resolve 或 dismiss");
        }
        if (mapper.lockDependencyReview(reviewId) == null) {
            throw new ResourceNotFoundException("依赖复核事项不存在");
        }
        KnowledgeDbRows.DependencyReviewDb review = mapper.findDependencyReviewById(reviewId);
        if (!"pending".equals(review.status())) {
            throw new ConflictException("依赖复核事项已处理，不能重复裁决");
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        String resolutionText = resolution == null || resolution.isBlank() ? reason.trim() : resolution.trim();
        if (mapper.updateDependencyReview(reviewId, targetStatus, resolutionText, nowUtc) != 1) {
            throw new ConflictException("依赖复核事项状态已变化");
        }
        KnowledgeDbRows.PointDb point = mapper.findPointById(review.knowledgePointId());
        int pending = mapper.countPendingDependencyReviews(point.id());
        String markerStatus;
        if (pending > 0) {
            markerStatus = "pending";
        } else if (mapper.countDependencyReviewsByStatus(point.id(), "resolved") > 0) {
            markerStatus = "resolved";
        } else {
            markerStatus = "dismissed";
        }
        mapper.updatePointDependencyReviewStatus(point.id(), markerStatus, nowUtc);
        Map<String, Object> before = Map.of("dependencyReviewId", String.valueOf(reviewId),
                "status", "pending", "pointDependencyReviewStatus", point.dependencyReviewStatus() == null ? ""
                        : point.dependencyReviewStatus());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("dependencyReviewId", String.valueOf(reviewId));
        after.put("status", targetStatus);
        after.put("resolution", resolutionText);
        after.put("reason", reason.trim());
        after.put("operationSource", operationSource);
        after.put("pointDependencyReviewStatus", markerStatus);
        writeLifecycleAudit(point.publicId(), actionRef(point.publicId()), actor, "update", before, after, nowUtc);
        return toReviewView(mapper.findDependencyReviewById(reviewId));
    }

    private List<KnowledgeDbRows.DependencyReviewDb> triggerDependencyReviews(KnowledgeDbRows.PointDb point,
                                                                             String targetStatus, String reason,
                                                                             LocalDateTime nowUtc) {
        List<KnowledgeDbRows.DependencyReviewDb> created = new ArrayList<>();
        List<KnowledgeDbRows.DependencyDb> downstream = mapper.listActiveDependenciesByPrerequisite(point.id());
        for (KnowledgeDbRows.DependencyDb dependency : downstream) {
            long dependentPointId = dependency.dependentKnowledgePointId();
            String dependencyRef = UuidBinary16Codec.toCanonicalString(dependency.publicId());
            boolean hasPending = mapper.listDependencyReviews("pending", dependentPointId).stream()
                    .anyMatch(r -> r.impactSnapshot() != null && r.impactSnapshot().contains(dependencyRef));
            if (hasPending) {
                continue;
            }
            Map<String, Object> impact = new LinkedHashMap<>();
            impact.put("dependencyRef", dependencyRef);
            impact.put("prerequisitePointRef", UuidBinary16Codec.toCanonicalString(point.publicId()));
            impact.put("dependentPointRef", pointRefOf(dependentPointId));
            impact.put("dependencyKind", dependency.dependencyKind());
            impact.put("dependencySourceLayer", dependency.sourceLayer());
            impact.put("lifecycleChange", "有效 -> " + targetStatus);
            impact.put("reason", reason);
            impact.put("rule", "下游有效依赖触发依赖待复核；不得静默解除、转移或虚构替代关系");
            String triggerReason = "前置知识点状态变更为" + targetStatus + "，下游有效依赖需复核";
            // dependency_id 可空：结构化引用保存在 impact_snapshot.dependencyRef，避免删除依赖时破坏复核历史
            mapper.insertDependencyReview(dependentPointId, null, triggerReason, json(impact), nowUtc);
            mapper.updatePointDependencyReviewStatus(dependentPointId, "pending", nowUtc);
            KnowledgeDbRows.DependencyReviewDb review =
                    mapper.listDependencyReviews("pending", dependentPointId).stream()
                            .filter(r -> r.impactSnapshot() != null && r.impactSnapshot().contains(dependencyRef))
                            .findFirst().orElse(null);
            if (review != null) {
                created.add(review);
            }
        }
        return created;
    }

    private Map<String, Object> lifecycleSnapshot(KnowledgeDbRows.PointDb point) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("lifecycleStatus", point.lifecycleStatus());
        snapshot.put("dependencyReviewStatus", point.dependencyReviewStatus());
        snapshot.put("title", point.title());
        snapshot.put("entryRef", uuidStr(mapper.findEntryById(point.entryId()).publicId()));
        return snapshot;
    }

    private String actionRef(byte[] publicId) {
        return UuidBinary16Codec.toCanonicalString(UuidV7.generate(clock.instant()));
    }

    private String writeLifecycleAudit(byte[] pointPublicId, String eventIdRef, String actor, String actionType,
                                       Map<String, Object> before, Map<String, Object> after,
                                       LocalDateTime occurredAt) {
        UUID eventId = UUID.fromString(eventIdRef);
        String effectiveActor = actor == null || actor.isBlank() ? ACTOR_USER : actor;
        mapper.insertAuditEvent(UuidBinary16Codec.encode(eventId), effectiveActor, "KnowledgePoint", pointPublicId,
                actionType, occurredAt, json(before), json(after), "succeeded", actionType + ":" + eventIdRef);
        return eventIdRef;
    }

    private KnowledgeDtos.DependencyReviewView toReviewView(KnowledgeDbRows.DependencyReviewDb review) {
        KnowledgeDbRows.PointDb point = mapper.findPointById(review.knowledgePointId());
        String dependencyRef = null;
        if (review.dependencyId() != null) {
            KnowledgeDbRows.DependencyDb dependency = mapper.findDependencyById(review.dependencyId());
            dependencyRef = dependency == null ? null : UuidBinary16Codec.toCanonicalString(dependency.publicId());
        } else if (review.impactSnapshot() != null && !review.impactSnapshot().isBlank()) {
            JsonNode impactNode = parseJson(review.impactSnapshot());
            dependencyRef = impactNode.hasNonNull("dependencyRef") ? impactNode.get("dependencyRef").asText() : null;
        }
        return new KnowledgeDtos.DependencyReviewView(String.valueOf(review.id()), pointRefOf(review.knowledgePointId()),
                dependencyRef, review.triggerReason(), parseJson(review.impactSnapshot()), review.status(),
                review.resolution(), DbTime.fromUtc(review.createdAt()), DbTime.fromUtc(review.resolvedAt()),
                point == null ? null : point.dependencyReviewStatus());
    }

    private List<KnowledgeDtos.DependencyReviewView> toReviewViews(List<KnowledgeDbRows.DependencyReviewDb> reviews) {
        List<KnowledgeDtos.DependencyReviewView> views = new ArrayList<>();
        for (KnowledgeDbRows.DependencyReviewDb review : reviews) {
            views.add(toReviewView(review));
        }
        return views;
    }

    private String pointRefOf(long pointId) {
        KnowledgeDbRows.PointDb point = mapper.findPointById(pointId);
        return point == null ? null : UuidBinary16Codec.toCanonicalString(point.publicId());
    }

    // ---- helpers ----
    private List<KnowledgeDbRows.EntryDb> assignedEntriesOf(long branchId) {
        return mapper.listEntries().stream()
                .filter(e -> "assigned".equals(e.bufferStatus()) && e.branchId() != null && e.branchId().equals(branchId))
                .sorted(Comparator.comparingLong(KnowledgeDbRows.EntryDb::id))
                .toList();
    }

    private String renderEntryMarkdown(KnowledgeDbRows.EntryDb entry, List<KnowledgeDbRows.EntryDb> siblings) {
        StringBuilder builder = new StringBuilder();
        builder.append("## ").append(entry.title()).append("\n\n");
        builder.append("条目标识：`").append(UuidBinary16Codec.toCanonicalString(entry.publicId())).append("`\n\n");
        builder.append("### 关联条目\n\n");
        for (KnowledgeDbRows.EntryDb other : siblings) {
            if (other.id() == entry.id()) {
                continue;
            }
            builder.append("- [").append(other.title()).append("](./")
                    .append(UuidBinary16Codec.toCanonicalString(other.publicId())).append(".md)\n");
        }
        builder.append("\n### 知识点\n\n");
        for (KnowledgeDbRows.PointDb point : mapper.listPointsByEntry(entry.id())) {
            builder.append("#### ").append(point.title()).append("\n\n");
            builder.append(contentText(point.content())).append("\n\n");
            builder.append("返回条目导航：[返回](#top)\n\n");
        }
        return builder.toString();
    }

    private KnowledgeDtos.EntryView toEntryView(KnowledgeDbRows.EntryDb entry) {
        String branchRef = entry.branchId() == null ? null : uuidStr(mapper.findBranchById(entry.branchId()).publicId());
        String branchName = entry.branchId() == null ? null : mapper.findBranchById(entry.branchId()).branchName();
        List<KnowledgeDtos.PointSummary> points = mapper.listPointsByEntry(entry.id()).stream()
                .map(p -> new KnowledgeDtos.PointSummary(UuidBinary16Codec.toCanonicalString(p.publicId()), p.title(),
                        contentText(p.content()), p.lifecycleStatus(), p.knowledgeType(),
                        p.sourceVerificationStatus()))
                .toList();
        return new KnowledgeDtos.EntryView(UuidBinary16Codec.toCanonicalString(entry.publicId()), entry.title(),
                entry.bufferStatus(), branchRef, branchName, entry.branchAssignmentSource(),
                DbTime.fromUtc(entry.bufferEnteredAt()), DbTime.fromUtc(entry.createdAt()), points);
    }

    private KnowledgeDtos.BranchView toBranchView(KnowledgeDbRows.BranchDb branch) {
        String parentRef = branch.parentBranchId() == null ? null
                : uuidStr(mapper.findBranchById(branch.parentBranchId()).publicId());
        return new KnowledgeDtos.BranchView(uuidStr(branch.publicId()), parentRef, branch.branchName(),
                branch.description(), branch.depth(), branch.siblingOrder(), branch.status(),
                DbTime.fromUtc(branch.createdAt()));
    }

    private KnowledgeDbRows.EntryDb requireEntry(String entryRef) {
        KnowledgeDbRows.EntryDb entry = mapper.findEntryByPublicId(parseUuid(entryRef));
        if (entry == null) {
            throw new ResourceNotFoundException("条目不存在");
        }
        return entry;
    }

    public KnowledgeDbRows.PointDb requirePoint(String pointRef) {
        KnowledgeDbRows.PointDb point = mapper.findPointByPublicId(parseUuid(pointRef));
        if (point == null) {
            throw new ResourceNotFoundException("知识点不存在");
        }
        return point;
    }

    private KnowledgeDbRows.BranchDb requireBranch(String branchRef) {
        KnowledgeDbRows.BranchDb branch = mapper.findBranchByPublicId(parseUuid(branchRef));
        if (branch == null) {
            throw new ResourceNotFoundException("分支不存在");
        }
        return branch;
    }

    private KnowledgeDbRows.ContentUnitDb requireUnit(String unitRef) {
        KnowledgeDbRows.ContentUnitDb unit = mapper.findUnitByPublicId(parseUuid(unitRef));
        if (unit == null) {
            throw new ResourceNotFoundException("内容单元不存在");
        }
        return unit;
    }

    private byte[] parseUuid(String value) {
        try {
            return UuidBinary16Codec.encode(UUID.fromString(value));
        } catch (IllegalArgumentException ex) {
            throw new ResourceNotFoundException("资源不存在");
        }
    }

    private String uuidStr(long pointId) {
        KnowledgeDbRows.PointDb point = mapper.findPointById(pointId);
        return point == null ? null : UuidBinary16Codec.toCanonicalString(point.publicId());
    }

    private String uuidStr(byte[] publicId) {
        return UuidBinary16Codec.toCanonicalString(publicId);
    }

    private String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, message);
        }
    }

    public String contentText(String contentJson) {
        JsonNode node = parseJson(contentJson);
        if (node != null && node.hasNonNull("text")) {
            return node.get("text").asText();
        }
        return contentJson;
    }

    private String bodyText(String bodyJson) {
        return contentText(bodyJson);
    }

    public JsonNode parseJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            return null;
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }
}
