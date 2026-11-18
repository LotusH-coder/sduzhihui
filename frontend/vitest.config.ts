import { defineConfig } from 'vitest/config'

// 独立于 vite.config.ts，避免在单元测试中加载 uni-app 插件
export default defineConfig({
  test: {
    environment: 'node',
    include: ['src/**/*.spec.ts'],
  },
})
