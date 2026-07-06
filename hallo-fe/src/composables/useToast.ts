import { createVNode, getCurrentInstance, render, type AppContext } from 'vue'
import Toast from '@/components/ToastComponent.vue'

// 轻量级消息提示
//非阻断式：不会打断用户当前操作。
let seed = 0
const instances = new Map<string, HTMLElement>()
function createToast(
  appContext: AppContext,
  message: string = '',
  type: 'success' | 'error' | 'info' | 'loading'
) {
  const appRoot = document.getElementById('app')!
  const container = document.createElement('div')
  appRoot.appendChild(container)

  const id = `toast_${seed++}`

  const vnode = createVNode(Toast, {
    id,
    message,
    type,
    onClose: (id: string) => {
      const el = instances.get(id)
      if (el) {
        render(null, el)
        appRoot.removeChild(el)
        instances.delete(id)
      }
    },
  })

  vnode.appContext = appContext
  render(vnode, container)
  instances.set(id, container)

  if (type === 'loading') {
    return {
      close: () => {
        const el = instances.get(id)
        if (el) {
          render(null, el)
          appRoot.removeChild(el)
          instances.delete(id)
        }
      },
    }
  }
}

export function useToast() {
  const instance = getCurrentInstance()
  if (!instance) {
    throw new Error('当前组件获取失败！')
  }

  const appContext = instance.appContext

  return {
    success: (msg: string) => createToast(appContext, msg, 'success'),
    error: (msg: string) => createToast(appContext, msg, 'error'),
    info: (msg: string) => createToast(appContext, msg, 'info'),
    loading: (msg: string) => createToast(appContext, msg, 'loading'),
  }
}
