package com.trellislearn.persistence;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T009 / DDL-03：MySQL 8.0.43 通用约束能力最小验证（真实实例，禁止 H2）。
 * 与 db-capability/mysql-8-0-43-capability.sql 覆盖同一组能力。
 */
class MySqlConstraintCapabilityTest {

    private Connection connection;

    @BeforeEach
    void setUp() throws SQLException {
        connection = MySqlTestSupport.openConnection();
        MySqlTestSupport.assertRealMySql8043(connection);
        cleanup();
    }

    @AfterEach
    void tearDown() throws SQLException {
        cleanup();
        connection.close();
    }

    private void cleanup() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            for (String table : new String[]{"cap_java_child", "cap_java_parent", "cap_java_child_wrong",
                    "cap_java_parent_wrong", "cap_java_null_unique", "cap_java_generated", "cap_java_check",
                    "cap_java_json", "cap_java_trim"}) {
                statement.execute("DROP TABLE IF EXISTS " + table);
            }
        }
    }

    @Test
    void jsonPathGeneratedColumnIsSupported() throws SQLException {
        MySqlTestSupport.execute(connection, """
                CREATE TABLE cap_java_json (
                    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    access_basis JSON NOT NULL,
                    has_threshold_snapshot TINYINT(1) GENERATED ALWAYS AS
                        (JSON_CONTAINS_PATH(access_basis, 'one', '$.threshold_percent_snapshot')) STORED
                )""");
        MySqlTestSupport.execute(connection, "INSERT INTO cap_java_json(access_basis) VALUES ('{\"threshold_percent_snapshot\": 70}')");
        MySqlTestSupport.execute(connection, "INSERT INTO cap_java_json(access_basis) VALUES ('{\"threshold_decision\": \"not_applicable_no_prerequisite\"}')");
        assertEquals("1,0", String.join(",", MySqlTestSupport.queryStrings(connection,
                "SELECT has_threshold_snapshot FROM cap_java_json ORDER BY id")));
    }

    @Test
    void checkWithJsonContainsPathAndTrimIsSupported() throws SQLException {
        MySqlTestSupport.execute(connection, """
                CREATE TABLE cap_java_check (
                    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    access_basis JSON NOT NULL,
                    has_threshold_snapshot TINYINT(1) GENERATED ALWAYS AS
                        (JSON_CONTAINS_PATH(access_basis, 'one', '$.threshold_percent_snapshot')) STORED,
                    rule_version_id BIGINT UNSIGNED NULL,
                    CONSTRAINT chk_java_pair CHECK ((rule_version_id IS NOT NULL AND has_threshold_snapshot = 1)
                                                    OR (rule_version_id IS NULL AND has_threshold_snapshot = 0))
                )""");
        MySqlTestSupport.execute(connection,
                "INSERT INTO cap_java_check(access_basis, rule_version_id) VALUES ('{\"threshold_percent_snapshot\": 70}', 9)");
        SQLException missingSnapshot = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO cap_java_check(access_basis, rule_version_id) VALUES ('{\"threshold_decision\": \"applied\"}', 9)");
        assertNotEquals("00000", missingSnapshot.getSQLState());
        SQLException snapshotWithoutRule = MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO cap_java_check(access_basis, rule_version_id) VALUES ('{\"threshold_percent_snapshot\": 70}', NULL)");
        assertNotEquals("00000", snapshotWithoutRule.getSQLState());

        MySqlTestSupport.execute(connection, """
                CREATE TABLE cap_java_trim (
                    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    basis VARCHAR(255) NOT NULL,
                    CONSTRAINT chk_java_trim CHECK (TRIM(basis) <> '')
                )""");
        MySqlTestSupport.expectSqlFailure(connection, "INSERT INTO cap_java_trim(basis) VALUES ('   ')");
        MySqlTestSupport.execute(connection, "INSERT INTO cap_java_trim(basis) VALUES ('ok')");
    }

    @Test
    void uniqueNullSemanticsAndGeneratedActiveFlagAreSupported() throws SQLException {
        MySqlTestSupport.execute(connection, """
                CREATE TABLE cap_java_generated (
                    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    status VARCHAR(16) NOT NULL,
                    active_flag TINYINT GENERATED ALWAYS AS (IF(status = 'active', 1, NULL)) STORED,
                    CONSTRAINT uk_java_active UNIQUE (active_flag)
                )""");
        MySqlTestSupport.execute(connection, "INSERT INTO cap_java_generated(status) VALUES ('active')");
        MySqlTestSupport.expectSqlFailure(connection, "INSERT INTO cap_java_generated(status) VALUES ('active')");
        MySqlTestSupport.execute(connection, "INSERT INTO cap_java_generated(status) VALUES ('superseded'), ('superseded')");

        MySqlTestSupport.execute(connection, """
                CREATE TABLE cap_java_null_unique (
                    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    source_attempt_id BIGINT UNSIGNED NULL,
                    CONSTRAINT uk_java_attempt UNIQUE (source_attempt_id)
                )""");
        MySqlTestSupport.execute(connection, "INSERT INTO cap_java_null_unique(source_attempt_id) VALUES (NULL), (NULL)");
        MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO cap_java_null_unique(source_attempt_id) VALUES (1), (1)");
    }

    @Test
    void compositeForeignKeyRequiresLeftPrefixUniqueKeyAndEnforcesPair() throws SQLException {
        MySqlTestSupport.execute(connection, """
                CREATE TABLE cap_java_parent (
                    id BIGINT UNSIGNED NOT NULL,
                    original_file_id BIGINT UNSIGNED NOT NULL,
                    PRIMARY KEY (id),
                    CONSTRAINT uk_java_parent_id_file UNIQUE (id, original_file_id)
                )""");
        MySqlTestSupport.execute(connection, """
                CREATE TABLE cap_java_child (
                    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    parent_id BIGINT UNSIGNED NOT NULL,
                    original_file_id BIGINT UNSIGNED NOT NULL,
                    CONSTRAINT fk_java_child FOREIGN KEY (parent_id, original_file_id)
                        REFERENCES cap_java_parent (id, original_file_id)
                )""");
        MySqlTestSupport.execute(connection, "INSERT INTO cap_java_parent(id, original_file_id) VALUES (1, 10), (2, 20)");
        MySqlTestSupport.execute(connection, "INSERT INTO cap_java_child(parent_id, original_file_id) VALUES (1, 10)");
        MySqlTestSupport.expectSqlFailure(connection,
                "INSERT INTO cap_java_child(parent_id, original_file_id) VALUES (1, 20)");

        MySqlTestSupport.execute(connection, """
                CREATE TABLE cap_java_parent_wrong (
                    id BIGINT UNSIGNED NOT NULL,
                    original_file_id BIGINT UNSIGNED NOT NULL,
                    PRIMARY KEY (id),
                    CONSTRAINT uk_java_parent_file_id UNIQUE (original_file_id, id)
                )""");
        SQLException wrongOrder = MySqlTestSupport.expectSqlFailure(connection, """
                CREATE TABLE cap_java_child_wrong (
                    id BIGINT UNSIGNED NOT NULL PRIMARY KEY,
                    parent_id BIGINT UNSIGNED NOT NULL,
                    original_file_id BIGINT UNSIGNED NOT NULL,
                    CONSTRAINT fk_java_wrong FOREIGN KEY (parent_id, original_file_id)
                        REFERENCES cap_java_parent_wrong (id, original_file_id)
                )""");
        assertTrue(wrongOrder.getMessage().contains("1822") || wrongOrder.getErrorCode() == 1822,
                "期望 1822 缺少左前缀唯一索引，实际: " + wrongOrder.getMessage());
    }
}
