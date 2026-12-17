package com.trellislearn.persistence;

import com.trellislearn.common.id.UuidBinary16Codec;
import com.trellislearn.common.id.UuidV7;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T011 / DDL-05：21.4 受控词表列定义与 CHECK 的正向/反向验证（真实 MySQL 8.0.43）。
 */
class ControlledVocabularyAlignmentTest {

    private Connection connection;

    @BeforeEach
    void setUp() throws SQLException {
        MySqlTestSupport.cleanAndMigrate(null);
        connection = MySqlTestSupport.openConnection();
        MySqlTestSupport.assertRealMySql8043(connection);
    }

    @AfterEach
    void tearDown() throws SQLException {
        connection.close();
    }

    private record Expectation(String table, String checkName, List<String> allowedValues) {
    }

    private static List<Expectation> expectations() {
        return List.of(
                new Expectation("key_version", "chk_key_version_status",
                        List.of("active", "rotating", "retired", "destroy_pending", "destroyed")),
                new Expectation("key_version", "chk_key_version_migration_status",
                        List.of("none", "pending", "in_progress", "completed", "failed")),
                new Expectation("key_group", "chk_key_group_rotation_status",
                        List.of("none", "rotating", "completed", "failed")),
                new Expectation("key_group", "chk_key_group_migration_status",
                        List.of("none", "pending", "in_progress", "completed", "failed")),
                new Expectation("key_group", "chk_key_group_deletion_domain",
                        List.of("backup", "model_credential", "owner_credential")),
                new Expectation("deletion_tombstone", "chk_deletion_tombstone_deletion_scope",
                        List.of("backup", "model_credential", "owner_credential")),
                new Expectation("deletion_tombstone", "chk_deletion_tombstone_purge_status",
                        List.of("pending", "in_progress", "completed", "failed")),
                new Expectation("deletion_tombstone", "chk_deletion_tombstone_key_destruction_status",
                        List.of("not_started", "in_progress", "completed", "failed")),
                new Expectation("deletion_tombstone", "chk_deletion_tombstone_backup_cleanup_status",
                        List.of("pending", "in_progress", "completed", "failed")),
                new Expectation("content_access_list", "chk_content_access_list_access_mode",
                        List.of("normal", "temporary_channel")),
                new Expectation("content_access_list", "chk_content_access_list_access_status",
                        List.of("open", "blocked")),
                new Expectation("cleanup_task", "chk_cleanup_task_cleanup_type",
                        List.of("backup", "primary_storage", "derived_artifact", "key_destruction", "log_retention")),
                new Expectation("cleanup_task", "chk_cleanup_task_status",
                        List.of("待执行", "执行中", "已完成", "部分完成", "失败", "已取消")),
                new Expectation("analysis_task", "chk_analysis_task_task_status",
                        List.of("待执行", "执行中", "已完成", "部分完成", "失败", "已取消")),
                new Expectation("data_import_job", "chk_data_import_job_execution_status",
                        List.of("pending", "in_progress", "completed", "partially_completed", "failed")),
                new Expectation("data_import_item", "chk_data_import_item_item_status",
                        List.of("pending", "succeeded", "failed")),
                new Expectation("knowledge_entry", "chk_knowledge_entry_buffer_status",
                        List.of("in_buffer", "assigned")),
                new Expectation("knowledge_entry", "chk_knowledge_entry_branch_assignment_source",
                        List.of("cluster_auto", "user_manual", "cluster_accepted", "cluster_adjusted", "unknown")),
                new Expectation("backup_record", "chk_backup_record_backup_type",
                        List.of("daily", "weekly", "monthly", "protection", "manual")),
                new Expectation("learning_task", "chk_learning_task_task_status",
                        List.of("待开始", "进行中", "已完成", "已延期", "已跳过", "已取消")),
                new Expectation("learning_task", "chk_learning_task_execution_marker",
                        List.of("受限执行", "阶段性完成")),
                new Expectation("knowledge_dependency", "chk_knowledge_dependency_kind",
                        List.of("hard", "non_hard")),
                new Expectation("knowledge_dependency", "chk_knowledge_dependency_status",
                        List.of("pending", "active")),
                new Expectation("knowledge_dependency", "chk_knowledge_dependency_source_layer",
                        List.of("L0", "L1", "L2", "L3")),
                new Expectation("ai_invocation", "chk_ai_invocation_usage_truth_status",
                        List.of("actual", "estimated", "pending_verification", "unavailable")),
                new Expectation("ai_invocation", "chk_ai_invocation_status",
                        List.of("pending", "running", "succeeded", "failed")),
                new Expectation("audit_event", "chk_audit_event_action_type",
                        List.of("create", "update", "delete", "archive", "recycle", "restore", "purge",
                                "confirm", "reject", "revoke", "replace", "plan_activate", "config_change",
                                "backup", "key_rotate", "key_destroy", "manual_verification")),
                new Expectation("audit_event", "chk_audit_event_result_status",
                        List.of("succeeded", "failed")),
                new Expectation("knowledge_source_link", "chk_knowledge_source_link_locator_type",
                        List.of("page", "section", "paragraph", "unspecified")),
                new Expectation("evidence_validity_policy", "chk_evidence_validity_policy_policy_status",
                        List.of("undetermined", "proposed", "validated", "active")),
                new Expectation("cluster_record", "chk_cluster_record_result_status",
                        List.of("completed", "unable_to_determine", "failed"))
        );
    }

