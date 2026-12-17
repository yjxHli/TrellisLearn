# T004 CI 流水线验证证据

- **执行日期：** 2026-12-17
- **Git 远程：** `https://github.com/yjxHli/TrellisLearn.git`（默认分支 `main`）
- **CI 配置：** `.github/workflows/ci.yml`
- **触发条件：** 推送任意分支（`push.branches: ['**']`）、针对 `main` 的 Pull Request、手动 `workflow_dispatch`
- **CI 平台：** GitHub Actions

## 1. CI 执行记录（GitHub Actions API 查询）

| 目的 | 分支 | 提交 SHA | Run ID | 结论 | 地址 |
|---|---|---|---|---|---|
| 正常主分支首次 CI | `main` | `dd18f42` | `49998680019` | **success** | https://github.com/yjxHli/TrellisLearn/actions/runs/49998680019 |
| 临时失败探针验证失败阻断 | `chore/t004-failure-check` | `4ed8ce1` | `49999062319` | **failure** | https://github.com/yjxHli/TrellisLearn/actions/runs/49999062319 |
| 回滚探针后恢复验证 | `chore/t004-failure-check` | `4d7e446` | `49999287410` | **success** | https://github.com/yjxHli/TrellisLearn/actions/runs/49999287410 |
| 文档证据提交首次运行（瞬时失败） | `main` | `f75c8f5` | `49999800270` | failure（见下方说明） | https://github.com/yjxHli/TrellisLearn/actions/runs/49999800270 |
| 空提交重试验证（同树内容） | `main` | `c426b26` | `50000205999` | **success** | https://github.com/yjxHli/TrellisLearn/actions/runs/50000205999 |

完整 API 摘要（含各 Job 状态与失败步骤）：`docs/evidence/m0/T004-github-actions-runs.json`

### 文档提交瞬时失败说明（Run 49999800270）
- 提交 `f75c8f5` 仅新增 `docs/evidence/m0/T004-*` 与更新 `tasks.md`，未改动任何源码、测试、依赖或构建配置。
- 该次运行中 `Frontend (Node 24 + pnpm)` 成功；`Backend (Java 21 + MySQL 8.0.43)` 在步骤 `Backend build and tests (real MySQL 8.0.43)` 启动后 0 秒内失败（`started_at` 与 `completed_at` 同为 `2026-12-17T07:21:13Z`），无 surefire 报告产物生成，未进入 Maven 编译/测试阶段。
- 随后以空提交 `c426b26`（与 `f75c8f5` 代码树完全一致）重新触发 Run `50000205999`，后端与前端 Job 全部 success。
- 结论：按可见事实记录为一次运行器/启动阶段的瞬时失败，而非代码或测试失败；不隐瞒该次失败记录。日志下载需要 GitHub 认证（公开 API 返回 403），按授权未读取或输出任何凭据，因此未取得更细日志。

### 正常执行（Run 49998680019）
- `Backend (Java 21 + MySQL 8.0.43)`：success
  - 使用 MySQL 8.0.43 服务容器；执行 `bash ./mvnw -B verify`；上传 surefire 报告 artifact。
- `Frontend (Node 24 + pnpm)`：success
  - `pnpm install --frozen-lockfile`、`pnpm run typecheck`、`pnpm run lint`、`pnpm exec vitest run --reporter=default --reporter=junit --outputFile=reports/vitest-junit.xml`、`pnpm run build`；上传 JUnit 报告 artifact。

### 失败阻断（Run 49999062319）
- 临时探针提交同时引入后端失败单测（`CiFailureProbeTest`）与前端失败单测（`ci-failure-probe.spec.ts`）。
- 结果：`conclusion = failure`
  - `Backend (Java 21 + MySQL 8.0.43)`：**failure**，失败步骤 `Backend build and tests (real MySQL 8.0.43)`。
  - `Frontend (Node 24 + pnpm)`：**failure**，失败步骤 `Vitest unit tests`。
- 平台将失败 Job 与失败工作流真实标记为 failure，未误报通过。

### 恢复后再次通过（Run 49999287410）
- 通过 `git revert` 撤销临时探针提交后推送；后端与前端 Job 均恢复 **success**。
- 临时探针分支 `chore/t004-failure-check` 已在验证后删除（本地与远程），临时失败测试文件未进入 `main`。

## 2. 数据库测试条件
- CI 后端 Job 通过 GitHub Actions `services.mysql` 启动 **`mysql:8.0.43`** 临时服务容器，数据库 `trellislearn_m0_test`。
- 连接参数通过作业级环境变量 `TRELLIS_TEST_MYSQL_URL/USERNAME/PASSWORD` 指向该临时实例；`MySqlTestSupport.assertRealMySql8043` 断言真实版本为 8.0.43；未使用 H2。
- CI 测试口令为本次临时服务容器的占位测试口令，不是生产或真实服务凭据；仓库未提交任何真实 API Key、数据库生产凭据或密钥。
- 本环境 Docker 引擎不可用，无法在本地复跑 Testcontainers 路径；CI 上使用 MySQL 8.0.43 服务容器，与设计一致。

## 3. 分支保护 / Required Checks 核实
- 公开 API `GET /repos/yjxHli/TrellisLearn/rules/branches/main` 返回 `[]`（当前无生效规则集）。
- `GET /repos/yjxHli/TrellisLearn/branches/main/protection` 返回 401（读取/设置分支保护需仓库管理员认证；按授权不得读取或输出认证凭据，未提取凭据，也未擅自修改仓库设置）。
- 结论：GitHub 平台支持 Rulesets/Branch protection 与 Required status checks；当前仓库尚未启用规则集。若需在合并层面强制“CI 失败禁止合并”，需项目所有者以管理员身份在 GitHub 仓库 Settings → Rules/Branches 中为 `main` 添加规则并将 `Backend (Java 21 + MySQL 8.0.43)`、`Frontend (Node 24 + pnpm)` 设为 required status checks。本项为证据中明确记录的待所有者补充设置，不虚报已配置。
- 探测输出：`docs/evidence/m0/T004-branch-protection-probe.txt`

## 4. 本地预检与备份证据
- `docs/evidence/m0/T004-git-init-and-preflight.txt`
- `docs/evidence/m0/T004-backup-manifest.txt`（备份路径：`E:\TrellisLearn_backup_M0_20261217`）
- `docs/evidence/m0/T004-git-repository-status.txt`（M0 首轮“非 Git 仓库”历史证据，保留追溯）
