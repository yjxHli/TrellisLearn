# M1 第二批（T018～T021）执行证据：资料中心与 AI 调用基础

- 日期：2026-12-18
- 数据库：真实 MySQL 8.0.43（`trellislearn_m1_test`，非 H2；Docker 不可用走外部实例）
- 假模型服务：测试内本机回环 `FakeOpenAiServer`（127.0.0.1 随机端口，不访问外部网络、不使用真实凭据/真实用户资料）

## 执行命令

```powershell
$env:JAVA_HOME="D:\Program Files\Java\jdk21"
$env:TRELLIS_TEST_MYSQL_URL="jdbc:mysql://localhost:3306/trellislearn_m1_test?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true"
$env:TRELLIS_TEST_MYSQL_USERNAME="root"
$env:TRELLIS_TEST_MYSQL_PASSWORD=<本地测试口令>
.\mvnw.cmd -B "-Dtest=ModelConfigApiTest,ModelGatewayQuotaTest,MaterialUploadApiTest,AnalysisTaskFlowIntegrationTest" test
```

## 测试结果

| 测试类 | 用例数 | 结果 | 对应 AC / REQ |
|---|---|---|---|
| `ModelConfigApiTest` | 6 | 0 失败 0 错误 | AC-79/80/83/84/125/126/131/132/134 |
| `ModelGatewayQuotaTest` | 6 | 0 失败 0 错误 | AC-81/82/83/133、NFR-16 |
| `MaterialUploadApiTest` | 6 | 0 失败 0 错误 | AC-73/74/75/105、REQ-01/02/90/91/92 |
| `AnalysisTaskFlowIntegrationTest` | 6 | 0 失败 0 错误 | AC-75/81/105、Q-04 触发边界、NFR-18 |

- 证据：`docs/evidence/m1/AnalysisTaskFlowIntegrationTest.txt`、`MaterialUploadApiTest.txt`、`ModelConfigApiTest.txt`、`ModelGatewayQuotaTest.txt`、`T018-T021-run.log`
- 说明：T020/T021 的测试与实现按同一批次交付；T018 测试先行覆盖上传/校验/失败/重试/调用追踪，T020 先行覆盖模型配置/能力/密钥/配额/调用追踪。所有断言均基于真实 MySQL 8.0.43 与 `MySqlTestSupport.assertRealMySql8043`。

## 主要交付

- 资料中心：`POST/GET /api/v1/material/files`、`GET /api/v1/material/files/{id}`、`GET /api/v1/material/tasks/{id}`、`POST /api/v1/material/tasks/{id}/retry|cancel`；PNG/Markdown 扩展名+MIME+签名+UTF-8+大小+像素校验；原文件先落盘再入队；`analysis_task`/`analysis_task_history`/`parsing_artifact`；幂等键去重；数据库条件更新 Worker（可配置开关/周期）。
- AI 模块：`/api/v1/settings/models` CRUD、`/test` 连接与四项能力分离验证、`/model-purposes`、`/ai-quotas`、`/ai-usage`、`/ai-tasks/{id}`、`/ai-tasks/{id}/retry`；OpenAI 兼容适配器（不跟随重定向、不记录密钥）；API Key AES-256-GCM（`model_credential` 独立密钥组）+ 脱敏；用途映射能力校验；全局/单模型/单次请求三层硬配额（行锁 + READ_COMMITTED + 账本幂等预留/结算/释放）；执行状态与用量真实性分离；结果未知保持 `running` + `pending_verification` 且不释放、不重发；禁止静默切换备用模型；可选价格版本与费用估算。
- 数据库：未新增表/字段/迁移；沿用 V1/V2。
