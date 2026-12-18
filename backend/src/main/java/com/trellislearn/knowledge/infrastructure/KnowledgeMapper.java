package com.trellislearn.knowledge.infrastructure;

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
public interface KnowledgeMapper {

    String BRANCH_COLS = "id, public_id AS publicId, parent_branch_id AS parentBranchId, branch_name AS branchName, "
            + "description AS description, depth AS depth, sibling_order AS siblingOrder, status AS status, "
            + "created_at AS createdAt, updated_at AS updatedAt FROM knowledge_branch ";
    String ENTRY_COLS = "id, public_id AS publicId, branch_id AS branchId, "
            + "branch_assignment_source AS branchAssignmentSource, branch_assigned_at AS branchAssignedAt, "
            + "title AS title, buffer_status AS bufferStatus, buffer_entered_at AS bufferEnteredAt, "
            + "organization_note AS organizationNote, source_analysis_task_id AS sourceAnalysisTaskId, "
            + "created_at AS createdAt, updated_at AS updatedAt FROM knowledge_entry ";
    String POINT_COLS = "id, public_id AS publicId, entry_id AS entryId, title AS title, content AS content, "
            + "knowledge_type AS knowledgeType, lifecycle_status AS lifecycleStatus, "
            + "dependency_review_status AS dependencyReviewStatus, "
            + "source_verification_status AS sourceVerificationStatus, created_at AS createdAt, "
            + "updated_at AS updatedAt FROM knowledge_point ";
    String UNIT_COLS = "id, public_id AS publicId, knowledge_point_id AS knowledgePointId, title AS title, "
            + "body AS body, unit_order AS unitOrder, candidate_status AS candidateStatus, "
            + "prerequisite_spec AS prerequisiteSpec, created_at AS createdAt, updated_at AS updatedAt "
            + "FROM content_unit ";
    String DEP_COLS = "id, public_id AS publicId, prerequisite_knowledge_point_id AS prerequisiteKnowledgePointId, "
            + "dependent_knowledge_point_id AS dependentKnowledgePointId, source_layer AS sourceLayer, "
            + "dependency_kind AS dependencyKind, status AS status, confidence AS confidence, "
            + "rationale AS rationale, evidence_snapshot AS evidenceSnapshot, confirmed_at AS confirmedAt, "
            + "created_at AS createdAt, updated_at AS updatedAt FROM knowledge_dependency ";
    String HIST_COLS = "id, dependency_id AS dependencyId, prerequisite_public_id AS prerequisitePublicId, "
            + "dependent_public_id AS dependentPublicId, event_type AS eventType, before_snapshot AS beforeSnapshot, "
            + "after_snapshot AS afterSnapshot, decision_reason AS decisionReason, actor AS actor, "
            + "occurred_at AS occurredAt FROM dependency_history ";
    String PROPOSAL_COLS = "id, public_id AS publicId, cluster_record_id AS clusterRecordId, "
            + "proposed_name AS proposedName, proposed_description AS proposedDescription, rationale AS rationale, "
            + "proposal_source AS proposalSource, status AS status, decision_at AS decisionAt, "
            + "created_at AS createdAt FROM branch_proposal ";

    // ---- branches ----
    @Insert("INSERT INTO knowledge_branch (public_id, parent_branch_id, branch_name, description, depth, "
            + "sibling_order, status, created_at, updated_at) VALUES (#{publicId}, #{parentId}, #{name}, "
            + "#{description}, #{depth}, #{siblingOrder}, #{status}, #{now}, #{now})")
    int insertBranch(@Param("publicId") byte[] publicId, @Param("parentId") Long parentId,
                     @Param("name") String name, @Param("description") String description,
                     @Param("depth") int depth, @Param("siblingOrder") int siblingOrder,
                     @Param("status") String status, @Param("now") LocalDateTime now);

