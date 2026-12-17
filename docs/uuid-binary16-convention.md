# TrellisLearn UUID v7 与 BINARY(16) 编解码规范（T007 / DDL-01）

> **状态：** M0 已固化  \n> **基线：** `db-design.md` 3.1、3.2、19.4.1 DDL-01；19.2 第 1 项  \n> **实现位置：** `backend/src/main/java/com/trellislearn/common/id/UuidV7.java`、`UuidBinary16Codec.java`  \n> **验证：** `backend/src/test/java/com/trellislearn/common/id/UuidBinary16CodecTest.java`（真实执行结果见 `docs/evidence/m0/T007-uuid-codec.txt`）

## 1. 职责分工

| 标识 | 物理类型 | 生成方 | 职责 |
|---|---|---|---|
| `id` | `BIGINT UNSIGNED AUTO_INCREMENT` | MySQL | 内部主键、聚簇索引、外键与索引连接键；不对外暴露 |
| `public_id` | `BINARY(16) NOT NULL` + `UNIQUE` | 应用层 | 外部稳定标识；出现在 API、导出、审计 `object_public_id`、依赖历史端点与跨表引用中；生成后不可变 |
| `DependencyHistory.prerequisite_public_id` / `dependent_public_id` | `BINARY(16) NOT NULL` | 应用层 | 依赖撤销后仍可追溯的历史端点标识（不因当前行删除而丢失） |
| `event_id`（AuditEvent）等 UUID 标识 | `BINARY(16)` | 应用层（UUID v7） | 与 `public_id` 使用同一字节序与编解码规则 |

数据库**不负责**生成 UUID；应用层在持久化前生成并统一编码。内部自增 `id` 与外部 `public_id` 互不复用、互不替代。

## 2. UUID 版本与位布局（RFC 9562 UUID v7）

采用 **UUID v7**（时间有序，减少 B-tree 索引随机写放大）：

```
 0                   1                   2                   3
 0 1 2 3 4 5 6 7 8 9 0 1 2 3 4 5 6 7 8 9 0 1 2 3 4 5 6 7 8 9 0 1
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|                         unix_ts_ms (48 bits)                  |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
| ver(4)=7  |       rand_a (12 bits)        | variant(2)=10     |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|                             rand_b (62 bits)                  |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
```

- `unix_ts_ms`：UTC 毫秒时间戳（48 位，左对齐写入 mostSignificantBits 高 48 位）。
- `ver`：固定 `0b0111`（版本 7）。
- `rand_a` / `rand_b`：由 `SecureRandom` 生成（v7 非单调计数器实现，要求时间有序但不承诺严格单调递增）。
- `variant`：固定 RFC 9562 `0b10`。
- 时间戳超出 48 位范围或为负时显式抛出 `IllegalArgumentException`（失败显式，不截断）。

## 3. BINARY(16) 字节序与编解码

- **字节序固定为网络字节序（大端）**：`byte[0..7]` = `uuid.getMostSignificantBits()` 大端，`byte[8..15]` = `uuid.getLeastSignificantBits()` 大端。该布局与 RFC 9562/4122 文本表示逐字节一致。
- **唯一入口：** 所有 `BINARY(16)` 读写必须调用 `UuidBinary16Codec.encode(UUID)` / `decode(byte[])`；禁止手工位运算散落在业务模块。
- **JDBC 写入/读取：** `PreparedStatement.setBytes(index, UuidBinary16Codec.encode(uuid))`；读取 `ResultSet.getBytes(column)` 后 `UuidBinary16Codec.decode(bytes)`。禁止把 UUID 字符串直接写入 `BINARY(16)`。
- **长度校验：** 解码非 16 字节或 `null` 显式抛出 `IllegalArgumentException`，不静默截断或补齐。
- **规范文本表示（导出/日志/接口）：** 小写带连字符 36 字符 UUID（`UUID.toString()`），与 `toCanonicalString(byte[])` 一致；可经 `fromCanonicalString(String)` 无损还原为相同 16 字节。
- **调试十六进制投影：** `toHex(byte[])` 为 32 位小写十六进制，仅用于样例/调试输出，不作为存储格式。

## 4. 示例数据

| 项 | 值 |
|---|---|
| 规范 UUID（v7） | `018f3b2a-7c40-7d21-9f3e-0123456789ab` |
| BINARY(16) 大端十六进制 | `018f3b2a7c407d219f3e0123456789ab` |
| 字节数组 | `01 8F 3B 2A 7C 40 7D 21 9F 3E 01 23 45 67 89 AB` |
| 邮出表示（规范小写） | `018f3b2a-7c40-7d21-9f3e-0123456789ab` |
| 解码还原 | 与原始 UUID 相同 |

## 5. 一致性规则

1. 同一 `public_id` 在写入、读取、跨表引用（如 `DependencyHistory.prerequisite_public_id`）、导出与日志中必须可无损还原且表示一致。
2. `public_id` 一经生成不可修改；不得复用已删除对象的 `public_id`。
3. 依赖历史端点使用 `BINARY(16)` 独立保存，不依赖 `KnowledgeDependency` 当前行是否存在（配合 Q-06 `ON DELETE SET NULL`）。
4. 测试断言必须覆盖：版本/变体位、时间戳位、时间有序、往返、跨表引用、导出表示、非法长度拒绝；当前用例全部通过（7 项）。
