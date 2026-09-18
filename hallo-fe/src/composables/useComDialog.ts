import { createVNode, render, getCurrentInstance } from 'vue'

import Dialog from '@/components/DialogComponent.vue'
//阻断式操作：显示时通常会遮罩背景，阻止其他交互。
//通常带有“确认”和“取消”两个按钮。
//回调机制支持 Promise 或事件绑定。
//确认/取消类弹窗
export function useShowYesNoDialog() {
  const instance = getCurrentInstance()
  if (!instance) {
    throw new Error('当前组件获取失败！')
  }
  const appContext = instance.appContext
  return {
    useShowYesNoDialog({
      title = '提示',
      message,
      onConfirm,
      onCancel,
      hideCancel = false,
      confirmText,
      copyText,
    }: {
      title?: string
      message: string
      onConfirm: () => void
      onCancel?: () => void
      hideCancel?: boolean
      confirmText?: string
      copyText?: string
    }) {
      const appRoot = document.getElementById('app')!
      const container = document.createElement('div')
      appRoot.appendChild(container)

      //createVNode(组件, 传给组件的 props)
      const vnode = createVNode(Dialog, {
        title,
        message,
        hideCancel,
        confirmText,
        copyText,
        onConfirm: () => {
          onConfirm()
          close()
        },
        onCancel: () => {
          onCancel?.()
          close()
        },
      })
      vnode.appContext = appContext
      // 销毁弹窗
      function close() {
        render(null, container)
        appRoot.removeChild(container)
      }
      // 把弹窗渲染到页面上
      render(vnode, container)
    },
  }
}
