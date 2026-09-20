import path from 'node:path'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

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
    // 开发期把 /api 代理到后端，这样浏览器看到的是同源请求，
    // 不需要在后端开 CORS，也不会把跨域配置带进生产。
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
