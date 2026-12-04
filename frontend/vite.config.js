import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import vueDevTools from 'vite-plugin-vue-devtools'

// 技术方案 §1.4 / §2.2：
// - 开发：npm run dev 起 5173，/api 代理到 8080（同源，无 CORS）
// - 交付：npm run build 产物写入 ../src/main/resources/static，由 8080 单端口托管
// - outDir 指向工程外，Vite 默认**不会**清空，必须显式 emptyOutDir: true（§1.4、质检官 L6）
export default defineConfig({
  plugins: [
    vue(),
    vueDevTools(),
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
    },
  },
  build: {
    outDir: '../src/main/resources/static',
    emptyOutDir: true,
  },
})
