import Toast from '@/components/ToastComponent.vue'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { createVNode, getCurrentInstance, render, type AppContext } from 'vue'

// 轻量级消息提示（非阻断，顶部 snackbar）
let seed = 0
const instances = new Map<string, { el: HTMLElement; type: ToastType }>()
let cachedAppContext: AppContext | null = null

export type ToastType = 'success' | 'error' | 'info' | 'warning' | 'loading'

export interface ToastHandle {
  close: () => void
}

function destroyToast(id: string) {
  const inst = instances.get(id)
  if (!inst) return
  render(null, inst.el)
  inst.el.remove()
  instances.delete(id)
}

/** 关闭全部已有 Toast，保证同时只显示一条 */
function clearAllToasts() {
  for (const id of [...instances.keys()]) {
    destroyToast(id)
  }
}

function createToast(
  appContext: AppContext,
  message: string = '',
  type: ToastType,
  duration?: number
): ToastHandle | void {
  if (type === 'error' && useLoginUserStore().isLoggingOut) return
  const appRoot = document.getElementById('app')
  if (!appRoot) {
    console.error('未找到 #app，无法显示 Toast')
    return
  }

  // 全局同时只保留一条，新的替换旧的
  clearAllToasts()

  const container = document.createElement('div')
  appRoot.appendChild(container)

  const id = `toast_${seed++}`

  const vnode = createVNode(Toast, {
    id,
    message,
    type,
    duration,
    onClose: (toastId: string) => destroyToast(toastId),
  })
  vnode.appContext = appContext
  render(vnode, container)
  instances.set(id, { el: container, type })

  if (type === 'loading') {
    return {
      close: () => destroyToast(id),
    }
  }
}

function toastApi(appContext: AppContext) {
  const extractMessage = (error: any): string => {
    if (error instanceof Error) return error.message
    if (typeof error === 'string') return error
    return String(error)
  }

  return {
    success: (msg: string, duration?: number) => createToast(appContext, msg, 'success', duration),
    error: (msg: string, duration?: number) => createToast(appContext, msg, 'error', duration),
    info: (msg: string, duration?: number) => createToast(appContext, msg, 'info', duration),
    warning: (msg: string, duration?: number) => createToast(appContext, msg, 'warning', duration),
    loading: (msg: string = '加载中...') => createToast(appContext, msg, 'loading') as ToastHandle,
    errorFn: (defaultMsg: string) => (error: any) =>
      createToast(appContext, `${defaultMsg}: ${extractMessage(error)}`, 'error'),
  }
}

/** 组件 setup 内使用 */
export function useToast() {
  const instance = getCurrentInstance()
  if (!instance) {
    throw new Error('useToast 必须在 setup 中调用')
  }

  const appContext = instance.appContext
  if (!cachedAppContext) {
    cachedAppContext = appContext
  }

  return toastApi(appContext)
}

/** 在 main.ts 中调用，注入 appContext 供全局使用 */
export function initGlobalToast(appContext: AppContext) {
  cachedAppContext = appContext
}

/** 非组件代码（logUtil 等）可直接使用 */
export const globalToast = {
  success: (msg: string, duration?: number) => {
    if (!cachedAppContext) return console.warn('globalToast: appContext 未初始化')
    createToast(cachedAppContext, msg, 'success', duration)
  },
  error: (msg: string, duration?: number) => {
    if (!cachedAppContext) return console.warn('globalToast: appContext 未初始化')
    createToast(cachedAppContext, msg, 'error', duration)
  },
  info: (msg: string, duration?: number) => {
    if (!cachedAppContext) return console.warn('globalToast: appContext 未初始化')
    createToast(cachedAppContext, msg, 'info', duration)
  },
  warning: (msg: string, duration?: number) => {
    if (!cachedAppContext) return console.warn('globalToast: appContext 未初始化')
    createToast(cachedAppContext, msg, 'warning', duration)
  },
}
