package com.trellislearn.persistence;

import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T012 / T013：真实 MySQL 8.0.43 上的 Flyway 空库迁移、重复迁移与结构核对。
 */
class PersistenceMigrationTest {

    @Test
    void baselineFlywayMigrationCreatesSchemaAndIsRepeatable() throws SQLException {
        MigrateResult first = MySqlTestSupport.cleanAndMigrate("1");
        assertEquals(1, first.migrationsExecuted, "空库应只执行 V1 基础迁移");
        assertTrue(first.success);

        try (Connection connection = MySqlTestSupport.openConnection()) {
            MySqlTestSupport.assertRealMySql8043(connection);
            assertEquals(90, countTables(connection),
                    "V1 基础迁移应创建 90 张业务表（不含 flyway_schema_history）");
            assertEquals("7", MySqlTestSupport.queryStrings(connection,
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
                            + "AND table_name IN ('knowledge_point', 'knowledge_dependency', 'dependency_history', "
                            + "'learning_plan_version', 'ai_invocation', 'content_access_list', 'key_version')").get(0));
            assertEquals(0, Integer.parseInt(MySqlTestSupport.queryStrings(connection,
                    "SELECT COUNT(*) FROM information_schema.table_constraints WHERE table_schema = DATABASE() "
                            + "AND table_name = 'dependency_history' AND constraint_type = 'FOREIGN KEY'").get(0)),
                    "T012 基础迁移不得包含 Q-06 的 dependency_history 外键");
        }

        MigrateResult second = MySqlTestSupport.flyway("1").migrate();
        assertEquals(0, second.migrationsExecuted, "重复执行迁移应为空操作且不报错");
        assertTrue(second.success);
    }

    @Test
    void fullMigrationAppliesQ06AsIndependentFollowUp() throws SQLException {
        MySqlTestSupport.cleanAndMigrate(null);
        try (Connection connection = MySqlTestSupport.openConnection()) {
            MySqlTestSupport.assertRealMySql8043(connection);
            List<String> versions = MySqlTestSupport.queryStrings(connection,
                    "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank");
            assertEquals(List.of("1", "2"), versions, "迁移历史应体现 基础迁移(V1) -> Q-06 独立迁移(V2)");
            assertEquals(90, countTables(connection));
        }
    }

    private int countTables(Connection connection) throws SQLException {
        return Integer.parseInt(MySqlTestSupport.queryStrings(connection,
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
                        + "AND table_name <> 'flyway_schema_history'").get(0));
    }
}
