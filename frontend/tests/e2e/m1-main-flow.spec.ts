import { expect, request, test } from '@playwright/test';
import http from 'node:http';

/**
 * T032：M1 主链路 Playwright E2E（登录 → 上传 PNG/MD → 分析任务与模型调用 → 知识条目/缓冲区 →
 * 依赖治理（AC-24 字段可见、用户确认生效）→ 基础计划与 Todo）。
 * 前置：后端 127.0.0.1:8080 使用真实 MySQL 空库启动；前端 127.0.0.1:5173 开发服务代理 /api。
 */
const BACKEND = 'http://127.0.0.1:8080';
const FAKE_AI_PORT = 18081;
const OWNER_PASSWORD = 'Str0ng-Passw0rd!2026';

const EXTRACTION_MARKDOWN = JSON.stringify({
  entryTitle: 'E2E 矩阵条目',
  points: [
    { title: '矩阵乘法', content: '矩阵乘法与向量空间定义详解，包含矩阵运算规则' },
    { title: '向量空间', content: '矩阵乘法与向量空间定义详解，包含基与维数的完整说明' }
  ]
});

const EXTRACTION_IMAGE = JSON.stringify({
  entryTitle: 'E2E 图片条目',
  points: [{ title: '图像知识点', content: '图像中的线性变换与矩阵表示' }]
});

const TINY_PNG_BASE64 =
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==';

let fakeAiServer: http.Server;

test.beforeAll(async () => {
  fakeAiServer = http.createServer((req, res) => {
    if (req.url?.includes('/chat/completions')) {
      let body = '';
      req.on('data', (chunk) => {
        body += chunk;
      });
      req.on('end', () => {
        if (body.includes('E2E_TIMEOUT')) {
          setTimeout(() => {
            if (!res.destroyed && !res.writableEnded) {
              res.writeHead(504, { 'Content-Type': 'application/json' });
              res.end(JSON.stringify({ error: { message: 'e2e timeout' } }));
            }
          }, 5000);
          return;
        }
        const vision = body.includes('image_url');
        const content = vision ? EXTRACTION_IMAGE : EXTRACTION_MARKDOWN;
        const payload = {
          id: 'chatcmpl-e2e',
          choices: [{ message: { role: 'assistant', content } }],
          usage: { prompt_tokens: 10, completion_tokens: 20, total_tokens: 30 }
        };
        res.writeHead(200, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify(payload));
      });
      return;
    }
    res.writeHead(404, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify({ error: { message: 'not found' } }));
  });
  await new Promise<void>((resolve) => fakeAiServer.listen(FAKE_AI_PORT, '127.0.0.1', () => resolve()));
});

test.afterAll(async () => {
  await new Promise<void>((resolve) => fakeAiServer.close(() => resolve()));
});

