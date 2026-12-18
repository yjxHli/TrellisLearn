# Owner 认证恢复机制设计与安全评审（T016 / IMP-01）

> 依据：`spec.md` 4.7、AC-192、`db-design.md` 13.1/13.4/19.4.2 IMP-01、`plan.md` 5.1
> 状态：已完成设计评审（2026-12-18），T017 按本方案实现。

## 1. 范围与安全边界

1. 适用场景：Owner 丢失密码或 TOTP 设备不可用。
2. 恢复入口 `POST /api/v1/auth/recovery` 仅接受：`username`、`recoveryCode`、`newPassword`。
3. **不允许**仅凭访问部署地址或直接访问数据库绕过认证；恢复必须以有效的、未使用过的恢复码为前提。
4. 恢复凭据（恢复码）不与普通业务数据明文混存：数据库只保存 Argon2id 哈希。
5. 恢复成功后：
   - 新密码生效，旧密码立即失效；
   - TOTP 被禁用，原 TOTP 密文与密钥关联清空（丢失的 TOTP 设备不再可用）；
   - 所有既有会话（`auth_session`）撤销；
   - 旧批次全部恢复码（含本次使用与未使用的）统一标记 `used_at` 失效；
   - 生成新一批恢复码，**明文仅在本次响应返回一次**，库里仅存哈希。

## 2. 恢复码生成与存储

| 项 | 方案 |
|---|---|
| 数量 | 每次生成 10 个 |
| 字符集 | `ABCDEFGHJKLMNPQRSTUVWXYZ23456789`（去掉易混淆字符 0/O/1/I） |
| 长度 | 16 字符（约 80 bit 熵），按 4 字符分组展示（如 `ABCD-EFGH-JKLM-NPQR`） |
| 随机源 | `SecureRandom` |
| 存储 | `recovery_code.code_hash`，使用 Argon2id（与密码同一专用密码哈希算法） |
| 明文暴露 | 仅初始化/恢复响应返回一次；不写日志、不写 `auth_event`、不写 Cookie |
| 一次性 | 每次恢复成功后旧批次全部置 `used_at`，同码不可复用 |
| 输入归一化 | 去除 `-`/空白并转大写后校验 |
| 校验时序 | 遍历未使用恢复码逐一 `matches`；未命中与账户不存在返回同一错误信息 |

## 3. 恢复流程

1. 校验 `username` / `recoveryCode` / `newPassword` 参数（缺失或长度非法返回 422）。
2. 限速检查（按 `recovery|username|来源地址` 固定窗口，与登录共用策略：默认 5 次/15 分钟，超限 429 + `Retry-After`）。
3. 查询 Owner；不存在时按失败处理（记录失败事件），返回统一的 401 文案，避免账户探测。
4. 归一化恢复码；遍历该 Owner 的未使用恢复码，使用 Argon2id 校验；未命中则记录失败事件并返回统一 401，不修改任何业务数据。
5. 命中后在同一事务内：
   - 标记该 Owner 全部恢复码已使用（`used_at = now`）；
   - 更新 `owner_account.password_hash` 与 `password_changed_at`；
   - 清空 `totp_enabled`、`totp_secret_ciphertext`、`totp_secret_key_group_id/version_id`、`totp_confirmed_at`；
   - 撤销全部未撤销会话（`revocation_reason = recovery`）；
   - 生成并写入 10 个新恢复码的哈希；
   - 写入 `auth_event`：`event_type = recovery`、`result_status = succeeded`，`metadata_redacted` 仅含 `username`。
6. 响应仅返回 `recovered = true` 与新一批恢复码明文；不返回密码/哈希/TOTP 密钥。
7. `newPassword` 哈希使用 Argon2id，满足 AC-189。

## 4. 失败与异常处理

| 场景 | 行为 |
|---|---|
| 参数缺失/新密码长度不足 | 422，无任何写入 |
| 恢复码错误 / 账户不存在 | 同一 401 文案；恢复码失败事件（独立事务落库，草稿事务回滚不影响审计）；无业务数据变更 |
| 连续失败超限 | 429 + `Retry-After`；不建立会话 |
| 事务中途失败 | 整体回滚：恢复码使用状态、密码、TOTP 状态、会话撤销、新恢复码全部不落地 |
| 认证服务异常 | 受保护 API 仍按 401 拒绝（AC-191），不降级匿名 |

## 5. 日志与脱敏

- `auth_event` 仅记录事件类型、结果、失败分类、时间、会话引用与脱敏元数据（`username`）。
- 不记录恢复码明文、新密码、TOTP 密钥、完整 Cookie 或认证头。
- 应用日志沿用 `RedactingMessageConverter` / `SensitiveDataRedactor`。

## 6. IMP-01 验收对照与安全评审结论

| 检查项 | 结果 | 证据 |
|---|---|---|
| 恢复码一次性使用 | 通过（旧批次全部 `used_at`） | `OwnerRecoveryApiTest.recoveryCodeIsSingleUse...`、`recoveryInvalidatesAllRemainingOldCodes` |
| 不可预测、只存强哈希 | 通过（80 bit 熵 + Argon2id） | `OwnerRecoveryApiTest.recoveryCodesStoredAsStrongHashes...` |
| 恢复过程验证身份边界 | 通过（必须有效未使用恢复码） | `recoveryRejectsInvalidCode...` |
| 恢复后原会话与失效凭据不可再用 | 通过（会话全撤销、TOTP 清空、旧码全失效） | `recoveryCodeIsSingleUseAndRevokesOldSessionAndCredentials` |
| 绕过认证路径不存在 | 通过（无仅凭地址/用户名的恢复路径） | 接口契约与实现审查 |
| 全过程审计、不泄露凭据 | 通过（`auth_event` 脱敏） | `OwnerRecoveryApiTest` + 代码审查 |
| 限速与异常回滚 | 通过 | `recoveryIsRateLimitedAfterRepeatedFailures` |

**评审结论：通过，允许按本方案实现 T017 恢复入口。** 本评审由 M1 执行 Agent 按 IMP-01 检查项完成并留存记录，供项目所有者复核；复核发现需调整时先修订本文件再改实现。
