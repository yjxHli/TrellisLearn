package com.trellislearn.material.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.ai.application.AiProperties;
import com.trellislearn.ai.application.ModelGateway;
import com.trellislearn.knowledge.application.ExtractionIngestion;
import com.trellislearn.common.error.ApiException;
import com.trellislearn.common.error.ErrorCode;
import com.trellislearn.common.id.UuidBinary16Codec;
import com.trellislearn.common.id.UuidV7;
import com.trellislearn.common.time.DbTime;
import com.trellislearn.material.domain.ExtractionResultParser;
import com.trellislearn.material.domain.UploadedFileValidator;
import com.trellislearn.material.infrastructure.MaterialDbRows;
import com.trellislearn.material.infrastructure.MaterialMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 资料分析异步 Worker（plan 3.5：数据库条件更新领取，有限并发，不依赖内存 @Async）。
 * 每次执行先创建/复用 AITask，再为真实调用新建 AIInvocation；重试沿用业务任务并新建调用记录。
 */
@Component
public class AnalysisTaskWorker {

    private static final Logger log = LoggerFactory.getLogger(AnalysisTaskWorker.class);

    private final MaterialMapper mapper;
    private final FileStorage fileStorage;
    private final MaterialProperties properties;
    private final AiProperties aiProperties;
    private final ModelGateway gateway;
    private final AnalysisPromptFactory promptFactory;
    private final ExtractionIngestion extractionIngestion;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    public AnalysisTaskWorker(MaterialMapper mapper, FileStorage fileStorage, MaterialProperties properties,
                              AiProperties aiProperties, ModelGateway gateway, AnalysisPromptFactory promptFactory,
                              ExtractionIngestion extractionIngestion, Clock clock, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.fileStorage = fileStorage;
        this.properties = properties;
        this.aiProperties = aiProperties;
        this.gateway = gateway;
        this.promptFactory = promptFactory;
        this.extractionIngestion = extractionIngestion;
        this.clock = clock;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${trellis.analysis.worker-interval-ms:500}")
    public void scheduledPoll() {
        if (properties.analysis() != null && properties.analysis().workerEnabled()) {
            processPending();
        }
    }

    /**
     * 领取并处理待执行任务（测试可直接调用以获得确定性时序）。
     */
    public int processPending() {
        List<MaterialDbRows.AnalysisTaskDb> candidates = mapper.listTasksByStatus(MaterialService.TASK_PENDING, 5);
        int processed = 0;
        for (MaterialDbRows.AnalysisTaskDb task : candidates) {
            Instant now = clock.instant();
            LocalDateTime nowUtc = DbTime.toUtc(now);
            if (mapper.claimTask(task.id(), nowUtc) != 1) {
                continue;
            }
            mapper.insertTaskHistory(task.id(), MaterialService.TASK_PENDING, MaterialService.TASK_RUNNING,
                    "preparing", null, nowUtc);
            try {
                processClaimed(task);
            } catch (RuntimeException ex) {
                log.warn("分析任务处理异常 taskRef={} type={}", UuidBinary16Codec.toCanonicalString(task.publicId()),
                        ex.getClass().getSimpleName());
                finish(task, MaterialService.TASK_FAILED, "failed", "internal_error", "分析任务执行异常", Map.of());
            }
            processed++;
        }
        return processed;
    }

    private void processClaimed(MaterialDbRows.AnalysisTaskDb task) {
        MaterialDbRows.OriginalFileDb file = mapper.findFileById(task.originalFileId());
        if (file == null || file.deletedAt() != null) {
            finish(task, MaterialService.TASK_FAILED, "failed", "source_file_missing", "原始文件不存在或已删除", Map.of());
            return;
        }
        byte[] content;
        try {
            content = fileStorage.read(file.storagePath());
        } catch (ApiException ex) {
            finish(task, MaterialService.TASK_FAILED, "failed", "source_file_unreadable", "原始文件读取失败", Map.of());
            return;
        }
        int maxOutput = aiProperties.defaultMaxOutputTokens() > 0 ? aiProperties.defaultMaxOutputTokens() : 1024;
        AnalysisPromptFactory.AnalysisPrompt analysisPrompt = promptFactory.build(task, file, content, maxOutput);

        String requestId;
        try {
            requestId = gateway.findPendingRequestId(MaterialService.BUSINESS_OBJECT_TYPE, task.id()).orElse(null);
            if (requestId == null) {
                ModelGateway.PreparedInvocation prepared = gateway.prepare(new ModelGateway.PrepareRequest(
                        MaterialService.BUSINESS_OBJECT_TYPE, task.id(), task.idempotencyKey(), "analysis",
                        analysisPrompt.purposeCode(), ModelGateway.estimateInputTokens(analysisPrompt.prompt()),
                        maxOutput, null));
                requestId = prepared.requestId();
            }
        } catch (ApiException ex) {
            String category = ex.errorCode() == ErrorCode.CONFLICT ? "model_or_quota_blocked" : "precheck_failed";
            finish(task, MaterialService.TASK_FAILED, "failed", category, safeMessage(ex.getMessage()), Map.of());
            return;
        }

        ModelGateway.ExecutionResult result = gateway.executeByRequestId(requestId, analysisPrompt.prompt());
        if ("succeeded".equals(result.status())) {
            handleSuccess(task, file, result, analysisPrompt.artifactFormat());
            return;
        }
        if ("failed".equals(result.status())) {
            String category = result.failureCategory() == null ? "model_call_failed" : result.failureCategory();
            finish(task, MaterialService.TASK_FAILED, "failed", category,
                    "模型调用失败：" + category + "；不会自动切换备用模型", Map.of("requestId", requestId));
            return;
        }
        // 结果未知（超时/连接中断/不可解析）：不置成功、不自动重发，等待 Owner 人工核查
        String category = result.failureCategory() == null ? "result_unknown" : result.failureCategory();
        finish(task, MaterialService.TASK_FAILED, "awaiting_verification", category,
                "模型调用结果未知，已进入待人工核查，不会自动重发", Map.of("requestId", requestId));
    }

    private void handleSuccess(MaterialDbRows.AnalysisTaskDb task, MaterialDbRows.OriginalFileDb file,
                               ModelGateway.ExecutionResult result, String artifactFormat) {
        ExtractionResultParser.ExtractedEntry extracted;
        try {
            extracted = ExtractionResultParser.parse(result.content(), objectMapper);
        } catch (IllegalArgumentException ex) {
            finish(task, MaterialService.TASK_FAILED, "extraction_failed", "invalid_extraction_result",
                    "模型输出无法解析为有效知识条目：" + safeMessage(ex.getMessage()),
                    Map.of("requestId", result.requestId()));
            return;
        }
        Instant now = clock.instant();
        LocalDateTime nowUtc = DbTime.toUtc(now);
        int nextVersion = mapper.maxArtifactVersion(file.id()) + 1;
        UUID artifactPublicId = UuidV7.generate(now);
        byte[] artifactBytes = result.content().getBytes(StandardCharsets.UTF_8);
        String storagePath = fileStorage.store("artifacts", artifactPublicId + ".json", artifactBytes);
        mapper.insertParsingArtifact(UuidBinary16Codec.encode(artifactPublicId), file.id(), task.id(), nextVersion,
                storagePath, artifactFormat, "completed", null, UploadedFileValidator.sha256Bytes(artifactBytes),
                nowUtc);
        MaterialDbRows.ParsingArtifactDb artifact = mapper.findArtifactByPublicId(
                UuidBinary16Codec.encode(artifactPublicId));

        java.util.List<ExtractionIngestion.ExtractedPoint> points = extracted.points().stream()
                .map(p -> new ExtractionIngestion.ExtractedPoint(p.title(), p.content()))
                .toList();
        ExtractionIngestion.ExtractionPayload payload = new ExtractionIngestion.ExtractionPayload(task.id(), file.id(),
                artifact == null ? null : artifact.id(), file.originalName(), extracted.entryTitle(), points);
        MaterialDbRows.TaskHistoryDb reuploadHistory = mapper.findLatestReuploadHistory(task.id());
        if (reuploadHistory != null) {
            String targetEntryRef = detailValue(reuploadHistory.detail(), "targetEntryRef");
            if (targetEntryRef == null || targetEntryRef.isBlank()) {
                targetEntryRef = detailValue(reuploadHistory.detail(), "matchedEntryRef");
            }
            if (targetEntryRef == null || targetEntryRef.isBlank()) {
                finish(task, MaterialService.TASK_FAILED, "reupload_target_missing", "target_missing",
                        "重新上传缺少目标条目绑定", Map.of("requestId", result.requestId()));
                return;
            }
            ExtractionIngestion.IngestOutcome reuploadOutcome;
            try {
                reuploadOutcome = extractionIngestion.applyReupload(payload, targetEntryRef, "重新上传修正");
            } catch (RuntimeException ex) {
                finish(task, MaterialService.TASK_FAILED, "extraction_failed", "reupload_failed",
                        "重新上传知识更新失败", Map.of("requestId", result.requestId()));
                return;
            }
            if (!reuploadOutcome.accepted()) {
                finish(task, MaterialService.TASK_FAILED, "unable_to_determine", "unable_to_determine",
                        safeMessage(reuploadOutcome.reason()), Map.of("requestId", result.requestId()));
                return;
            }
            mapper.finishTask(task.id(), MaterialService.TASK_COMPLETED, "completed", null, null, nowUtc);
            mapper.insertTaskHistory(task.id(), MaterialService.TASK_RUNNING, MaterialService.TASK_COMPLETED,
                    "completed", detail(Map.of("requestId", result.requestId(),
                            "artifactRef", UuidBinary16Codec.toCanonicalString(artifactPublicId),
                            "entryRef", reuploadOutcome.entryRef() == null ? targetEntryRef : reuploadOutcome.entryRef(),
                            "versionNumber", String.valueOf(nextVersion))), nowUtc);
            return;
        }
        try {
            ExtractionIngestion.DuplicateCheck duplicateCheck = extractionIngestion.checkDuplicate(payload);
            if (duplicateCheck.duplicate()) {
                finishDuplicatePending(task, result.requestId(), artifactPublicId, extracted, duplicateCheck, nowUtc);
                return;
            }
        } catch (RuntimeException ex) {
            finish(task, MaterialService.TASK_FAILED, "extraction_failed", "duplicate_check_failed",
                    "重复内容检测失败", Map.of("requestId", result.requestId()));
            return;
        }
        ExtractionIngestion.IngestOutcome outcome;
        try {
            outcome = extractionIngestion.ingest(payload);
        } catch (RuntimeException ex) {
            finish(task, MaterialService.TASK_FAILED, "extraction_failed", "knowledge_ingestion_failed",
                    "知识条目生成失败", Map.of("requestId", result.requestId()));
            return;
        }
        if (!outcome.accepted()) {
            finish(task, MaterialService.TASK_FAILED, "unable_to_determine", "unable_to_determine",
                    safeMessage(outcome.reason()), Map.of("requestId", result.requestId()));
            return;
        }
        mapper.finishTask(task.id(), MaterialService.TASK_COMPLETED, "completed", null, null, nowUtc);
        mapper.insertTaskHistory(task.id(), MaterialService.TASK_RUNNING, MaterialService.TASK_COMPLETED,
                "completed", detail(Map.of("requestId", result.requestId(),
                        "artifactRef", UuidBinary16Codec.toCanonicalString(artifactPublicId),
                        "entryRef", outcome.entryRef() == null ? "" : outcome.entryRef(),
                        "versionNumber", String.valueOf(nextVersion))), nowUtc);
    }

    private void finishDuplicatePending(MaterialDbRows.AnalysisTaskDb task, String requestId, UUID artifactPublicId,
                                        ExtractionResultParser.ExtractedEntry extracted,
                                        ExtractionIngestion.DuplicateCheck duplicateCheck, LocalDateTime nowUtc) {
        java.util.List<Map<String, Object>> candidates = new java.util.ArrayList<>();
        for (ExtractionIngestion.DuplicateCandidate candidate : duplicateCheck.candidates()) {
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("entryRef", candidate.entryRef());
            item.put("entryTitle", candidate.entryTitle());
            item.put("matchedPointTitle", candidate.matchedPointTitle());
            item.put("similarity", candidate.similarity());
            item.put("matchReason", candidate.matchReason());
            candidates.add(item);
        }
        Map<String, Object> detail = new java.util.LinkedHashMap<>();
        detail.put("requestId", requestId);
        detail.put("artifactRef", artifactPublicId.toString());
        detail.put("entryTitle", extracted.entryTitle());
        detail.put("candidates", candidates);
        String detailJson;
        try {
            detailJson = objectMapper.writeValueAsString(detail);
        } catch (Exception ex) {
            detailJson = "{}";
        }
        mapper.finishTask(task.id(), "部分完成", "duplicate_decision_pending", null, null, nowUtc);
        mapper.insertTaskHistory(task.id(), MaterialService.TASK_RUNNING, "部分完成", "duplicate_decision_pending",
                detailJson, nowUtc);
    }

    private String detailValue(String detailJson, String key) {
        if (detailJson == null || detailJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(detailJson).path(key).asText(null);
        } catch (Exception ex) {
            return null;
        }
    }

    private void finish(MaterialDbRows.AnalysisTaskDb task, String status, String stage, String failureCategory,
                        String failureReason, Map<String, String> detailValues) {
        LocalDateTime nowUtc = DbTime.toUtc(clock.instant());
        mapper.finishTask(task.id(), status, stage, truncate(failureCategory, 64), truncate(failureReason, 1000),
                nowUtc);
        mapper.insertTaskHistory(task.id(), MaterialService.TASK_RUNNING, status, stage,
                detail(detailValues), nowUtc);
    }

    private String safeMessage(String message) {
        if (message == null) {
            return "";
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }

    private String detail(Map<String, String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(values);
        } catch (Exception ex) {
            return null;
        }
    }
}
