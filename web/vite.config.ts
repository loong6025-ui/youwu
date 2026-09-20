import path from 'node:path'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

/**
 * 开发期把 /api 代理到后端，浏览器看到的是同源请求，
 * 因此后端不需要开 CORS，也不会把跨域配置带进生产。
 *
 * server 与 preview 必须共用同一份配置：
 * Vite 的代理【只在 dev server 生效】，preview 需要单独配置，
 * 否则 `npm run preview` 出来的页面里所有接口都会 404。
 */
const API_PROXY = {
  '/api': {
    target: 'http://localhost:8080',
    changeOrigin: true,
  },
}

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: {
      // 用 import.meta.dirname 而非 __dirname：
      // Vite 未来默认的原生配置加载器不支持 CommonJS 的 __dirname
      '@': path.resolve(import.meta.dirname, './src'),
    },
  },
  server: {
    port: 5173,
    proxy: API_PROXY,
  },
  preview: {
    port: 4173,
    proxy: API_PROXY,
  },
})