    @Test
    void all21_4ConfirmedChecksExistWithExactAllowedValues() throws SQLException {
        Map<String, String> checkClauses = loadCheckClauses();
        for (Expectation expectation : expectations()) {
            String key = expectation.table() + "|" + expectation.checkName();
            String clause = checkClauses.get(key);
            assertTrue(clause != null, "缺少受控词表 CHECK: " + key);
            String normalized = normalize(clause);
            for (String value : expectation.allowedValues()) {
                assertTrue(normalized.contains("'" + value + "'"),
                        "CHECK " + key + " 缺少允许值 " + value + "，实际: " + clause);
            }
        }
    }

    @Test
    void chineseTaskStatusChecksOperateOnActualData() throws SQLException {
        byte[] checksum = new byte[32];
        long fileId = insertReturningKey(
                "INSERT INTO original_file(public_id, original_name, storage_path, mime_type, file_size_bytes, "
                        + "checksum_sha256, upload_status, uploaded_at, deleted_at) "
                        + "VALUES (?, 'a.png', 'files/a.png', 'image/png', 100, ?, '已上传', NOW(6), NULL)",
                publicIdBytes(), checksum);
        insertReturningKey(
                "INSERT INTO analysis_task(public_id, original_file_id, task_status, idempotency_key, created_at) "
                        + "VALUES (?, ?, '待执行', 'idem-cn-1', NOW(6))",
                publicIdBytes(), fileId);
        SQLException englishStatus = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO analysis_task(public_id, original_file_id, task_status, idempotency_key, created_at) "
                        + "VALUES (?, ?, 'pending', 'idem-cn-2', NOW(6))",
                publicIdBytes(), fileId);
        assertEquals(3819, englishStatus.getErrorCode());