test('M1 主链路：登录、上传、模型调用追踪、知识治理与基础计划', async ({ page, context }) => {
  // 1. 首次初始化 Owner（空库）；若已初始化则忽略 409
  const initResponse = await context.request.post(`${BACKEND}/api/v1/auth/initialize`, {
    data: { username: 'owner', password: OWNER_PASSWORD, totpEnabled: false }
  });
  expect([201, 409]).toContain(initResponse.status());

  // 2. 通过 UI 登录
  await page.goto('/login');
  await page.getByLabel('用户名').fill('owner');
  await page.getByLabel('密码').fill(OWNER_PASSWORD);
  await page.getByRole('button', { name: '登录' }).click();
  await expect(page).toHaveURL('/');
  await expect(page.getByRole('heading', { name: '学习工作台' })).toBeVisible();
  await expect(page.locator('[data-nav-code]')).toHaveCount(7);

  // 3. 配置模型、连接测试、用途映射与配额（AC-105 基础链路前置）
  const csrf = async (): Promise<string> => {
    const cookies = await context.cookies();
    const token = cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value ?? '';
    return decodeURIComponent(token);
  };
  const api = async (method: string, path: string, data?: unknown) => {
    const response = await context.request.fetch(`${BACKEND}${path}`, {
      method,
      headers: { 'X-CSRF-Token': await csrf() },
      data: data ?? {}
    });
    expect(response.ok(), `${method} ${path} -> ${response.status()} ${await response.text()}`).toBeTruthy();
    return response.json();
  };
  const model = await api('POST', '/api/v1/settings/models', {
    displayName: 'E2E 本地假模型',
    providerName: 'local',
    protocolType: 'openai_compatible',
    apiBaseUrl: `http://127.0.0.1:${FAKE_AI_PORT}/v1`,
    apiKey: 'sk-e2e-test-key-123456',
    modelId: 'fake-e2e-model',
    enabled: true
  });
  await api('POST', `/api/v1/settings/models/${model.id}/test`, {});
  await api('PUT', '/api/v1/settings/model-purposes', {
    mappings: [
      { purposeCode: 'knowledge_extraction', modelConfigRef: model.id, priorityOrder: 1 },
      { purposeCode: 'image_parse', modelConfigRef: model.id, priorityOrder: 1 }
    ]
  });
  await api('PUT', '/api/v1/settings/ai-quotas', {
    policies: [{ scopeType: 'global', periodType: 'daily', tokenLimit: 100000, enabled: true }]
  });

  // 4. 资料中心：上传 PNG + Markdown，等待异步分析完成并校验任务/模型调用状态
  await page.goto('/material');
  await expect(page.getByRole('heading', { name: '资料中心' })).toBeVisible();
  const uploadPromise = page.waitForResponse(
    (response) => response.url().includes('/api/v1/material/files') && response.request().method() === 'POST'
  );
  await page.getByTestId('material-files').setInputFiles([
    { name: 'e2e-note.md', mimeType: 'text/markdown', buffer: Buffer.from('# E2E Markdown\n矩阵乘法与向量空间', 'utf-8') },
    { name: 'e2e-image.png', mimeType: 'image/png', buffer: Buffer.from(TINY_PNG_BASE64, 'base64') }
  ]);
  await page.getByTestId('material-instruction').fill('提取线性代数知识点');
  await page.getByTestId('material-upload').click();
  const uploadResponse = await uploadPromise;
  expect(uploadResponse.status()).toBe(202);
  const uploadBody = (await uploadResponse.json()) as { tasks: Array<{ taskId: string }> };
  expect(uploadBody.tasks.length).toBe(2);
  // 轮询任务直到完成，并验证 AnalysisTask → AITask → AIInvocation 基础链路（AC-105）
  let finishedTasks = 0;
  await expect
    .poll(
      async () => {
        let finished = 0;
        for (const task of uploadBody.tasks) {
          const response = await context.request.get(`${BACKEND}/api/v1/material/tasks/${task.taskId}`);
          if (response.ok()) {
            const detail = (await response.json()) as {
              taskStatus: string;
              aiTask: { status: string; invocations: Array<{ requestId: string; status: string; usageTruthStatus: string; failureCategory: string | null }> } | null;
            };
            if (detail.taskStatus === '已完成') {
              expect(detail.aiTask).not.toBeNull();
              expect(detail.aiTask?.invocations.length).toBeGreaterThan(0);
              expect(detail.aiTask?.invocations[0]?.requestId).toBeTruthy();
              expect(detail.aiTask?.invocations[0]?.status).toBe('succeeded');
              expect(detail.aiTask?.invocations[0]?.usageTruthStatus).toBe('actual');
              finished++;
            }
          }
        }
        finishedTasks = finished;
        return finished;
      },
      { timeout: 30_000 }
    )
    .toBe(2);
  await page.getByTestId('refresh-tasks').click();
  await expect(page.locator('[data-task-status]').first()).toContainText('已完成');
  expect(finishedTasks).toBe(2);

  // 5. 知识库：条目进入缓冲区、创建分支并手动归类、L1 依赖候选展示置信度/依据并由用户确认
  await page.goto('/knowledge');
  await expect(page.getByRole('heading', { name: '知识库管理' })).toBeVisible();
  await expect(page.locator('[data-entry-id]')).toHaveCount(2);
  const markdownEntry = page.locator('[data-entry-id]', { hasText: 'E2E 矩阵条目' });
  await expect(markdownEntry).toHaveCount(1);
  await expect(page.locator('[data-entry-id]', { hasText: 'E2E 图片条目' })).toHaveCount(1);
  await page.getByTestId('new-branch-name').fill('E2E 数学分支');
  await page.getByTestId('create-branch').click();
  await expect(page.locator('li', { hasText: 'E2E 数学分支' }).first()).toBeVisible();
  await markdownEntry.locator('select').selectOption({ label: 'E2E 数学分支' });
  await markdownEntry.locator('button', { hasText: '手动归类' }).click();
  await expect(markdownEntry).toContainText('assigned');
  await expect(markdownEntry).toContainText('E2E 数学分支');
  // AC-24：待确认依赖候选展示 sourceLayer / 置信度 / 依据，高置信度不自动生效
  const candidate = page.locator('[data-candidate-id]').first();
  await expect(candidate).toBeVisible();
  await expect(candidate).toContainText('L1');
  await expect(candidate).toContainText('待确认');
  await expect(candidate).toContainText('依据：');
  await expect(candidate).not.toContainText('0.00');
  await candidate.locator('[data-confirm]').click();
  await expect(page.locator('[data-testid="dependency-table"]')).toContainText('已生效');
  await page.goto('/knowledge/graph');
  await expect(page.getByRole('heading', { name: '知识图谱' })).toBeVisible();
  await expect(page.getByTestId('dependency-graph')).toContainText('矩阵乘法');
  await expect(page.getByTestId('dependency-graph')).toContainText('已生效');

  // 5.1 生命周期：归档触发下游依赖待复核 → 复核处理 → 审核恢复
  await page.goto('/knowledge');
  await expect(page.getByRole('heading', { name: '知识库管理' })).toBeVisible();
  const pointLifecycle = page.locator('[data-lifecycle-point]', { hasText: '矩阵乘法' }).first();
  await expect(pointLifecycle).toBeVisible();
  const pointRef = await pointLifecycle.getAttribute('data-lifecycle-point');
  await page.locator(`[data-confirm-point="${pointRef}"]`).click();
  await expect(page.getByText('知识点已确认生效')).toBeVisible();
  await page.locator(`[data-lifecycle-reason="${pointRef}"]`).fill('E2E 归档验证');
  await page.locator(`[data-archive-point="${pointRef}"]`).click();
  await expect(page.getByText('知识点已归档；下游依赖已触发待复核')).toBeVisible();
  const reviewItem = page.locator('[data-review-id]').first();
  await expect(reviewItem).toBeVisible();
  const reviewId = await reviewItem.getAttribute('data-review-id');
  await page.locator(`[data-review-resolution="${reviewId}"]`).fill('E2E 复核确认');
  await page.locator(`[data-review-resolve="${reviewId}"]`).click();
  await expect(page.getByText('依赖复核已处理')).toBeVisible();
  await page.locator(`[data-lifecycle-reason="${pointRef}"]`).fill('E2E 审核确认内容仍有效');
  await page.locator(`[data-restore-point="${pointRef}"]`).click();
  await expect(page.getByText('知识点已审核恢复为有效')).toBeVisible();

  // 5.2 AC-04：重复上传分析后停在待裁决，三选项合并到已有条目
  await page.goto('/material');
  await expect(page.getByRole('heading', { name: '资料中心' })).toBeVisible();
  const dupUploadPromise = page.waitForResponse(
    (response) => response.url().includes('/api/v1/material/files') && response.request().method() === 'POST'
  );
  await page.getByTestId('material-files').setInputFiles([
    { name: 'e2e-dup.md', mimeType: 'text/markdown', buffer: Buffer.from('# E2E 重复内容', 'utf-8') }
  ]);
  await page.getByTestId('material-upload').click();
  const dupUploadResponse = await dupUploadPromise;
  expect(dupUploadResponse.status()).toBe(202);
  const dupTaskId = ((await dupUploadResponse.json()) as { tasks: Array<{ taskId: string }> }).tasks[0].taskId;
  await expect
    .poll(
      async () => {
        const response = await context.request.get(`${BACKEND}/api/v1/material/tasks/${dupTaskId}`);
        if (!response.ok()) {
          return '';
        }
        return ((await response.json()) as { processingStage: string }).processingStage;
      },
      { timeout: 30_000 }
    )
    .toBe('duplicate_decision_pending');
  await page.getByTestId('refresh-tasks').click();
  const dupBlock = page.locator(`[data-duplicate-task="${dupTaskId}"]`);
  await expect(dupBlock).toBeVisible();
  await expect(dupBlock).toContainText('选择前不会修改任何知识数据');
  const entriesResponse = await context.request.get(`${BACKEND}/api/v1/knowledge/entries`);
  const entriesList = (await entriesResponse.json()) as Array<{ id: string; title: string }>;
  const targetEntryId = entriesList.find((entry) => entry.title === 'E2E 矩阵条目')?.id ?? '';
  expect(targetEntryId).toBeTruthy();
  await page.locator(`[data-duplicate-target="${dupTaskId}"]`).fill(targetEntryId);
  await page.locator(`[data-duplicate-merge="${dupTaskId}"]`).click();
  await expect(page.getByTestId('duplicate-decision-result')).toContainText('merge');
  await expect(page.getByText('已合并到已有条目并保留版本历史')).toBeVisible();

  // 5.3 AC-25：导出快照仅只读；通过重新上传进入系统，内嵌条目标识匹配原条目并追加版本
  const branchesResponse = await context.request.get(`${BACKEND}/api/v1/knowledge/branches`);
  const branchesList = (await branchesResponse.json()) as Array<{ id: string; branchName: string }>;
  const branchId = branchesList.find((branch) => branch.branchName === 'E2E 数学分支')?.id;
  expect(branchId).toBeTruthy();
  const exportResponse = await context.request.get(`${BACKEND}/api/v1/knowledge/branches/${branchId}/export`);
  const exportJson = (await exportResponse.json()) as { content: string };
  const modifiedExport = exportJson.content.replace('E2E 矩阵条目', 'E2E 矩阵条目（外部修改）');
  const pointBeforeResponse = await context.request.get(
    `${BACKEND}/api/v1/knowledge/points/${pointRef}`
  );
  const versionCountBefore = ((await pointBeforeResponse.json()) as { versionCount: number }).versionCount;
  const reuploadPromise = page.waitForResponse(
    (response) => response.url().includes('/api/v1/material/reuploads') && response.request().method() === 'POST'
  );
  await page.getByTestId('reupload-file').setInputFiles([
    { name: 'e2e-updated.md', mimeType: 'text/markdown', buffer: Buffer.from(modifiedExport, 'utf-8') }
  ]);
  await page.getByTestId('submit-reupload').click();
  const reuploadResponse = await reuploadPromise;
  expect(reuploadResponse.status()).toBe(202);
  const reuploadBody = (await reuploadResponse.json()) as { reuploadId: string; matchStatus: string; matchedEntryRef: string | null };
  expect(reuploadBody.matchStatus).toBe('matched');
  expect(reuploadBody.matchedEntryRef).toBe(targetEntryId);
  await expect
    .poll(
      async () => {
        const response = await context.request.get(`${BACKEND}/api/v1/material/tasks/${reuploadBody.reuploadId}`);
        if (!response.ok()) {
          return '';
        }
        return ((await response.json()) as { taskStatus: string }).taskStatus;
      },
      { timeout: 30_000 }
    )
    .toBe('已完成');
  const pointAfterResponse = await context.request.get(`${BACKEND}/api/v1/knowledge/points/${pointRef}`);
  const versionCountAfter = ((await pointAfterResponse.json()) as { versionCount: number }).versionCount;
  expect(versionCountAfter).toBeGreaterThan(versionCountBefore);

  // 6. 学习计划中心：创建目标、选择分支生成草案、确认激活、Todo 完成任务
  await page.goto('/planning');
  await expect(page.getByRole('heading', { name: '学习计划中心' })).toBeVisible();
  await page.getByTestId('goal-name').fill('E2E 学习目标');
  await page.getByTestId('create-goal').click();
  await expect(page.getByText('E2E 学习目标（优先级')).toBeVisible();
  await page.getByTestId('plan-branch').selectOption({ label: 'E2E 数学分支' });
  await page.getByTestId('daily-budget').fill('120');
  await page.getByTestId('generate-plan').click();
  await expect(page.getByTestId('plan-view')).toContainText('计划草案（待确认）');
  await page.getByTestId('confirm-plan').click();
  await expect(page.getByTestId('plan-view')).toContainText('当前生效计划');
  await expect(page.getByTestId('plan-completion')).toContainText('原始计划完成率');
  // TodoList：记录今日学习内容并勾选完成
  await page.getByTestId('load-todo').click();
  const todoTask = page.locator('[data-daily-record]').first();
  await expect(todoTask).toBeVisible();
  await page.locator('[data-study-content]').first().fill('E2E 完成今日矩阵乘法学习');
  await page.locator('[data-completed-checkbox]').first().check();
  await todoTask.click();
  await expect(page.getByText('今日学习记录已保存')).toBeVisible();
  await expect(page.locator('[data-task-status]', { hasText: '已完成' }).first()).toBeVisible();

  // 6.1 依赖变化触发计划调整提议（不静默修改 active 计划）
  const depsResponse = await context.request.get(`${BACKEND}/api/v1/knowledge/dependencies?status=active`);
  const activeDeps = (await depsResponse.json()) as Array<{ id: string }>;
  expect(activeDeps.length).toBeGreaterThan(0);
  const activePlanBefore = await context.request.get(`${BACKEND}/api/v1/planning/plans/current`);
  const activePlanBeforeJson = (await activePlanBefore.json()) as { id: string };
  const revokeResponse = await context.request.delete(
    `${BACKEND}/api/v1/knowledge/dependencies/${activeDeps[0].id}`,
    { headers: { 'X-CSRF-Token': await csrf() }, data: { reason: 'E2E 依赖变化触发提议' } }
  );
  expect(revokeResponse.ok()).toBeTruthy();
  const revokeBody = (await revokeResponse.json()) as {
    impact: { affectedPlanVersionRefs: string[]; planProposalRef: string | null };
  };
  expect(revokeBody.impact.affectedPlanVersionRefs).toContain(activePlanBeforeJson.id);
  expect(revokeBody.impact.planProposalRef).toBeTruthy();
  const activePlanAfter = await context.request.get(`${BACKEND}/api/v1/planning/plans/current`);
  expect(((await activePlanAfter.json()) as { id: string }).id).toBe(activePlanBeforeJson.id);
  await page.goto('/planning');
  await expect(page.locator('[data-proposal-id]').first()).toContainText('状态 pending');

  // 7. 返回工作台：聚合展示今日任务/进度/最近记录
  await page.goto('/');
  await expect(page.getByRole('heading', { name: '学习工作台' })).toBeVisible();
  await expect(page.getByTestId('today-tasks')).toContainText('矩阵乘法');
  await expect(page.getByTestId('progress')).toContainText('原始计划完成率');
  await expect(page.getByTestId('recent-records')).toContainText('E2E 完成今日矩阵乘法学习');

  // 8. Q-04：Owner 通过 UI 对待核查调用执行 C-2 受控证据核查；未认证 401
  await page.goto('/material');
  const timeoutUploadPromise = page.waitForResponse(
    (response) => response.url().includes('/api/v1/material/files') && response.request().method() === 'POST'
  );
  await page.getByTestId('material-files').setInputFiles([
    { name: 'e2e-timeout.md', mimeType: 'text/markdown', buffer: Buffer.from('# timeout content', 'utf-8') }
  ]);
  await page.getByTestId('material-instruction').fill('E2E_TIMEOUT 触发未知结果调用');
  await page.getByTestId('material-upload').click();
  await timeoutUploadPromise;
  await expect
    .poll(
      async () => {
        const response = await context.request.get(`${BACKEND}/api/v1/settings/ai-invocations/pending-verification`);
        if (!response.ok()) {
          return 0;
        }
        return ((await response.json()) as { items: unknown[] }).items.length;
      },
      { timeout: 30_000 }
    )
    .toBeGreaterThan(0);
  const anonymous = await request.newContext();
  try {
    const unauth = await anonymous.get(`${BACKEND}/api/v1/settings/ai-invocations/pending-verification`);
    expect(unauth.status()).toBe(401);
  } finally {
    await anonymous.dispose();
  }
  await page.goto('/settings');
  await expect(page.getByTestId('pending-verification-list')).toContainText('pending_verification');
  await page.locator('[data-request-id] button').first().click();
  await page.getByTestId('outcome-select').selectOption('C');
  await page.getByTestId('execution-outcome-select').selectOption('succeeded');
  await page.getByTestId('evidence-ref').fill('e2e-provider-evidence');
  await page.getByTestId('verification-reason').fill('E2E 证据支持执行成功但用量不可得');
  await page.getByTestId('submit-verification').click();
  await expect(page.getByTestId('verification-result')).toContainText('succeeded');
  await expect(page.getByTestId('verification-result')).toContainText('unavailable');
  await expect(page.getByTestId('verification-result')).toContainText('不写入实际用量');
  await expect(page.getByTestId('verification-result')).toContainText('不释放预留');

  await page.screenshot({ path: '../docs/evidence/m1/T032-e2e-main-flow.png', fullPage: true });
});
