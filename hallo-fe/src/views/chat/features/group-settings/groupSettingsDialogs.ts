import { mountAppComponent } from '@/utils/mountAppComponent'
import GroupSettingsDialog from '@/views/chat/features/group-settings/GroupSettingsDialog.vue'

// 群设置弹窗单例：打开时挂载，关闭时销毁
let destroy: (() => void) | null = null

/** 打开群设置弹窗：弹窗直接读写名录 */
export function openGroupSettingsDialog(groupUid: string) {
  if (destroy) return
  destroy = mountAppComponent(GroupSettingsDialog, {
    modelValue: true,
    groupUid,
    'onUpdate:modelValue': (visible: boolean) => {
      if (!visible) closeGroupSettingsDialog()
    },
  })
}

/** 关闭群设置弹窗（离开群聊时兜底） */
export function closeGroupSettingsDialog() {
  destroy?.()
  destroy = null
}
