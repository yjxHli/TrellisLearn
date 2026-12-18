# TrellisLearn M1 最终 E2E 测试报告（2026-12-18）

## 环境

- 后端：`java -jar target/trellislearn-backend-0.1.0-SNAPSHOT.jar`，专用数据库 `trellislearn_m1_e2e`（测试前重建，Flyway 迁移至 v2）
- 启动参数：`--trellis.storage.root=./target/e2e-storage --trellis.ai.allow-insecure-local=true --trellis.ai.connect-timeout=PT2S --trellis.ai.request-timeout=PT2S`
- 前端：Vite dev server `http://127.0.0.1:5173`
- AI：本机回环 Fake Model（OpenAI 兼容端点）；**不代表真实第三方服务商能力已通过验证**
- 浏览器驱动：Playwright（Chromium）

## 执行命令与结果

| 项 | 值 |
|---|---|
| 命令 | `pnpm exec playwright test` |
| 测试文件 | `tests/e2e/m1-main-flow.spec.ts` |
| 测试数 | 1 |
| 通过 | **1** |
| 失败 | 0 |
| 退出码 | `0` |
| 耗时 | 测试 15.7s（总 19.6s） |
| 原始日志 | `docs/evidence/m1/T032-e2e-run.log` |
| 截图 | `docs/evidence/m1/T032-e2e-main-flow.png` |

## 覆盖链路

1. Owner 初始化/登录（真实会话与 CSRF）。
2. 上传 Markdown 与 PNG → AI 分析（Fake Model）→ 调用追踪可见。
3. 缓冲区 → 手动归类 → 删除分支/条目 → 知识治理 → 依赖候选确认 → 知识图谱。
4. **AC-172～177**：确认生效 → 归档 → 下游依赖触发待复核 → 复核处理 → 审核恢复。
5. **AC-04**：重复上传 → 停在待重复裁决 → 三选项合并到已有条目（选择前无知识变更）。
6. **AC-25**：导出快照内嵌条目标识 → 通过重新上传进入系统 → 匹配原条目 → 分析完成并追加版本（版本数增加）。
7. 学习计划生成/确认/激活 → Todo 完成学习记录 → 工作台聚合与最近记录。
8. **D-M1-04 A 类**：撤销有效依赖 → 返回受影响 active 计划与 `planProposalRef`，active 计划不变，计划中心显示 pending 提议。
9. **Q-04 C-2**：注入超时产生 `pending_verification` 调用 → 未认证访问待核查接口返回 401 → Owner UI 选择结论 C + `executionOutcome=succeeded` 提交 → 展示 `succeeded`、`unavailable`、不写入实际用量、不释放预留。

## 说明

- E2E 只使用 M1 授权范围功能，未启动 M2/M3/M4。
- 单 Owner 模型下无法通过浏览器构造真实第二个非 Owner 账户；非 Owner 403 防御路径由后端 `OwnerIdentityO3ApiTest` 与已有 MockMvc 测试覆盖，E2E 验证未认证 401。
- Fake Model 仅验证应用链路与超时/未知结果处理，不构成真实服务商验证。
