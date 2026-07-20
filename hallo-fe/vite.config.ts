import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath } from 'url'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'

const BACKEND_BASE_URL = 'http://localhost:8080';
const CONTEXT_PATH = '/hallo';

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    vue(),
    // 自动导入 API
    AutoImport({
      imports: ['vue', 'vue-router', 'pinia'], // 常用库
      dts: 'auto-imports.d.ts', // 生成类型声明
    }),
    // 自动导入组件
    Components({
      dts: 'components.d.ts',
    }),
  ],

  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
      '@styles': fileURLToPath(new URL('./src/styles', import.meta.url)),
    },
  },
  server: {
    host: '0.0.0.0', // 允许外部IP访问
    proxy: {
      '/api': {
        target: `${BACKEND_BASE_URL}${CONTEXT_PATH}`,
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, '/api'),
      },
      '/hallo': {
        target: BACKEND_BASE_URL,
        changeOrigin: true,
        ws: true, // 支持 WebSocket 代理，确保远程访问时消息通信正常
      },
      '/file': {
        target: `${BACKEND_BASE_URL}${CONTEXT_PATH}`,
        changeOrigin: true,
      },
    },
  },
})
