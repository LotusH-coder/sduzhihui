import { defineConfig, devices } from '@playwright/test'

/**
 * 端到端测试配置：覆盖「登录 → 导入 → 确认 → 查询 → 导出」关键路径。
 * 使用本机已安装的 Edge（channel: msedge），无需下载浏览器二进制。
 * webServer 会自动拉起后端（8080）与前端 H5（5173）；已运行时直接复用。
 */
export default defineConfig({
  testDir: './e2e',
  fullyParallel: false,
  workers: 1,
  timeout: 90_000,
  expect: { timeout: 20_000 },
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: 'http://localhost:5173',
    headless: true,
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
  },
  projects: [
    { name: 'msedge', use: { ...devices['Desktop Edge'], channel: 'msedge' } },
  ],
  webServer: [
    {
      command: '.\\mvnw.cmd -q -DskipTests spring-boot:run',
      cwd: '../backend',
      port: 8080,
      timeout: 240_000,
      reuseExistingServer: true,
      stdout: 'ignore',
      stderr: 'pipe',
    },
    {
      command: 'npm run dev:h5',
      cwd: '.',
      port: 5173,
      timeout: 240_000,
      reuseExistingServer: true,
      stdout: 'ignore',
      stderr: 'pipe',
    },
  ],
})
