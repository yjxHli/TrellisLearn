package com.trellislearn.workspace.infrastructure;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 学习工作台只读聚合查询行投影（仅读取其他模块既有数据，不建立独立任务或掌握度数据）。
 */
public final class WorkspaceDbRows {

    private WorkspaceDbRows() {
    }

    public record ActivePlanDb(long id, byte[] publicId) {
    }

    public record TaskRowDb(byte[] taskPublicId, LocalDate taskDate, int taskOrder, int allocatedMinutes,
                            String primaryMode, String taskStatus, String executionMarker, byte[] pointPublicId,
                            String pointTitle) {
    }

    public record RecentRecordDb(long id, byte[] taskPublicId, byte[] pointPublicId, String pointTitle,
                                 String fromStatus, String toStatus, String executionMarkerAfter, String reason,
                                 LocalDateTime occurredAt) {
    }

    public record DashboardPreferenceDb(long id, String moduleCode, boolean visible, int displayOrder,
                                        String layoutConfig, LocalDateTime updatedAt) {
    }
}
