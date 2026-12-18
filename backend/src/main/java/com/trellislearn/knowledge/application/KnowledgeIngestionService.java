package com.trellislearn.knowledge.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ConflictException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.common.error.ResourceNotFoundException;
import com.trellislearn.common.id.UuidBinary16Codec;
import com.trellislearn.common.id.UuidV7;
import com.trellislearn.common.time.DbTime;
import com.trellislearn.knowledge.domain.TextFeatureExtractor;
import com.trellislearn.knowledge.infrastructure.KnowledgeDbRows;
import com.trellislearn.knowledge.infrastructure.KnowledgeMapper;
import com.trellislearn.planning.application.PlanningService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
 * L1 分析产物入库（T023）：条目进入缓冲区、知识点/版本/来源链接、候选内容单元、L1 候选依赖（待确认）。
 * 无法提取有效特征时明确返回 unable_to_determine，不生成条目、不进入缓冲区（AC-156/AC-220）。
 */
@Service
public class KnowledgeIngestionService implements ExtractionIngestion {

    /** 重复检测相似度阈值：保守高相似候选，不使用聚类阈值 0.82；精确标题匹配优先。 */
    public static final double DUPLICATE_SIMILARITY_THRESHOLD = 0.92;
    public static final int MAX_DUPLICATE_CANDIDATES = 5;
    private static final java.util.regex.Pattern ENTRY_REF_PATTERN = java.util.regex.Pattern.compile(
            "条目标识\\s*[：:]\\s*`?([0-9a-fA-F-]{36})`?");

