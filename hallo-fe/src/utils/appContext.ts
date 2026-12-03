import type { AppContext } from 'vue'

// 命令式挂载（mountAppComponent）与全局 toast 在 setup 外都需要 appContext，
// 统一在 main.ts 启动时注入一次。
let cachedAppContext: AppContext | null = null

export function initAppContext(context: AppContext) {
  cachedAppContext = context
}

export function getAppContext(): AppContext {
  if (!cachedAppContext) {
    throw new Error('appContext 未初始化：请在 main.ts 调用 initAppContext')
  }
  return cachedAppContext
}
