package com.trellislearn.support;

import com.trellislearn.persistence.MySqlTestSupport;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.Connection;
import java.util.Base64;

/**
 * M1 集成测试基座：真实 MySQL 8.0.43（禁止 H2），Spring Boot 全上下文 + MockMvc。
 * 连接信息由 MySqlTestSupport 解析（环境变量优先，否则 Testcontainers）。
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class AbstractMySqlIntegrationTest {

    /** 仅用于测试的 32 字节凭据加密密钥（非真实/生产密钥）。 */
    public static final String TEST_CREDENTIAL_KEY_BASE64 = Base64.getEncoder().encodeToString(
            new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16,
                    17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32});

    @DynamicPropertySource
    static void mysqlProperties(DynamicPropertyRegistry registry) {
        MySqlTestSupport.ConnectionInfo info = MySqlTestSupport.connectionInfo();
        registry.add("spring.datasource.url", info::jdbcUrl);
        registry.add("spring.datasource.username", info::username);
        registry.add("spring.datasource.password", info::password);
        registry.add("trellis.security.credential-key-base64", () -> TEST_CREDENTIAL_KEY_BASE64);
        registry.add("trellis.storage.root", () -> "target/test-storage");
        registry.add("trellis.analysis.worker-enabled", () -> "false");
        registry.add("trellis.ai.allow-insecure-local", () -> "true");
        registry.add("trellis.ai.connect-timeout", () -> "PT1S");
        registry.add("trellis.ai.request-timeout", () -> "PT1S");
    }

    @BeforeAll
    static void verifyRealMySqlVersion() throws Exception {
        try (Connection connection = MySqlTestSupport.openConnection()) {
            MySqlTestSupport.assertRealMySql8043(connection);
        }
    }
}