    @Select("SELECT " + BRANCH_COLS + "WHERE public_id = #{publicId} LIMIT 1")
    KnowledgeDbRows.BranchDb findBranchByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + BRANCH_COLS + "WHERE id = #{id} LIMIT 1")
    KnowledgeDbRows.BranchDb findBranchById(@Param("id") long id);

    @Select("SELECT " + BRANCH_COLS + "WHERE (parent_branch_id = #{parentId} OR (#{parentId} IS NULL AND parent_branch_id IS NULL)) "
            + "AND branch_name = #{name} LIMIT 1")
    KnowledgeDbRows.BranchDb findBranchByName(@Param("parentId") Long parentId, @Param("name") String name);

    @Select("SELECT " + BRANCH_COLS + "ORDER BY depth, sibling_order, id")
    List<KnowledgeDbRows.BranchDb> listBranches();

    @Select("SELECT COALESCE(MAX(sibling_order), 0) FROM knowledge_branch "
            + "WHERE (parent_branch_id = #{parentId} OR (#{parentId} IS NULL AND parent_branch_id IS NULL))")
    int maxSiblingOrder(@Param("parentId") Long parentId);

    @Update("UPDATE knowledge_branch SET branch_name = #{name}, description = #{description}, "
            + "sibling_order = #{siblingOrder}, status = #{status}, updated_at = #{now} WHERE id = #{id}")
    int updateBranch(@Param("id") long id, @Param("name") String name, @Param("description") String description,
                     @Param("siblingOrder") int siblingOrder, @Param("status") String status,
                     @Param("now") LocalDateTime now);

    @Delete("DELETE FROM knowledge_branch WHERE id = #{id}")
    int deleteBranch(@Param("id") long id);

    @Select("SELECT id FROM knowledge_branch WHERE id = #{id} FOR UPDATE")
    Long lockBranch(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM knowledge_branch WHERE parent_branch_id = #{id}")
    int countChildBranches(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM knowledge_entry WHERE branch_id = #{id}")
    int countAssignedEntries(@Param("id") long id);

    // ---- entries ----
    @Insert("INSERT INTO knowledge_entry (public_id, branch_id, branch_assignment_source, branch_assigned_at, "
            + "title, buffer_status, buffer_entered_at, organization_note, source_analysis_task_id, created_at, "
            + "updated_at) VALUES (#{publicId}, #{branchId}, #{source}, #{assignedAt}, #{title}, #{bufferStatus}, "
            + "#{bufferEnteredAt}, #{note}, #{sourceTaskId}, #{now}, #{now})")
    int insertEntry(@Param("publicId") byte[] publicId, @Param("branchId") Long branchId,
                    @Param("source") String source, @Param("assignedAt") LocalDateTime assignedAt,
                    @Param("title") String title, @Param("bufferStatus") String bufferStatus,
                    @Param("bufferEnteredAt") LocalDateTime bufferEnteredAt,
                    @Param("note") String note, @Param("sourceTaskId") Long sourceTaskId,
                    @Param("now") LocalDateTime now);

    @Select("SELECT " + ENTRY_COLS + "WHERE public_id = #{publicId} LIMIT 1")
    KnowledgeDbRows.EntryDb findEntryByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + ENTRY_COLS + "WHERE id = #{id} LIMIT 1")
    KnowledgeDbRows.EntryDb findEntryById(@Param("id") long id);

    @Select("SELECT " + ENTRY_COLS + "ORDER BY created_at DESC, id DESC")
    List<KnowledgeDbRows.EntryDb> listEntries();

    @Select("SELECT e.id, e.public_id AS publicId, e.branch_id AS branchId, "
            + "e.branch_assignment_source AS branchAssignmentSource, e.branch_assigned_at AS branchAssignedAt, "
            + "e.title AS title, e.buffer_status AS bufferStatus, e.buffer_entered_at AS bufferEnteredAt, "
            + "e.organization_note AS organizationNote, e.source_analysis_task_id AS sourceAnalysisTaskId, "
            + "e.created_at AS createdAt, e.updated_at AS updatedAt FROM knowledge_entry e "
            + "JOIN analysis_task t ON t.id = e.source_analysis_task_id "
            + "JOIN original_file f ON f.id = t.original_file_id WHERE f.public_id = #{publicId} "
            + "ORDER BY e.id DESC LIMIT 1")
    KnowledgeDbRows.EntryDb findEntryBySourceFilePublicId(@Param("publicId") byte[] publicId);

    @Update("UPDATE knowledge_entry SET branch_id = #{branchId}, branch_assignment_source = #{source}, "
            + "branch_assigned_at = #{assignedAt}, buffer_status = 'assigned', updated_at = #{now} WHERE id = #{id}")
    int assignEntry(@Param("id") long id, @Param("branchId") long branchId, @Param("source") String source,
                    @Param("assignedAt") LocalDateTime assignedAt, @Param("now") LocalDateTime now);

    @Update("UPDATE knowledge_entry SET branch_id = NULL, branch_assignment_source = NULL, "
            + "branch_assigned_at = NULL, buffer_status = 'in_buffer', updated_at = #{now} WHERE id = #{id}")
    int resetEntryToBuffer(@Param("id") long id, @Param("now") LocalDateTime now);

    // ---- points ----
    @Insert("INSERT INTO knowledge_point (public_id, entry_id, title, content, knowledge_type, lifecycle_status, "
            + "source_verification_status, created_at, updated_at) VALUES (#{publicId}, #{entryId}, #{title}, "
            + "#{content}, #{knowledgeType}, #{lifecycleStatus}, #{sourceVerificationStatus}, #{now}, #{now})")
    int insertPoint(@Param("publicId") byte[] publicId, @Param("entryId") long entryId,
                    @Param("title") String title, @Param("content") String content,
                    @Param("knowledgeType") String knowledgeType, @Param("lifecycleStatus") String lifecycleStatus,
                    @Param("sourceVerificationStatus") String sourceVerificationStatus,
                    @Param("now") LocalDateTime now);

    @Select("SELECT " + POINT_COLS + "WHERE public_id = #{publicId} LIMIT 1")
    KnowledgeDbRows.PointDb findPointByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + POINT_COLS + "WHERE id = #{id} LIMIT 1")
    KnowledgeDbRows.PointDb findPointById(@Param("id") long id);

    @Select("SELECT id FROM knowledge_point WHERE id = #{id} FOR UPDATE")
    Long lockPoint(@Param("id") long id);

    @Update("UPDATE knowledge_point SET content = #{content}, updated_at = #{now} WHERE id = #{id}")
    int updatePointContent(@Param("id") long id, @Param("content") String content, @Param("now") LocalDateTime now);

    @Update("UPDATE knowledge_point SET lifecycle_status = #{lifecycleStatus}, updated_at = #{now} WHERE id = #{id}")
    int updatePointLifecycle(@Param("id") long id, @Param("lifecycleStatus") String lifecycleStatus,
                             @Param("now") LocalDateTime now);

    @Update("UPDATE knowledge_point SET dependency_review_status = #{status}, updated_at = #{now} WHERE id = #{id}")
    int updatePointDependencyReviewStatus(@Param("id") long id, @Param("status") String status,
                                          @Param("now") LocalDateTime now);

    @Select("SELECT " + DEP_COLS + "WHERE prerequisite_knowledge_point_id = #{pointId} AND status = 'active' "
            + "ORDER BY id")
    List<KnowledgeDbRows.DependencyDb> listActiveDependenciesByPrerequisite(@Param("pointId") long pointId);

    @Select("SELECT " + POINT_COLS + "WHERE entry_id = #{entryId} ORDER BY id")
    List<KnowledgeDbRows.PointDb> listPointsByEntry(@Param("entryId") long entryId);

    @Select("SELECT p.id, p.public_id AS publicId, p.entry_id AS entryId, p.title AS title, p.content AS content, "
            + "p.knowledge_type AS knowledgeType, p.lifecycle_status AS lifecycleStatus, "
            + "p.dependency_review_status AS dependencyReviewStatus, "
            + "p.source_verification_status AS sourceVerificationStatus, p.created_at AS createdAt, "
            + "p.updated_at AS updatedAt FROM knowledge_point p JOIN knowledge_entry e ON e.id = p.entry_id "
            + "WHERE e.branch_id = #{branchId} AND e.buffer_status = 'assigned' ORDER BY p.id")
    List<KnowledgeDbRows.PointDb> listPointsByBranch(@Param("branchId") long branchId);

    @Select("SELECT p.id, p.public_id AS publicId, p.entry_id AS entryId, p.title AS title, p.content AS content, "
            + "p.knowledge_type AS knowledgeType, p.lifecycle_status AS lifecycleStatus, "
            + "p.dependency_review_status AS dependencyReviewStatus, "
            + "p.source_verification_status AS sourceVerificationStatus, p.created_at AS createdAt, "
            + "p.updated_at AS updatedAt FROM knowledge_point p JOIN knowledge_entry e ON e.id = p.entry_id "
            + "WHERE e.buffer_status = 'assigned' ORDER BY p.id")
    List<KnowledgeDbRows.PointDb> listAssignedPoints();

    // ---- content units ----
    @Insert("INSERT INTO content_unit (public_id, knowledge_point_id, title, body, unit_order, candidate_status, "
            + "prerequisite_spec, created_at, updated_at) VALUES (#{publicId}, #{pointId}, #{title}, #{body}, "
            + "#{unitOrder}, #{status}, #{spec}, #{now}, #{now})")
    int insertContentUnit(@Param("publicId") byte[] publicId, @Param("pointId") long pointId,
                          @Param("title") String title, @Param("body") String body,
                          @Param("unitOrder") int unitOrder, @Param("status") String status,
                          @Param("spec") String spec, @Param("now") LocalDateTime now);

    @Select("SELECT " + UNIT_COLS + "WHERE public_id = #{publicId} LIMIT 1")
    KnowledgeDbRows.ContentUnitDb findUnitByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + UNIT_COLS + "WHERE id = #{id} LIMIT 1")
    KnowledgeDbRows.ContentUnitDb findUnitById(@Param("id") long id);

    @Select("SELECT " + UNIT_COLS + "WHERE knowledge_point_id = #{pointId} ORDER BY unit_order, id")
    List<KnowledgeDbRows.ContentUnitDb> listUnitsByPoint(@Param("pointId") long pointId);

    @Select("SELECT COALESCE(MAX(unit_order), 0) FROM content_unit WHERE knowledge_point_id = #{pointId}")
    int maxUnitOrder(@Param("pointId") long pointId);

    @Select("SELECT COUNT(*) FROM content_unit WHERE knowledge_point_id = #{pointId} AND candidate_status = 'confirmed'")
    int countConfirmedUnits(@Param("pointId") long pointId);

    @Update("UPDATE content_unit SET title = #{title}, body = #{body}, candidate_status = #{status}, "
            + "updated_at = #{now} WHERE id = #{id}")
    int updateUnit(@Param("id") long id, @Param("title") String title, @Param("body") String body,
                   @Param("status") String status, @Param("now") LocalDateTime now);

    @Update("UPDATE content_unit SET unit_order = #{unitOrder}, updated_at = #{now} WHERE id = #{id}")
    int updateUnitOrder(@Param("id") long id, @Param("unitOrder") int unitOrder, @Param("now") LocalDateTime now);

    @Insert("INSERT INTO content_unit_history (content_unit_id, knowledge_point_id, action, before_snapshot, "
            + "after_snapshot, actor, reason, occurred_at) VALUES (#{unitId}, #{pointId}, #{action}, #{before}, "
            + "#{after}, #{actor}, #{reason}, #{now})")
    int insertUnitHistory(@Param("unitId") long unitId, @Param("pointId") long pointId, @Param("action") String action,
                          @Param("before") String before, @Param("after") String after, @Param("actor") String actor,
                          @Param("reason") String reason, @Param("now") LocalDateTime now);

    @Select("SELECT COUNT(*) FROM content_unit_history WHERE knowledge_point_id = #{pointId}")
    int countUnitHistory(@Param("pointId") long pointId);

    @Insert("INSERT INTO knowledge_version (public_id, knowledge_point_id, version_number, content_snapshot, "
            + "change_summary, source_analysis_task_id, created_at) VALUES (#{publicId}, #{pointId}, "
            + "#{versionNumber}, #{snapshot}, #{summary}, #{sourceTaskId}, #{now})")
    int insertVersion(@Param("publicId") byte[] publicId, @Param("pointId") long pointId,
                      @Param("versionNumber") int versionNumber, @Param("snapshot") String snapshot,
                      @Param("summary") String summary, @Param("sourceTaskId") Long sourceTaskId,
                      @Param("now") LocalDateTime now);

    @Select("SELECT COALESCE(MAX(version_number), 0) FROM knowledge_version WHERE knowledge_point_id = #{pointId}")
    int maxVersion(@Param("pointId") long pointId);

    @Insert("INSERT INTO knowledge_source_link (public_id, knowledge_point_id, original_file_id, "
            + "parsing_artifact_id, locator_type, locator_value, verification_status, source_snapshot, linked_at) "
            + "VALUES (#{publicId}, #{pointId}, #{originalFileId}, #{artifactFileId}, 'unspecified', NULL, "
            + "'待核实', #{snapshot}, #{now})")
    int insertSourceLink(@Param("publicId") byte[] publicId, @Param("pointId") long pointId,
                         @Param("originalFileId") long originalFileId, @Param("artifactFileId") Long parsingArtifactId,
                         @Param("snapshot") String snapshot, @Param("now") LocalDateTime now);

    // ---- dependencies ----
    @Insert("INSERT INTO knowledge_dependency (public_id, prerequisite_knowledge_point_id, "
            + "dependent_knowledge_point_id, source_layer, dependency_kind, status, confidence, rationale, "
            + "evidence_snapshot, confirmed_at, created_at, updated_at) VALUES (#{publicId}, #{prereqId}, "
            + "#{depId}, #{sourceLayer}, #{kind}, #{status}, #{confidence}, #{rationale}, #{evidence}, "
            + "#{confirmedAt}, #{now}, #{now})")
    int insertDependency(@Param("publicId") byte[] publicId, @Param("prereqId") long prereqId,
                         @Param("depId") long depId, @Param("sourceLayer") String sourceLayer,
                         @Param("kind") String kind, @Param("status") String status,
                         @Param("confidence") BigDecimal confidence, @Param("rationale") String rationale,
                         @Param("evidence") String evidence, @Param("confirmedAt") LocalDateTime confirmedAt,
                         @Param("now") LocalDateTime now);

    @Select("SELECT " + DEP_COLS + "WHERE public_id = #{publicId} LIMIT 1")
    KnowledgeDbRows.DependencyDb findDependencyByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + DEP_COLS + "WHERE id = #{id} LIMIT 1")
    KnowledgeDbRows.DependencyDb findDependencyById(@Param("id") long id);

    @Select("SELECT " + DEP_COLS + "WHERE prerequisite_knowledge_point_id = #{prereqId} "
            + "AND dependent_knowledge_point_id = #{depId} LIMIT 1")
    KnowledgeDbRows.DependencyDb findDependencyByEndpoints(@Param("prereqId") long prereqId,
                                                           @Param("depId") long depId);

    @Select("SELECT " + DEP_COLS + "ORDER BY created_at DESC, id DESC")
    List<KnowledgeDbRows.DependencyDb> listDependencies();

    @Select("SELECT " + DEP_COLS + "WHERE status = 'active' ORDER BY id")
    List<KnowledgeDbRows.DependencyDb> listActiveDependencies();

    @Select("SELECT " + DEP_COLS + "WHERE prerequisite_knowledge_point_id = #{pointId} "
            + "OR dependent_knowledge_point_id = #{pointId} ORDER BY id")
    List<KnowledgeDbRows.DependencyDb> listDependenciesForPoint(@Param("pointId") long pointId);

    @Update("UPDATE knowledge_dependency SET dependency_kind = #{kind}, rationale = #{rationale}, "
            + "status = #{status}, confirmed_at = #{confirmedAt}, updated_at = #{now} WHERE id = #{id}")
    int updateDependency(@Param("id") long id, @Param("kind") String kind, @Param("rationale") String rationale,
                         @Param("status") String status, @Param("confirmedAt") LocalDateTime confirmedAt,
                         @Param("now") LocalDateTime now);

    @Delete("DELETE FROM knowledge_dependency WHERE id = #{id}")
    int deleteDependency(@Param("id") long id);

    @Select("SELECT id FROM knowledge_dependency WHERE id = #{id} FOR UPDATE")
    Long lockDependency(@Param("id") long id);

    @Insert("INSERT INTO dependency_history (dependency_id, prerequisite_public_id, dependent_public_id, "
            + "event_type, before_snapshot, after_snapshot, decision_reason, actor, occurred_at) "
            + "VALUES (#{dependencyId}, #{prereqPublicId}, #{depPublicId}, #{eventType}, #{before}, #{after}, "
            + "#{reason}, #{actor}, #{now})")
    int insertDependencyHistory(@Param("dependencyId") Long dependencyId,
                                @Param("prereqPublicId") byte[] prereqPublicId,
                                @Param("depPublicId") byte[] depPublicId,
                                @Param("eventType") String eventType, @Param("before") String before,
                                @Param("after") String after, @Param("reason") String reason,
                                @Param("actor") String actor, @Param("now") LocalDateTime now);

    @Select("SELECT " + HIST_COLS + "WHERE id = #{id} LIMIT 1")
    KnowledgeDbRows.DependencyHistoryDb findHistoryById(@Param("id") long id);

    @Select("SELECT " + HIST_COLS + "WHERE dependency_id = #{dependencyId} ORDER BY id")
    List<KnowledgeDbRows.DependencyHistoryDb> listHistoryByDependency(@Param("dependencyId") long dependencyId);

    @Select("SELECT " + HIST_COLS + "WHERE prerequisite_public_id = #{prereqPublicId} "
            + "AND dependent_public_id = #{depPublicId} ORDER BY id")
    List<KnowledgeDbRows.DependencyHistoryDb> listHistoryByEndpoints(@Param("prereqPublicId") byte[] prereqPublicId,
                                                                     @Param("depPublicId") byte[] depPublicId);

    @Select("SELECT " + HIST_COLS + "WHERE prerequisite_public_id = #{prereqPublicId} "
            + "AND dependent_public_id = #{depPublicId} AND event_type = 'revoked' ORDER BY id LIMIT 1")
    KnowledgeDbRows.DependencyHistoryDb findEarliestRevokedHistory(@Param("prereqPublicId") byte[] prereqPublicId,
                                                                   @Param("depPublicId") byte[] depPublicId);

    @Select("SELECT " + HIST_COLS + "WHERE dependency_id IS NULL ORDER BY id")
    List<KnowledgeDbRows.DependencyHistoryDb> listOrphanedHistory();

    // ---- dependency review & lifecycle audit ----
    @Insert("INSERT INTO dependency_review (knowledge_point_id, dependency_id, trigger_reason, impact_snapshot, "
            + "status, created_at) VALUES (#{pointId}, #{dependencyId}, #{triggerReason}, #{impactSnapshot}, "
            + "'pending', #{now})")
    int insertDependencyReview(@Param("pointId") long pointId, @Param("dependencyId") Long dependencyId,
                               @Param("triggerReason") String triggerReason,
                               @Param("impactSnapshot") String impactSnapshot, @Param("now") LocalDateTime now);

    @Select("SELECT id, knowledge_point_id AS knowledgePointId, dependency_id AS dependencyId, "
            + "trigger_reason AS triggerReason, impact_snapshot AS impactSnapshot, status AS status, "
            + "resolution AS resolution, created_at AS createdAt, resolved_at AS resolvedAt FROM dependency_review "
            + "WHERE id = #{id} LIMIT 1")
    KnowledgeDbRows.DependencyReviewDb findDependencyReviewById(@Param("id") long id);

    @Select("SELECT id FROM dependency_review WHERE id = #{id} FOR UPDATE")
    Long lockDependencyReview(@Param("id") long id);

    @Select("SELECT id, knowledge_point_id AS knowledgePointId, dependency_id AS dependencyId, "
            + "trigger_reason AS triggerReason, impact_snapshot AS impactSnapshot, status AS status, "
            + "resolution AS resolution, created_at AS createdAt, resolved_at AS resolvedAt FROM dependency_review "
            + "WHERE (#{status} IS NULL OR status = #{status}) AND (#{pointId} IS NULL OR knowledge_point_id = #{pointId}) "
            + "ORDER BY id DESC")
    List<KnowledgeDbRows.DependencyReviewDb> listDependencyReviews(@Param("status") String status,
                                                                  @Param("pointId") Long pointId);

    @Select("SELECT COUNT(*) FROM dependency_review WHERE knowledge_point_id = #{pointId} AND status = 'pending'")
    int countPendingDependencyReviews(@Param("pointId") long pointId);

    @Select("SELECT COUNT(*) FROM dependency_review WHERE knowledge_point_id = #{pointId} AND status = #{status}")
    int countDependencyReviewsByStatus(@Param("pointId") long pointId, @Param("status") String status);

    @Select("SELECT COUNT(*) FROM dependency_review WHERE knowledge_point_id = #{pointId} "
            + "AND dependency_id = #{dependencyId} AND status = 'pending'")
    int countPendingReviewForPointAndDependency(@Param("pointId") long pointId,
                                                @Param("dependencyId") long dependencyId);

    @Select("SELECT id, knowledge_point_id AS knowledgePointId, dependency_id AS dependencyId, "
            + "trigger_reason AS triggerReason, impact_snapshot AS impactSnapshot, status AS status, "
            + "resolution AS resolution, created_at AS createdAt, resolved_at AS resolvedAt FROM dependency_review "
            + "WHERE knowledge_point_id = #{pointId} AND dependency_id = #{dependencyId} AND status = 'pending' "
            + "ORDER BY id DESC LIMIT 1")
    KnowledgeDbRows.DependencyReviewDb findPendingReviewForPointAndDependency(@Param("pointId") long pointId,
                                                                             @Param("dependencyId") long dependencyId);

    @Update("UPDATE dependency_review SET status = #{status}, resolution = #{resolution}, "
            + "resolved_at = #{resolvedAt} WHERE id = #{id} AND status = 'pending'")
    int updateDependencyReview(@Param("id") long id, @Param("status") String status,
                               @Param("resolution") String resolution,
                               @Param("resolvedAt") LocalDateTime resolvedAt);

    @Insert("INSERT INTO audit_event (event_id, actor, object_type, object_public_id, action_type, occurred_at, "
            + "before_summary, after_summary, result_status, failure_reason, operation_id) VALUES (#{eventId}, "
            + "#{actor}, #{objectType}, #{objectPublicId}, #{actionType}, #{occurredAt}, #{beforeSummary}, "
            + "#{afterSummary}, #{resultStatus}, NULL, #{operationId})")
    int insertAuditEvent(@Param("eventId") byte[] eventId, @Param("actor") String actor,
                         @Param("objectType") String objectType, @Param("objectPublicId") byte[] objectPublicId,
                         @Param("actionType") String actionType, @Param("occurredAt") LocalDateTime occurredAt,
                         @Param("beforeSummary") String beforeSummary, @Param("afterSummary") String afterSummary,
                         @Param("resultStatus") String resultStatus, @Param("operationId") String operationId);

    @Select("SELECT id, event_id AS eventId, actor AS actor, object_type AS objectType, "
            + "object_public_id AS objectPublicId, action_type AS actionType, occurred_at AS occurredAt, "
            + "before_summary AS beforeSummary, after_summary AS afterSummary, result_status AS resultStatus, "
            + "failure_reason AS failureReason, operation_id AS operationId FROM audit_event "
            + "WHERE object_type = #{objectType} AND object_public_id = #{objectPublicId} ORDER BY id DESC")
    List<KnowledgeDbRows.PointAuditEventDb> listAuditEvents(@Param("objectType") String objectType,
                                                           @Param("objectPublicId") byte[] objectPublicId);

    // ---- clusters & proposals ----
    @Insert("INSERT INTO cluster_record (public_id, algorithm_name, algorithm_version, parameter_version, threshold, "
            + "result_status, input_snapshot, result_snapshot, started_at, completed_at) VALUES (#{publicId}, "
            + "#{algorithmName}, #{algorithmVersion}, #{parameterVersion}, #{threshold}, #{resultStatus}, "
            + "#{inputSnapshot}, #{resultSnapshot}, #{startedAt}, #{completedAt})")
    int insertClusterRecord(@Param("publicId") byte[] publicId, @Param("algorithmName") String algorithmName,
                            @Param("algorithmVersion") String algorithmVersion,
                            @Param("parameterVersion") String parameterVersion,
                            @Param("threshold") BigDecimal threshold, @Param("resultStatus") String resultStatus,
                            @Param("inputSnapshot") String inputSnapshot,
                            @Param("resultSnapshot") String resultSnapshot,
                            @Param("startedAt") LocalDateTime startedAt,
                            @Param("completedAt") LocalDateTime completedAt);

    @Select("SELECT id, public_id AS publicId, algorithm_name AS algorithmName, "
            + "algorithm_version AS algorithmVersion, parameter_version AS parameterVersion, "
            + "threshold AS threshold, result_status AS resultStatus, input_snapshot AS inputSnapshot, "
            + "result_snapshot AS resultSnapshot, started_at AS startedAt, completed_at AS completedAt "
            + "FROM cluster_record WHERE public_id = #{publicId} LIMIT 1")
    KnowledgeDbRows.ClusterRecordDb findClusterRecordByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT id, public_id AS publicId, algorithm_name AS algorithmName, "
            + "algorithm_version AS algorithmVersion, parameter_version AS parameterVersion, "
            + "threshold AS threshold, result_status AS resultStatus, input_snapshot AS inputSnapshot, "
            + "result_snapshot AS resultSnapshot, started_at AS startedAt, completed_at AS completedAt "
            + "FROM cluster_record ORDER BY id DESC")
    List<KnowledgeDbRows.ClusterRecordDb> listClusterRecords();

    @Insert("INSERT INTO cluster_member (cluster_record_id, cluster_key, entry_id, similarity_min, feature_version) "
            + "VALUES (#{recordId}, #{clusterKey}, #{entryId}, #{similarityMin}, #{featureVersion})")
    int insertClusterMember(@Param("recordId") long recordId, @Param("clusterKey") String clusterKey,
                            @Param("entryId") long entryId, @Param("similarityMin") BigDecimal similarityMin,
                            @Param("featureVersion") String featureVersion);

    @Select("SELECT cluster_record_id AS clusterRecordId, cluster_key AS clusterKey, entry_id AS entryId, "
            + "similarity_min AS similarityMin, feature_version AS featureVersion FROM cluster_member "
            + "WHERE cluster_record_id = #{recordId} ORDER BY cluster_key, entry_id")
    List<KnowledgeDbRows.ClusterMemberDb> listClusterMembers(@Param("recordId") long recordId);

    @Insert("INSERT INTO branch_proposal (public_id, cluster_record_id, proposed_name, proposed_description, "
            + "rationale, proposal_source, status, decision_at, created_at) VALUES (#{publicId}, #{clusterRecordId}, "
            + "#{name}, #{description}, #{rationale}, #{source}, #{status}, #{decisionAt}, #{now})")
    int insertProposal(@Param("publicId") byte[] publicId, @Param("clusterRecordId") Long clusterRecordId,
                       @Param("name") String name, @Param("description") String description,
                       @Param("rationale") String rationale, @Param("source") String source,
                       @Param("status") String status, @Param("decisionAt") LocalDateTime decisionAt,
                       @Param("now") LocalDateTime now);

    @Select("SELECT " + PROPOSAL_COLS + "WHERE public_id = #{publicId} LIMIT 1")
    KnowledgeDbRows.BranchProposalDb findProposalByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + PROPOSAL_COLS + "WHERE id = #{id} LIMIT 1")
    KnowledgeDbRows.BranchProposalDb findProposalById(@Param("id") long id);

    @Select("SELECT " + PROPOSAL_COLS + "ORDER BY id DESC")
    List<KnowledgeDbRows.BranchProposalDb> listProposals();

    @Update("UPDATE branch_proposal SET status = #{status}, decision_at = #{decisionAt}, "
            + "proposed_name = #{name} WHERE id = #{id}")
    int updateProposal(@Param("id") long id, @Param("status") String status,
                       @Param("decisionAt") LocalDateTime decisionAt, @Param("name") String name);

    @Update("UPDATE branch_proposal SET cluster_record_id = #{recordId} WHERE id = #{id}")
    int linkProposalToCluster(@Param("id") long id, @Param("recordId") long recordId);
}
