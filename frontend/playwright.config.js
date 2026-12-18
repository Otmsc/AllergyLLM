import { defineConfig } from '@playwright/test'

// DEC-067 T5：E2E 全部跑隔离测试栈（vite 5174 → 后端 8082 → MySQL 3307）。
// MySQL 与后端由 scripts/teststack/teststack.ps1 先行启动；此处仅自动起/复用 vite。
// channel: 'chrome' 复用本机 Chrome，零浏览器下载（DEC-054 先例）。
export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 120_000,
  expect: { timeout: 15_000 },
  use: {
    baseURL: 'http://127.0.0.1:5174',
    channel: 'chrome',
    headless: true,
    actionTimeout: 15_000,
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure'
  },
  reporter: [['list'], ['html', { open: 'never' }]],
  webServer: {
    command: 'node node_modules/vite/bin/vite.js --port 5174 --strictPort',
    url: 'http://127.0.0.1:5174',
    reuseExistingServer: true,
    timeout: 60_000,
    env: { VITE_API_TARGET: process.env.E2E_API_TARGET || 'http://127.0.0.1:8082' }
  }
})