    private final KnowledgeMapper mapper;
    private final PlanningService planningService;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    public KnowledgeIngestionService(KnowledgeMapper mapper, PlanningService planningService, Clock clock,
                                     ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.planningService = planningService;
        this.clock = clock;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional
    public IngestOutcome ingest(ExtractionPayload payload) {
        if (payload.points() == null || payload.points().isEmpty()) {
            return new IngestOutcome(false, "模型输出不包含可抽取的知识点", null);
        }
        for (ExtractedPoint point : payload.points()) {
            String combined = (point.title() == null ? "" : point.title()) + " "
                    + (point.content() == null ? "" : point.content());
            if (!TextFeatureExtractor.hasExtractableFeatures(combined)) {
                return new IngestOutcome(false, "无法提取有效特征，判定为无法判定（不生成条目、不进入缓冲区）", null);
            }
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);

        UUID entryPublicId = UuidV7.generate(now);
        mapper.insertEntry(UuidBinary16Codec.encode(entryPublicId), null, null, null,
                payload.entryTitle().trim(), "in_buffer", nowUtc, null, payload.analysisTaskId(), nowUtc);
        KnowledgeDbRows.EntryDb entry = mapper.findEntryByPublicId(UuidBinary16Codec.encode(entryPublicId));
        String entryRef = entryPublicId.toString();

        List<KnowledgeDbRows.PointDb> createdPoints = new java.util.ArrayList<>();
        int unitOrder = 1;
        for (ExtractedPoint point : payload.points()) {
            UUID pointPublicId = UuidV7.generate(now);
            String contentJson = json(Map.of("text", point.content().trim()));
            mapper.insertPoint(UuidBinary16Codec.encode(pointPublicId), entry.id(), point.title().trim(), contentJson,
                    "概念理解型", "待整理", "待核实", nowUtc);
            KnowledgeDbRows.PointDb pointRow = mapper.findPointByPublicId(UuidBinary16Codec.encode(pointPublicId));
            createdPoints.add(pointRow);

            // L1 版本与来源链接（来源待核实；定位暂为 unspecified）
            UUID versionPublicId = UuidV7.generate(now);
            String snapshot = json(Map.of("title", point.title().trim(), "content", point.content().trim(),
                    "entryTitle", payload.entryTitle().trim(), "source", "L1_auto_extraction"));
            mapper.insertVersion(UuidBinary16Codec.encode(versionPublicId), pointRow.id(), 1, snapshot,
                    "L1 自动抽取生成初始版本", payload.analysisTaskId(), nowUtc);
            UUID linkPublicId = UuidV7.generate(now);
            String sourceSnapshot = json(Map.of("originalName", payload.originalName() == null ? "" : payload.originalName(),
                    "analysisTaskId", payload.analysisTaskId(), "source", "L1_auto_extraction"));
            mapper.insertSourceLink(UuidBinary16Codec.encode(linkPublicId), pointRow.id(), payload.originalFileId(),
                    payload.parsingArtifactId(), sourceSnapshot, nowUtc);

            // L1 自动抽取内容单元只能是候选；不得静默修改已确认结构
            if (mapper.countConfirmedUnits(pointRow.id()) == 0) {
                UUID unitPublicId = UuidV7.generate(now);
                String body = json(Map.of("text", point.content().trim()));
                mapper.insertContentUnit(UuidBinary16Codec.encode(unitPublicId), pointRow.id(),
                        point.title().trim() + "（候选内容单元）", body, unitOrder, "candidate", "{}", nowUtc);
                KnowledgeDbRows.ContentUnitDb unit = mapper.findUnitByPublicId(UuidBinary16Codec.encode(unitPublicId));
                mapper.insertUnitHistory(unit.id(), pointRow.id(), "create", null,
                        json(Map.of("title", unit.title(), "candidateStatus", "candidate")), "L1",
                        "L1 自动抽取候选内容单元", nowUtc);
                unitOrder++;
            }
        }

        // L1 候选依赖：同一资料条目内相邻知识点顺序建议，仅进入待确认（不参与学习顺序/解锁/计划约束）
        for (int i = 0; i + 1 < createdPoints.size(); i++) {
            KnowledgeDbRows.PointDb prereq = createdPoints.get(i);
            KnowledgeDbRows.PointDb dep = createdPoints.get(i + 1);
            if (mapper.findDependencyByEndpoints(prereq.id(), dep.id()) != null) {
                continue;
            }
            UUID depPublicId = UuidV7.generate(now);
            String rationale = "同一资料条目内知识点顺序建议（L1 自动抽取候选，须用户确认后生效）";
            String evidence = json(Map.of("type", "same_entry_sequence", "entryRef", entryRef,
                    "analysisTaskId", payload.analysisTaskId()));
            mapper.insertDependency(UuidBinary16Codec.encode(depPublicId), prereq.id(), dep.id(), "L1", "hard",
                    "pending", new java.math.BigDecimal("0.68"), rationale, evidence, null, nowUtc);
            KnowledgeDbRows.DependencyDb dependency = mapper.findDependencyByPublicId(UuidBinary16Codec.encode(depPublicId));
            mapper.insertDependencyHistory(dependency.id(), prereq.publicId(), dep.publicId(), "proposed", null,
                    dependencySnapshot(dependency, prereq, dep), rationale, "L1", nowUtc);
        }
        return new IngestOutcome(true, null, entryRef);
    }

    @Override
    public DuplicateCheck checkDuplicate(ExtractionPayload payload) {
        if (payload == null || payload.points() == null || payload.points().isEmpty()) {
            return new DuplicateCheck(false, List.of());
        }
        String incomingTitle = TextFeatureExtractor.normalize(payload.entryTitle());
        Map<String, Double> incomingTitleFeatures = TextFeatureExtractor.extract(
                payload.entryTitle() == null ? "" : payload.entryTitle());
        StringBuilder incomingBuilder = new StringBuilder();
        for (ExtractedPoint point : payload.points()) {
            incomingBuilder.append(' ').append(point.title() == null ? "" : point.title())
                    .append(' ').append(point.content() == null ? "" : point.content());
        }
        Map<String, Double> incomingFeatures = TextFeatureExtractor.extract(incomingBuilder.toString());
        List<DuplicateCandidate> candidates = new ArrayList<>();
        for (KnowledgeDbRows.EntryDb entry : mapper.listEntries()) {
            List<KnowledgeDbRows.PointDb> activePoints = mapper.listPointsByEntry(entry.id()).stream()
                    .filter(p -> !"已归档".equals(p.lifecycleStatus()) && !"已废弃".equals(p.lifecycleStatus()))
                    .toList();
            String entryTitleNormalized = TextFeatureExtractor.normalize(entry.title());
            boolean titleMatch = !incomingTitle.isEmpty() && incomingTitle.equals(entryTitleNormalized);
            String matchedPointTitle = null;
            StringBuilder existingBuilder = new StringBuilder();
            for (KnowledgeDbRows.PointDb existingPoint : activePoints) {
                existingBuilder.append(' ').append(existingPoint.title() == null ? "" : existingPoint.title())
                        .append(' ').append(contentTextOf(existingPoint.content()));
            }
            Map<String, Double> existingFeatures = TextFeatureExtractor.extract(existingBuilder.toString());
            Double similarity = TextFeatureExtractor.cosine(incomingFeatures, existingFeatures);
            Double titleSimilarity = TextFeatureExtractor.cosine(incomingTitleFeatures,
                    TextFeatureExtractor.extract(entry.title() == null ? "" : entry.title()));
            String matchReason = null;
            if (titleMatch) {
                matchReason = "exact_title";
            } else if (titleSimilarity != null && titleSimilarity >= DUPLICATE_SIMILARITY_THRESHOLD
                    && similarity != null && similarity >= DUPLICATE_SIMILARITY_THRESHOLD) {
                matchReason = "similarity_threshold_" + DUPLICATE_SIMILARITY_THRESHOLD;
            }
            if (matchReason != null) {
                candidates.add(new DuplicateCandidate(UuidBinary16Codec.toCanonicalString(entry.publicId()),
                        entry.title(), matchedPointTitle, similarity == null ? 0.0 : similarity, matchReason));
            }
        }
        candidates.sort(Comparator.comparingInt((DuplicateCandidate c) -> reasonRank(c.matchReason()))
                .thenComparing(Comparator.comparingDouble(DuplicateCandidate::similarity).reversed())
                .thenComparing(DuplicateCandidate::entryRef));
        List<DuplicateCandidate> limited = candidates.size() > MAX_DUPLICATE_CANDIDATES
                ? candidates.subList(0, MAX_DUPLICATE_CANDIDATES) : candidates;
        return new DuplicateCheck(!limited.isEmpty(), limited);
    }

    private int reasonRank(String matchReason) {
        return "exact_title".equals(matchReason) ? 0 : 1;
    }

    @Override
    public ReuploadMatch matchReupload(String fileText, String filename, String sourceFileId, String targetEntryId) {
        if (targetEntryId != null && !targetEntryId.isBlank()) {
            validateEntryTarget(targetEntryId);
            return new ReuploadMatch("matched", targetEntryId, List.of());
        }
        // 1) 导出文件内嵌条目标识（确定性锚点）
        java.util.regex.Matcher matcher = ENTRY_REF_PATTERN.matcher(fileText == null ? "" : fileText);
        if (matcher.find()) {
            String entryRef = matcher.group(1);
            try {
                KnowledgeDbRows.EntryDb entry = mapper.findEntryByPublicId(
                        UuidBinary16Codec.encode(UUID.fromString(entryRef)));
                if (entry != null && entryAvailable(entry)) {
                    return new ReuploadMatch("matched", UuidBinary16Codec.toCanonicalString(entry.publicId()),
                            List.of());
                }
            } catch (IllegalArgumentException ignored) {
                // 非法内嵌标识不作为匹配结果，继续进入候选判断
            }
        }
        // 2) 可靠来源关联：源文件 -> 分析任务 -> 条目
        if (sourceFileId != null && !sourceFileId.isBlank()) {
            try {
                KnowledgeDbRows.EntryDb entry = mapper.findEntryBySourceFilePublicId(
                        UuidBinary16Codec.encode(UUID.fromString(sourceFileId.trim())));
                if (entry != null && entryAvailable(entry)) {
                    return new ReuploadMatch("matched", UuidBinary16Codec.toCanonicalString(entry.publicId()),
                            List.of());
                }
            } catch (IllegalArgumentException ignored) {
                // 来源文件不可解析时继续候选判断
            }
        }
        // 3) 候选列表（保守阈值；不因文件名相同直接覆盖）
        String searchText = (fileText == null ? "" : fileText) + " " + (filename == null ? "" : filename);
        Map<String, Double> incomingFeatures = TextFeatureExtractor.extract(searchText);
        List<DuplicateCandidate> candidates = new ArrayList<>();
        for (KnowledgeDbRows.EntryDb entry : mapper.listEntries()) {
            if (!entryAvailable(entry)) {
                continue;
            }
            List<KnowledgeDbRows.PointDb> activePoints = mapper.listPointsByEntry(entry.id()).stream()
                    .filter(p -> !"已归档".equals(p.lifecycleStatus()) && !"已废弃".equals(p.lifecycleStatus()))
                    .toList();
            StringBuilder existingBuilder = new StringBuilder(entry.title() == null ? "" : entry.title());
            for (KnowledgeDbRows.PointDb point : activePoints) {
                existingBuilder.append(' ').append(point.title() == null ? "" : point.title())
                        .append(' ').append(contentTextOf(point.content()));
            }
            Double similarity = TextFeatureExtractor.cosine(incomingFeatures,
                    TextFeatureExtractor.extract(existingBuilder.toString()));
            String normalizedTitle = TextFeatureExtractor.normalize(entry.title());
            boolean titleClue = !normalizedTitle.isEmpty()
                    && TextFeatureExtractor.normalize(searchText).contains(normalizedTitle);
            if (titleClue || (similarity != null && similarity >= DUPLICATE_SIMILARITY_THRESHOLD)) {
                candidates.add(new DuplicateCandidate(UuidBinary16Codec.toCanonicalString(entry.publicId()),
                        entry.title(), null, similarity == null ? 0.0 : similarity,
                        titleClue ? "title_contains_candidate" : "similarity_threshold_" + DUPLICATE_SIMILARITY_THRESHOLD));
            }
        }
        candidates.sort(Comparator.comparingInt((DuplicateCandidate c) ->
                        "title_contains_candidate".equals(c.matchReason()) ? 0 : 1)
                .thenComparing(Comparator.comparingDouble(DuplicateCandidate::similarity).reversed())
                .thenComparing(DuplicateCandidate::entryRef));
        List<DuplicateCandidate> limited = candidates.size() > MAX_DUPLICATE_CANDIDATES
                ? candidates.subList(0, MAX_DUPLICATE_CANDIDATES) : candidates;
        return new ReuploadMatch(limited.isEmpty() ? "unmatched" : "ambiguous", null, limited);
    }

    private boolean entryAvailable(KnowledgeDbRows.EntryDb entry) {
        List<KnowledgeDbRows.PointDb> points = mapper.listPointsByEntry(entry.id());
        return points.isEmpty() || points.stream().anyMatch(p ->
                !"已归档".equals(p.lifecycleStatus()) && !"已废弃".equals(p.lifecycleStatus()));
    }

    @Override
    @Transactional
    public IngestOutcome merge(ExtractionPayload payload, String targetEntryRef, String reason) {
        return mergeInternal(payload, targetEntryRef, reason, false);
    }

    @Override
    @Transactional
    public IngestOutcome applyReupload(ExtractionPayload payload, String targetEntryRef, String reason) {
        return mergeInternal(payload, targetEntryRef, reason, true);
    }

    private IngestOutcome mergeInternal(ExtractionPayload payload, String targetEntryRef, String reason,
                                        boolean reupload) {
        if (payload == null || payload.points() == null || payload.points().isEmpty()) {
            return new IngestOutcome(false, "模型输出不包含可抽取的知识点", null);
        }
        for (ExtractedPoint point : payload.points()) {
            String combined = (point.title() == null ? "" : point.title()) + " "
                    + (point.content() == null ? "" : point.content());
            if (!TextFeatureExtractor.hasExtractableFeatures(combined)) {
                return new IngestOutcome(false, "无法提取有效特征，判定为无法判定（不更新知识）", null);
            }
        }
        KnowledgeDbRows.EntryDb entry = requireEntry(targetEntryRef);
        List<KnowledgeDbRows.PointDb> existingPoints = mapper.listPointsByEntry(entry.id());
        if (!existingPoints.isEmpty() && existingPoints.stream().allMatch(p ->
                "已归档".equals(p.lifecycleStatus()) || "已废弃".equals(p.lifecycleStatus()))) {
            throw new ConflictException("目标条目不可用：全部知识点已归档或已废弃");
        }
        Map<String, KnowledgeDbRows.PointDb> byTitle = new LinkedHashMap<>();
        for (KnowledgeDbRows.PointDb point : existingPoints) {
            byTitle.putIfAbsent(TextFeatureExtractor.normalize(point.title()), point);
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        List<KnowledgeDbRows.PointDb> orderedPoints = new ArrayList<>();
        List<String> updatedRefs = new ArrayList<>();
        List<String> createdRefs = new ArrayList<>();
        String sourceTag = reupload ? "reupload" : "duplicate_merge";
        for (ExtractedPoint extracted : payload.points()) {
            String title = extracted.title().trim();
            String content = extracted.content().trim();
            String contentJson = json(Map.of("text", content));
            KnowledgeDbRows.PointDb matched = byTitle.get(TextFeatureExtractor.normalize(title));
            if (matched != null) {
                mapper.updatePointContent(matched.id(), contentJson, nowUtc);
                KnowledgeDbRows.PointDb updated = mapper.findPointById(matched.id());
                int versionNumber = mapper.maxVersion(updated.id()) + 1;
                UUID versionPublicId = UuidV7.generate(now);
                String snapshot = json(Map.of("title", title, "content", content,
                        "entryTitle", payload.entryTitle().trim(), "source", sourceTag,
                        "analysisTaskId", payload.analysisTaskId()));
                mapper.insertVersion(UuidBinary16Codec.encode(versionPublicId), updated.id(), versionNumber, snapshot,
                        reupload ? "重新上传修正生成新版本（旧版本保留）" : "重复内容合并生成新版本（旧版本保留）",
                        payload.analysisTaskId(), nowUtc);
                appendSourceLink(updated, payload, sourceTag, now, nowUtc);
                orderedPoints.add(updated);
                updatedRefs.add(UuidBinary16Codec.toCanonicalString(updated.publicId()));
            } else {
                UUID pointPublicId = UuidV7.generate(now);
                mapper.insertPoint(UuidBinary16Codec.encode(pointPublicId), entry.id(), title, contentJson,
                        "概念理解型", "待整理", "待核实", nowUtc);
                KnowledgeDbRows.PointDb created = mapper.findPointByPublicId(UuidBinary16Codec.encode(pointPublicId));
                UUID versionPublicId = UuidV7.generate(now);
                String snapshot = json(Map.of("title", title, "content", content,
                        "entryTitle", payload.entryTitle().trim(), "source", sourceTag,
                        "analysisTaskId", payload.analysisTaskId()));
                mapper.insertVersion(UuidBinary16Codec.encode(versionPublicId), created.id(), 1, snapshot,
                        reupload ? "重新上传分析新增知识点初始版本" : "合并分析新增知识点初始版本",
                        payload.analysisTaskId(), nowUtc);
                appendSourceLink(created, payload, sourceTag, now, nowUtc);
                if (mapper.countConfirmedUnits(created.id()) == 0) {
                    UUID unitPublicId = UuidV7.generate(now);
                    mapper.insertContentUnit(UuidBinary16Codec.encode(unitPublicId), created.id(),
                            title + "（候选内容单元）", json(Map.of("text", content)), 1, "candidate", "{}", nowUtc);
                    KnowledgeDbRows.ContentUnitDb unit =
                            mapper.findUnitByPublicId(UuidBinary16Codec.encode(unitPublicId));
                    mapper.insertUnitHistory(unit.id(), created.id(), "create", null,
                            json(Map.of("title", unit.title(), "candidateStatus", "candidate")), "L1",
                            "分析新增候选内容单元", nowUtc);
                }
                orderedPoints.add(created);
                createdRefs.add(UuidBinary16Codec.toCanonicalString(created.publicId()));
            }
        }
        // 新增抽取关系仍只进入待确认，不自动生效
        for (int i = 0; i + 1 < orderedPoints.size(); i++) {
            KnowledgeDbRows.PointDb prereq = orderedPoints.get(i);
            KnowledgeDbRows.PointDb dep = orderedPoints.get(i + 1);
            if (prereq.id() == dep.id() || mapper.findDependencyByEndpoints(prereq.id(), dep.id()) != null) {
                continue;
            }
            UUID depPublicId = UuidV7.generate(now);
            String rationale = reupload
                    ? "重新上传分析产生的知识点顺序建议（待确认，不自动生效）"
                    : "合并分析产生的知识点顺序建议（待确认，不自动生效）";
            String evidence = json(Map.of("type", "reupload_or_merge_sequence", "analysisTaskId",
                    payload.analysisTaskId()));
            mapper.insertDependency(UuidBinary16Codec.encode(depPublicId), prereq.id(), dep.id(), "L1", "hard",
                    "pending", new java.math.BigDecimal("0.68"), rationale, evidence, null, nowUtc);
            KnowledgeDbRows.DependencyDb dependency =
                    mapper.findDependencyByPublicId(UuidBinary16Codec.encode(depPublicId));
            mapper.insertDependencyHistory(dependency.id(), prereq.publicId(), dep.publicId(), "proposed", null,
                    dependencySnapshot(dependency, prereq, dep), rationale, "L1", nowUtc);
        }
        // 审计记录（使用既有 AuditEvent 与既有 action_type=update，不新增受控动作值）
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("decision", sourceTag);
        after.put("reason", reason == null ? "" : reason);
        after.put("targetEntryRef", targetEntryRef);
        after.put("analysisTaskId", payload.analysisTaskId());
        after.put("updatedPointRefs", updatedRefs);
        after.put("createdPointRefs", createdRefs);
        mapper.insertAuditEvent(UuidBinary16Codec.encode(UuidV7.generate(now)),
                "owner", "KnowledgeEntry", entry.publicId(), "update", nowUtc, null, json(after),
                "succeeded", sourceTag + ":" + payload.analysisTaskId());
        if (reupload) {
            List<String> affected = new ArrayList<>(updatedRefs);
            affected.addAll(createdRefs);
            planningService.createDependencyImpactProposal(affected,
                    reason == null || reason.isBlank() ? "重新上传修正影响学习计划" : reason,
                    "reupload:" + payload.analysisTaskId());
        }
        return new IngestOutcome(true, null, UuidBinary16Codec.toCanonicalString(entry.publicId()));
    }

    private void appendSourceLink(KnowledgeDbRows.PointDb point, ExtractionPayload payload, String sourceTag,
                                  Instant now, LocalDateTime nowUtc) {
        UUID linkPublicId = UuidV7.generate(now);
        String sourceSnapshot = json(Map.of("originalName", payload.originalName() == null ? "" : payload.originalName(),
                "analysisTaskId", payload.analysisTaskId(), "source", sourceTag));
        mapper.insertSourceLink(UuidBinary16Codec.encode(linkPublicId), point.id(), payload.originalFileId(),
                payload.parsingArtifactId(), sourceSnapshot, nowUtc);
    }

    @Override
    public void validateEntryTarget(String entryRef) {
        KnowledgeDbRows.EntryDb entry = requireEntry(entryRef);
        List<KnowledgeDbRows.PointDb> points = mapper.listPointsByEntry(entry.id());
        if (!points.isEmpty() && points.stream().allMatch(p ->
                "已归档".equals(p.lifecycleStatus()) || "已废弃".equals(p.lifecycleStatus()))) {
            throw new ConflictException("目标条目不可用：全部知识点已归档或已废弃");
        }
    }

    private KnowledgeDbRows.EntryDb requireEntry(String entryRef) {
        if (entryRef == null || entryRef.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "目标条目不能为空");
        }
        try {
            KnowledgeDbRows.EntryDb entry = mapper.findEntryByPublicId(
                    UuidBinary16Codec.encode(UUID.fromString(entryRef.trim())));
            if (entry == null) {
                throw new ResourceNotFoundException("目标条目不存在");
            }
            return entry;
        } catch (IllegalArgumentException ex) {
            throw new ResourceNotFoundException("目标条目不存在");
        }
    }

    private String contentTextOf(String contentJson) {
        if (contentJson == null) {
            return "";
        }
        try {
            var node = objectMapper.readTree(contentJson);
            return node.hasNonNull("text") ? node.get("text").asText() : contentJson;
        } catch (Exception ex) {
            return contentJson;
        }
    }

    private String dependencySnapshot(KnowledgeDbRows.DependencyDb dependency, KnowledgeDbRows.PointDb prereq,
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
        return json(snapshot);
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }
}
