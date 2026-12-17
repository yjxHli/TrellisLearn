# M0 阶段门禁重新核查（T004 专项收尾后）

- **核查日期：** 2026-12-17
- **核查依据：** `tasks.md` 第 8 章门禁、M0 执行记录、`docs/evidence/m0/`

## 1. 任务完成情况

| 任务 | 状态 | 证据/说明 |
|---|---|---|
| T001 | 已完成 | `docs/evidence/m0/T001-*` |
| T002 | 已完成 | `docs/evidence/m0/T002-T005-T007-backend-unit-tests.txt` |
| T003 | 已完成 | `docs/evidence/m0/T003-frontend-*` |
| T004 | **已完成（专项收尾）** | `docs/evidence/m0/T004-ci-verification.md`；GitHub Actions Run `49998680019` success、`49999062319` failure（失败阻断验证）、`49999287410` success（恢复验证）、`50000205999` success（空提交重试，代码树与 `f75c8f5` 一致）；远程 `https://github.com/yjxHli/TrellisLearn`，CI 配置 `.github/workflows/ci.yml` |
| T005 | 已完成 | `docs/evidence/m0/T002-T005-T007-backend-unit-tests.txt` |
| T006 | 已完成 | `docs/evidence/m0/T006-frontend-vitest.txt` |
| T007 | 已完成 | `docs/evidence/m0/T007-uuid-codec.txt` |
| T008 | 已完成 | `docs/db-field-dictionary.md` |
| T009 | 已完成 | `docs/evidence/m0/T009-mysql-capability-script-output.txt`、`T009-difference-notes.md` |
| T010 | 已完成 | `docs/metric-code-mapping.md`、`T010-metric-code-check.txt` |
| T011 | 已完成 | `docs/controlled-vocabulary-alignment.md`、`T011-vocabulary-validation.txt` |
| T012 | 已完成 | `docs/evidence/m0/T012-migration-structure.md`、`T013-persistence-tests.txt` |
| T013 | 已完成 | `docs/evidence/m0/T013-persistence-tests.txt`（真实 MySQL 8.0.43，未用 H2） |
| T111 | 已完成 | `docs/evidence/m0/T111-show-create-table.txt`、`T111-T112-q06-fk-test.txt` |
| T112 | 已完成 | `docs/evidence/m0/T112-mysql-fk-behavior.md`、`T112-mysql-fk-behavior-metadata.txt` |

## 2. DDL 与 Q-06 门禁

- `DDL-01`～`DDL-05`：**全部关闭**（`db-design.md` 19.4.1 关闭登记、21.1 修订记录；`tasks.md` 第 10 章状态已更新）。
- `T009` MySQL 8.0.43 通用约束能力：通过；无需降级。
- `Q-06` 局部数据库门禁：**通过**（T111 结构核对 + T112 真实 MySQL 8.0.43 行为实测）。
- `Q-06` 完整闭环：**尚未完成**（M1 的 T027、T104、T113 未授权、未执行，未提前关闭）。

## 3. M0 → M1 全局门禁判定

依据 `tasks.md` 8.1：T001～T013 完成；除 T111/T112 后置项外的 DDL-01～DDL-05 前置部分有证据；MySQL 8.0.43 通用能力核验通过或已完成正式降级修订。

- **T001～T013：全部已完成并具备证据**（T004 已补完成）。
- **DDL-01～DDL-05：全部关闭并具备证据。**
- **MySQL 8.0.43 通用能力核验：通过。**
- **结论：M0 → M1 全局门禁：通过。**

## 4. 遗留说明

- 仓库规则集/分支保护当前为空（`GET /repos/yjxHli/TrellisLearn/rules/branches/main` 返回 `[]`）；如需合并级 Required Checks 强制阻断，需项目所有者以管理员身份在 GitHub 仓库设置中配置，未虚报已配置。工作流级失败阻断已验证。
- 本轮不自动开始 M1，等待项目所有者另行授权。
