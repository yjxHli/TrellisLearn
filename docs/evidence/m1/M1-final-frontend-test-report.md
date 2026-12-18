# TrellisLearn M1 最终前端测试报告（2026-12-18）

## 执行环境

- 工作目录：`E:\TrellisLearn\frontend`
- 包管理器：pnpm；Vitest 4.1.12；Vue 3.5；Vite 7.3.8；TypeScript

## 执行结果

| 检查 | 命令 | 退出码 | 结果 |
|---|---|---|---|
| 单元/组件测试 | `pnpm run test` | `0` | **8 个测试文件，23 个测试全部通过**；0 failed；0 skipped |
| TypeScript 类型检查 | `pnpm run typecheck` | `0` | 0 错误 |
| ESLint | `pnpm run lint` | `0` | **0 errors**；484 warnings（原 438 条，本轮新增组件产生警告；未大范围格式化无关文件） |
| 生产构建 | `pnpm run build` | `0` | 构建成功（90 modules transformed，dist 产物生成） |
| JUnit 报告 | `pnpm exec vitest run --reporter=default --reporter=junit --outputFile=../docs/evidence/m1/frontend-vitest-junit.xml` | `0` | 已生成 XML |

原始日志：
- `docs/evidence/m1/M1-final-frontend-tests.log`
- `docs/evidence/m1/frontend-vitest-full.log`
- `docs/evidence/m1/frontend-vitest-junit.xml`
- `docs/evidence/m1/T029-frontend-typecheck.log`（与最终 typecheck 输出字节一致，保留此历史归档副本，删除重复副本）
- `docs/evidence/m1/M1-final-frontend-lint.log`
- `docs/evidence/m1/M1-final-frontend-build.log`

## 本轮新增/更新测试

| 测试文件 | 用例数 | 覆盖 |
|---|---|---|
| `src/modules/material/material-views.spec.ts` | 2 | AC-04 三选项裁决（选择前不修改知识、合并目标必填/提交）、AC-25 重新上传匹配不确定时目标选择与队列提示 |
| `src/modules/knowledge/lifecycle.spec.ts` | 2 | AC-172～177 归档/废弃/审核恢复（恢复需审核说明）与依赖待复核展示/处理 |
| `src/stores/auth.spec.ts` | 1 | ISS-07 O-3：默认与自定义用户名唯一 Owner 的 `isOwner` 判定，不依赖固定用户名 |
| `src/modules/settings/verification.spec.ts` | 6 | Q-04 C-2 可选执行结果证据、无证据不发送字段、非 C 校验、无跳过/直接置成功、非 Owner 隐藏 |
| 既有测试 | 12 | 依赖置信度展示、工作台、API Client、应用壳等回归通过 |

## 说明

- 全部测试真实重跑；未删除测试、未弱化断言。
- lint 仅 0 errors 作为门禁；warning 数已如实记录，不宣称已清零。
