import { defineConfig } from '@playwright/test'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('../..', import.meta.url))
export default defineConfig({
  testDir: './tests',
  testMatch: '**/*.pw.mjs',
  timeout: 45000,
  workers: 1,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: 'http://127.0.0.1:9327',
    viewport: { width: 393, height: 851 },
    isMobile: true,
    hasTouch: true,
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
    launchOptions: process.env.ODDLY_CHROME ? { executablePath: process.env.ODDLY_CHROME, args: ['--no-sandbox'] } : {},
  },
  webServer: [
    { command: 'node android/tools/server.mjs', cwd: root, port: 9327, reuseExistingServer: false },
    { command: 'node scripts/mock-image-api.mjs', cwd: root, port: 9328, env: { MOCK_IMAGE_API_PORT: '9328' }, reuseExistingServer: false },
  ],
})
