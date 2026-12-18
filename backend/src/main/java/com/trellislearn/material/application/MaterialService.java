package com.trellislearn.material.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.ai.application.AiProperties;
import com.trellislearn.ai.application.ModelGateway;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ConflictException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.common.error.ResourceNotFoundException;
import com.trellislearn.common.id.UuidBinary16Codec;
import com.trellislearn.common.id.UuidV7;
import com.trellislearn.common.time.DbTime;
import com.trellislearn.knowledge.application.ExtractionIngestion;
import com.trellislearn.material.domain.ExtractionResultParser;
import com.trellislearn.material.domain.UploadedFileValidator;
import com.trellislearn.material.infrastructure.MaterialDbRows;
import com.trellislearn.material.infrastructure.MaterialMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 资料上传、异步分析任务与查询（T019 / REQ-01/02/90～93 / plan 5.3）。
 */
@Service
public class MaterialService {

    public static final String TASK_PENDING = "待执行";
    public static final String TASK_RUNNING = "执行中";
    public static final String TASK_COMPLETED = "已完成";
    public static final String TASK_PARTIAL = "部分完成";
    public static final String TASK_FAILED = "失败";
    public static final String TASK_CANCELLED = "已取消";
    public static final String BUSINESS_OBJECT_TYPE = "analysis_task";
    public static final String STAGE_DUPLICATE_PENDING = "duplicate_decision_pending";
    public static final String STAGE_REUPLOAD_AWAITING_TARGET = "reupload_awaiting_target";

    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("^[A-Za-z0-9_-]{1,100}$");

    private final MaterialMapper mapper;
    private final FileStorage fileStorage;
    private final MaterialProperties properties;
    private final AiProperties aiProperties;
    private final ModelGateway gateway;
    private final ExtractionIngestion extractionIngestion;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    public MaterialService(MaterialMapper mapper, FileStorage fileStorage, MaterialProperties properties,
                           AiProperties aiProperties, ModelGateway gateway, ExtractionIngestion extractionIngestion,
                           Clock clock, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.fileStorage = fileStorage;
        this.properties = properties;
        this.aiProperties = aiProperties;
        this.gateway = gateway;
        this.extractionIngestion = extractionIngestion;
        this.clock = clock;
        this.objectMapper = objectMapper;
    }

    public record IncomingFile(String filename, String contentType, byte[] content) {
    }

