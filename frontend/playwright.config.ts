import { defineConfig } from '@playwright/test';

/**
 * M1 主链路 E2E 配置（T032）。
 * 运行前置：真实后端服务 http://127.0.0.1:8080（真实 MySQL）与前端开发服务 http://127.0.0.1:5173。
 * 默认使用本机已安装 Chrome（channel: 'chrome'），不额外下载浏览器二进制。
 */
export default defineConfig({
  testDir: './tests/e2e',
  timeout: 90_000,
  expect: { timeout: 15_000 },
  fullyParallel: false,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: 'http://127.0.0.1:5173',
    channel: 'chrome',
    headless: true,
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure'
  }
});
