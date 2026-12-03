import { getAppContext } from '@/utils/appContext'
import { createVNode, render, type Component } from 'vue'

/**
 * 把组件命令式挂到 #app 下的临时容器，返回销毁函数。
 * 只负责挂载与销毁；弹窗的开关、返回值、防重入由调用方决定。
 * appContext 来自 main.ts 的统一注入（setup 内外都可调用）。
 *
 * 注意：调用方通常挂载时就传入 `modelValue: true`。子组件若用
 * `watch(() => props.modelValue)` 同步内部 visible，必须加 `{ immediate: true }`，
 * 否则初始 true 不会触发回调，弹窗永远不显示。
 */
export function mountAppComponent(
  component: Component,
  props: Record<string, unknown>
): () => void {
  const appRoot = document.getElementById('app')
  if (!appRoot) throw new Error('未找到 #app，无法挂载组件')

  const container = document.createElement('div')
  appRoot.appendChild(container)

  const vnode = createVNode(component, props)
  vnode.appContext = getAppContext()
  render(vnode, container)

  return () => {
    render(null, container)
    container.remove()
  }
}