        insertReturningKey(
                "INSERT INTO cleanup_task(cleanup_type, target_snapshot, status, attempt_count, idempotency_key) "
                        + "VALUES ('backup', JSON_OBJECT(), '执行中', 0, 'cleanup-cn-1')");
        SQLException invalidCleanupStatus = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO cleanup_task(cleanup_type, target_snapshot, status, attempt_count, idempotency_key) "
                        + "VALUES ('backup', JSON_OBJECT(), 'running', 0, 'cleanup-cn-2')");
        assertEquals(3819, invalidCleanupStatus.getErrorCode());
    }

    @Test
    void sourceVerificationFieldsHaveNoCheckConstraintAndAllowUnknownValues() throws SQLException {
        Map<String, String> checkClauses = loadCheckClauses();
        checkClauses.forEach((key, clause) -> {
            if (key.startsWith("knowledge_point|")) {
                assertFalse(clause.contains("source_verification_status"),
                        "KnowledgePoint.source_verification_status 在 M0 不得有 CHECK: " + clause);
            }
            if (key.startsWith("knowledge_source_link|")) {
                assertFalse(clause.contains("verification_status"),
                        "KnowledgeSourceLink.verification_status 在 M0 不得有 CHECK: " + clause);
            }
        });

        long branchId = insertBranch();
        long entryId = insertEntry(branchId);
        long pointId = insertPoint(entryId, "任意核实值（待 M4 确认）");
        assertTrue(pointId > 0);

        long fileId = insertOriginalFile();
        long linkId = insertReturningKey(
                "INSERT INTO knowledge_source_link(public_id, knowledge_point_id, original_file_id, parsing_artifact_id, "
                        + "locator_type, locator_value, verification_status, source_snapshot, linked_at) "
                        + "VALUES (?, ?, ?, NULL, 'page', '12', '任意值（待 M4 确认）', JSON_OBJECT('note', 'manual'), NOW(6))",
                publicIdBytes(), pointId, fileId);
        assertTrue(linkId > 0);

        SQLException invalidLocator = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO knowledge_source_link(public_id, knowledge_point_id, original_file_id, parsing_artifact_id, "
                        + "locator_type, locator_value, verification_status, source_snapshot, linked_at) "
                        + "VALUES (?, ?, ?, NULL, 'chapter', NULL, NULL, JSON_OBJECT(), NOW(6))",
                publicIdBytes(), pointId, fileId);
        assertEquals(3819, invalidLocator.getErrorCode(), "locator_type 非法值必须被 CHECK 拒绝");
    }

    @Test
    void auditEventAcceptsConfirmedActionsAndRejectsOthers() throws SQLException {
        insertReturningKey(
                "INSERT INTO audit_event(event_id, actor, object_type, object_public_id, action_type, occurred_at, "
                        + "before_summary, after_summary, result_status, failure_reason, operation_id) "
                        + "VALUES (?, 'user', 'AIInvocation', ?, 'manual_verification', NOW(6), NULL, JSON_OBJECT('outcome','A'), 'succeeded', NULL, 'op-1')",
                publicIdBytes(), publicIdBytes());
        SQLException badAction = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO audit_event(event_id, actor, object_type, object_public_id, action_type, occurred_at, "
                        + "result_status) VALUES (?, 'user', 'AIInvocation', ?, 'unknown_action', NOW(6), 'succeeded')",
                publicIdBytes(), publicIdBytes());
        assertEquals(3819, badAction.getErrorCode());
        SQLException badResult = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO audit_event(event_id, actor, object_type, object_public_id, action_type, occurred_at, "
                        + "result_status) VALUES (?, 'user', 'AIInvocation', ?, 'manual_verification', NOW(6), 'unknown')",
                publicIdBytes(), publicIdBytes());
        assertEquals(3819, badResult.getErrorCode());
    }

    @Test
    void deletionTombstoneChecksAndDefaultsAreApplied() throws SQLException {
        long id = insertReturningKey(
                "INSERT INTO deletion_tombstone(object_type, object_public_id, deletion_scope, requested_at, "
                        + "dependency_resolution_snapshot) VALUES ('KnowledgePoint', ?, 'backup', NOW(6), JSON_OBJECT())",
                publicIdBytes());
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT purge_status, backup_cleanup_status, key_destruction_status FROM deletion_tombstone WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                assertEquals("pending", resultSet.getString("purge_status"));
                assertEquals("pending", resultSet.getString("backup_cleanup_status"));
                assertEquals((Object) null, resultSet.getObject("key_destruction_status"));
            }
        }
        SQLException badPurge = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO deletion_tombstone(object_type, object_public_id, deletion_scope, requested_at, purge_status, "
                        + "dependency_resolution_snapshot) VALUES ('KnowledgePoint', ?, 'backup', NOW(6), 'overdue', JSON_OBJECT())",
                publicIdBytes());
        assertEquals(3819, badPurge.getErrorCode());
        SQLException badScope = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO deletion_tombstone(object_type, object_public_id, deletion_scope, requested_at, "
                        + "dependency_resolution_snapshot) VALUES ('KnowledgePoint', ?, 'unknown_scope', NOW(6), JSON_OBJECT())",
                publicIdBytes());
        assertEquals(3819, badScope.getErrorCode());
        SQLException badKeyStatus = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO deletion_tombstone(object_type, object_public_id, deletion_scope, requested_at, "
                        + "key_destruction_status, dependency_resolution_snapshot) "
                        + "VALUES ('KnowledgePoint', ?, 'backup', NOW(6), 'pending_review', JSON_OBJECT())",
                publicIdBytes());
        assertEquals(3819, badKeyStatus.getErrorCode());
    }

    @Test
    void keyVersionLifecycleAndMigrationPairingChecksAreEnforced() throws SQLException {
        long groupId = insertKeyGroup("ai_credentials", 1);
        long activeVersion = insertReturningKey(
                "INSERT INTO key_version(key_group_id, key_version, key_reference, status, migration_status, "
                        + "migration_verified_at, migration_verified_basis, destruction_task_id, activated_at, retired_at, destroyed_at) "
                        + "VALUES (?, 1, 'ref://dek/1', 'active', 'none', NOW(6), '从未用于加密', NULL, NOW(6), NULL, NULL)",
                groupId);
        assertTrue(activeVersion > 0);

        SQLException badStatus = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO key_version(key_group_id, key_version, key_reference, status, migration_status, "
                        + "migration_verified_at, migration_verified_basis, activated_at) "
                        + "VALUES (?, 2, 'ref://dek/2', 'pending_verification', 'none', NOW(6), '从未用于加密', NOW(6))",
                groupId);
        assertEquals(3819, badStatus.getErrorCode());

        long otherGroup = insertKeyGroup("backup_domain", 1);
        SQLException destroyWithoutMigration = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO key_version(key_group_id, key_version, key_reference, status, migration_status, "
                        + "migration_verified_at, migration_verified_basis, destruction_task_id, activated_at, retired_at) "
                        + "VALUES (?, 1, 'ref://dek/x', 'destroy_pending', 'pending', NULL, NULL, NULL, NOW(6), NOW(6))",
                otherGroup);
        assertEquals(3819, destroyWithoutMigration.getErrorCode());

        SQLException blankBasis = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO key_version(key_group_id, key_version, key_reference, status, migration_status, "
                        + "migration_verified_at, migration_verified_basis, activated_at) "
                        + "VALUES (?, 2, 'ref://dek/2', 'retired', 'completed', NOW(6), '   ', NOW(6))",
                groupId);
        assertEquals(3819, blankBasis.getErrorCode());
    }

    // ---------- helpers ----------

    private Map<String, String> loadCheckClauses() throws SQLException {
        Map<String, String> clauses = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT tc.table_name, tc.constraint_name, cc.check_clause "
                        + "FROM information_schema.table_constraints tc "
                        + "JOIN information_schema.check_constraints cc "
                        + "ON cc.constraint_schema = tc.constraint_schema AND cc.constraint_name = tc.constraint_name "
                        + "WHERE tc.table_schema = DATABASE() AND tc.constraint_type = 'CHECK'");
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                clauses.put(resultSet.getString(1) + "|" + resultSet.getString(2), resultSet.getString(3));
            }
        }
        return clauses;
    }

    private String normalize(String clause) {
        String cleaned = clause.replace("_utf8mb4", "").replace("\\", "").replace("`", "");
        // MySQL 8 的 information_schema.CHECK_CLAUSE 对非 ASCII 字面量返回 UTF-8 二次编码文本，先按字节还原再比较
        boolean latin1Only = cleaned.chars().allMatch(ch -> ch <= 0xFF);
        if (latin1Only) {
            try {
                return new String(cleaned.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1),
                        java.nio.charset.StandardCharsets.UTF_8);
            } catch (RuntimeException ignored) {
                return cleaned;
            }
        }
        return cleaned;
    }

    private byte[] publicIdBytes() {
        return UuidBinary16Codec.encode(UuidV7.generate());
    }

    private long insertBranch() throws SQLException {
        return insertReturningKey(
                "INSERT INTO knowledge_branch(public_id, parent_branch_id, branch_name, description, depth, sibling_order, "
                        + "status, created_at, updated_at) VALUES (?, NULL, '分支A', NULL, 1, 0, 'active', NOW(6), NOW(6))",
                publicIdBytes());
    }

    private long insertEntry(long branchId) throws SQLException {
        return insertReturningKey(
                "INSERT INTO knowledge_entry(public_id, branch_id, branch_assignment_source, branch_assigned_at, title, "
                        + "buffer_status, buffer_entered_at, organization_note, source_analysis_task_id, created_at, updated_at) "
                        + "VALUES (?, ?, 'user_manual', NOW(6), '条目A', 'assigned', NOW(6), NULL, NULL, NOW(6), NOW(6))",
                publicIdBytes(), branchId);
    }

    private long insertPoint(long entryId, String sourceVerificationStatus) throws SQLException {
        return insertReturningKey(
                "INSERT INTO knowledge_point(public_id, entry_id, title, content, knowledge_type, lifecycle_status, "
                        + "dependency_review_status, source_verification_status, created_at, updated_at) "
                        + "VALUES (?, ?, '知识点A', JSON_OBJECT('schemaVersion', 1), '事实记忆型', '有效', NULL, ?, NOW(6), NOW(6))",
                publicIdBytes(), entryId, sourceVerificationStatus);
    }

    private long insertOriginalFile() throws SQLException {
        byte[] checksum = new byte[32];
        return insertReturningKey(
                "INSERT INTO original_file(public_id, original_name, storage_path, mime_type, file_size_bytes, "
                        + "checksum_sha256, upload_status, uploaded_at, deleted_at) "
                        + "VALUES (?, 'a.png', 'files/a.png', 'image/png', 100, ?, '已上传', NOW(6), NULL)",
                publicIdBytes(), checksum);
    }

    private long insertKeyGroup(String groupCode, int keyVersion) throws SQLException {
        return insertReturningKey(
                "INSERT INTO key_group(group_code, deletion_domain, key_version, key_reference, rotation_status, "
                        + "migration_status, created_at, updated_at) "
                        + "VALUES (?, 'model_credential', ?, 'ref://kek/alias', 'none', 'none', NOW(6), NOW(6))",
                groupCode, keyVersion);
    }

    private long insertReturningKey(String sql, Object... params) throws SQLException {
        return MySqlTestSupport.insertReturningKey(connection, sql, params);
    }
}
