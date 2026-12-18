package com.trellislearn.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.persistence.MySqlTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 需要已登录 Owner 会话的 API 集成测试基座（真实 MySQL 8.0.43）。
 */
public abstract class AuthenticatedApiTestBase extends AbstractMySqlIntegrationTest {

    protected static final ObjectMapper JSON = new ObjectMapper();
    protected static final String OWNER_PASSWORD = "Str0ng-Passw0rd!2026";

    @Autowired
    protected MockMvc mockMvc;

    protected String sessionToken;
    protected String csrfToken;

    @BeforeEach
    void setUpAuthenticatedSession() throws Exception {
        resetAllTables();
        Map<String, Object> initBody = new LinkedHashMap<>();
        initBody.put("username", "owner");
        initBody.put("password", OWNER_PASSWORD);
        initBody.put("totpEnabled", false);
        mockMvc.perform(post("/api/v1/auth/initialize").with(addr("127.0.0.1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(initBody)))
                .andExpect(status().isCreated());

        Map<String, Object> loginBody = new LinkedHashMap<>();
        loginBody.put("username", "owner");
        loginBody.put("password", OWNER_PASSWORD);
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login").with(addr("127.0.0.1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(loginBody)))
                .andExpect(status().isOk())
                .andReturn();
        sessionToken = cookie(login, "TRELLIS_SESSION");
        csrfToken = cookie(login, "XSRF-TOKEN");
    }

    public static org.springframework.test.web.servlet.request.RequestPostProcessor addr(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    public static String cookie(MvcResult result, String name) {
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            String[] parts = header.split(";");
            String[] pair = parts[0].split("=", 2);
            if (pair.length == 2 && pair[0].trim().equals(name)) {
                return pair[1].trim();
            }
        }
        return null;
    }

    protected MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder builder) {
        return builder.cookie(new Cookie("TRELLIS_SESSION", sessionToken), new Cookie("XSRF-TOKEN", csrfToken))
                .header("X-CSRF-Token", csrfToken)
                .with(addr("127.0.0.1"));
    }

    protected MvcResult apiGet(String url) throws Exception {
        return mockMvc.perform(authed(get(url))).andReturn();
    }