    @Transactional
    public MaterialModels.UploadResult upload(List<IncomingFile> incomingFiles, String instruction,
                                              String idempotencyHeader) {
        MaterialProperties.Upload upload = properties.upload();
        if (incomingFiles == null || incomingFiles.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "请选择要上传的文件");
        }
        if (incomingFiles.size() > upload.maxFilesPerRequest()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "单次最多上传 " + upload.maxFilesPerRequest() + " 个文件");
        }
        String customInstruction = instruction == null || instruction.isBlank() ? null : instruction.trim();
        String effectiveInstruction = customInstruction == null ? upload.defaultInstruction() : customInstruction;

        List<UploadedFileValidator.ValidatedFile> validated = new ArrayList<>();
        for (IncomingFile file : incomingFiles) {
            byte[] content = file.content() == null ? new byte[0] : file.content();
            validated.add(UploadedFileValidator.validate(file.filename(), file.contentType(), content,
                    upload.maxPngBytes(), upload.maxMdBytes(), upload.maxPngPixels()));
        }

        String baseKey = normalizeIdempotencyKey(idempotencyHeader);
        if (baseKey != null) {
            List<MaterialDbRows.AnalysisTaskDb> existing = mapper.findTasksByKeyPrefix(baseKey + ":");
            if (!existing.isEmpty()) {
                return buildUploadResult(existing, true);
            }
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        String keyBase = baseKey == null ? UuidV7.generate(now).toString() : baseKey;

        List<MaterialDbRows.AnalysisTaskDb> createdTasks = new ArrayList<>();
        for (int index = 0; index < validated.size(); index++) {
            UploadedFileValidator.ValidatedFile file = validated.get(index);
            UUID filePublicId = UuidV7.generate(now);
            String storagePath = fileStorage.store("originals", filePublicId + file.extension(), file.content());
            byte[] checksum = HexFormat.of().parseHex(file.checksumSha256());
            mapper.insertOriginalFile(UuidBinary16Codec.encode(filePublicId), file.originalName(), storagePath,
                    file.mimeType(), file.content().length, checksum, "stored", nowUtc);
            MaterialDbRows.OriginalFileDb fileRow = mapper.findFileByPublicId(UuidBinary16Codec.encode(filePublicId));

            UUID taskPublicId = UuidV7.generate(now);
            String taskKey = keyBase + ":" + index;
            mapper.insertAnalysisTask(UuidBinary16Codec.encode(taskPublicId), fileRow.id(), customInstruction,
                    effectiveInstruction, TASK_PENDING, "queued", null, taskKey, nowUtc);
            MaterialDbRows.AnalysisTaskDb taskRow = mapper.findTaskByKey(taskKey);
            mapper.insertTaskHistory(taskRow.id(), null, TASK_PENDING, "queued", null, nowUtc);
            createdTasks.add(taskRow);
        }
        return buildUploadResult(createdTasks, false);
    }

    public List<MaterialModels.FileDetail> listFiles(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        return mapper.listFiles(safeSize, safePage * safeSize).stream().map(this::toFileDetail).toList();
    }

    public MaterialModels.FileDetail getFile(String filePublicId) {
        MaterialDbRows.OriginalFileDb file = mapper.findFileByPublicId(parseUuid(filePublicId));
        if (file == null) {
            throw new ResourceNotFoundException("资料文件不存在");
        }
        return toFileDetail(file);
    }

    public MaterialModels.TaskDetail getTask(String taskPublicId) {
        MaterialDbRows.AnalysisTaskDb task = requireTask(taskPublicId);
        MaterialDbRows.OriginalFileDb file = mapper.findFileById(task.originalFileId());
        ModelGateway.AiBusinessTaskInfo aiTask = gateway.findBusinessTask(BUSINESS_OBJECT_TYPE, task.id())
                .orElse(null);
        List<MaterialModels.ArtifactItem> artifacts = mapper.listArtifactsByTask(task.id()).stream()
                .map(a -> new MaterialModels.ArtifactItem(UuidBinary16Codec.toCanonicalString(a.publicId()),
                        a.versionNumber(), a.artifactFormat(), a.processingStatus(), DbTime.fromUtc(a.createdAt())))
                .toList();
        com.fasterxml.jackson.databind.JsonNode duplicateDetail = null;
        if ("duplicate_decision_pending".equals(task.processingStage())) {
            MaterialDbRows.TaskHistoryDb history =
                    mapper.findLatestTaskHistoryByStage(task.id(), "duplicate_decision_pending");
            if (history != null && history.detail() != null && !history.detail().isBlank()) {
                try {
                    duplicateDetail = objectMapper.readTree(history.detail());
                } catch (Exception ex) {
                    duplicateDetail = null;
                }
            }
        }
        return new MaterialModels.TaskDetail(UuidBinary16Codec.toCanonicalString(task.publicId()),
                file == null ? null : UuidBinary16Codec.toCanonicalString(file.publicId()),
                file == null ? null : file.originalName(), file == null ? null : file.mimeType(),
                task.taskStatus(), task.processingStage(), task.failureCategory(), task.failureReason(),
                task.userInstruction(), task.effectiveInstructionSnapshot(), DbTime.fromUtc(task.createdAt()),
                DbTime.fromUtc(task.startedAt()), DbTime.fromUtc(task.completedAt()), aiTask, artifacts,
                duplicateDetail);
    }

    @Transactional
    public MaterialModels.RetryResult retryTask(String taskPublicId, String reason) {
        MaterialDbRows.AnalysisTaskDb task = requireTask(taskPublicId);
        return retryInternal(task, reason);
    }

    @Transactional
    public MaterialModels.RetryResult retryByTaskDbId(long taskDbId, String reason) {
        MaterialDbRows.AnalysisTaskDb task = mapper.findTaskById(taskDbId);
        if (task == null) {
            throw new ResourceNotFoundException("分析任务不存在");
        }
        return retryInternal(task, reason);
    }

    private MaterialModels.RetryResult retryInternal(MaterialDbRows.AnalysisTaskDb task, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "重试原因不能为空");
        }
        if (!TASK_FAILED.equals(task.taskStatus())) {
            throw new ConflictException("仅失败的分析任务可以重试");
        }
        MaterialDbRows.OriginalFileDb file = mapper.findFileById(task.originalFileId());
        if (file == null || file.deletedAt() != null) {
            throw new ConflictException("原始文件已删除，无法重新分析");
        }
        byte[] content = fileStorage.read(file.storagePath());
        int maxOutput = aiProperties.defaultMaxOutputTokens() > 0 ? aiProperties.defaultMaxOutputTokens() : 1024;
        AnalysisPromptFactory promptFactory = new AnalysisPromptFactory(properties);
        AnalysisPromptFactory.AnalysisPrompt analysisPrompt = promptFactory.build(task, file, content, maxOutput);
        String latestRequestId = gateway.findLatestRequestId(BUSINESS_OBJECT_TYPE, task.id()).orElse(null);
        ModelGateway.PreparedInvocation prepared = gateway.prepare(new ModelGateway.PrepareRequest(
                BUSINESS_OBJECT_TYPE, task.id(), task.idempotencyKey(), "analysis", analysisPrompt.purposeCode(),
                ModelGateway.estimateInputTokens(analysisPrompt.prompt()), maxOutput, latestRequestId));
        Instant now = clock.instant();
        int updated = mapper.resetTaskForRetry(task.id());
        if (updated == 0) {
            throw new ConflictException("任务状态已变化，无法重试");
        }
        mapper.insertTaskHistory(task.id(), TASK_FAILED, TASK_PENDING, "retry_queued",
                detail(Map.of("reason", reason, "requestId", prepared.requestId(),
                        "retryOfRequestId", latestRequestId == null ? "" : latestRequestId)),
                DbTime.toUtc(now));
        return new MaterialModels.RetryResult(UuidBinary16Codec.toCanonicalString(task.publicId()),
                UuidBinary16Codec.toCanonicalString(file.publicId()), TASK_PENDING, "retry_queued",
                prepared.taskRef(), prepared.requestId(), latestRequestId);
    }

    @Transactional
    public MaterialModels.TaskDetail cancelTask(String taskPublicId) {
        MaterialDbRows.AnalysisTaskDb task = requireTask(taskPublicId);
        if (!TASK_PENDING.equals(task.taskStatus())) {
            throw new ConflictException("仅待执行任务可以取消");
        }
        Instant now = clock.instant();
        int updated = mapper.cancelTask(task.id(), DbTime.toUtc(now));
        if (updated == 0) {
            throw new ConflictException("任务状态已变化，无法取消");
        }
        mapper.insertTaskHistory(task.id(), TASK_PENDING, TASK_CANCELLED, "cancelled", null, DbTime.toUtc(now));
        return getTask(taskPublicId);
    }

    // ==================== AC-04 重复上传三选项裁决 ====================
    @Transactional
    public MaterialModels.DuplicateDecisionResult decideDuplicateDecision(String taskPublicId, String decision,
                                                                          String targetEntryRef, String reason) {
        MaterialDbRows.AnalysisTaskDb task = mapper.findTaskByPublicIdForUpdate(parseUuid(taskPublicId));
        if (task == null) {
            throw new ResourceNotFoundException("分析任务不存在");
        }
        String normalized = decision == null ? "" : decision.trim().toLowerCase();
        if (!Set.of("merge", "new", "cancel").contains(normalized)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "重复内容裁决必须为 merge、new 或 cancel");
        }
        String target = targetEntryRef == null || targetEntryRef.isBlank() ? null : targetEntryRef.trim();
        if ("merge".equals(normalized) && target == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "合并到已有条目必须指定目标条目");
        }
        String reasonText = reason == null || reason.isBlank() ? "重复内容裁决：" + normalized : reason.trim();
        MaterialDbRows.TaskHistoryDb prior = mapper.findLatestDuplicateDecisionHistory(task.id());
        if (prior != null) {
            JsonNode priorDetail = parseDetail(prior.detail());
            String priorDecision = priorDetail.path("decision").asText(null);
            String priorTarget = priorDetail.hasNonNull("targetEntryRef")
                    ? priorDetail.get("targetEntryRef").asText() : null;
            if (normalized.equals(priorDecision) && Objects.equals(target, priorTarget)) {
                return new MaterialModels.DuplicateDecisionResult(
                        UuidBinary16Codec.toCanonicalString(task.publicId()), normalized, priorTarget,
                        priorDetail.path("entryRef").asText(null), task.taskStatus(), task.processingStage(), true,
                        "幂等重放：重复裁决未重复产生知识变更");
            }
            throw new ConflictException("该分析任务已完成重复内容裁决，不同裁决冲突");
        }
        if (!STAGE_DUPLICATE_PENDING.equals(task.processingStage())
                || !TASK_PARTIAL.equals(task.taskStatus())) {
            throw new ConflictException("任务不处于待重复内容裁决状态");
        }
        MaterialDbRows.OriginalFileDb file = mapper.findFileById(task.originalFileId());
        if (file == null || file.deletedAt() != null) {
            throw new ConflictException("原始文件不存在或已删除");
        }
        List<MaterialDbRows.ParsingArtifactDb> artifacts = mapper.listArtifactsByTask(task.id());
        if (artifacts.isEmpty()) {
            throw new ConflictException("分析产物不存在，无法执行重复内容裁决");
        }
        MaterialDbRows.ParsingArtifactDb artifact = artifacts.get(artifacts.size() - 1);
        ExtractionResultParser.ExtractedEntry extracted;
        try {
            byte[] artifactBytes = fileStorage.read(artifact.storagePath());
            extracted = ExtractionResultParser.parse(new String(artifactBytes, StandardCharsets.UTF_8), objectMapper);
        } catch (RuntimeException ex) {
            throw new ConflictException("分析产物无法解析，无法执行重复内容裁决");
        }
        List<ExtractionIngestion.ExtractedPoint> points = extracted.points().stream()
                .map(p -> new ExtractionIngestion.ExtractedPoint(p.title(), p.content()))
                .toList();
        ExtractionIngestion.ExtractionPayload payload = new ExtractionIngestion.ExtractionPayload(task.id(),
                file.id(), artifact.id(), file.originalName(), extracted.entryTitle(), points);
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        String taskRef = UuidBinary16Codec.toCanonicalString(task.publicId());
        if ("cancel".equals(normalized)) {
            mapper.finishTask(task.id(), TASK_CANCELLED, "cancelled", null, null, nowUtc);
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("decision", normalized);
            detail.put("reason", reasonText);
            mapper.insertTaskHistory(task.id(), TASK_PARTIAL, TASK_CANCELLED, "duplicate_decision_cancel",
                    toJson(detail), nowUtc);
            return new MaterialModels.DuplicateDecisionResult(taskRef, normalized, null, null, TASK_CANCELLED,
                    "cancelled", false, "已取消：未创建或修改任何知识数据");
        }
        String entryRef;
        if ("merge".equals(normalized)) {
            extractionIngestion.validateEntryTarget(target);
            ExtractionIngestion.IngestOutcome outcome = extractionIngestion.merge(payload, target, reasonText);
            if (!outcome.accepted()) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        outcome.reason() == null ? "合并失败" : outcome.reason());
            }
            entryRef = outcome.entryRef();
        } else {
            ExtractionIngestion.IngestOutcome outcome = extractionIngestion.ingest(payload);
            if (!outcome.accepted()) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        outcome.reason() == null ? "仍作为新条目失败" : outcome.reason());
            }
            entryRef = outcome.entryRef();
        }
        mapper.finishTask(task.id(), TASK_COMPLETED, "completed", null, null, nowUtc);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("decision", normalized);
        if (target != null) {
            detail.put("targetEntryRef", target);
        }
        detail.put("entryRef", entryRef == null ? "" : entryRef);
        detail.put("reason", reasonText);
        mapper.insertTaskHistory(task.id(), TASK_PARTIAL, TASK_COMPLETED, "duplicate_decision_" + normalized,
                toJson(detail), nowUtc);
        String message = "merge".equals(normalized) ? "已合并到已有条目并保留版本历史"
                : "已仍作为新条目进入缓冲区";
        return new MaterialModels.DuplicateDecisionResult(taskRef, normalized, target, entryRef, TASK_COMPLETED,
                "completed", false, message);
    }

    // ==================== AC-25 导出后外部修改重新上传 ====================
    @Transactional
    public MaterialModels.ReuploadResponse createReupload(List<IncomingFile> incomingFiles, String instruction,
                                                         String idempotencyHeader, String sourceFileId,
                                                         String targetEntryId) {
        MaterialProperties.Upload upload = properties.upload();
        if (incomingFiles == null || incomingFiles.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "请选择要重新上传的文件");
        }
        if (incomingFiles.size() > 1) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "重新上传每次仅接受一个文件");
        }
        IncomingFile fileInput = incomingFiles.get(0);
        byte[] content = fileInput.content() == null ? new byte[0] : fileInput.content();
        UploadedFileValidator.ValidatedFile validated = UploadedFileValidator.validate(fileInput.filename(),
                fileInput.contentType(), content, upload.maxPngBytes(), upload.maxMdBytes(), upload.maxPngPixels());
        String customInstruction = instruction == null || instruction.isBlank() ? null : instruction.trim();
        String effectiveInstruction = customInstruction == null ? upload.defaultInstruction() : customInstruction;
        String baseKey = normalizeIdempotencyKey(idempotencyHeader);
        String taskKey;
        if (baseKey != null) {
            taskKey = "reupload:" + baseKey;
            MaterialDbRows.AnalysisTaskDb existing = mapper.findTaskByKey(taskKey);
            if (existing != null) {
                MaterialDbRows.TaskHistoryDb history = mapper.findLatestReuploadHistory(existing.id());
                if (history != null) {
                    return buildReuploadResponse(existing, parseDetail(history.detail()));
                }
            }
        } else {
            taskKey = "reupload:" + UuidV7.generate(clock.instant());
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        String fileText = "text/markdown".equalsIgnoreCase(fileInput.contentType())
                || (fileInput.filename() != null && fileInput.filename().toLowerCase().endsWith(".md"))
                ? new String(content, StandardCharsets.UTF_8) : "";
        ExtractionIngestion.ReuploadMatch match = extractionIngestion.matchReupload(fileText,
                validated.originalName(), sourceFileId, targetEntryId);
        boolean requiresSelection = match.matchedEntryRef() == null;
        String taskStatus = requiresSelection ? TASK_PARTIAL : TASK_PENDING;
        String stage = requiresSelection ? STAGE_REUPLOAD_AWAITING_TARGET : "queued";
        UUID filePublicId = UuidV7.generate(now);
        String storagePath = fileStorage.store("originals", filePublicId + validated.extension(), content);
        byte[] checksum = HexFormat.of().parseHex(validated.checksumSha256());
        mapper.insertOriginalFile(UuidBinary16Codec.encode(filePublicId), validated.originalName(), storagePath,
                validated.mimeType(), content.length, checksum, "stored", nowUtc);
        MaterialDbRows.OriginalFileDb fileRow = mapper.findFileByPublicId(UuidBinary16Codec.encode(filePublicId));
        UUID taskPublicId = UuidV7.generate(now);
        mapper.insertAnalysisTask(UuidBinary16Codec.encode(taskPublicId), fileRow.id(), customInstruction,
                effectiveInstruction, taskStatus, stage, null, taskKey, nowUtc);
        MaterialDbRows.AnalysisTaskDb task = mapper.findTaskByKey(taskKey);
        String taskRef = taskPublicId.toString();
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("reuploadId", taskRef);
        detail.put("matchStatus", match.matchStatus());
        detail.put("matchedEntryRef", match.matchedEntryRef());
        detail.put("targetEntryRef", match.matchedEntryRef());
        detail.put("candidateEntries", candidateMaps(match.candidateEntries()));
        detail.put("requiresTargetSelection", requiresSelection);
        detail.put("sourceFileId", sourceFileId);
        detail.put("targetEntryId", targetEntryId);
        detail.put("originalName", validated.originalName());
        mapper.insertTaskHistory(task.id(), null, taskStatus, "reupload_created", toJson(detail), nowUtc);
        return buildReuploadResponse(task, parseDetail(toJson(detail)));
    }

    @Transactional
    public MaterialModels.ReuploadResponse selectReuploadTarget(String reuploadId, String targetEntryRef,
                                                                String reason) {
        if (targetEntryRef == null || targetEntryRef.isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "必须选择目标条目");
        }
        String target = targetEntryRef.trim();
        MaterialDbRows.AnalysisTaskDb task = mapper.findTaskByPublicIdForUpdate(parseUuid(reuploadId));
        if (task == null) {
            throw new ResourceNotFoundException("重新上传任务不存在");
        }
        MaterialDbRows.TaskHistoryDb history = mapper.findLatestReuploadHistory(task.id());
        if (history == null) {
            throw new ConflictException("任务不是重新上传任务");
        }
        JsonNode detail = parseDetail(history.detail());
        String existingTarget = detail.hasNonNull("targetEntryRef")
                ? detail.get("targetEntryRef").asText() : detail.hasNonNull("matchedEntryRef")
                ? detail.get("matchedEntryRef").asText() : null;
        if (existingTarget != null && !existingTarget.isBlank()) {
            if (target.equals(existingTarget)) {
                return buildReuploadResponse(task, detail);
            }
            throw new ConflictException("重新上传已绑定其他目标条目，不得改写");
        }
        if (!STAGE_REUPLOAD_AWAITING_TARGET.equals(task.processingStage())
                || !TASK_PARTIAL.equals(task.taskStatus())) {
            throw new ConflictException("重新上传当前不处于等待目标选择状态");
        }
        extractionIngestion.validateEntryTarget(target);
        if (mapper.queueReuploadTask(task.id()) != 1) {
            throw new ConflictException("重新上传任务状态已变化");
        }
        Instant now = clock.instant();
        Map<String, Object> updatedDetail = new LinkedHashMap<>();
        updatedDetail.put("reuploadId", UuidBinary16Codec.toCanonicalString(task.publicId()));
        updatedDetail.put("matchStatus", "matched");
        updatedDetail.put("matchedEntryRef", target);
        updatedDetail.put("targetEntryRef", target);
        updatedDetail.put("candidateEntries", detail.has("candidateEntries")
                ? objectMapper.convertValue(detail.get("candidateEntries"), List.class) : List.of());
        updatedDetail.put("requiresTargetSelection", false);
        updatedDetail.put("reason", reason == null ? "" : reason.trim());
        updatedDetail.put("sourceFileId", detail.hasNonNull("sourceFileId") ? detail.get("sourceFileId").asText() : null);
        mapper.insertTaskHistory(task.id(), TASK_PARTIAL, TASK_PENDING, "reupload_target_selected",
                toJson(updatedDetail), DbTime.toUtc(now));
        MaterialDbRows.AnalysisTaskDb updated = mapper.findTaskById(task.id());
        return buildReuploadResponse(updated, parseDetail(toJson(updatedDetail)));
    }

    private MaterialModels.ReuploadResponse buildReuploadResponse(MaterialDbRows.AnalysisTaskDb task, JsonNode detail) {
        List<MaterialModels.DuplicateDecisionCandidate> candidates = new ArrayList<>();
        JsonNode candidateNodes = detail.path("candidateEntries");
        if (candidateNodes.isArray()) {
            for (JsonNode node : candidateNodes) {
                candidates.add(new MaterialModels.DuplicateDecisionCandidate(
                        node.path("entryRef").asText(null), node.path("entryTitle").asText(null),
                        node.path("matchedPointTitle").asText(null), node.path("similarity").asDouble(0.0),
                        node.path("matchReason").asText(null)));
            }
        }
        String matched = detail.hasNonNull("matchedEntryRef") && !detail.get("matchedEntryRef").isNull()
                ? detail.get("matchedEntryRef").asText() : null;
        if (matched == null && detail.hasNonNull("targetEntryRef") && !detail.get("targetEntryRef").isNull()) {
            matched = detail.get("targetEntryRef").asText();
        }
        boolean requires = detail.path("requiresTargetSelection").asBoolean(matched == null);
        String taskRef = UuidBinary16Codec.toCanonicalString(task.publicId());
        MaterialDbRows.OriginalFileDb file = mapper.findFileById(task.originalFileId());
        return new MaterialModels.ReuploadResponse(taskRef, taskRef,
                detail.path("matchStatus").asText(matched == null ? "unmatched" : "matched"), matched, candidates,
                requires, file == null ? null : UuidBinary16Codec.toCanonicalString(file.publicId()));
    }

    private List<Map<String, Object>> candidateMaps(List<ExtractionIngestion.DuplicateCandidate> candidates) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (candidates == null) {
            return list;
        }
        for (ExtractionIngestion.DuplicateCandidate candidate : candidates) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("entryRef", candidate.entryRef());
            item.put("entryTitle", candidate.entryTitle());
            item.put("matchedPointTitle", candidate.matchedPointTitle());
            item.put("similarity", candidate.similarity());
            item.put("matchReason", candidate.matchReason());
            list.add(item);
        }
        return list;
    }

    private JsonNode parseDetail(String json) {
        if (json == null || json.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            return objectMapper.createObjectNode();
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }

    private MaterialModels.UploadResult buildUploadResult(List<MaterialDbRows.AnalysisTaskDb> tasks,
                                                          boolean duplicate) {
        List<MaterialModels.FileItem> files = new ArrayList<>();
        List<MaterialModels.TaskItem> taskItems = new ArrayList<>();
        for (MaterialDbRows.AnalysisTaskDb task : tasks) {
            MaterialDbRows.OriginalFileDb file = mapper.findFileById(task.originalFileId());
            if (file == null) {
                continue;
            }
            String fileRef = UuidBinary16Codec.toCanonicalString(file.publicId());
            String taskRef = UuidBinary16Codec.toCanonicalString(task.publicId());
            files.add(new MaterialModels.FileItem(fileRef, file.originalName(), file.mimeType(),
                    file.fileSizeBytes(), HexFormat.of().formatHex(file.checksumSha256())));
            taskItems.add(new MaterialModels.TaskItem(taskRef, fileRef, task.taskStatus(), task.processingStage()));
        }
        return new MaterialModels.UploadResult(duplicate, files, taskItems);
    }

    private MaterialModels.FileDetail toFileDetail(MaterialDbRows.OriginalFileDb file) {
        return new MaterialModels.FileDetail(UuidBinary16Codec.toCanonicalString(file.publicId()),
                file.originalName(), file.mimeType(), file.fileSizeBytes(),
                HexFormat.of().formatHex(file.checksumSha256()), file.uploadStatus(),
                DbTime.fromUtc(file.uploadedAt()));
    }

    private MaterialDbRows.AnalysisTaskDb requireTask(String taskPublicId) {
        MaterialDbRows.AnalysisTaskDb task = mapper.findTaskByPublicId(parseUuid(taskPublicId));
        if (task == null) {
            throw new ResourceNotFoundException("分析任务不存在");
        }
        return task;
    }

    private byte[] parseUuid(String value) {
        try {
            return UuidBinary16Codec.encode(UUID.fromString(value));
        } catch (IllegalArgumentException ex) {
            throw new ResourceNotFoundException("资源不存在");
        }
    }

    private String normalizeIdempotencyKey(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        String trimmed = header.trim();
        if (!IDEMPOTENCY_KEY.matcher(trimmed).matches()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Idempotency-Key 格式非法");
        }
        return trimmed;
    }

    private String detail(Map<String, String> values) {
        try {
            return objectMapper.writeValueAsString(values);
        } catch (Exception ex) {
            return "{}";
        }
    }
}
