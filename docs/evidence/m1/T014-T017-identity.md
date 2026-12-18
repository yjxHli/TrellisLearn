# M1 第一批（T014～T017）执行证据

- 日期：2026-12-18
- 数据库：真实 MySQL 8.0.43（`SELECT VERSION()`=8.0.43，本地实例 `trellislearn_m1_test`，非 H2、未使用 Docker）
- 运行环境：JDK 21.0.8、Maven Wrapper 3.9.12、Spring Boot 3.5.16

## 实际执行命令

```powershell
$env:JAVA_HOME="D:\Program Files\Java\jdk21"
$env:TRELLIS_TEST_MYSQL_URL="jdbc:mysql://localhost:3306/trellislearn_m1_test?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true"
$env:TRELLIS_TEST_MYSQL_USERNAME="root"
$env:TRELLIS_TEST_MYSQL_PASSWORD=<本地测试实例口令，不写入仓库>
.\mvnw.cmd -B "-Dtest=OwnerAuthApiTest,OwnerRecoveryApiTest" test
```

## 测试先行（失败证据）

- `T014-red-tests.log`：T014/T017 测试在实现前失败（OwnerAuthApiTest 15 项失败、OwnerRecoveryApiTest 5 项失败）。
- 首次运行暴露 M0 遗留缺陷：`RedactingMessageConverter` 未继承 `CompositeConverter` 导致 Spring Boot 上下文无法启动；已按 logback `%redact(%msg)` 约定修正。

## 实现后结果

| 测试类 | 用例数 | 结果 | 对应 AC |
|---|---|---|---|
| `OwnerAuthApiTest` | 15 | 0 失败 0 错误 | AC-185～AC-191 |
| `OwnerRecoveryApiTest` | 5 | 0 失败 0 错误 | AC-192 / IMP-01 |

- Surefire 报告：`com.trellislearn.identity.OwnerAuthApiTest.txt`、`com.trellislearn.identity.OwnerRecoveryApiTest.txt`
- 运行日志：`T015-auth-tests.log`、`T017-recovery-tests.log`

## 主要交付

- 接口：`POST /api/v1/auth/initialize`、`POST /api/v1/auth/login`、`GET /api/v1/auth/me`、`POST /api/v1/auth/logout`、`PUT /api/v1/auth/password`、`POST /api/v1/auth/recovery`
- 安全：Argon2id 密码与恢复码哈希、TOTP（RFC 6238）密钥 AES-256-GCM 加密存储、会话令牌仅存 SHA-256 哈希、HttpOnly/SameSite=Strict Cookie、CSRF 双提交、登录/恢复失败限速、登录会话轮换、失败认证事件独立事务留痕。
- 设计评审：`docs/auth-recovery-design.md`（T016 / IMP-01）。
- 修改文件：`backend/pom.xml`、`backend/src/main/resources/application.yml`、`backend/src/main/java/com/trellislearn/identity/**`、`backend/src/test/java/com/trellislearn/identity/**`、`backend/src/test/java/com/trellislearn/support/AbstractMySqlIntegrationTest.java`、`backend/src/main/java/com/trellislearn/common/{error,time,web,logging}/`。
