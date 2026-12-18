package com.trellislearn.ai.infrastructure;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface AiMapper {

    String MODEL_COLUMNS = "id, public_id AS publicId, display_name AS displayName, provider_name AS providerName, "
            + "protocol_type AS protocolType, api_base_url AS apiBaseUrl, api_key_ciphertext AS apiKeyCiphertext, "
            + "api_key_key_group_id AS apiKeyKeyGroupId, api_key_key_version_id AS apiKeyKeyVersionId, "
            + "model_id AS modelId, enabled AS enabled, connection_status AS connectionStatus, "
            + "context_length AS contextLength, capability_snapshot AS capabilitySnapshot, "
            + "capability_validation_status AS capabilityValidationStatus, created_at AS createdAt, "
            + "updated_at AS updatedAt FROM ai_model_config ";

    @Insert("INSERT INTO ai_model_config (public_id, display_name, provider_name, protocol_type, api_base_url, "
            + "api_key_ciphertext, api_key_key_group_id, api_key_key_version_id, model_id, enabled, connection_status, "
            + "context_length, capability_snapshot, capability_validation_status, created_at, updated_at) "
            + "VALUES (#{publicId}, #{displayName}, #{providerName}, #{protocolType}, #{apiBaseUrl}, "
            + "#{apiKeyCiphertext}, #{keyGroupId}, #{keyVersionId}, #{modelId}, #{enabled}, #{connectionStatus}, "
            + "#{contextLength}, #{capabilitySnapshot}, #{capabilityValidationStatus}, #{now}, #{now})")
    int insertModelConfig(@Param("publicId") byte[] publicId, @Param("displayName") String displayName,
                          @Param("providerName") String providerName, @Param("protocolType") String protocolType,
                          @Param("apiBaseUrl") String apiBaseUrl, @Param("apiKeyCiphertext") String apiKeyCiphertext,
                          @Param("keyGroupId") Long keyGroupId, @Param("keyVersionId") Long keyVersionId,
                          @Param("modelId") String modelId, @Param("enabled") boolean enabled,
                          @Param("connectionStatus") String connectionStatus,
                          @Param("contextLength") Integer contextLength,
                          @Param("capabilitySnapshot") String capabilitySnapshot,
                          @Param("capabilityValidationStatus") String capabilityValidationStatus,
                          @Param("now") LocalDateTime now);

    @Select("SELECT " + MODEL_COLUMNS + "WHERE public_id = #{publicId} LIMIT 1")
    AiDbRows.ModelConfigDb findModelByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + MODEL_COLUMNS + "WHERE id = #{id} LIMIT 1")
    AiDbRows.ModelConfigDb findModelById(@Param("id") long id);

    @Select("SELECT " + MODEL_COLUMNS + "ORDER BY id DESC")
    List<AiDbRows.ModelConfigDb> listModels();

    @Update("UPDATE ai_model_config SET display_name = #{displayName}, provider_name = #{providerName}, "
            + "protocol_type = #{protocolType}, api_base_url = #{apiBaseUrl}, model_id = #{modelId}, "
            + "enabled = #{enabled}, connection_status = #{connectionStatus}, context_length = #{contextLength}, "
            + "capability_snapshot = #{capabilitySnapshot}, "
            + "capability_validation_status = #{capabilityValidationStatus}, updated_at = #{now} WHERE id = #{id}")
    int updateModelConfig(@Param("id") long id, @Param("displayName") String displayName,
                          @Param("providerName") String providerName, @Param("protocolType") String protocolType,
                          @Param("apiBaseUrl") String apiBaseUrl, @Param("modelId") String modelId,
                          @Param("enabled") boolean enabled, @Param("connectionStatus") String connectionStatus,
                          @Param("contextLength") Integer contextLength,
                          @Param("capabilitySnapshot") String capabilitySnapshot,
                          @Param("capabilityValidationStatus") String capabilityValidationStatus,
                          @Param("now") LocalDateTime now);

    @Update("UPDATE ai_model_config SET api_key_ciphertext = #{ciphertext}, api_key_key_group_id = #{keyGroupId}, "
            + "api_key_key_version_id = #{keyVersionId}, updated_at = #{now} WHERE id = #{id}")
    int updateModelApiKey(@Param("id") long id, @Param("ciphertext") String ciphertext,
                          @Param("keyGroupId") long keyGroupId, @Param("keyVersionId") long keyVersionId,
                          @Param("now") LocalDateTime now);

    @Update("UPDATE ai_model_config SET connection_status = #{connectionStatus}, "
            + "capability_validation_status = #{capabilityValidationStatus}, updated_at = #{now} WHERE id = #{id}")
    int updateModelValidation(@Param("id") long id, @Param("connectionStatus") String connectionStatus,
                              @Param("capabilityValidationStatus") String capabilityValidationStatus,
                              @Param("now") LocalDateTime now);

    @Delete("DELETE FROM ai_model_config WHERE id = #{id}")
    int deleteModelConfig(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM ai_model_purpose_mapping WHERE model_config_id = #{modelConfigId}")
    int countPurposeMappingsForModel(@Param("modelConfigId") long modelConfigId);

    @Select("SELECT COUNT(*) FROM ai_invocation WHERE model_config_id = #{modelConfigId}")
    int countInvocationsForModel(@Param("modelConfigId") long modelConfigId);

    @Select("SELECT id, purpose_code AS purposeCode, model_config_id AS modelConfigId, "
            + "priority_order AS priorityOrder, enabled AS enabled FROM ai_model_purpose_mapping "
            + "ORDER BY purpose_code, priority_order, id")
    List<AiDbRows.PurposeMappingDb> listPurposeMappings();

    @Select("SELECT id, purpose_code AS purposeCode, model_config_id AS modelConfigId, "
            + "priority_order AS priorityOrder, enabled AS enabled FROM ai_model_purpose_mapping "
            + "WHERE purpose_code = #{purposeCode} AND enabled = 1 ORDER BY priority_order, id LIMIT 1")
    AiDbRows.PurposeMappingDb findPrimaryPurposeMapping(@Param("purposeCode") String purposeCode);

    @Delete("DELETE FROM ai_model_purpose_mapping")
    int deleteAllPurposeMappings();

    @Insert("INSERT INTO ai_model_purpose_mapping (purpose_code, model_config_id, priority_order, enabled, "
            + "created_at, updated_at) VALUES (#{purposeCode}, #{modelConfigId}, #{priorityOrder}, #{enabled}, "
            + "#{now}, #{now})")
    int insertPurposeMapping(@Param("purposeCode") String purposeCode, @Param("modelConfigId") long modelConfigId,
                             @Param("priorityOrder") int priorityOrder, @Param("enabled") boolean enabled,
                             @Param("now") LocalDateTime now);

    @Select("SELECT id, model_config_id AS modelConfigId, input_price_per_million AS inputPricePerMillion, "
            + "output_price_per_million AS outputPricePerMillion, currency_code AS currencyCode, "
            + "effective_from AS effectiveFrom, effective_to AS effectiveTo FROM ai_model_price_version "
            + "WHERE model_config_id = #{modelConfigId} AND effective_from <= #{now} "
            + "AND (effective_to IS NULL OR effective_to > #{now}) ORDER BY effective_from DESC, id DESC LIMIT 1")
    AiDbRows.PriceVersionDb findActivePrice(@Param("modelConfigId") long modelConfigId,
                                            @Param("now") LocalDateTime now);

    @Select("SELECT id, model_config_id AS modelConfigId, input_price_per_million AS inputPricePerMillion, "
            + "output_price_per_million AS outputPricePerMillion, currency_code AS currencyCode, "
            + "effective_from AS effectiveFrom, effective_to AS effectiveTo FROM ai_model_price_version "
            + "WHERE id = #{id} LIMIT 1")
    AiDbRows.PriceVersionDb findPriceById(@Param("id") long id);

    @Insert("INSERT INTO ai_model_price_version (model_config_id, input_price_per_million, "
            + "output_price_per_million, currency_code, effective_from, created_at) "
            + "VALUES (#{modelConfigId}, #{inputPrice}, #{outputPrice}, #{currencyCode}, #{effectiveFrom}, #{now})")
    int insertPriceVersion(@Param("modelConfigId") long modelConfigId,
                           @Param("inputPrice") BigDecimal inputPrice, @Param("outputPrice") BigDecimal outputPrice,
                           @Param("currencyCode") String currencyCode,
                           @Param("effectiveFrom") LocalDateTime effectiveFrom, @Param("now") LocalDateTime now);

    @Select("SELECT COUNT(*) FROM ai_task WHERE idempotency_key = #{idempotencyKey}")
    int countAiTaskByIdempotency(@Param("idempotencyKey") String idempotencyKey);

    @Insert("INSERT INTO ai_task (public_id, task_type, purpose_code, business_object_type, business_object_id, "
            + "status, idempotency_key, created_at) VALUES (#{publicId}, #{taskType}, #{purposeCode}, "
            + "#{businessObjectType}, #{businessObjectId}, #{status}, #{idempotencyKey}, #{now})")
    int insertAiTask(@Param("publicId") byte[] publicId, @Param("taskType") String taskType,
                     @Param("purposeCode") String purposeCode, @Param("businessObjectType") String businessObjectType,
                     @Param("businessObjectId") long businessObjectId, @Param("status") String status,
                     @Param("idempotencyKey") String idempotencyKey, @Param("now") LocalDateTime now);

    @Select("SELECT id, public_id AS publicId, task_type AS taskType, purpose_code AS purposeCode, "
            + "business_object_type AS businessObjectType, business_object_id AS businessObjectId, status AS status, "
            + "idempotency_key AS idempotencyKey, created_at AS createdAt, completed_at AS completedAt "
            + "FROM ai_task WHERE business_object_type = #{type} AND business_object_id = #{businessObjectId} "
            + "ORDER BY id DESC LIMIT 1")
    AiDbRows.AiTaskDb findAiTaskByBusinessObject(@Param("type") String type,
                                                 @Param("businessObjectId") long businessObjectId);

    @Select("SELECT id, public_id AS publicId, task_type AS taskType, purpose_code AS purposeCode, "
            + "business_object_type AS businessObjectType, business_object_id AS businessObjectId, status AS status, "
            + "idempotency_key AS idempotencyKey, created_at AS createdAt, completed_at AS completedAt "
            + "FROM ai_task WHERE public_id = #{publicId} LIMIT 1")
    AiDbRows.AiTaskDb findAiTaskByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT id, public_id AS publicId, task_type AS taskType, purpose_code AS purposeCode, "
            + "business_object_type AS businessObjectType, business_object_id AS businessObjectId, status AS status, "
            + "idempotency_key AS idempotencyKey, created_at AS createdAt, completed_at AS completedAt "
            + "FROM ai_task WHERE id = #{id} LIMIT 1")
    AiDbRows.AiTaskDb findAiTaskById(@Param("id") long id);

    @Update("UPDATE ai_task SET status = #{status}, completed_at = #{completedAt} WHERE id = #{id}")
    int updateAiTaskStatus(@Param("id") long id, @Param("status") String status,
                           @Param("completedAt") LocalDateTime completedAt);

    String INVOCATION_COLUMNS = "id, public_id AS publicId, ai_task_id AS aiTaskId, request_id AS requestId, "
            + "retry_of_request_id AS retryOfRequestId, idempotency_key AS idempotencyKey, "
            + "model_config_id AS modelConfigId, price_version_id AS priceVersionId, purpose_code AS purposeCode, "
            + "status AS status, failure_category AS failureCategory, provider_request_id AS providerRequestId, "
            + "input_tokens AS inputTokens, output_tokens AS outputTokens, total_tokens AS totalTokens, "
            + "usage_truth_status AS usageTruthStatus, estimated_cost AS estimatedCost, currency_code AS currencyCode, "
            + "started_at AS startedAt, completed_at AS completedAt, created_at AS createdAt FROM ai_invocation ";

    @Insert("INSERT INTO ai_invocation (public_id, ai_task_id, request_id, retry_of_request_id, idempotency_key, "
            + "model_config_id, price_version_id, purpose_code, status, input_tokens, output_tokens, "
            + "usage_truth_status, created_at) VALUES (#{publicId}, #{aiTaskId}, #{requestId}, #{retryOfRequestId}, "
            + "#{idempotencyKey}, #{modelConfigId}, #{priceVersionId}, #{purposeCode}, 'pending', 0, 0, 'estimated', "
            + "#{now})")
    int insertInvocation(@Param("publicId") byte[] publicId, @Param("aiTaskId") long aiTaskId,
                         @Param("requestId") String requestId, @Param("retryOfRequestId") String retryOfRequestId,
                         @Param("idempotencyKey") String idempotencyKey,
                         @Param("modelConfigId") long modelConfigId, @Param("priceVersionId") Long priceVersionId,
                         @Param("purposeCode") String purposeCode, @Param("now") LocalDateTime now);

    @Select("SELECT " + INVOCATION_COLUMNS + "WHERE request_id = #{requestId} LIMIT 1")
    AiDbRows.AiInvocationDb findInvocationByRequestId(@Param("requestId") String requestId);

    @Select("SELECT " + INVOCATION_COLUMNS + "WHERE id = #{id} LIMIT 1")
    AiDbRows.AiInvocationDb findInvocationById(@Param("id") long id);

    @Select("SELECT " + INVOCATION_COLUMNS + "WHERE request_id = #{requestId} FOR UPDATE")
    AiDbRows.AiInvocationDb findInvocationByRequestIdForUpdate(@Param("requestId") String requestId);

    @Select("<script>SELECT i.id, i.public_id AS publicId, i.request_id AS requestId, "
            + "i.provider_request_id AS providerRequestId, i.status AS status, "
            + "i.failure_category AS failureCategory, i.usage_truth_status AS usageTruthStatus, "
            + "i.purpose_code AS purposeCode, i.input_tokens AS inputTokens, i.output_tokens AS outputTokens, "
            + "i.total_tokens AS totalTokens, i.created_at AS createdAt, t.public_id AS aiTaskPublicId, "
            + "t.status AS taskStatus, t.business_object_type AS businessObjectType, "
            + "m.public_id AS modelPublicId, m.display_name AS modelDisplayName "
            + "FROM ai_invocation i JOIN ai_task t ON t.id = i.ai_task_id "
            + "JOIN ai_model_config m ON m.id = i.model_config_id "
            + "WHERE i.usage_truth_status = 'pending_verification' "
            + "<if test='status != null'>AND i.status = #{status} </if>"
            + "<if test='purpose != null'>AND i.purpose_code = #{purpose} </if>"
            + "<if test='modelConfigId != null'>AND i.model_config_id = #{modelConfigId} </if>"
            + "<if test='cursorId != null'>AND i.id &lt; #{cursorId} </if>"
            + "ORDER BY i.id DESC LIMIT #{limit}</script>")
    List<AiDbRows.PendingVerificationRowDb> listPendingVerificationInvocations(
            @Param("status") String status, @Param("purpose") String purpose,
            @Param("modelConfigId") Long modelConfigId, @Param("cursorId") Long cursorId,
            @Param("limit") int limit);

    @Select("SELECT " + INVOCATION_COLUMNS + "WHERE ai_task_id = #{aiTaskId} ORDER BY id DESC")
    List<AiDbRows.AiInvocationDb> listInvocationsByTaskId(@Param("aiTaskId") long aiTaskId);

    @Select("SELECT " + INVOCATION_COLUMNS + "WHERE ai_task_id = #{aiTaskId} ORDER BY id DESC LIMIT 1")
    AiDbRows.AiInvocationDb findLatestInvocationByTaskId(@Param("aiTaskId") long aiTaskId);

    @Select("SELECT " + INVOCATION_COLUMNS + "WHERE ai_task_id = #{aiTaskId} AND status = 'pending' "
            + "ORDER BY id ASC LIMIT 1")
    AiDbRows.AiInvocationDb findPendingInvocationByTaskId(@Param("aiTaskId") long aiTaskId);

    @Update("UPDATE ai_invocation SET status = 'running', started_at = #{startedAt} "
            + "WHERE id = #{id} AND status = 'pending'")
    int markInvocationRunning(@Param("id") long id, @Param("startedAt") LocalDateTime startedAt);

    @Update("UPDATE ai_invocation SET status = #{status}, failure_category = #{failureCategory}, "
            + "provider_request_id = #{providerRequestId}, input_tokens = #{inputTokens}, "
            + "output_tokens = #{outputTokens}, total_tokens = #{totalTokens}, "
            + "usage_truth_status = #{usageTruthStatus}, estimated_cost = #{estimatedCost}, "
            + "currency_code = #{currencyCode}, completed_at = #{completedAt} WHERE id = #{id}")
    int updateInvocationResult(@Param("id") long id, @Param("status") String status,
                               @Param("failureCategory") String failureCategory,
                               @Param("providerRequestId") String providerRequestId,
                               @Param("inputTokens") long inputTokens, @Param("outputTokens") long outputTokens,
                               @Param("totalTokens") Long totalTokens,
                               @Param("usageTruthStatus") String usageTruthStatus,
                               @Param("estimatedCost") BigDecimal estimatedCost,
                               @Param("currencyCode") String currencyCode,
                               @Param("completedAt") LocalDateTime completedAt);

    @Insert("INSERT INTO ai_usage_record (invocation_id, input_tokens, output_tokens, total_tokens, usage_status, "
            + "recorded_at) VALUES (#{invocationId}, #{inputTokens}, #{outputTokens}, #{totalTokens}, "
            + "#{usageStatus}, #{recordedAt})")
    int insertUsageRecord(@Param("invocationId") long invocationId, @Param("inputTokens") long inputTokens,
                          @Param("outputTokens") long outputTokens, @Param("totalTokens") long totalTokens,
                          @Param("usageStatus") String usageStatus, @Param("recordedAt") LocalDateTime recordedAt);

    @Select("SELECT COUNT(*) FROM ai_usage_record WHERE invocation_id = #{invocationId}")
    int countUsageRecord(@Param("invocationId") long invocationId);

    @Select("SELECT id FROM ai_usage_record WHERE invocation_id = #{invocationId} LIMIT 1")
    Long findUsageRecordIdByInvocation(@Param("invocationId") long invocationId);

    @Update("UPDATE ai_usage_record SET input_tokens = #{inputTokens}, output_tokens = #{outputTokens}, "
            + "total_tokens = #{totalTokens}, usage_status = #{usageStatus}, recorded_at = #{recordedAt} "
            + "WHERE invocation_id = #{invocationId}")
    int updateUsageRecord(@Param("invocationId") long invocationId, @Param("inputTokens") long inputTokens,
                          @Param("outputTokens") long outputTokens, @Param("totalTokens") long totalTokens,
                          @Param("usageStatus") String usageStatus, @Param("recordedAt") LocalDateTime recordedAt);

    @Select("SELECT id, scope_type AS scopeType, model_config_id AS modelConfigId, period_type AS periodType, "
            + "token_limit AS tokenLimit, enabled AS enabled, effective_from AS effectiveFrom, "
            + "effective_to AS effectiveTo FROM ai_quota_policy ORDER BY id")
    List<AiDbRows.QuotaPolicyDb> listQuotaPolicies();

    @Select("SELECT id, scope_type AS scopeType, model_config_id AS modelConfigId, period_type AS periodType, "
            + "token_limit AS tokenLimit, enabled AS enabled, effective_from AS effectiveFrom, "
            + "effective_to AS effectiveTo FROM ai_quota_policy WHERE scope_type = #{scopeType} "
            + "AND COALESCE(model_config_id, 0) = COALESCE(#{modelConfigId}, 0) "
            + "AND period_type = #{periodType} ORDER BY id LIMIT 1")
    AiDbRows.QuotaPolicyDb findQuotaPolicy(@Param("scopeType") String scopeType,
                                           @Param("modelConfigId") Long modelConfigId,
                                           @Param("periodType") String periodType);

    @Insert("INSERT INTO ai_quota_policy (scope_type, model_config_id, period_type, token_limit, enabled, "
            + "effective_from, effective_to) VALUES (#{scopeType}, #{modelConfigId}, #{periodType}, #{tokenLimit}, "
            + "#{enabled}, #{effectiveFrom}, NULL)")
    int insertQuotaPolicy(@Param("scopeType") String scopeType, @Param("modelConfigId") Long modelConfigId,
                          @Param("periodType") String periodType, @Param("tokenLimit") long tokenLimit,
                          @Param("enabled") boolean enabled, @Param("effectiveFrom") LocalDateTime effectiveFrom);

    @Update("UPDATE ai_quota_policy SET token_limit = #{tokenLimit}, enabled = #{enabled}, "
            + "effective_from = #{effectiveFrom} WHERE id = #{id}")
    int updateQuotaPolicy(@Param("id") long id, @Param("tokenLimit") long tokenLimit,
                          @Param("enabled") boolean enabled, @Param("effectiveFrom") LocalDateTime effectiveFrom);

    @Update("UPDATE ai_quota_policy SET enabled = 0 WHERE id = #{id}")
    int disableQuotaPolicy(@Param("id") long id);

    @Select("SELECT id FROM ai_quota_policy WHERE enabled = 1 ORDER BY id FOR UPDATE")
    List<Long> lockEnabledPolicyIds();

    @Select("SELECT id, scope_type AS scopeType, model_config_id AS modelConfigId, period_type AS periodType, "
            + "token_limit AS tokenLimit, enabled AS enabled, effective_from AS effectiveFrom, "
            + "effective_to AS effectiveTo FROM ai_quota_policy WHERE id = #{id}")
    AiDbRows.QuotaPolicyDb findQuotaPolicyById(@Param("id") long id);

    @Select("SELECT COALESCE(SUM(delta_tokens), 0) FROM ai_quota_ledger "
            + "WHERE policy_id = #{policyId} AND period_start = #{periodStart}")
    long sumLedgerDelta(@Param("policyId") long policyId, @Param("periodStart") LocalDateTime periodStart);

    @Select("SELECT COUNT(*) FROM ai_quota_ledger WHERE idempotency_key = #{idempotencyKey}")
    int countLedgerByIdempotency(@Param("idempotencyKey") String idempotencyKey);

    @Insert("INSERT INTO ai_quota_ledger (invocation_id, policy_id, event_type, reserved_tokens, actual_tokens, "
            + "delta_tokens, period_start, period_end, timezone_name, occurred_at, idempotency_key) "
            + "VALUES (#{invocationId}, #{policyId}, #{eventType}, #{reservedTokens}, #{actualTokens}, "
            + "#{deltaTokens}, #{periodStart}, #{periodEnd}, 'Asia/Shanghai', #{occurredAt}, #{idempotencyKey})")
    int insertLedger(@Param("invocationId") long invocationId, @Param("policyId") long policyId,
                     @Param("eventType") String eventType, @Param("reservedTokens") long reservedTokens,
                     @Param("actualTokens") Long actualTokens, @Param("deltaTokens") long deltaTokens,
                     @Param("periodStart") LocalDateTime periodStart, @Param("periodEnd") LocalDateTime periodEnd,
                     @Param("occurredAt") LocalDateTime occurredAt, @Param("idempotencyKey") String idempotencyKey);

    @Select("SELECT id, invocation_id AS invocationId, policy_id AS policyId, event_type AS eventType, "
            + "reserved_tokens AS reservedTokens, actual_tokens AS actualTokens, delta_tokens AS deltaTokens, "
            + "period_start AS periodStart, period_end AS periodEnd FROM ai_quota_ledger "
            + "WHERE invocation_id = #{invocationId} AND event_type = 'reserve' ORDER BY id")
    List<AiDbRows.LedgerEventDb> listReserveLedgers(@Param("invocationId") long invocationId);

    @Select("SELECT id, invocation_id AS invocationId, policy_id AS policyId, event_type AS eventType, "
            + "reserved_tokens AS reservedTokens, actual_tokens AS actualTokens, delta_tokens AS deltaTokens, "
            + "period_start AS periodStart, period_end AS periodEnd, occurred_at AS occurredAt, "
            + "idempotency_key AS idempotencyKey FROM ai_quota_ledger "
            + "WHERE invocation_id = #{invocationId} ORDER BY id")
    List<AiDbRows.LedgerRowDb> listLedgerRowsByInvocation(@Param("invocationId") long invocationId);

    @Select("SELECT COALESCE(SUM(delta_tokens), 0) FROM ai_quota_ledger WHERE policy_id = #{policyId}")
    long sumLedgerDeltaAllTime(@Param("policyId") long policyId);

    @Select("SELECT i.model_config_id AS modelConfigId, i.purpose_code AS purposeCode, "
            + "DATE_FORMAT(i.created_at, '%Y-%m-%d') AS dateLabel, "
            + "SUM(i.input_tokens) AS inputTokens, SUM(i.output_tokens) AS outputTokens, "
            + "SUM(COALESCE(i.total_tokens, i.input_tokens + i.output_tokens)) AS totalTokens, "
            + "COUNT(*) AS invocationCount FROM ai_invocation i "
            + "GROUP BY i.model_config_id, i.purpose_code, DATE_FORMAT(i.created_at, '%Y-%m-%d') "
            + "ORDER BY dateLabel DESC, i.model_config_id")
    List<AiDbRows.UsageAggregateDb> aggregateUsage();

    @Insert("INSERT INTO audit_event (event_id, actor, object_type, object_public_id, action_type, occurred_at, "
            + "before_summary, after_summary, result_status, failure_reason, operation_id) VALUES (#{eventId}, "
            + "#{actor}, #{objectType}, #{objectPublicId}, #{actionType}, #{occurredAt}, #{beforeSummary}, "
            + "#{afterSummary}, #{resultStatus}, #{failureReason}, #{operationId})")
    int insertAuditEvent(@Param("eventId") byte[] eventId, @Param("actor") String actor,
                         @Param("objectType") String objectType, @Param("objectPublicId") byte[] objectPublicId,
                         @Param("actionType") String actionType, @Param("occurredAt") LocalDateTime occurredAt,
                         @Param("beforeSummary") String beforeSummary,
                         @Param("afterSummary") String afterSummary, @Param("resultStatus") String resultStatus,
                         @Param("failureReason") String failureReason, @Param("operationId") String operationId);

    @Select("SELECT id, event_id AS eventId, actor AS actor, object_type AS objectType, "
            + "object_public_id AS objectPublicId, action_type AS actionType, occurred_at AS occurredAt, "
            + "before_summary AS beforeSummary, after_summary AS afterSummary, result_status AS resultStatus, "
            + "failure_reason AS failureReason, operation_id AS operationId FROM audit_event "
            + "WHERE object_type = #{objectType} AND object_public_id = #{objectPublicId} "
            + "AND action_type = #{actionType} ORDER BY id DESC LIMIT 1 FOR UPDATE")
    AiDbRows.AuditEventDb findLatestAuditEvent(@Param("objectType") String objectType,
                                              @Param("objectPublicId") byte[] objectPublicId,
                                              @Param("actionType") String actionType);

    @Select("SELECT id FROM key_group WHERE group_code = #{groupCode} LIMIT 1")
    Long findKeyGroupId(@Param("groupCode") String groupCode);

    @Insert("INSERT INTO key_group (group_code, deletion_domain, key_version, key_reference, rotation_status, "
            + "migration_status, created_at, updated_at) VALUES (#{groupCode}, 'model_credential', 1, "
            + "#{keyReference}, 'none', 'none', #{now}, #{now})")
    int insertKeyGroup(@Param("groupCode") String groupCode, @Param("keyReference") String keyReference,
                       @Param("now") LocalDateTime now);

    @Select("SELECT id FROM key_version WHERE key_group_id = #{groupId} AND key_version = 1 LIMIT 1")
    Long findKeyVersionId(@Param("groupId") long groupId);

    @Insert("INSERT INTO key_version (key_group_id, key_version, key_reference, status, migration_status, "
            + "migration_verified_at, migration_verified_basis, activated_at) "
            + "VALUES (#{groupId}, 1, #{keyReference}, 'active', 'completed', #{now}, "
            + "'initial_model_credential_key', #{now})")
    int insertKeyVersion(@Param("groupId") long groupId, @Param("keyReference") String keyReference,
                         @Param("now") LocalDateTime now);
}
