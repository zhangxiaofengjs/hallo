import { useToast } from '@/composables/useToast'
import checkinService from '@/services/checkinService'
import { mountAppComponent } from '@/utils/mountAppComponent'
import CheckinCreateDialog from '@/views/chat/features/checkin/CheckinCreateDialog.vue'

interface CheckinCreateData {
  title: string
  description: string
  deadline: number | null
}

/**
 * 命令式打开发起签到弹窗：确认后直接创建签到。
 * 发起结果由后端 WS 广播 CHECKIN_CREATED 回推，签到特性（checkinStore）自行刷新横幅/列表。
 */
export function useCheckinCreateDialog() {
  const toast = useToast()
  const showError = toast.errorFn('群签到操作失败')

  return async function openCreateCheckin(groupUid: string) {
    if (!groupUid) return
    if (!document.getElementById('app')) {
      console.error('未找到 #app，无法打开发起签到弹窗')
      return
    }

    let done = false
    let destroy: (() => void) | null = null
    const data = await new Promise<CheckinCreateData | null>((resolve) => {
      // 确认时组件会连发 confirm 与 update:modelValue，只结算一次
      const finish = (result: CheckinCreateData | null) => {
        if (done) return
        done = true
        resolve(result)
        destroy?.()
      }

      destroy = mountAppComponent(CheckinCreateDialog, {
        modelValue: true,
        onConfirm: (result: CheckinCreateData) => finish(result),
        'onUpdate:modelValue': (visible: boolean) => {
          if (!visible) finish(null)
        },
      })
    })

    if (!data) return
    try {
      await checkinService.createCheckin(groupUid, data)
      toast.success('签到已发起')
    } catch (error) {
      showError(error)
    }
  }
}
