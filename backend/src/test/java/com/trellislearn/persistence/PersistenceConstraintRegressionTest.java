package com.trellislearn.persistence;

import com.trellislearn.common.id.UuidBinary16Codec;
import com.trellislearn.common.id.UuidV7;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T013：核心表 PK / FK / UNIQUE / CHECK / 组合外键 / 生成列 / 事务回滚回归测试（真实 MySQL 8.0.43）。
 */
class PersistenceConstraintRegressionTest {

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

    @Test
    void primaryKeyDuplicateIsRejected() throws SQLException {
        long id = insertBranch("分支A");
        SQLException error = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO knowledge_branch(id, public_id, parent_branch_id, branch_name, description, depth, "
                        + "sibling_order, status, created_at, updated_at) VALUES (?, ?, NULL, '重复PK', NULL, 1, 0, 'active', NOW(6), NOW(6))",
                id, publicIdBytes());
        assertEquals("23000", error.getSQLState());
        assertEquals(1062, error.getErrorCode());
    }

    @Test
    void foreignKeyViolationIsRejected() {
        SQLException error = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO knowledge_entry(public_id, branch_id, branch_assignment_source, branch_assigned_at, title, "
                        + "buffer_status, buffer_entered_at, organization_note, source_analysis_task_id, created_at, updated_at) "
                        + "VALUES (?, 999999, 'user_manual', NOW(6), '孤儿条目', 'assigned', NOW(6), NULL, NULL, NOW(6), NOW(6))",
                publicIdBytes());
        assertEquals("23000", error.getSQLState());
        assertEquals(1452, error.getErrorCode());
    }

    @Test
    void uniquePublicIdIsEnforced() throws SQLException {
        byte[] publicId = publicIdBytes();
        insertReturningKey(connection, "INSERT INTO knowledge_branch(public_id, parent_branch_id, branch_name, description, "
                + "depth, sibling_order, status, created_at, updated_at) VALUES (?, NULL, '分支1', NULL, 1, 0, 'active', NOW(6), NOW(6))", publicId);
        SQLException error = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO knowledge_branch(public_id, parent_branch_id, branch_name, description, "
                        + "depth, sibling_order, status, created_at, updated_at) VALUES (?, NULL, '分支2', NULL, 1, 1, 'active', NOW(6), NOW(6))", publicId);
        assertEquals(1062, error.getErrorCode());
    }

    @Test
    void checkConstraintOnEntryBufferStatusAndBranchIsEnforced() throws SQLException {
        long branchId = insertBranch("分支A");
        SQLException error = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO knowledge_entry(public_id, branch_id, branch_assignment_source, branch_assigned_at, title, "
                        + "buffer_status, buffer_entered_at, organization_note, source_analysis_task_id, created_at, updated_at) "
                        + "VALUES (?, ?, 'user_manual', NOW(6), '非法缓冲区条目', 'in_buffer', NOW(6), NULL, NULL, NOW(6), NOW(6))",
                publicIdBytes(), branchId);
        assertNotEquals("00000", error.getSQLState());
        assertEquals(3819, error.getErrorCode(), "MySQL CHECK 违反错误码应为 3819");

        long inBufferEntry = insertReturningKey(connection,
                "INSERT INTO knowledge_entry(public_id, branch_id, branch_assignment_source, branch_assigned_at, title, "
                        + "buffer_status, buffer_entered_at, organization_note, source_analysis_task_id, created_at, updated_at) "
                        + "VALUES (?, NULL, NULL, NULL, '缓冲区条目', 'in_buffer', NOW(6), NULL, NULL, NOW(6), NOW(6))",
                publicIdBytes());
        assertTrue(inBufferEntry > 0);
    }

    @Test
    void generatedActiveFlagAllowsAtMostOneActivePlanVersion() throws SQLException {
        long supersededA = insertPlanVersion("superseded");
        long supersededB = insertPlanVersion("superseded");
        long active = insertPlanVersion("active");
        assertTrue(supersededA > 0 && supersededB > 0 && active > 0);

        SQLException duplicateActive = MySqlTestSupport.expectSqlFailure(connection,
                planVersionInsertSql(), publicIdBytes(), 2, "active");
        assertEquals(1062, duplicateActive.getErrorCode(), "active_flag 唯一约束应拒绝第二条 active");

        insertPlanVersion("draft");
        insertPlanVersion("failed");

        MySqlTestSupport.execute(connection, "UPDATE learning_plan_version SET status = 'superseded' WHERE id = ?", active);
        long nextActive = insertPlanVersion("active");
        assertTrue(nextActive > active);
    }

