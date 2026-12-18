package com.trellislearn.planning.infrastructure;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 学习计划中心数据访问（T030/T031）。
 */
@Mapper
public interface PlanningMapper {

    String GOAL_COLS = "id, public_id AS publicId, goal_name AS goalName, goal_description AS goalDescription, "
            + "goal_type AS goalType, user_priority AS userPriority, status AS status, start_time AS startTime, "
            + "end_time AS endTime, created_at AS createdAt, updated_at AS updatedAt FROM learning_goal ";
    String PLAN_COLS = "id, public_id AS publicId, version_number AS versionNumber, "
            + "parent_version_id AS parentVersionId, status AS status, plan_snapshot AS planSnapshot, "
            + "goal_snapshot AS goalSnapshot, dependency_snapshot AS dependencySnapshot, "
            + "estimate_snapshot AS estimateSnapshot, daily_budget_snapshot AS dailyBudgetSnapshot, "
            + "generation_basis AS generationBasis, adaptation_proposal_id AS adaptationProposalId, "
            + "effective_at AS effectiveAt, created_at AS createdAt FROM learning_plan_version ";
    String GROUP_COLS = "id, plan_version_id AS planVersionId, task_date AS taskDate, group_order AS groupOrder, "
            + "daily_budget_minutes AS dailyBudgetMinutes, allocated_minutes AS allocatedMinutes, "
            + "created_at AS createdAt FROM daily_task_group ";
    String TASK_COLS = "id, public_id AS publicId, plan_version_id AS planVersionId, "
            + "daily_task_group_id AS dailyTaskGroupId, knowledge_point_id AS knowledgePointId, "
            + "task_date AS taskDate, task_order AS taskOrder, allocated_minutes AS allocatedMinutes, "
            + "estimated_minutes_snapshot AS estimatedMinutesSnapshot, primary_mode AS primaryMode, "
            + "task_status AS taskStatus, execution_marker AS executionMarker, created_at AS createdAt, "
            + "updated_at AS updatedAt FROM learning_task ";
    String HISTORY_COLS = "id, learning_task_id AS learningTaskId, from_status AS fromStatus, "
            + "to_status AS toStatus, execution_marker_before AS executionMarkerBefore, "
            + "execution_marker_after AS executionMarkerAfter, reason AS reason, actor AS actor, "
            + "occurred_at AS occurredAt FROM task_status_history ";
    String PROPOSAL_COLS = "id, public_id AS publicId, current_plan_version_id AS currentPlanVersionId, "
            + "proposed_plan_snapshot AS proposedPlanSnapshot, diff_snapshot AS diffSnapshot, "
            + "reason_snapshot AS reasonSnapshot, basis_snapshot AS basisSnapshot, status AS status, "
            + "decision_reason AS decisionReason, created_at AS createdAt, decided_at AS decidedAt "
            + "FROM adaptation_proposal ";
    String TIME_COLS = "id, public_id AS publicId, learning_task_id AS learningTaskId, "
            + "plan_version_id AS planVersionId, knowledge_point_id AS knowledgePointId, "
            + "started_at AS startedAt, ended_at AS endedAt, actual_duration_seconds AS actualDurationSeconds, "
            + "record_status AS recordStatus, correction_of_record_id AS correctionOfRecordId, note AS note, "
            + "recorded_at AS recordedAt FROM learning_time_record ";

    // ---- goals ----
    @Insert("INSERT INTO learning_goal (public_id, goal_name, goal_description, goal_type, user_priority, status, "
            + "start_time, end_time, created_at, updated_at) VALUES (#{publicId}, #{goalName}, #{goalDescription}, "
            + "#{goalType}, #{userPriority}, #{status}, #{startTime}, #{endTime}, #{now}, #{now})")
    int insertGoal(@Param("publicId") byte[] publicId, @Param("goalName") String goalName,
                   @Param("goalDescription") String goalDescription, @Param("goalType") String goalType,
                   @Param("userPriority") int userPriority, @Param("status") String status,
                   @Param("startTime") LocalDateTime startTime, @Param("endTime") LocalDateTime endTime,
                   @Param("now") LocalDateTime now);

