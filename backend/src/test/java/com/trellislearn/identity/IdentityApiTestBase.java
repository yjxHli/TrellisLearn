package com.trellislearn.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.trellislearn.persistence.MySqlTestSupport;
import com.trellislearn.support.AbstractMySqlIntegrationTest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 认证测试公共支撑（T014）：真实 MySQL 清理、初始化/登录辅助、Cookie 解析。
 */
abstract class IdentityApiTestBase extends AbstractMySqlIntegrationTest {

    protected static final String OWNER = "owner";
    protected static final String PASSWORD = "Str0ng-Passw0rd!2026";
    protected static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    protected MockMvc mockMvc;

    @BeforeEach
    void resetIdentityTables() throws Exception {
        try (Connection connection = MySqlTestSupport.openConnection();
             Statement statement = connection.createStatement()) {
            for (String sql : List.of(
                    "DELETE FROM audit_event",
                    "DELETE FROM ai_quota_ledger",
                    "DELETE FROM ai_usage_record",
                    "UPDATE ai_invocation SET retry_of_request_id = NULL",
                    "DELETE FROM ai_invocation",
                    "DELETE FROM ai_task",
                    "DELETE FROM ai_quota_policy",
                    "DELETE FROM ai_model_price_version",
                    "DELETE FROM ai_model_purpose_mapping",
                    "DELETE FROM ai_model_config",
                    "DELETE FROM auth_event",
                    "DELETE FROM recovery_code",
                    "DELETE FROM auth_session",
                    "DELETE FROM owner_account",
                    "DELETE FROM key_version",
                    "DELETE FROM key_group")) {
                statement.executeUpdate(sql);
            }
        }
    }

    protected static RequestPostProcessor addr(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    protected MvcResult initialize(String username, String password, boolean totpEnabled, String ip,
                                   int expectedStatus) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", password);
        body.put("totpEnabled", totpEnabled);
        return mockMvc.perform(post("/api/v1/auth/initialize")
                        .with(addr(ip))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(body)))
                .andExpect(status().is(expectedStatus))
                .andReturn();
    }

    protected JsonNode json(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString());
    }

    protected String headerCookie(MvcResult result, String name) {
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            String[] parts = header.split(";");
            String[] pair = parts[0].split("=", 2);
            if (pair.length == 2 && pair[0].trim().equals(name)) {
                return pair[1].trim();
            }
        }
        return null;
    }

    protected org.springframework.test.web.servlet.ResultActions performLogin(
            String username, String password, String totpCode, String ip) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", password);
        if (totpCode != null) {
            body.put("totpCode", totpCode);
        }
        return mockMvc.perform(post("/api/v1/auth/login")
                .with(addr(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body)));
    }

    protected LoginSession loginOk(String username, String password, String totpCode, String ip) throws Exception {
        MvcResult result = performLogin(username, password, totpCode, ip)
                .andExpect(status().isOk())
                .andReturn();
        String token = headerCookie(result, "TRELLIS_SESSION");
        String csrf = headerCookie(result, "XSRF-TOKEN");
        if (token == null || csrf == null) {
            throw new AssertionError("登录响应缺少会话或 CSRF Cookie");
        }
        return new LoginSession(token, csrf, ip);
    }

    protected record LoginSession(String token, String csrf, String ip) {
        Cookie sessionCookie() {
            return new Cookie("TRELLIS_SESSION", token);
        }

        Cookie csrfCookie() {
            return new Cookie("XSRF-TOKEN", csrf);
        }
    }

    protected int countRows(String table) throws Exception {
        try (Connection connection = MySqlTestSupport.openConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    protected String querySingle(String sql) throws Exception {
        try (Connection connection = MySqlTestSupport.openConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    protected void executeSql(String sql) throws Exception {
        try (Connection connection = MySqlTestSupport.openConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    protected static String validTotp(String secret) {
        return TestTotp.code(secret, Instant.now());
    }

    protected static String wrongTotp(String secret) {
        String valid = validTotp(secret);
        int last = (valid.charAt(valid.length() - 1) - '0' + 5) % 10;
        return valid.substring(0, valid.length() - 1) + last;
    }
}