    protected MvcResult apiPost(String url, Object body) throws Exception {
        return mockMvc.perform(authed(post(url))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "{}" : JSON.writeValueAsString(body))).andReturn();
    }

    protected MvcResult apiPut(String url, Object body) throws Exception {
        return mockMvc.perform(authed(put(url))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body))).andReturn();
    }

    protected MvcResult apiPatch(String url, Object body) throws Exception {
        return mockMvc.perform(authed(patch(url))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body))).andReturn();
    }

    protected MvcResult apiDelete(String url) throws Exception {
        return mockMvc.perform(authed(delete(url))).andReturn();
    }

    protected MvcResult apiDelete(String url, Object body) throws Exception {
        return mockMvc.perform(authed(delete(url))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body == null ? "{}" : JSON.writeValueAsString(body))).andReturn();
    }

    protected JsonNode body(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString());
    }

    protected int countRows(String table) throws Exception {
        try (Connection connection = MySqlTestSupport.openConnection();
             Statement statement = connection.createStatement();
             var rs = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    protected String querySingle(String sql) throws Exception {
        try (Connection connection = MySqlTestSupport.openConnection();
             Statement statement = connection.createStatement();
             var rs = statement.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    protected int executeSql(String sql) throws Exception {
        try (Connection connection = MySqlTestSupport.openConnection();
             Statement statement = connection.createStatement()) {
            return statement.executeUpdate(sql);
        }
    }

    protected long insertAndReturnKey(String sql) throws Exception {
        try (Connection connection = MySqlTestSupport.openConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql, Statement.RETURN_GENERATED_KEYS);
            try (var keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    protected static String hexUuid(String canonicalUuid) {
        return canonicalUuid.replace("-", "");
    }

    protected long branchInternalId(String branchRef) throws Exception {
        String value = querySingle("SELECT id FROM knowledge_branch WHERE public_id = UNHEX('"
                + hexUuid(branchRef) + "')");
        if (value == null) {
            throw new AssertionError("分支不存在: " + branchRef);
        }
        return Long.parseLong(value);
    }

    protected long pointInternalId(String pointRef) throws Exception {
        String value = querySingle("SELECT id FROM knowledge_point WHERE public_id = UNHEX('"
                + hexUuid(pointRef) + "')");
        if (value == null) {
            throw new AssertionError("知识点不存在: " + pointRef);
        }
        return Long.parseLong(value);
    }

    /** 测试夹具：在指定分支下直接写入已归类条目与知识点（不经过大模型链路）。 */
    protected String insertAssignedPoint(String branchRef, String title, String lifecycleStatus,
                                         Integer estimateMinutes) throws Exception {
        long branchId = branchInternalId(branchRef);
        String entryUuid = java.util.UUID.randomUUID().toString();
        long entryId = insertAndReturnKey("INSERT INTO knowledge_entry (public_id, branch_id, "
                + "branch_assignment_source, branch_assigned_at, title, buffer_status, created_at, updated_at) "
                + "VALUES (UNHEX('" + hexUuid(entryUuid) + "'), " + branchId + ", 'user_manual', UTC_TIMESTAMP(6), '"
                + sqlText(title) + "', 'assigned', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))");
        String pointUuid = java.util.UUID.randomUUID().toString();
        long pointId = insertAndReturnKey("INSERT INTO knowledge_point (public_id, entry_id, title, content, "
                + "knowledge_type, lifecycle_status, source_verification_status, created_at, updated_at) "
                + "VALUES (UNHEX('" + hexUuid(pointUuid) + "'), " + entryId + ", '" + sqlText(title)
                + "', JSON_OBJECT('text', '内容'), '概念理解型', '" + lifecycleStatus
                + "', '待核实', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))");
        if (estimateMinutes != null) {
            executeSql("INSERT INTO learning_time_estimate (knowledge_point_id, system_estimated_minutes, "
                    + "adopted_minutes, estimate_status, basis_snapshot, estimate_version, updated_at) VALUES ("
                    + pointId + ", " + estimateMinutes + ", " + estimateMinutes
                    + ", 'complete', JSON_OBJECT('formula_version', 'test-fixture'), 1, UTC_TIMESTAMP(6))");
        }
        return pointUuid;
    }

    protected String insertDependencyRow(String prerequisitePointRef, String dependentPointRef, String kind,
                                         String status, String sourceLayer) throws Exception {
        long prereqId = pointInternalId(prerequisitePointRef);
        long depId = pointInternalId(dependentPointRef);
        String uuid = java.util.UUID.randomUUID().toString();
        long id = insertAndReturnKey("INSERT INTO knowledge_dependency (public_id, "
                + "prerequisite_knowledge_point_id, dependent_knowledge_point_id, source_layer, dependency_kind, "
                + "status, rationale, confirmed_at, created_at, updated_at) VALUES (UNHEX('" + hexUuid(uuid)
                + "'), " + prereqId + ", " + depId + ", '" + sourceLayer + "', '" + kind + "', '" + status
                + "', '测试依赖依据', " + ("active".equals(status) ? "UTC_TIMESTAMP(6)" : "NULL")
                + ", UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))");
        return querySingle("SELECT LOWER(HEX(public_id)) FROM knowledge_dependency WHERE id = " + id);
    }

    private static String sqlText(String value) {
        return value == null ? "" : value.replace("'", "''");
    }

    public static void resetAllTables() throws Exception {
        try (Connection connection = MySqlTestSupport.openConnection();
             Statement statement = connection.createStatement()) {
            for (String sql : List.of(
                    "DELETE FROM audit_event",
                    "DELETE FROM dashboard_preference",
                    "DELETE FROM user_preference",
                    "DELETE FROM task_status_history",
                    "UPDATE learning_time_record SET correction_of_record_id = NULL",
                    "DELETE FROM learning_time_record",
                    "DELETE FROM content_access_list",
                    "DELETE FROM learning_task",
                    "DELETE FROM daily_task_group",
                    "UPDATE learning_plan_version SET parent_version_id = NULL, adaptation_proposal_id = NULL",
                    "DELETE FROM adaptation_proposal",
                    "DELETE FROM learning_plan_version",
                    "DELETE FROM learning_goal_history",
                    "DELETE FROM learning_goal_link",
                    "DELETE FROM learning_goal",
                    "DELETE FROM learning_readiness",
                    "DELETE FROM learning_priority",
                    "DELETE FROM learning_time_estimate_history",
                    "DELETE FROM learning_time_estimate",
                    "DELETE FROM learning_time_calibration",
                    "DELETE FROM content_unit_history",
                    "DELETE FROM content_unit",
                    "DELETE FROM assessment_record",
                    "DELETE FROM knowledge_mastery",
                    "DELETE FROM knowledge_version",
                    "DELETE FROM knowledge_source_link",
                    "DELETE FROM dependency_review",
                    "DELETE FROM dependency_history",
                    "DELETE FROM knowledge_dependency",
                    "DELETE FROM cluster_member",
                    "DELETE FROM branch_proposal",
                    "DELETE FROM cluster_record",
                    "DELETE FROM knowledge_point",
                    "DELETE FROM knowledge_entry",
                    "UPDATE knowledge_branch SET parent_branch_id = NULL",
                    "DELETE FROM knowledge_branch",
                    "DELETE FROM ai_quota_ledger",
                    "DELETE FROM ai_usage_record",
                    "UPDATE ai_invocation SET retry_of_request_id = NULL",
                    "DELETE FROM ai_invocation",
                    "DELETE FROM ai_task",
                    "DELETE FROM ai_quota_policy",
                    "DELETE FROM ai_model_price_version",
                    "DELETE FROM ai_model_purpose_mapping",
                    "DELETE FROM ai_model_config",
                    "DELETE FROM parsing_artifact",
                    "DELETE FROM analysis_task_history",
                    "DELETE FROM analysis_task",
                    "DELETE FROM original_file",
                    "DELETE FROM auth_event",
                    "DELETE FROM recovery_code",
                    "DELETE FROM auth_session",
                    "DELETE FROM owner_account",
                    "DELETE FROM key_version",
                    "DELETE FROM key_group")) {
                statement.executeUpdate(sql);
            }
        }
        Path storage = Path.of("target/test-storage");
        if (Files.isDirectory(storage)) {
            try (Stream<Path> paths = Files.walk(storage)) {
                paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.delete(path);
                    } catch (Exception ignored) {
                        // 测试目录清理失败不影响用例结果
                    }
                });
            }
        }
    }
}