    @Test
    void compositeForeignKeyEnforcesSameOriginalFile() throws SQLException {
        long fileA = insertOriginalFile("A");
        long fileB = insertOriginalFile("B");
        long taskA = insertAnalysisTask(fileA, "task-a");

        SQLException mismatched = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO parsing_artifact(public_id, original_file_id, analysis_task_id, version_number, storage_path, "
                        + "artifact_format, processing_status, quality_status, failure_reason, checksum_sha256, created_at) "
                        + "VALUES (?, ?, ?, 1, 'files/x.json', 'json', '已完成', NULL, NULL, ?, NOW(6))",
                publicIdBytes(), fileB, taskA, checksum());
        assertEquals(1452, mismatched.getErrorCode(), "组合外键应拒绝跨文件挂接解析产物");

        long artifact = insertReturningKey(connection,
                "INSERT INTO parsing_artifact(public_id, original_file_id, analysis_task_id, version_number, storage_path, "
                        + "artifact_format, processing_status, quality_status, failure_reason, checksum_sha256, created_at) "
                        + "VALUES (?, ?, ?, 1, 'files/x.json', 'json', '已完成', NULL, NULL, ?, NOW(6))",
                publicIdBytes(), fileA, taskA, checksum());
        assertTrue(artifact > 0);
    }

    @Test
    void transactionRollbackRevertsAllWrites() throws SQLException {
        connection.setAutoCommit(false);
        insertBranch("将回滚分支");
        assertEquals(1, MySqlTestSupport.queryStrings(connection, "SELECT COUNT(*) FROM knowledge_branch").stream()
                .mapToInt(Integer::parseInt).sum());
        connection.rollback();
        connection.setAutoCommit(true);
        assertEquals(0, MySqlTestSupport.count("knowledge_branch", null));
    }

    // ---------- helpers ----------

    private long insertReturningKey(Connection connection, String sql, Object... params) throws SQLException {
        return MySqlTestSupport.insertReturningKey(connection, sql, params);
    }

    private byte[] publicIdBytes() {
        return UuidBinary16Codec.encode(UuidV7.generate(Instant.now()));
    }

    private byte[] checksum() {
        byte[] bytes = new byte[32];
        for (int i = 0; i < 32; i++) {
            bytes[i] = (byte) (i + 1);
        }
        return bytes;
    }

    private long insertBranch(String name) throws SQLException {
        return insertReturningKey(connection, "INSERT INTO knowledge_branch(public_id, parent_branch_id, branch_name, description, "
                + "depth, sibling_order, status, created_at, updated_at) VALUES (?, NULL, ?, NULL, 1, 0, 'active', NOW(6), NOW(6))",
                publicIdBytes(), name);
    }

    private long insertOriginalFile(String suffix) throws SQLException {
        return insertReturningKey(connection,
                "INSERT INTO original_file(public_id, original_name, storage_path, mime_type, file_size_bytes, "
                        + "checksum_sha256, upload_status, uploaded_at, deleted_at) "
                        + "VALUES (?, ?, ?, 'image/png', 100, ?, '已上传', NOW(6), NULL)",
                publicIdBytes(), "file-" + suffix + ".png", "files/file-" + suffix + ".png", checksum());
    }

    private long insertAnalysisTask(long originalFileId, String key) throws SQLException {
        return insertReturningKey(connection,
                "INSERT INTO analysis_task(public_id, original_file_id, user_instruction, effective_instruction_snapshot, "
                        + "task_status, processing_stage, failure_category, failure_reason, retry_of_task_id, idempotency_key, "
                        + "started_at, completed_at, created_at) "
                        + "VALUES (?, ?, NULL, NULL, '待执行', NULL, NULL, NULL, NULL, ?, NULL, NULL, NOW(6))",
                publicIdBytes(), originalFileId, key);
    }

    private String planVersionInsertSql() {
        return "INSERT INTO learning_plan_version(public_id, version_number, parent_version_id, status, plan_snapshot, "
                + "goal_snapshot, dependency_snapshot, estimate_snapshot, daily_budget_snapshot, generation_basis, "
                + "adaptation_proposal_id, effective_at, created_at) "
                + "VALUES (?, ?, NULL, ?, JSON_OBJECT(), JSON_OBJECT(), JSON_OBJECT(), JSON_OBJECT(), JSON_OBJECT(), JSON_OBJECT(), NULL, NULL, NOW(6))";
    }

    private long insertPlanVersion(String status) throws SQLException {
        int versionNumber = (int) (System.nanoTime() % 1_000_000);
        return insertReturningKey(connection, planVersionInsertSql(), publicIdBytes(), versionNumber, status);
    }
}