    @Select("SELECT " + GOAL_COLS + "WHERE public_id = #{publicId} LIMIT 1")
    PlanningDbRows.GoalDb findGoalByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + GOAL_COLS + "WHERE id = #{id} LIMIT 1")
    PlanningDbRows.GoalDb findGoalById(@Param("id") long id);

    @Select("SELECT " + GOAL_COLS + "ORDER BY user_priority DESC, id ASC")
    List<PlanningDbRows.GoalDb> listGoals();

    @Update("UPDATE learning_goal SET goal_name = #{goalName}, goal_description = #{goalDescription}, "
            + "goal_type = #{goalType}, user_priority = #{userPriority}, status = #{status}, "
            + "start_time = #{startTime}, end_time = #{endTime}, updated_at = #{now} WHERE id = #{id}")
    int updateGoal(@Param("id") long id, @Param("goalName") String goalName,
                   @Param("goalDescription") String goalDescription, @Param("goalType") String goalType,
                   @Param("userPriority") int userPriority, @Param("status") String status,
                   @Param("startTime") LocalDateTime startTime, @Param("endTime") LocalDateTime endTime,
                   @Param("now") LocalDateTime now);

    @Insert("INSERT INTO learning_goal_link (goal_id, knowledge_point_id, link_status, relevance_level, "
            + "target_level, created_at, updated_at) VALUES (#{goalId}, #{pointId}, #{linkStatus}, "
            + "#{relevanceLevel}, #{targetLevel}, #{now}, #{now})")
    int insertGoalLink(@Param("goalId") long goalId, @Param("pointId") long pointId,
                       @Param("linkStatus") String linkStatus, @Param("relevanceLevel") BigDecimal relevanceLevel,
                       @Param("targetLevel") String targetLevel, @Param("now") LocalDateTime now);

    @Update("UPDATE learning_goal_link SET link_status = 'inactive', updated_at = #{now} WHERE goal_id = #{goalId}")
    int deactivateGoalLinks(@Param("goalId") long goalId, @Param("now") LocalDateTime now);

    @Select("SELECT id, goal_id AS goalId, knowledge_point_id AS knowledgePointId, link_status AS linkStatus, "
            + "relevance_level AS relevanceLevel, target_level AS targetLevel FROM learning_goal_link "
            + "WHERE goal_id = #{goalId} ORDER BY id")
    List<PlanningDbRows.GoalLinkDb> listGoalLinks(@Param("goalId") long goalId);

    @Insert("INSERT INTO learning_goal_history (goal_id, event_type, before_snapshot, after_snapshot, reason, "
            + "occurred_at) VALUES (#{goalId}, #{eventType}, #{before}, #{after}, #{reason}, #{now})")
    int insertGoalHistory(@Param("goalId") long goalId, @Param("eventType") String eventType,
                          @Param("before") String before, @Param("after") String after,
                          @Param("reason") String reason, @Param("now") LocalDateTime now);

    @Select("SELECT COUNT(*) FROM learning_goal_history WHERE goal_id = #{goalId}")
    int countGoalHistory(@Param("goalId") long goalId);

    @Select("SELECT public_id FROM knowledge_point WHERE public_id = #{publicId} LIMIT 1")
    byte[] findPointPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT id, public_id AS publicId, title AS title FROM knowledge_point WHERE public_id = #{publicId} "
            + "LIMIT 1")
    PlanningDbRows.PointTitleDb findPointTitleByPublicId(@Param("publicId") byte[] publicId);

    // ---- knowledge queries for plan generation ----
    @Select("SELECT id, public_id AS publicId, branch_name AS branchName, status AS status FROM knowledge_branch "
            + "WHERE public_id = #{publicId} LIMIT 1")
    PlanningDbRows.BranchDb findBranchByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT p.id, p.public_id AS publicId, p.title AS title, p.lifecycle_status AS lifecycleStatus, "
            + "COALESCE(lte.user_override_minutes, lte.adopted_minutes, lte.system_estimated_minutes) AS estimateMinutes, "
            + "lte.estimate_status AS estimateStatus FROM knowledge_point p "
            + "JOIN knowledge_entry ke ON ke.id = p.entry_id "
            + "LEFT JOIN learning_time_estimate lte ON lte.knowledge_point_id = p.id "
            + "WHERE ke.branch_id = #{branchId} AND ke.buffer_status = 'assigned' "
            + "AND p.lifecycle_status NOT IN ('已归档', '已废弃') "
            + "AND (p.dependency_review_status IS NULL OR p.dependency_review_status <> 'pending') ORDER BY p.id")
    List<PlanningDbRows.PointForPlanDb> listPointsForPlan(@Param("branchId") long branchId);

    @Select("SELECT d.id AS id, d.prerequisite_knowledge_point_id AS prerequisiteId, "
            + "d.dependent_knowledge_point_id AS dependentId, pp.public_id AS prerequisitePublicId, "
            + "dp.public_id AS dependentPublicId, d.dependency_kind AS dependencyKind, d.status AS status, "
            + "pe.branch_id AS prerequisiteBranchId, de.branch_id AS dependentBranchId FROM knowledge_dependency d "
            + "JOIN knowledge_point pp ON pp.id = d.prerequisite_knowledge_point_id "
            + "JOIN knowledge_entry pe ON pe.id = pp.entry_id "
            + "JOIN knowledge_point dp ON dp.id = d.dependent_knowledge_point_id "
            + "JOIN knowledge_entry de ON de.id = dp.entry_id "
            + "WHERE pe.branch_id = #{branchId} OR de.branch_id = #{branchId} ORDER BY d.id")
    List<PlanningDbRows.BranchDependencyDb> listBranchDependencies(@Param("branchId") long branchId);

    @Select("SELECT id FROM knowledge_point WHERE public_id = #{publicId} LIMIT 1")
    Long findPointIdByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT p.id, p.public_id AS publicId, p.title AS title FROM knowledge_point p "
            + "WHERE p.id = #{pointId} LIMIT 1")
    PlanningDbRows.PointTitleDb findPointById(@Param("pointId") long pointId);

    // ---- plan versions ----
    @Insert("INSERT INTO learning_plan_version (public_id, version_number, parent_version_id, status, "
            + "plan_snapshot, goal_snapshot, dependency_snapshot, estimate_snapshot, daily_budget_snapshot, "
            + "generation_basis, adaptation_proposal_id, effective_at, created_at) VALUES (#{publicId}, "
            + "#{versionNumber}, #{parentVersionId}, #{status}, #{planSnapshot}, #{goalSnapshot}, "
            + "#{dependencySnapshot}, #{estimateSnapshot}, #{dailyBudgetSnapshot}, #{generationBasis}, "
            + "#{adaptationProposalId}, #{effectiveAt}, #{now})")
    int insertPlanVersion(@Param("publicId") byte[] publicId, @Param("versionNumber") int versionNumber,
                          @Param("parentVersionId") Long parentVersionId, @Param("status") String status,
                          @Param("planSnapshot") String planSnapshot, @Param("goalSnapshot") String goalSnapshot,
                          @Param("dependencySnapshot") String dependencySnapshot,
                          @Param("estimateSnapshot") String estimateSnapshot,
                          @Param("dailyBudgetSnapshot") String dailyBudgetSnapshot,
                          @Param("generationBasis") String generationBasis,
                          @Param("adaptationProposalId") Long adaptationProposalId,
                          @Param("effectiveAt") LocalDateTime effectiveAt, @Param("now") LocalDateTime now);

    @Select("SELECT " + PLAN_COLS + "WHERE public_id = #{publicId} LIMIT 1")
    PlanningDbRows.PlanVersionDb findPlanByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + PLAN_COLS + "WHERE id = #{id} LIMIT 1")
    PlanningDbRows.PlanVersionDb findPlanById(@Param("id") long id);

    @Select("SELECT " + PLAN_COLS + "WHERE status = 'active' LIMIT 1")
    PlanningDbRows.PlanVersionDb findActivePlan();

    @Select("SELECT id FROM learning_plan_version WHERE status = 'active' LIMIT 1 FOR UPDATE")
    Long lockActivePlan();

    @Select("SELECT id FROM learning_plan_version WHERE status = 'superseded' ORDER BY id DESC LIMIT 1 FOR UPDATE")
    Long lockLatestSuperseded();

    @Select("SELECT COALESCE(MAX(version_number), 0) FROM learning_plan_version")
    int maxVersionNumber();

    @Update("UPDATE learning_plan_version SET status = 'superseded' WHERE id = #{id}")
    int markPlanSuperseded(@Param("id") long id);

    @Update("UPDATE learning_plan_version SET status = 'active', effective_at = #{effectiveAt} "
            + "WHERE id = #{id} AND status = 'draft'")
    int activatePlan(@Param("id") long id, @Param("effectiveAt") LocalDateTime effectiveAt);

    @Update("UPDATE learning_plan_version SET status = #{status} WHERE id = #{id} AND status = 'draft'")
    int markDraftStatus(@Param("id") long id, @Param("status") String status);

    @Select("SELECT COUNT(*) FROM learning_task WHERE plan_version_id = #{planVersionId}")
    int countTasksByPlan(@Param("planVersionId") long planVersionId);

    @Select("SELECT " + PLAN_COLS + "ORDER BY id DESC")
    List<PlanningDbRows.PlanVersionDb> listPlanVersions();

    // ---- daily groups & tasks ----
    @Insert("INSERT INTO daily_task_group (plan_version_id, task_date, group_order, daily_budget_minutes, "
            + "allocated_minutes, created_at) VALUES (#{planVersionId}, #{taskDate}, #{groupOrder}, "
            + "#{dailyBudgetMinutes}, #{allocatedMinutes}, #{now})")
    int insertDailyTaskGroup(@Param("planVersionId") long planVersionId, @Param("taskDate") LocalDate taskDate,
                             @Param("groupOrder") int groupOrder, @Param("dailyBudgetMinutes") int dailyBudgetMinutes,
                             @Param("allocatedMinutes") int allocatedMinutes, @Param("now") LocalDateTime now);

    @Select("SELECT " + GROUP_COLS + "WHERE plan_version_id = #{planVersionId} AND task_date = #{taskDate} "
            + "AND group_order = #{groupOrder} LIMIT 1")
    PlanningDbRows.DailyTaskGroupDb findDailyTaskGroup(@Param("planVersionId") long planVersionId,
                                                       @Param("taskDate") LocalDate taskDate,
                                                       @Param("groupOrder") int groupOrder);

    @Select("SELECT " + GROUP_COLS + "WHERE plan_version_id = #{planVersionId} ORDER BY task_date, group_order")
    List<PlanningDbRows.DailyTaskGroupDb> listDailyTaskGroups(@Param("planVersionId") long planVersionId);

    @Insert("INSERT INTO learning_task (public_id, plan_version_id, daily_task_group_id, knowledge_point_id, "
            + "task_date, task_order, allocated_minutes, estimated_minutes_snapshot, primary_mode, task_status, "
            + "execution_marker, created_at, updated_at) VALUES (#{publicId}, #{planVersionId}, #{groupId}, "
            + "#{pointId}, #{taskDate}, #{taskOrder}, #{allocatedMinutes}, #{estimatedMinutes}, #{primaryMode}, "
            + "#{taskStatus}, #{executionMarker}, #{now}, #{now})")
    int insertLearningTask(@Param("publicId") byte[] publicId, @Param("planVersionId") long planVersionId,
                           @Param("groupId") long groupId, @Param("pointId") long pointId,
                           @Param("taskDate") LocalDate taskDate, @Param("taskOrder") int taskOrder,
                           @Param("allocatedMinutes") int allocatedMinutes,
                           @Param("estimatedMinutes") Integer estimatedMinutes,
                           @Param("primaryMode") String primaryMode, @Param("taskStatus") String taskStatus,
                           @Param("executionMarker") String executionMarker, @Param("now") LocalDateTime now);

    @Select("SELECT " + TASK_COLS + "WHERE public_id = #{publicId} LIMIT 1")
    PlanningDbRows.LearningTaskDb findTaskByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + TASK_COLS + "WHERE id = #{id} LIMIT 1")
    PlanningDbRows.LearningTaskDb findTaskById(@Param("id") long id);

    @Select("SELECT " + TASK_COLS + "WHERE plan_version_id = #{planVersionId} ORDER BY task_date, task_order, id")
    List<PlanningDbRows.LearningTaskDb> listTasksByPlan(@Param("planVersionId") long planVersionId);

    @Select("SELECT " + TASK_COLS + "WHERE plan_version_id = #{planVersionId} AND task_date = #{taskDate} "
            + "ORDER BY task_order, id")
    List<PlanningDbRows.LearningTaskDb> listTasksByPlanAndDate(@Param("planVersionId") long planVersionId,
                                                               @Param("taskDate") LocalDate taskDate);

    @Select("SELECT " + TASK_COLS + "WHERE plan_version_id = #{planVersionId} AND task_date < #{taskDate} "
            + "AND task_status NOT IN ('已完成', '已跳过', '已取消') ORDER BY task_date, task_order, id")
    List<PlanningDbRows.LearningTaskDb> listOverdueTasks(@Param("planVersionId") long planVersionId,
                                                          @Param("taskDate") LocalDate taskDate);

    @Update("UPDATE learning_task SET task_status = #{taskStatus}, execution_marker = #{executionMarker}, "
            + "updated_at = #{now} WHERE id = #{id}")
    int updateTaskStatus(@Param("id") long id, @Param("taskStatus") String taskStatus,
                         @Param("executionMarker") String executionMarker, @Param("now") LocalDateTime now);

    @Insert("INSERT INTO task_status_history (learning_task_id, from_status, to_status, execution_marker_before, "
            + "execution_marker_after, reason, actor, occurred_at) VALUES (#{taskId}, #{fromStatus}, #{toStatus}, "
            + "#{markerBefore}, #{markerAfter}, #{reason}, #{actor}, #{now})")
    int insertTaskStatusHistory(@Param("taskId") long taskId, @Param("fromStatus") String fromStatus,
                                @Param("toStatus") String toStatus,
                                @Param("markerBefore") String markerBefore, @Param("markerAfter") String markerAfter,
                                @Param("reason") String reason, @Param("actor") String actor,
                                @Param("now") LocalDateTime now);

    @Select("SELECT COALESCE(MAX(id), 0) FROM task_status_history WHERE learning_task_id = #{taskId}")
    long maxHistoryIdForTask(@Param("taskId") long taskId);

    @Select("SELECT " + HISTORY_COLS + "WHERE learning_task_id = #{taskId} ORDER BY occurred_at, id")
    List<PlanningDbRows.TaskStatusHistoryDb> listTaskHistory(@Param("taskId") long taskId);

    @Select("SELECT h.id, h.learning_task_id AS learningTaskId, h.from_status AS fromStatus, "
            + "h.to_status AS toStatus, h.execution_marker_before AS executionMarkerBefore, "
            + "h.execution_marker_after AS executionMarkerAfter, h.reason AS reason, h.actor AS actor, "
            + "h.occurred_at AS occurredAt FROM task_status_history h "
            + "JOIN learning_task t ON t.id = h.learning_task_id WHERE t.plan_version_id = #{planVersionId} "
            + "ORDER BY h.occurred_at, h.id")
    List<PlanningDbRows.TaskStatusHistoryDb> listHistoryByPlan(@Param("planVersionId") long planVersionId);

    // ---- adaptation proposals ----
    @Insert("INSERT INTO adaptation_proposal (public_id, current_plan_version_id, proposed_plan_snapshot, "
            + "diff_snapshot, reason_snapshot, basis_snapshot, status, created_at) VALUES (#{publicId}, "
            + "#{currentPlanVersionId}, #{proposedSnapshot}, #{diffSnapshot}, #{reasonSnapshot}, #{basisSnapshot}, "
            + "'pending', #{now})")
    int insertProposal(@Param("publicId") byte[] publicId,
                       @Param("currentPlanVersionId") long currentPlanVersionId,
                       @Param("proposedSnapshot") String proposedSnapshot, @Param("diffSnapshot") String diffSnapshot,
                       @Param("reasonSnapshot") String reasonSnapshot, @Param("basisSnapshot") String basisSnapshot,
                       @Param("now") LocalDateTime now);

    @Select("SELECT " + PROPOSAL_COLS + "WHERE public_id = #{publicId} LIMIT 1")
    PlanningDbRows.ProposalDb findProposalByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + PROPOSAL_COLS + "WHERE id = #{id} LIMIT 1")
    PlanningDbRows.ProposalDb findProposalById(@Param("id") long id);

    @Select("SELECT " + PROPOSAL_COLS + "ORDER BY id DESC")
    List<PlanningDbRows.ProposalDb> listProposals();

    @Select("SELECT " + PROPOSAL_COLS + "WHERE current_plan_version_id = #{planVersionId} AND status = 'pending' "
            + "AND JSON_UNQUOTE(JSON_EXTRACT(basis_snapshot, '$.triggerSource')) = #{triggerSource} "
            + "ORDER BY id DESC LIMIT 1")
    PlanningDbRows.ProposalDb findPendingProposalByTriggerSource(@Param("planVersionId") long planVersionId,
                                                                  @Param("triggerSource") String triggerSource);

    @Update("UPDATE adaptation_proposal SET proposed_plan_snapshot = #{proposedSnapshot}, "
            + "diff_snapshot = #{diffSnapshot}, reason_snapshot = #{reasonSnapshot}, "
            + "basis_snapshot = #{basisSnapshot} WHERE id = #{id} AND status = 'pending'")
    int updateProposalSnapshots(@Param("id") long id, @Param("proposedSnapshot") String proposedSnapshot,
                                @Param("diffSnapshot") String diffSnapshot, @Param("reasonSnapshot") String reasonSnapshot,
                                @Param("basisSnapshot") String basisSnapshot);

    @Update("UPDATE adaptation_proposal SET status = #{status}, decision_reason = #{reason}, "
            + "decided_at = #{decidedAt} WHERE id = #{id} AND status = 'pending'")
    int decideProposal(@Param("id") long id, @Param("status") String status, @Param("reason") String reason,
                       @Param("decidedAt") LocalDateTime decidedAt);

    // ---- time records & content access ----
    @Insert("INSERT INTO learning_time_record (public_id, learning_task_id, plan_version_id, "
            + "knowledge_point_id, started_at, ended_at, actual_duration_seconds, record_status, "
            + "correction_of_record_id, note, recorded_at) VALUES (#{publicId}, #{taskId}, #{planVersionId}, "
            + "#{pointId}, #{startedAt}, #{endedAt}, #{seconds}, #{status}, #{correctionOf}, #{note}, #{now})")
    int insertTimeRecord(@Param("publicId") byte[] publicId, @Param("taskId") long taskId,
                         @Param("planVersionId") long planVersionId, @Param("pointId") long pointId,
                         @Param("startedAt") LocalDateTime startedAt, @Param("endedAt") LocalDateTime endedAt,
                         @Param("seconds") int seconds, @Param("status") String status,
                         @Param("correctionOf") Long correctionOf, @Param("note") String note,
                         @Param("now") LocalDateTime now);

    @Select("SELECT " + TIME_COLS + "WHERE public_id = #{publicId} LIMIT 1")
    PlanningDbRows.TimeRecordDb findTimeRecordByPublicId(@Param("publicId") byte[] publicId);

    @Select("SELECT " + TIME_COLS + "WHERE learning_task_id = #{taskId} ORDER BY recorded_at, id")
    List<PlanningDbRows.TimeRecordDb> listTimeRecordsByTask(@Param("taskId") long taskId);

    @Select("SELECT id, content_unit_id AS contentUnitId, knowledge_point_id AS knowledgePointId, "
            + "access_mode AS accessMode, access_status AS accessStatus, access_basis AS accessBasis, "
            + "opened_at AS openedAt, updated_at AS updatedAt FROM content_access_list "
            + "WHERE learning_task_id = #{taskId} ORDER BY id")
    List<PlanningDbRows.ContentAccessDb> listContentAccess(@Param("taskId") long taskId);
}
