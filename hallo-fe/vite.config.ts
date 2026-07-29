import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath } from 'url'
import AutoImport from 'unplugin-auto-import/vite'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  // 根据 --mode 加载对应的 .env 文件（development / production）
  const env = loadEnv(mode, process.cwd())

  const BACKEND_BASE_URL = env.VITE_BACKEND_BASE_URL || 'http://localhost:8080'
  const CONTEXT_PATH = env.VITE_CONTEXT_PATH || '/hallo'

  return {
    plugins: [
      vue(),
      // 自动导入 API
      AutoImport({
        imports: ['vue', 'vue-router', 'pinia'], // 常用库
        dts: 'auto-imports.d.ts', // 生成类型声明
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
  }
})
