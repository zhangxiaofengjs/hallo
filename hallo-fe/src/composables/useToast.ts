import Toast from '@/components/ToastComponent.vue'
import { useLoginUserStore } from '@/stores/loginUserStore'
import { getAppContext } from '@/utils/appContext'
import { createVNode, render } from 'vue'

// 轻量级消息提示（非阻断，顶部 snackbar）
let seed = 0
const instances = new Map<string, { el: HTMLElement; type: ToastType }>()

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

function createToast(message: string = '', type: ToastType, duration?: number): ToastHandle | void {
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
  vnode.appContext = getAppContext()
  render(vnode, container)
  instances.set(id, { el: container, type })

  if (type === 'loading') {
    return {
      close: () => destroyToast(id),
    }
  }
}

function toastApi() {
  const extractMessage = (error: any): string => {
    if (error instanceof Error) return error.message
    if (typeof error === 'string') return error
    return String(error)
  }

  return {
    success: (msg: string, duration?: number) => createToast(msg, 'success', duration),
    error: (msg: string, duration?: number) => createToast(msg, 'error', duration),
    info: (msg: string, duration?: number) => createToast(msg, 'info', duration),
    warning: (msg: string, duration?: number) => createToast(msg, 'warning', duration),
    loading: (msg: string = '加载中...') => createToast(msg, 'loading') as ToastHandle,
    errorFn: (defaultMsg: string) => (error: any) =>
      createToast(`${defaultMsg}: ${extractMessage(error)}`, 'error'),
  }
}

/** 组件内使用（setup 内外均可，appContext 由 main.ts 统一注入） */
export function useToast() {
  return toastApi()
}

/** 非组件代码（store / logUtil 等）可直接使用 */
export const globalToast = toastApi()
