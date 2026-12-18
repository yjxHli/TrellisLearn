package com.trellislearn.persistence;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.support.AuthenticatedApiTestBase;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T113：Q-06 撤销事务集成测试与失败回滚（真实 MySQL 8.0.43）。
 * 断言：① 删除当前行后历史 dependency_id 为 NULL；② 历史字段完整；③ 应用层无 UPDATE ... SET NULL（源码检索 + SQL 捕获）；
 * ④ 事务中途失败整体回滚；⑤ 删除后同端点重建命中 T104 pending；⑥ 其他外键 RESTRICT 行为不受影响。
 */
@Import(DependencyRevocationIntegrationTest.SqlCaptureConfig.class)
class DependencyRevocationIntegrationTest extends AuthenticatedApiTestBase {

    static final List<String> CAPTURED_SQL = Collections.synchronizedList(new ArrayList<>());

    @TestConfiguration
    static class SqlCaptureConfig {
        @Bean
        Interceptor sqlCaptureInterceptor() {
            return new SqlCaptureInterceptor();
        }
    }

    @Intercepts({@Signature(type = Executor.class, method = "update",
            args = {MappedStatement.class, Object.class})})
    static class SqlCaptureInterceptor implements Interceptor {
        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            MappedStatement statement = (MappedStatement) invocation.getArgs()[0];
            Object parameter = invocation.getArgs()[1];
            CAPTURED_SQL.add(statement.getBoundSql(parameter).getSql());
            return invocation.proceed();
        }
    }

    private String createBranch(String name) throws Exception {
        MvcResult result = apiPost("/api/v1/knowledge/branches", Map.of("branchName", name));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return body(result).get("id").asText();
    }

    private String createDependency(String prereqRef, String depRef, String kind) throws Exception {
        MvcResult result = apiPost("/api/v1/knowledge/dependencies", Map.of(
                "prerequisitePointId", prereqRef, "dependentPointId", depRef, "kind", kind,
                "rationale", "用户手工建立依赖", "reason", "建立依赖"));
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return body(result).get("id").asText();
    }

    @Test
    void revocationNullsHistoryDependencyIdViaDatabaseForeignKeyWithoutApplicationUpdate() throws Exception {
        // ① ② ③：撤销成功；历史 dependency_id 为 NULL 且字段完整；应用层无 UPDATE dependency_history SET NULL
        String branchRef = createBranch("Q06分支");
        String pointA = insertAssignedPoint(branchRef, "知识点A", "有效", 30);
        String pointB = insertAssignedPoint(branchRef, "知识点B", "有效", 30);
        String dependencyRef = createDependency(pointA, pointB, "hard");
        long dependencyId = Long.parseLong(querySingle("SELECT id FROM knowledge_dependency WHERE public_id = UNHEX('"
                + hexUuid(dependencyRef) + "')"));
        int historyBefore = countRows("dependency_history");

        CAPTURED_SQL.clear();
        MvcResult revoke = apiDelete("/api/v1/knowledge/dependencies/" + dependencyRef,
                Map.of("reason", "Q-06 撤销集成测试"));
        assertThat(revoke.getResponse().getStatus()).isEqualTo(200);
        assertThat(body(revoke).get("historyDependencyIdNull").asBoolean()).isTrue();
        // ① 当前依赖行已删除，历史行保留且 dependency_id 为 NULL
        assertThat(countRows("knowledge_dependency")).isZero();
        assertThat(countRows("dependency_history")).isEqualTo(historyBefore + 1);
        String historyId = querySingle("SELECT id FROM dependency_history WHERE event_type = 'revoked' "
                + "ORDER BY id DESC LIMIT 1");
        assertThat(historyId).isNotBlank();
        assertThat(querySingle("SELECT dependency_id FROM dependency_history WHERE id = " + historyId)).isNull();
        // ② 历史字段完整：两端 public_id、事件类型、前后快照、操作者、原因、时间
        assertThat(querySingle("SELECT LOWER(HEX(prerequisite_public_id)) FROM dependency_history WHERE id = "
                + historyId)).isEqualTo(hexUuid(pointA));
        assertThat(querySingle("SELECT LOWER(HEX(dependent_public_id)) FROM dependency_history WHERE id = "
                + historyId)).isEqualTo(hexUuid(pointB));
        assertThat(querySingle("SELECT event_type FROM dependency_history WHERE id = " + historyId))
                .isEqualTo("revoked");
        String beforeSnapshot = querySingle("SELECT CAST(before_snapshot AS CHAR) FROM dependency_history WHERE id = "
                + historyId);
        assertThat(beforeSnapshot).isNotBlank().contains(pointA).contains(pointB);
        assertThat(querySingle("SELECT decision_reason FROM dependency_history WHERE id = " + historyId))
                .isEqualTo("Q-06 撤销集成测试");
        assertThat(querySingle("SELECT actor FROM dependency_history WHERE id = " + historyId)).isEqualTo("owner");
        assertThat(querySingle("SELECT occurred_at FROM dependency_history WHERE id = " + historyId)).isNotBlank();
        assertThat(dependencyId).isPositive();
        // ③-a 源码检索：应用层不存在任何 UPDATE dependency_history 语句
        boolean foundHistoryUpdate = false;
        try (Stream<Path> paths = Files.walk(Path.of("src/main/java/com/trellislearn"))) {
            List<Path> javaFiles = paths.filter(p -> p.toString().endsWith(".java")).toList();
            for (Path file : javaFiles) {
                String source = Files.readString(file, StandardCharsets.UTF_8);
                String lower = source.toLowerCase();
                if (lower.contains("update dependency_history") || lower.contains("update  dependency_history")) {
                    foundHistoryUpdate = true;
                }
                assertThat(lower).doesNotContain("dependency_id = null");
            }
        }
        assertThat(foundHistoryUpdate).isFalse();
        // ③-b SQL 捕获：撤销事务中仅有 INSERT dependency_history 与 DELETE knowledge_dependency，无 UPDATE
        boolean sawInsertHistory = false;
        boolean sawDeleteDependency = false;
        for (String sql : CAPTURED_SQL) {
            String normalized = sql.toLowerCase();
            assertThat(normalized).doesNotContain("update dependency_history");
            if (normalized.contains("insert into dependency_history")) {
                sawInsertHistory = true;
            }
            if (normalized.contains("delete from knowledge_dependency")) {
                sawDeleteDependency = true;
            }
        }
        assertThat(sawInsertHistory).isTrue();
        assertThat(sawDeleteDependency).isTrue();
    }

    @Test
    void midTransactionFailureRollsBackHistoryAndKeepsCurrentDependency() throws Exception {
        // ④ 事务中途失败（历史已 INSERT 后删除当前依赖失败）：历史与当前依赖整体回滚
        String branchRef = createBranch("回滚分支");
        String pointA = insertAssignedPoint(branchRef, "知识点A", "有效", 30);
        String pointB = insertAssignedPoint(branchRef, "知识点B", "有效", 30);
        String dependencyRef = createDependency(pointA, pointB, "hard");
        long dependencyId = Long.parseLong(querySingle("SELECT id FROM knowledge_dependency WHERE public_id = UNHEX('"
                + hexUuid(dependencyRef) + "')"));
        int historyBefore = countRows("dependency_history");
        executeSql("DROP TRIGGER IF EXISTS trg_q06_inject_delete_failure");
        executeSql("CREATE TRIGGER trg_q06_inject_delete_failure BEFORE DELETE ON knowledge_dependency "
                + "FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'injected delete failure'");
        MvcResult result;
        try {
            result = apiDelete("/api/v1/knowledge/dependencies/" + dependencyRef,
                    Map.of("reason", "触发删除阶段失败"));
        } finally {
            executeSql("DROP TRIGGER IF EXISTS trg_q06_inject_delete_failure");
        }
        assertThat(result.getResponse().getStatus()).isEqualTo(500);
        // 历史 INSERT 已回滚、当前依赖仍存在且未被删除
        assertThat(countRows("dependency_history")).isEqualTo(historyBefore);
        assertThat(querySingle("SELECT id FROM knowledge_dependency WHERE id = " + dependencyId))
                .isEqualTo(String.valueOf(dependencyId));
        assertThat(querySingle("SELECT status FROM knowledge_dependency WHERE id = " + dependencyId))
                .isEqualTo("active");
    }

    @Test
    void rebuildSameEndpointsAfterRevocationHitsPendingAndOtherForeignKeysRemainRestrict() throws Exception {
        // ⑤ 删除后同端点重建命中 T104 pending；⑥ 其他外键 RESTRICT 行为不受影响
        String branchRef = createBranch("重建分支");
        String pointA = insertAssignedPoint(branchRef, "知识点A", "有效", 30);
        String pointB = insertAssignedPoint(branchRef, "知识点B", "有效", 30);
        String dependencyRef = createDependency(pointA, pointB, "hard");
        assertThat(apiDelete("/api/v1/knowledge/dependencies/" + dependencyRef, Map.of("reason", "撤销以便重建"))
                .getResponse().getStatus()).isEqualTo(200);

        MvcResult rebuild = apiPost("/api/v1/knowledge/dependencies", Map.of(
                "prerequisitePointId", pointA, "dependentPointId", pointB, "kind", "hard",
                "rationale", "撤销后重建依赖", "reason", "重建同端点依赖"));
        assertThat(rebuild.getResponse().getStatus()).isEqualTo(201);
        JsonNode rebuilt = body(rebuild);
        assertThat(rebuilt.get("status").asText()).isEqualTo("pending");
        assertThat(rebuilt.get("pendingReason").asText()).isEqualTo("same_endpoints_rebuild");
        assertThat(rebuilt.get("matchedRevokedHistoryRef").asText()).isNotBlank();
        // 原 revoked 历史保留（dependency_id 为 NULL），新关系为 pending 且未覆盖历史
        assertThat(querySingle("SELECT COUNT(*) FROM dependency_history WHERE event_type = 'revoked' "
                + "AND dependency_id IS NULL")).isEqualTo("1");
        assertThat(querySingle("SELECT COUNT(*) FROM dependency_history WHERE event_type = 'proposed'"))
                .isEqualTo("1");

        // ⑥ 其他外键仍为 RESTRICT：被依赖引用的知识点不能删除
        long pointBInternalId = Long.parseLong(querySingle("SELECT id FROM knowledge_point WHERE public_id = UNHEX('"
                + hexUuid(pointB) + "')"));
        SQLException failure = null;
        try {
            executeSql("DELETE FROM knowledge_point WHERE id = " + pointBInternalId);
        } catch (SQLException ex) {
            failure = ex;
        }
        assertThat((Object) failure).isNotNull();
        assertThat(failure.getErrorCode()).isEqualTo(1451);
        assertThat(querySingle("SELECT COUNT(*) FROM knowledge_point WHERE id = " + pointBInternalId)).isEqualTo("1");
        // 全库仍无 ON DELETE CASCADE，只有 Q-06 例外外键为 SET NULL
        assertThat(querySingle("SELECT COUNT(*) FROM information_schema.referential_constraints "
                + "WHERE constraint_schema = DATABASE() AND delete_rule = 'CASCADE'")).isEqualTo("0");
        assertThat(querySingle("SELECT COUNT(*) FROM information_schema.referential_constraints "
                + "WHERE constraint_schema = DATABASE() AND delete_rule = 'SET NULL'")).isEqualTo("1");
    }
}
