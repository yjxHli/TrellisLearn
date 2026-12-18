package com.trellislearn.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.persistence.MySqlTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T014：Owner 初始化、登录、TOTP、会话、限速、CSRF 测试（AC-185～AC-191）。
 */
class OwnerAuthApiTest extends IdentityApiTestBase {

    @Test
    void unauthenticatedBusinessAndAuthApiAccessIsRejected() throws Exception {
        // AC-185 / AC-191：未认证访问受保护接口必须 401，不得匿名降级
        mockMvc.perform(get("/api/v1/auth/me").with(addr("10.1.0.1")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        // 伪造/损坏的会话 Cookie 同样拒绝
        mockMvc.perform(get("/api/v1/auth/me").with(addr("10.1.0.1"))
                        .cookie(new Cookie("TRELLIS_SESSION", "not-a-real-session-token")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void ownerCanOnlyBeInitializedOnceThroughDeploymentInitialization() throws Exception {
        // AC-186：Owner 只能通过初始化创建，且只允许一次
        MvcResult init = initialize(OWNER, PASSWORD, false, "10.1.0.2", 201);
        assertThat(json(init).get("initialized").asBoolean()).isTrue();

        // 重复初始化必须冲突
        initialize("intruder", PASSWORD, false, "10.1.0.2", 409);

        // 用初始化凭据登录并访问受保护接口
        LoginSession session = loginOk(OWNER, PASSWORD, null, "10.1.0.2");
        mockMvc.perform(get("/api/v1/auth/me").with(addr("10.1.0.2")).cookie(session.sessionCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(OWNER));
    }

    @Test
    void initializeValidatesInput() throws Exception {
        initialize(" ", PASSWORD, false, "10.1.0.3", 422);
        initialize(OWNER, "short", false, "10.1.0.3", 422);
        assertThat(countRows("owner_account")).isZero();
    }

    @Test
    void loginFailureDoesNotRevealAccountExistence() throws Exception {
        // AC-186 / 4.5：错误凭据不泄露账户信息
        initialize(OWNER, PASSWORD, false, "10.1.0.4", 201);

        MvcResult wrongPassword = performLogin(OWNER, "Wrong-Password-123!", null, "10.1.0.4")
                .andExpect(status().isUnauthorized())
                .andReturn();
        MvcResult unknownUser = performLogin("nobody", "Wrong-Password-123!", null, "10.1.0.4")
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertThat(json(wrongPassword).get("message").asText())
                .isEqualTo(json(unknownUser).get("message").asText());
        assertThat(json(wrongPassword).get("code").asText())
                .isEqualTo(json(unknownUser).get("code").asText());
    }

    @Test
    void publicNetworkLoginRequiresBothPasswordAndTotp() throws Exception {
        // AC-187：公网/跨不可信网络必须密码 + TOTP；仅密码不得建立会话
        String publicIp = "203.0.113.10";
        MvcResult init = initialize(OWNER, PASSWORD, true, "10.1.0.5", 201);
        String totpSecret = json(init).get("totpSecret").asText();
        assertThat(totpSecret).isNotBlank();

        // 仅密码：拒绝且不创建会话
        performLogin(OWNER, PASSWORD, null, publicIp).andExpect(status().isUnauthorized());
        assertThat(countRows("auth_session")).isZero();

        // 错误 TOTP：拒绝且不创建会话
        performLogin(OWNER, PASSWORD, wrongTotp(totpSecret), publicIp).andExpect(status().isUnauthorized());
        assertThat(countRows("auth_session")).isZero();

        // 错误密码 + 正确 TOTP：拒绝
        performLogin(OWNER, "Wrong-Password-123!", validTotp(totpSecret), publicIp)
                .andExpect(status().isUnauthorized());
        assertThat(countRows("auth_session")).isZero();

        // 密码 + 正确 TOTP：建立会话
        LoginSession session = loginOk(OWNER, PASSWORD, validTotp(totpSecret), publicIp);
        mockMvc.perform(get("/api/v1/auth/me").with(addr(publicIp)).cookie(session.sessionCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(OWNER));
    }

    @Test
    void publicNetworkRejectsPasswordOnlyLoginWhenTotpNotConfigured() throws Exception {
        // AC-187：公网访问必须启用 TOTP，未配置 TOTP 时不得仅凭密码建立会话
        initialize(OWNER, PASSWORD, false, "10.1.0.6", 201);
        performLogin(OWNER, PASSWORD, null, "203.0.113.11").andExpect(status().isForbidden());
        assertThat(countRows("auth_session")).isZero();
    }

    @Test
    void localNetworkStillRequiresPasswordAuthentication() throws Exception {
        // AC-188：本机/局域网不得默认免认证
        initialize(OWNER, PASSWORD, false, "10.1.0.7", 201);

        mockMvc.perform(get("/api/v1/auth/me").with(addr("127.0.0.1")))
                .andExpect(status().isUnauthorized());

        performLogin(OWNER, "Wrong-Password-123!", null, "127.0.0.1")
                .andExpect(status().isUnauthorized());

        LoginSession session = loginOk(OWNER, PASSWORD, null, "127.0.0.1");
        mockMvc.perform(get("/api/v1/auth/me").with(addr("127.0.0.1")).cookie(session.sessionCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(OWNER));
    }

    @Test
    void passwordHashAndTotpSecretAreProtectedAtRestAndNeverExposed() throws Exception {
        // AC-189：密码/ TOTP 密钥不得明文存储、不得写入普通日志或响应
        MvcResult init = initialize(OWNER, PASSWORD, true, "10.1.0.8", 201);
        String totpSecret = json(init).get("totpSecret").asText();

        String passwordHash = querySingle("SELECT password_hash FROM owner_account");
        String totpCipher = querySingle("SELECT totp_secret_ciphertext FROM owner_account");
        String keyVersionId = querySingle("SELECT totp_secret_key_version_id FROM owner_account");

        assertThat(passwordHash).contains("argon2").doesNotContain(PASSWORD);
        assertThat(totpCipher).isNotBlank().isNotEqualTo(totpSecret).doesNotContain(totpSecret);
        assertThat(keyVersionId).isNotBlank();

        String initBody = init.getResponse().getContentAsString();
        assertThat(initBody).doesNotContain(PASSWORD);

        LoginSession session = loginOk(OWNER, PASSWORD, validTotp(totpSecret), "10.1.0.8");
        MvcResult me = mockMvc.perform(get("/api/v1/auth/me").with(addr("10.1.0.8")).cookie(session.sessionCookie()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(me.getResponse().getContentAsString())
                .doesNotContain(totpSecret)
                .doesNotContain(passwordHash)
                .doesNotContain(PASSWORD);

        String metadata = querySingle("SELECT COALESCE(MAX(metadata_redacted), '{}') FROM auth_event");
        assertThat(metadata).doesNotContain(PASSWORD).doesNotContain(totpSecret);
    }

    @Test
    void loginRateLimitActivatesAfterRepeatedFailures() throws Exception {
        // AC-190：连续登录失败触发限速/失败保护
        String ip = "10.1.0.9";
        initialize(OWNER, PASSWORD, false, ip, 201);
        for (int i = 0; i < 5; i++) {
            performLogin(OWNER, "Wrong-Password-123!", null, ip).andExpect(status().isUnauthorized());
        }
        performLogin(OWNER, PASSWORD, null, ip)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));
        assertThat(countRows("auth_session")).isZero();
    }

    @Test
    void logoutRevokesSessionAndLoginRotatesSessionIdentifier() throws Exception {
        // AC-190：主动退出使当前会话失效；登录成功后更新会话标识（防会话固定）
        String ip = "10.1.0.10";
        initialize(OWNER, PASSWORD, false, ip, 201);
        LoginSession first = loginOk(OWNER, PASSWORD, null, ip);

        // 携带旧会话再次登录：签发新会话标识，旧会话被撤销
        MvcResult secondResult = performLogin(OWNER, PASSWORD, null, ip)
                .andExpect(status().isOk())
                .andReturn();
        // 再次登录前旧会话仍有效（模拟未携带旧 Cookie 的正常登录），此处通过带旧 Cookie 的登录验证轮换
        MvcResult rotatedResult = mockMvc.perform(post("/api/v1/auth/login")
                        .with(addr(ip))
                        .cookie(first.sessionCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of(
                                "username", OWNER, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        String rotatedToken = headerCookie(rotatedResult, "TRELLIS_SESSION");
        String rotatedCsrf = headerCookie(rotatedResult, "XSRF-TOKEN");
        assertThat(rotatedToken).isNotBlank().isNotEqualTo(first.token());
        assertThat(secondResult.getResponse().getContentAsString()).contains("csrfToken");

        // 旧会话立即失效
        mockMvc.perform(get("/api/v1/auth/me").with(addr(ip)).cookie(first.sessionCookie()))
                .andExpect(status().isUnauthorized());

        // 新会话可用
        mockMvc.perform(get("/api/v1/auth/me").with(addr(ip))
                        .cookie(new Cookie("TRELLIS_SESSION", rotatedToken)))
                .andExpect(status().isOk());

        // 主动退出：需要 CSRF，有效请求后会话失效
        mockMvc.perform(post("/api/v1/auth/logout").with(addr(ip))
                        .cookie(new Cookie("TRELLIS_SESSION", rotatedToken), new Cookie("XSRF-TOKEN", rotatedCsrf))
                        .header("X-CSRF-Token", rotatedCsrf))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/auth/me").with(addr(ip))
                        .cookie(new Cookie("TRELLIS_SESSION", rotatedToken)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredOrIdleSessionRequiresReauthentication() throws Exception {
        // AC-190：会话过期或空闲超时后必须重新认证
        String ip = "10.1.0.11";
        initialize(OWNER, PASSWORD, false, ip, 201);
        LoginSession session = loginOk(OWNER, PASSWORD, null, ip);
        executeSql("UPDATE auth_session SET expires_at = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 SECOND)");
        mockMvc.perform(get("/api/v1/auth/me").with(addr(ip)).cookie(session.sessionCookie()))
                .andExpect(status().isUnauthorized());

        LoginSession second = loginOk(OWNER, PASSWORD, null, ip);
        executeSql("UPDATE auth_session SET last_seen_at = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 2 HOUR)");
        mockMvc.perform(get("/api/v1/auth/me").with(addr(ip)).cookie(second.sessionCookie()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void csrfProtectionAppliesToAuthenticatedStateChangingRequests() throws Exception {
        // 4.1 / AC-190：Cookie 会话启用 CSRF 防护
        String ip = "10.1.0.12";
        initialize(OWNER, PASSWORD, false, ip, 201);
        LoginSession session = loginOk(OWNER, PASSWORD, null, ip);

        mockMvc.perform(post("/api/v1/auth/logout").with(addr(ip)).cookie(session.sessionCookie()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(post("/api/v1/auth/logout").with(addr(ip))
                        .cookie(session.sessionCookie(), session.csrfCookie())
                        .header("X-CSRF-Token", "wrong-csrf-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/auth/logout").with(addr(ip))
                        .cookie(session.sessionCookie(), session.csrfCookie())
                        .header("X-CSRF-Token", session.csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revoked").value(true));
    }

    @Test
    void invalidTotpDoesNotCreateSessionAndRecordsRedactedAuthEvent() throws Exception {
        // AC-191：认证因子验证失败不得建立有效会话；审计事件脱敏
        String ip = "10.1.0.13";
        MvcResult init = initialize(OWNER, PASSWORD, true, ip, 201);
        String totpSecret = json(init).get("totpSecret").asText();

        performLogin(OWNER, PASSWORD, "000000".equals(validTotp(totpSecret)) ? "111111" : "000000", ip)
                .andExpect(status().isUnauthorized());
        assertThat(countRows("auth_session")).isZero();

        String failureCategory = querySingle(
                "SELECT failure_category FROM auth_event WHERE event_type = 'login' AND result_status = 'failed' LIMIT 1");
        assertThat(failureCategory).isNotBlank();
        String metadata = querySingle(
                "SELECT CAST(metadata_redacted AS CHAR) FROM auth_event WHERE event_type = 'login' AND result_status = 'failed' LIMIT 1");
        assertThat(metadata).doesNotContain(PASSWORD).doesNotContain(totpSecret);
    }

    @Test
    void passwordChangeRequiresAuthenticationAndRevokesExistingSessions() throws Exception {
        // 4.7：经过身份验证的密码修改；修改后旧会话失效
        String ip = "10.1.0.14";
        initialize(OWNER, PASSWORD, false, ip, 201);
        LoginSession session = loginOk(OWNER, PASSWORD, null, ip);

        mockMvc.perform(put("/api/v1/auth/password").with(addr(ip))
                        .cookie(session.sessionCookie(), session.csrfCookie())
                        .header("X-CSRF-Token", session.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of(
                                "currentPassword", "Wrong-Password-123!",
                                "newPassword", "New-Str0ng-Passw0rd!2026"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/v1/auth/password").with(addr(ip))
                        .cookie(session.sessionCookie(), session.csrfCookie())
                        .header("X-CSRF-Token", session.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of(
                                "currentPassword", PASSWORD,
                                "newPassword", "New-Str0ng-Passw0rd!2026"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changed").value(true));

        mockMvc.perform(get("/api/v1/auth/me").with(addr(ip)).cookie(session.sessionCookie()))
                .andExpect(status().isUnauthorized());
        performLogin(OWNER, PASSWORD, null, ip).andExpect(status().isUnauthorized());
        loginOk(OWNER, "New-Str0ng-Passw0rd!2026", null, ip);
    }

    @Test
    void sessionTokenIsStoredHashedNotPlaintext() throws Exception {
        // AC-189：会话凭据不得明文存储
        String ip = "10.1.0.15";
        initialize(OWNER, PASSWORD, false, ip, 201);
        LoginSession session = loginOk(OWNER, PASSWORD, null, ip);
        String storedHash = querySingle("SELECT session_token_hash FROM auth_session LIMIT 1");
        assertThat(storedHash).isNotBlank().isNotEqualTo(session.token()).doesNotContain(session.token());
        List<String> cookies = List.of(session.token(), session.csrf());
        assertThat(cookies).doesNotContainNull();
    }
}
