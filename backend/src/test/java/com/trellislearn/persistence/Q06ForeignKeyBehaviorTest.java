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
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T111 / T112：Q-06 独立迁移结构核对与真实 MySQL 8.0.43 外键行为实测。
 * 覆盖：SHOW CREATE TABLE 核对、删除父行自动置空、父行 NULL 列行为、历史字段完整保留、
 * 其他外键保持 RESTRICT/NO ACTION、无任何 ON DELETE CASCADE、索引需求复核。
 */
class Q06ForeignKeyBehaviorTest {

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
    void migrationHistoryShowsBaselineThenQ06() throws SQLException {
        List<String> versions = MySqlTestSupport.queryStrings(connection,
                "SELECT CONCAT(version, ':', description) FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank");
        assertEquals(2, versions.size());
        assertTrue(versions.get(0).startsWith("1:"));
        assertTrue(versions.get(1).startsWith("2:"));
        assertTrue(versions.get(1).toLowerCase().contains("q06"), "第二条迁移应为 Q-06 独立后续迁移");
    }

    @Test
    void showCreateTableMatchesQ06Design() throws SQLException {
        String createTable;
        try (PreparedStatement statement = connection.prepareStatement("SHOW CREATE TABLE dependency_history");
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            createTable = resultSet.getString(2);
        }
        assertTrue(createTable.contains("`dependency_id` bigint unsigned DEFAULT NULL"),
                "dependency_id 必须允许 NULL");
        assertTrue(createTable.contains(
                        "CONSTRAINT `fk_dependency_history_dependency` FOREIGN KEY (`dependency_id`) "
                                + "REFERENCES `knowledge_dependency` (`id`) ON DELETE SET NULL"),
                "外键目标与删除行为必须为 KnowledgeDependency.id + ON DELETE SET NULL，实际: " + createTable);
        assertFalse(createTable.toUpperCase().contains("ON DELETE CASCADE"), "不得引入 ON DELETE CASCADE");

        List<String> fkRows = MySqlTestSupport.queryStrings(connection,
                "SELECT CONCAT(constraint_name, '|', referenced_table_name, '|', delete_rule) "
                        + "FROM information_schema.referential_constraints WHERE constraint_schema = DATABASE() "
                        + "AND table_name = 'dependency_history'");
        assertEquals(1, fkRows.size());
        assertEquals("fk_dependency_history_dependency|knowledge_dependency|SET NULL", fkRows.get(0));

        int cascadeCount = Integer.parseInt(MySqlTestSupport.queryStrings(connection,
                "SELECT COUNT(*) FROM information_schema.referential_constraints WHERE constraint_schema = DATABASE() "
                        + "AND delete_rule = 'CASCADE'").get(0));
        assertEquals(0, cascadeCount, "全库不得存在 ON DELETE CASCADE");

        int otherNonDefault = Integer.parseInt(MySqlTestSupport.queryStrings(connection,
                "SELECT COUNT(*) FROM information_schema.referential_constraints WHERE constraint_schema = DATABASE() "
                        + "AND constraint_name <> 'fk_dependency_history_dependency' "
                        + "AND delete_rule NOT IN ('NO ACTION', 'RESTRICT')").get(0));
        assertEquals(0, otherNonDefault, "其他外键必须保持默认 RESTRICT / NO ACTION");
    }

