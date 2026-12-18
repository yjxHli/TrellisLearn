package com.trellislearn.knowledge.application;

import java.util.List;

/**
 * 分析产物进入知识域的应用端口（由资料模块在分析成功后调用，避免资料模块直接依赖知识持久化细节）。
 */
public interface ExtractionIngestion {

    record ExtractedPoint(String title, String content) {
    }

    record ExtractionPayload(long analysisTaskId, long originalFileId, Long parsingArtifactId,
                             String originalName, String entryTitle, List<ExtractedPoint> points) {
    }

    record IngestOutcome(boolean accepted, String reason, String entryRef) {
    }

    record DuplicateCandidate(String entryRef, String entryTitle, String matchedPointTitle,
                              double similarity, String matchReason) {
    }

    record DuplicateCheck(boolean duplicate, List<DuplicateCandidate> candidates) {
    }

    record ReuploadMatch(String matchStatus, String matchedEntryRef, List<DuplicateCandidate> candidateEntries) {
    }

    IngestOutcome ingest(ExtractionPayload payload);

    ReuploadMatch matchReupload(String fileText, String filename, String sourceFileId, String targetEntryId);

    DuplicateCheck checkDuplicate(ExtractionPayload payload);

    IngestOutcome merge(ExtractionPayload payload, String targetEntryRef, String reason);

    IngestOutcome applyReupload(ExtractionPayload payload, String targetEntryRef, String reason);

    void validateEntryTarget(String entryRef);
}
