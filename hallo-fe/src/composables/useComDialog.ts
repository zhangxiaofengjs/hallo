import ComDialog from '@/components/ComDialog.vue'
import { mountAppComponent } from '@/utils/mountAppComponent'

//阻断式操作：显示时通常会遮罩背景，阻止其他交互。
//通常带有“确认”和“取消”两个按钮。
//回调机制支持 Promise 或事件绑定。
//确认/取消类弹窗
export function useComDialog() {
  /** 命令式渲染一个 ComDialog 弹窗（挂到 #app，确认/取消后销毁） */
  function renderDialog(options: {
    title: string
    text: string
    buttons?: ('Yes' | 'No' | 'Copy')[]
    onConfirm?: () => void
    onCancel?: () => void
  }) {
    let destroy: (() => void) | null = null
    destroy = mountAppComponent(ComDialog, {
      title: options.title,
      text: options.text,
      buttons: options.buttons,
      onConfirm: () => {
        options.onConfirm?.()
        destroy?.()
      },
      onCancel: () => {
        options.onCancel?.()
        destroy?.()
      },
    })
  }

  return {
    /** 确认/取消弹窗 */
    showYesNo({
      title = '提示',
      text,
      onConfirm,
      onCancel,
    }: {
      title?: string
      text: string
      onConfirm: () => void
      onCancel?: () => void
    }) {
      renderDialog({ title, text, onConfirm, onCancel })
    },

    /** 仅确认弹窗（无取消按钮），正文 text 同时作为可复制内容 */
    showOK({
      title = '提示',
      text,
      onConfirm,
    }: {
      title?: string
      text: string
      onConfirm?: () => void
    }) {
      renderDialog({ title, text, buttons: ['Yes', 'Copy'], onConfirm })
    },
  }
}