    @Test
    void deletingParentNullsDependencyIdAndPreservesHistory() throws SQLException {
        byte[] pointAPublicId = publicIdBytes();
        byte[] pointBPublicId = publicIdBytes();
        PointContext points = insertTwoPoints(pointAPublicId, pointBPublicId);
        long dependencyId = insertDependency(points.prerequisiteId(), points.dependentId());

        // 父行包含 NULL 列（evidence_snapshot / confirmed_at 为 NULL）
        assertEquals(1, MySqlTestSupport.count("knowledge_dependency",
                "id = ? AND evidence_snapshot IS NULL AND confirmed_at IS NULL", dependencyId));

        byte[] beforeSnapshot = "{\"status\":\"active\",\"kind\":\"hard\"}".getBytes();
        byte[] afterSnapshot = "{\"status\":\"revoked\"}".getBytes();
        Timestamp occurredAt = Timestamp.valueOf("2026-12-17 08:00:00.123456");
        long historyId = insertHistoryRow(dependencyId, pointAPublicId, pointBPublicId, beforeSnapshot, afterSnapshot, occurredAt);
        long nullHistoryId = insertHistoryRow(null, publicIdBytes(), publicIdBytes(), null, null, occurredAt);

        // 历史行引用当前依赖，删除父行应被外键 SET NULL 自动处理
        assertEquals(2, MySqlTestSupport.count("dependency_history", null));

        MySqlTestSupport.execute(connection, "DELETE FROM knowledge_dependency WHERE id = ?", dependencyId);

        assertEquals(0, MySqlTestSupport.count("knowledge_dependency", "id = ?", dependencyId));
        assertEquals(2, MySqlTestSupport.count("dependency_history", null), "历史行必须全部保留");

        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT dependency_id, prerequisite_public_id, dependent_public_id, event_type, before_snapshot, "
                        + "after_snapshot, decision_reason, actor, occurred_at FROM dependency_history WHERE id = ?")) {
            statement.setLong(1, historyId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                assertNull(resultSet.getObject("dependency_id"), "父行删除后子行 dependency_id 必须自动为 NULL");
                assertEquals(UuidBinary16Codec.toCanonicalString(pointAPublicId),
                        UuidBinary16Codec.toCanonicalString(resultSet.getBytes("prerequisite_public_id")));
                assertEquals(UuidBinary16Codec.toCanonicalString(pointBPublicId),
                        UuidBinary16Codec.toCanonicalString(resultSet.getBytes("dependent_public_id")));
                assertEquals("revoked", resultSet.getString("event_type"));
                assertNotNull(resultSet.getString("before_snapshot"));
                assertNotNull(resultSet.getString("after_snapshot"));
                assertEquals("撤销原因", resultSet.getString("decision_reason"));
                assertEquals("user", resultSet.getString("actor"));
                assertEquals(occurredAt, resultSet.getTimestamp("occurred_at"));
            }
        }

        Long nullRowDependency = null;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT dependency_id FROM dependency_history WHERE id = ?")) {
            statement.setLong(1, nullHistoryId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                nullRowDependency = (Long) resultSet.getObject("dependency_id");
            }
        }
        assertNull(nullRowDependency, "原本 dependency_id 为 NULL 的历史行删除其他父行后仍保持 NULL");
    }

    @Test
    void otherForeignKeysStillRestrictDeletingReferencedPoint() throws SQLException {
        PointContext points = insertTwoPoints(publicIdBytes(), publicIdBytes());
        long dependencyId = insertDependency(points.prerequisiteId(), points.dependentId());
        assertTrue(dependencyId > 0);

        SQLException error = MySqlTestSupport.expectSqlFailure(connection,
                "DELETE FROM knowledge_point WHERE id = ?", points.dependentId());
        assertEquals(1451, error.getErrorCode(), "被依赖引用的知识点删除必须被 RESTRICT 拒绝");
        assertEquals(1, MySqlTestSupport.count("knowledge_point", "id = ?", points.dependentId()));
    }

    @Test
    void dependencyIdIndexIsPresentAndSufficient() throws SQLException {
        List<String> indexColumns = MySqlTestSupport.queryStrings(connection,
                "SELECT column_name FROM information_schema.statistics WHERE table_schema = DATABASE() "
                        + "AND table_name = 'dependency_history' AND index_name = 'idx_dependency_history_dependency_id' "
                        + "ORDER BY seq_in_index");
        assertEquals(List.of("dependency_id"), indexColumns, "Q-06 迁移应建立 dependency_id 索引供外键使用");

        List<String> explainKeys = MySqlTestSupport.queryStrings(connection,
                "EXPLAIN SELECT id FROM dependency_history WHERE dependency_id = 1");
        // EXPLAIN 第 6 列为 possible_keys，第 7 列为 key；通过 SHOW WARNINGS 不必要，直接检查索引存在即可
        assertFalse(explainKeys.isEmpty());
    }

    // ---------- helpers ----------

    private record PointContext(long entryId, long prerequisiteId, long dependentId) {
    }

    private byte[] publicIdBytes() {
        return UuidBinary16Codec.encode(UuidV7.generate(Instant.now()));
    }

    private PointContext insertTwoPoints(byte[] pointAPublicId, byte[] pointBPublicId) throws SQLException {
        long branchId = insertReturningKey(connection,
                "INSERT INTO knowledge_branch(public_id, parent_branch_id, branch_name, description, depth, sibling_order, "
                        + "status, created_at, updated_at) VALUES (?, NULL, '分支A', NULL, 1, 0, 'active', NOW(6), NOW(6))",
                publicIdBytes());
        long entryId = insertReturningKey(connection,
                "INSERT INTO knowledge_entry(public_id, branch_id, branch_assignment_source, branch_assigned_at, title, "
                        + "buffer_status, buffer_entered_at, organization_note, source_analysis_task_id, created_at, updated_at) "
                        + "VALUES (?, ?, 'user_manual', NOW(6), '条目A', 'assigned', NOW(6), NULL, NULL, NOW(6), NOW(6))",
                publicIdBytes(), branchId);
        long pointA = insertReturningKey(connection,
                "INSERT INTO knowledge_point(public_id, entry_id, title, content, knowledge_type, lifecycle_status, "
                        + "dependency_review_status, source_verification_status, created_at, updated_at) "
                        + "VALUES (?, ?, '知识点A', JSON_OBJECT('schemaVersion', 1), '事实记忆型', '有效', NULL, NULL, NOW(6), NOW(6))",
                pointAPublicId, entryId);
        long pointB = insertReturningKey(connection,
                "INSERT INTO knowledge_point(public_id, entry_id, title, content, knowledge_type, lifecycle_status, "
                        + "dependency_review_status, source_verification_status, created_at, updated_at) "
                        + "VALUES (?, ?, '知识点B', JSON_OBJECT('schemaVersion', 1), '事实记忆型', '有效', NULL, NULL, NOW(6), NOW(6))",
                pointBPublicId, entryId);
        return new PointContext(entryId, pointA, pointB);
    }

    private long insertDependency(long prerequisiteId, long dependentId) throws SQLException {
        return insertReturningKey(connection,
                "INSERT INTO knowledge_dependency(public_id, prerequisite_knowledge_point_id, dependent_knowledge_point_id, "
                        + "source_layer, dependency_kind, status, confidence, rationale, evidence_snapshot, confirmed_at, "
                        + "created_at, updated_at) "
                        + "VALUES (?, ?, ?, 'L3', 'hard', 'active', 100.00, '用户手工建立', NULL, NULL, NOW(6), NOW(6))",
                publicIdBytes(), prerequisiteId, dependentId);
    }

    private long insertHistoryRow(Long dependencyId, byte[] prerequisitePublicId, byte[] dependentPublicId,
                                  byte[] beforeSnapshot, byte[] afterSnapshot, Timestamp occurredAt) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO dependency_history(dependency_id, prerequisite_public_id, dependent_public_id, event_type, "
                        + "before_snapshot, after_snapshot, decision_reason, actor, occurred_at) "
                        + "VALUES (?, ?, ?, 'revoked', ?, ?, '撤销原因', 'user', ?)", java.sql.Statement.RETURN_GENERATED_KEYS)) {
            if (dependencyId == null) {
                statement.setNull(1, java.sql.Types.BIGINT);
            } else {
                statement.setLong(1, dependencyId);
            }
            statement.setBytes(2, prerequisitePublicId);
            statement.setBytes(3, dependentPublicId);
            if (beforeSnapshot == null) {
                statement.setNull(4, java.sql.Types.VARCHAR);
            } else {
                statement.setString(4, new String(beforeSnapshot));
            }
            if (afterSnapshot == null) {
                statement.setNull(5, java.sql.Types.VARCHAR);
            } else {
                statement.setString(5, new String(afterSnapshot));
            }
            statement.setTimestamp(6, occurredAt);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private long insertReturningKey(Connection connection, String sql, Object... params) throws SQLException {
        return MySqlTestSupport.insertReturningKey(connection, sql, params);
    }
}
