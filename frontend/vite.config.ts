import { fileURLToPath, URL } from 'node:url'
import vue from '@vitejs/plugin-vue'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue(), tailwindcss()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    host: true,
    port: 5174,
    // 允许内网穿透域名访问（Vite 默认只接受本机 Host）
    allowedHosts: ['longer.zicp.fun','127.0.0.1','192.16.4.30'],
    // 开发期将 /api 代理到后端（后端已在 application.yaml 配置 context-path: /api）
    // 注意：dev 环境后端端口为 18081（见 application-dev.yaml）
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:18081',
        changeOrigin: true,
      },
    },
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
    chunkSizeWarningLimit: 1500,
  },
})
