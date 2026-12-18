package com.trellislearn.material.infrastructure;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface MaterialMapper {

    String FILE_COLUMNS = "id, public_id AS publicId, original_name AS originalName, storage_path AS storagePath, "
            + "mime_type AS mimeType, file_size_bytes AS fileSizeBytes, checksum_sha256 AS checksumSha256, "
            + "upload_status AS uploadStatus, uploaded_at AS uploadedAt, deleted_at AS deletedAt FROM original_file ";

    String TASK_COLUMNS = "id, public_id AS publicId, original_file_id AS originalFileId, "
            + "user_instruction AS userInstruction, effective_instruction_snapshot AS effectiveInstructionSnapshot, "
            + "task_status AS taskStatus, processing_stage AS processingStage, failure_category AS failureCategory, "
            + "failure_reason AS failureReason, retry_of_task_id AS retryOfTaskId, idempotency_key AS idempotencyKey, "
            + "started_at AS startedAt, completed_at AS completedAt, created_at AS createdAt FROM analysis_task ";

    @Insert("INSERT INTO original_file (public_id, original_name, storage_path, mime_type, file_size_bytes, "
            + "checksum_sha256, upload_status, uploaded_at) VALUES (#{publicId}, #{originalName}, #{storagePath}, "
            + "#{mimeType}, #{fileSizeBytes}, #{checksumSha256}, #{uploadStatus}, #{uploadedAt})")
    int insertOriginalFile(@Param("publicId") byte[] publicId, @Param("originalName") String originalName,
                           @Param("storagePath") String storagePath, @Param("mimeType") String mimeType,
                           @Param("fileSizeBytes") long fileSizeBytes,
                           @Param("checksumSha256") byte[] checksumSha256,
                           @Param("uploadStatus") String uploadStatus, @Param("uploadedAt") LocalDateTime uploadedAt);

    @Select("SELECT " + FILE_COLUMNS + "WHERE public_id = #{publicId} LIMIT 1")
    MaterialDbRows.OriginalFileDb findFileByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + FILE_COLUMNS + "WHERE id = #{id} LIMIT 1")
    MaterialDbRows.OriginalFileDb findFileById(@Param("id") long id);

    @Select("SELECT " + FILE_COLUMNS + "ORDER BY uploaded_at DESC, id DESC LIMIT #{limit} OFFSET #{offset}")
    List<MaterialDbRows.OriginalFileDb> listFiles(@Param("limit") int limit, @Param("offset") int offset);

    @Insert("INSERT INTO analysis_task (public_id, original_file_id, user_instruction, "
            + "effective_instruction_snapshot, task_status, processing_stage, failure_category, failure_reason, "
            + "retry_of_task_id, idempotency_key, started_at, completed_at, created_at) "
            + "VALUES (#{publicId}, #{originalFileId}, #{userInstruction}, #{effectiveInstruction}, #{taskStatus}, "
            + "#{processingStage}, NULL, NULL, #{retryOfTaskId}, #{idempotencyKey}, NULL, NULL, #{createdAt})")
    int insertAnalysisTask(@Param("publicId") byte[] publicId, @Param("originalFileId") long originalFileId,
                           @Param("userInstruction") String userInstruction,
                           @Param("effectiveInstruction") String effectiveInstruction,
                           @Param("taskStatus") String taskStatus, @Param("processingStage") String processingStage,
                           @Param("retryOfTaskId") Long retryOfTaskId,
                           @Param("idempotencyKey") String idempotencyKey, @Param("createdAt") LocalDateTime createdAt);

    @Select("SELECT " + TASK_COLUMNS + "WHERE public_id = #{publicId} LIMIT 1")
    MaterialDbRows.AnalysisTaskDb findTaskByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + TASK_COLUMNS + "WHERE id = #{id} LIMIT 1")
    MaterialDbRows.AnalysisTaskDb findTaskById(@Param("id") long id);

    @Select("SELECT " + TASK_COLUMNS + "WHERE public_id = #{publicId} LIMIT 1 FOR UPDATE")
    MaterialDbRows.AnalysisTaskDb findTaskByPublicIdForUpdate(@Param("publicId") byte[] publicId);

    @Select("SELECT id FROM analysis_task WHERE public_id = #{publicId} FOR UPDATE")
    Long lockTaskByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + TASK_COLUMNS + "WHERE idempotency_key = #{key} LIMIT 1")
    MaterialDbRows.AnalysisTaskDb findTaskByKey(@Param("key") String key);

    @Select("SELECT " + TASK_COLUMNS + "WHERE idempotency_key LIKE CONCAT(#{prefix}, '%') ORDER BY id")
    List<MaterialDbRows.AnalysisTaskDb> findTasksByKeyPrefix(@Param("prefix") String prefix);

    @Select("SELECT " + TASK_COLUMNS + "WHERE task_status = #{status} ORDER BY id LIMIT #{limit}")
    List<MaterialDbRows.AnalysisTaskDb> listTasksByStatus(@Param("status") String status,
                                                          @Param("limit") int limit);

    @Update("UPDATE analysis_task SET task_status = '执行中', processing_stage = 'preparing', started_at = #{now}, "
            + "failure_category = NULL, failure_reason = NULL WHERE id = #{id} AND task_status = '待执行'")
    int claimTask(@Param("id") long id, @Param("now") LocalDateTime now);

    @Update("UPDATE analysis_task SET task_status = #{status}, processing_stage = #{stage}, "
            + "failure_category = #{failureCategory}, failure_reason = #{failureReason}, "
            + "completed_at = #{completedAt} WHERE id = #{id}")
    int finishTask(@Param("id") long id, @Param("status") String status, @Param("stage") String stage,
                   @Param("failureCategory") String failureCategory, @Param("failureReason") String failureReason,
                   @Param("completedAt") LocalDateTime completedAt);

    @Update("UPDATE analysis_task SET task_status = '待执行', processing_stage = 'retry_queued', "
            + "failure_category = NULL, failure_reason = NULL, started_at = NULL, completed_at = NULL "
            + "WHERE id = #{id} AND task_status = '失败'")
    int resetTaskForRetry(@Param("id") long id);

    @Update("UPDATE analysis_task SET task_status = '已取消', processing_stage = 'cancelled', completed_at = #{now} "
            + "WHERE id = #{id} AND task_status = '待执行'")
    int cancelTask(@Param("id") long id, @Param("now") LocalDateTime now);

    @Update("UPDATE analysis_task SET task_status = '待执行', processing_stage = 'queued', failure_category = NULL, "
            + "failure_reason = NULL, started_at = NULL, completed_at = NULL WHERE id = #{id} "
            + "AND processing_stage = 'reupload_awaiting_target' AND task_status = '部分完成'")
    int queueReuploadTask(@Param("id") long id);

    @Insert("INSERT INTO analysis_task_history (analysis_task_id, from_status, to_status, stage, detail, occurred_at) "
            + "VALUES (#{taskId}, #{fromStatus}, #{toStatus}, #{stage}, #{detail}, #{occurredAt})")
    int insertTaskHistory(@Param("taskId") long taskId, @Param("fromStatus") String fromStatus,
                          @Param("toStatus") String toStatus, @Param("stage") String stage,
                          @Param("detail") String detail, @Param("occurredAt") LocalDateTime occurredAt);

    String TASK_HISTORY_COLS = "id, analysis_task_id AS analysisTaskId, from_status AS fromStatus, "
            + "to_status AS toStatus, stage AS stage, detail AS detail, occurred_at AS occurredAt "
            + "FROM analysis_task_history ";

    @Select("SELECT " + TASK_HISTORY_COLS + "WHERE analysis_task_id = #{taskId} AND stage = #{stage} "
            + "ORDER BY id DESC LIMIT 1")
    MaterialDbRows.TaskHistoryDb findLatestTaskHistoryByStage(@Param("taskId") long taskId,
                                                              @Param("stage") String stage);

    @Select("SELECT " + TASK_HISTORY_COLS + "WHERE analysis_task_id = #{taskId} AND stage IN "
            + "('duplicate_decision_merge','duplicate_decision_new','duplicate_decision_cancel') "
            + "ORDER BY id DESC LIMIT 1")
    MaterialDbRows.TaskHistoryDb findLatestDuplicateDecisionHistory(@Param("taskId") long taskId);

    @Select("SELECT " + TASK_HISTORY_COLS + "WHERE analysis_task_id = #{taskId} AND stage IN "
            + "('reupload_created','reupload_target_selected') ORDER BY id DESC LIMIT 1")
    MaterialDbRows.TaskHistoryDb findLatestReuploadHistory(@Param("taskId") long taskId);

    @Select("SELECT COALESCE(MAX(version_number), 0) FROM parsing_artifact WHERE original_file_id = #{fileId}")
    int maxArtifactVersion(@Param("fileId") long fileId);

    @Insert("INSERT INTO parsing_artifact (public_id, original_file_id, analysis_task_id, version_number, "
            + "storage_path, artifact_format, processing_status, quality_status, failure_reason, checksum_sha256, "
            + "created_at) VALUES (#{publicId}, #{originalFileId}, #{analysisTaskId}, #{versionNumber}, "
            + "#{storagePath}, #{artifactFormat}, #{processingStatus}, NULL, #{failureReason}, #{checksumSha256}, "
            + "#{createdAt})")
    int insertParsingArtifact(@Param("publicId") byte[] publicId, @Param("originalFileId") long originalFileId,
                              @Param("analysisTaskId") long analysisTaskId,
                              @Param("versionNumber") int versionNumber, @Param("storagePath") String storagePath,
                              @Param("artifactFormat") String artifactFormat,
                              @Param("processingStatus") String processingStatus,
                              @Param("failureReason") String failureReason,
                              @Param("checksumSha256") byte[] checksumSha256,
                              @Param("createdAt") LocalDateTime createdAt);

    @Select("SELECT id, public_id AS publicId, original_file_id AS originalFileId, "
            + "analysis_task_id AS analysisTaskId, version_number AS versionNumber, storage_path AS storagePath, "
            + "artifact_format AS artifactFormat, processing_status AS processingStatus, "
            + "quality_status AS qualityStatus, failure_reason AS failureReason, "
            + "checksum_sha256 AS checksumSha256, created_at AS createdAt FROM parsing_artifact "
            + "WHERE analysis_task_id = #{taskId} ORDER BY version_number")
    List<MaterialDbRows.ParsingArtifactDb> listArtifactsByTask(@Param("taskId") long taskId);

    @Select("SELECT id, public_id AS publicId, original_file_id AS originalFileId, "
            + "analysis_task_id AS analysisTaskId, version_number AS versionNumber, storage_path AS storagePath, "
            + "artifact_format AS artifactFormat, processing_status AS processingStatus, "
            + "quality_status AS qualityStatus, failure_reason AS failureReason, "
            + "checksum_sha256 AS checksumSha256, created_at AS createdAt FROM parsing_artifact "
            + "WHERE public_id = #{publicId} LIMIT 1")
    MaterialDbRows.ParsingArtifactDb findArtifactByPublicId(@Param("publicId") byte[] publicId);
}
