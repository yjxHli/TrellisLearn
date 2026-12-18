package com.trellislearn.workspace.infrastructure;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 学习工作台只读聚合与界面偏好（dashboard_preference）访问。
 */
@Mapper
public interface WorkspaceMapper {

    @Select("SELECT id, public_id AS publicId FROM learning_plan_version WHERE status = 'active' LIMIT 1")
    WorkspaceDbRows.ActivePlanDb findActivePlan();

    @Select("SELECT t.public_id AS taskPublicId, t.task_date AS taskDate, t.task_order AS taskOrder, "
            + "t.allocated_minutes AS allocatedMinutes, t.primary_mode AS primaryMode, "
            + "t.task_status AS taskStatus, t.execution_marker AS executionMarker, "
            + "p.public_id AS pointPublicId, p.title AS pointTitle FROM learning_task t "
            + "JOIN knowledge_point p ON p.id = t.knowledge_point_id "
            + "WHERE t.plan_version_id = #{planVersionId} AND t.task_date = #{taskDate} "
            + "ORDER BY t.task_order, t.id")
    List<WorkspaceDbRows.TaskRowDb> listTasksForDate(@Param("planVersionId") long planVersionId,
                                                     @Param("taskDate") LocalDate taskDate);

    @Select("SELECT t.public_id AS taskPublicId, t.task_date AS taskDate, t.task_order AS taskOrder, "
            + "t.allocated_minutes AS allocatedMinutes, t.primary_mode AS primaryMode, "
            + "t.task_status AS taskStatus, t.execution_marker AS executionMarker, "
            + "p.public_id AS pointPublicId, p.title AS pointTitle FROM learning_task t "
            + "JOIN knowledge_point p ON p.id = t.knowledge_point_id "
            + "WHERE t.plan_version_id = #{planVersionId} AND t.primary_mode = '周期复习' "
            + "AND t.task_date <= #{taskDate} AND t.task_status NOT IN ('已完成', '已跳过', '已取消') "
            + "ORDER BY t.task_date, t.task_order, t.id")
    List<WorkspaceDbRows.TaskRowDb> listDueReviews(@Param("planVersionId") long planVersionId,
                                                   @Param("taskDate") LocalDate taskDate);

    @Select("SELECT h.id AS id, t.public_id AS taskPublicId, p.public_id AS pointPublicId, p.title AS pointTitle, "
            + "h.from_status AS fromStatus, h.to_status AS toStatus, "
            + "h.execution_marker_after AS executionMarkerAfter, h.reason AS reason, "
            + "h.occurred_at AS occurredAt FROM task_status_history h "
            + "JOIN learning_task t ON t.id = h.learning_task_id "
            + "JOIN knowledge_point p ON p.id = t.knowledge_point_id "
            + "ORDER BY h.occurred_at DESC, h.id DESC LIMIT #{limit}")
    List<WorkspaceDbRows.RecentRecordDb> listRecentRecords(@Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM knowledge_dependency WHERE status = 'pending'")
    long countPendingDependencies();

    @Select("SELECT COUNT(*) FROM branch_proposal WHERE status = 'pending'")
    long countPendingBranchProposals();

    @Select("SELECT COUNT(*) FROM adaptation_proposal WHERE status = 'pending'")
    long countPendingPlanProposals();

    @Select("SELECT COUNT(*) FROM ai_invocation WHERE usage_truth_status = 'pending_verification'")
    long countPendingAiVerifications();

    @Select("SELECT COUNT(*) FROM knowledge_entry")
    long countKnowledgeEntries();

    @Select("SELECT COUNT(*) FROM original_file")
    long countOriginalFiles();

    @Select("SELECT id, module_code AS moduleCode, visible AS visible, display_order AS displayOrder, "
            + "layout_config AS layoutConfig, updated_at AS updatedAt FROM dashboard_preference "
            + "ORDER BY display_order, id")
    List<WorkspaceDbRows.DashboardPreferenceDb> listDashboardPreferences();

    @Delete("DELETE FROM dashboard_preference WHERE module_code = #{moduleCode}")
    int deleteDashboardPreference(@Param("moduleCode") String moduleCode);

    @Insert("INSERT INTO dashboard_preference (module_code, visible, display_order, layout_config, updated_at) "
            + "VALUES (#{moduleCode}, #{visible}, #{displayOrder}, #{layoutConfig}, #{now})")
    int insertDashboardPreference(@Param("moduleCode") String moduleCode, @Param("visible") boolean visible,
                                  @Param("displayOrder") int displayOrder,
                                  @Param("layoutConfig") String layoutConfig, @Param("now") LocalDateTime now);
}
