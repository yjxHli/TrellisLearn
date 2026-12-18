package com.trellislearn.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.trellislearn.persistence.MySqlTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T014（AC-192 / IMP-01）：恢复码方案、一次性使用、强哈希存储、恢复后旧会话失效与恢复边界测试。
 * 在 T016 完成设计评审、T017 实现恢复流程后转为通过。
 */
class OwnerRecoveryApiTest extends IdentityApiTestBase {

    private static final String NEW_PASSWORD = "Recovered-Str0ng-Passw0rd!2026";

    private record Initialized(String totpSecret, List<String> recoveryCodes) {
    }

    private Initialized initializeWithRecovery(String ip) throws Exception {
        MvcResult init = initialize(OWNER, PASSWORD, true, ip, 201);
        JsonNode node = json(init);
        String totpSecret = node.get("totpSecret").asText();
        assertThat(totpSecret).isNotBlank();
        assertThat(node.has("recoveryCodes")).isTrue();
        JsonNode codesNode = node.get("recoveryCodes");
        assertThat(codesNode.isArray()).isTrue();
        assertThat(codesNode.size()).isGreaterThanOrEqualTo(8);
        List<String> codes = new ArrayList<>();
        codesNode.forEach(code -> codes.add(code.asText()));
        assertThat(codes).allMatch(code -> code != null && !code.isBlank()).doesNotHaveDuplicates();
        // 恢复码明文不得进入认证事件元数据
        String metadata = querySingle("SELECT COALESCE(MAX(metadata_redacted), '{}') FROM auth_event");
        for (String code : codes) {
            assertThat(metadata).doesNotContain(code);
        }
        return new Initialized(totpSecret, codes);
    }

    private ResultActions performRecovery(String username, String recoveryCode, String newPassword, String ip)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("recoveryCode", recoveryCode);
        body.put("newPassword", newPassword);
        return mockMvc.perform(post("/api/v1/auth/recovery")
                .with(addr(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body)));
    }

    @Test
    void recoveryCodeIsSingleUseAndRevokesOldSessionAndCredentials() throws Exception {
        // AC-192：恢复成功后原有会话失效；恢复码一次性使用
        String ip = "10.2.0.1";
        Initialized initialized = initializeWithRecovery(ip);
        LoginSession oldSession = loginOk(OWNER, PASSWORD, validTotp(initialized.totpSecret()), ip);

        MvcResult recovered = performRecovery(OWNER, initialized.recoveryCodes().get(0), NEW_PASSWORD, ip)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recovered").value(true))
                .andReturn();
        JsonNode recoveredJson = json(recovered);
        assertThat(recoveredJson.has("recoveryCodes")).isTrue();
        List<String> newCodes = new ArrayList<>();
        recoveredJson.get("recoveryCodes").forEach(node -> newCodes.add(node.asText()));
        assertThat(newCodes).isNotEmpty().doesNotContainAnyElementsOf(initialized.recoveryCodes());

        // 旧会话立即失效
        mockMvc.perform(get("/api/v1/auth/me").with(addr(ip)).cookie(oldSession.sessionCookie()))
                .andExpect(status().isUnauthorized());

        // 同一恢复码不得重复使用
        performRecovery(OWNER, initialized.recoveryCodes().get(0), "Another-Passw0rd!2026", ip)
                .andExpect(status().isUnauthorized());

        // 旧密码失效，新密码可登录；TOTP 已重置（恢复后可用新密码直接登录）
        performLogin(OWNER, PASSWORD, null, ip).andExpect(status().isUnauthorized());
        loginOk(OWNER, NEW_PASSWORD, null, ip);

        assertThat(querySingle("SELECT totp_secret_ciphertext FROM owner_account")).isNull();
        assertThat(querySingle("SELECT totp_enabled FROM owner_account")).isEqualTo("0");
    }

    @Test
    void recoveryRejectsInvalidCodeAndDoesNotRevealAccountExistence() throws Exception {
        String ip = "10.2.0.2";
        Initialized initialized = initializeWithRecovery(ip);

        MvcResult unknownUser = performRecovery("nobody", "AAAA-BBBB-CCCC", NEW_PASSWORD, ip)
                .andExpect(status().isUnauthorized())
                .andReturn();
        MvcResult wrongCode = performRecovery(OWNER, "AAAA-BBBB-CCCC", NEW_PASSWORD, ip)
                .andExpect(status().isUnauthorized())
                .andReturn();
        assertThat(json(unknownUser).get("message").asText())
                .isEqualTo(json(wrongCode).get("message").asText());

        // 密码未被改动
        loginOk(OWNER, PASSWORD, validTotp(initialized.totpSecret()), ip);
    }

    @Test
    void recoveryInvalidatesAllRemainingOldCodes() throws Exception {
        String ip = "10.2.0.3";
        Initialized initialized = initializeWithRecovery(ip);

        performRecovery(OWNER, initialized.recoveryCodes().get(0), NEW_PASSWORD, ip)
                .andExpect(status().isOk());

        // 其余旧恢复码一并失效
        performRecovery(OWNER, initialized.recoveryCodes().get(1), "Another-Passw0rd!2026", ip)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void recoveryCodesStoredAsStrongHashesAndNotPlaintext() throws Exception {
        String ip = "10.2.0.4";
        Initialized initialized = initializeWithRecovery(ip);

        try (Connection connection = MySqlTestSupport.openConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT code_hash FROM recovery_code")) {
            int count = 0;
            while (rs.next()) {
                String hash = rs.getString(1);
                count++;
                assertThat(hash).contains("argon2");
                for (String code : initialized.recoveryCodes()) {
                    assertThat(hash).doesNotContain(code);
                }
            }
            assertThat(count).isEqualTo(initialized.recoveryCodes().size());
        }

        performRecovery(OWNER, initialized.recoveryCodes().get(0), NEW_PASSWORD, ip)
                .andExpect(status().isOk());

        // 旧恢复码全部标记为已使用/失效
        String unusedOldCodes = querySingle(
                "SELECT COUNT(*) FROM recovery_code WHERE used_at IS NULL AND created_at <= "
                        + "(SELECT MIN(created_at) FROM recovery_code)");
        assertThat(unusedOldCodes).isEqualTo("0");
    }

    @Test
    void recoveryIsRateLimitedAfterRepeatedFailures() throws Exception {
        // AC-190 / AC-192：恢复入口同样具备失败保护
        String ip = "10.2.0.5";
        initializeWithRecovery(ip);
        for (int i = 0; i < 5; i++) {
            performRecovery(OWNER, "AAAA-BBBB-CCCC", NEW_PASSWORD, ip)
                    .andExpect(status().isUnauthorized());
        }
        performRecovery(OWNER, "AAAA-BBBB-CCCC", NEW_PASSWORD, ip)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        assertThat(countRows("auth_session")).isZero();
    }
}
