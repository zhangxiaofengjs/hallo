import ContactSelectDialog from '@/components/ContactSelectDialog.vue'
import type { User } from '@/types/user'
import { mountAppComponent } from '@/utils/mountAppComponent'

/** 联系人选择弹窗的用途：决定标题、确认文案与候选列表来源 */
export type ContactSelectMode = 'addFriend' | 'forward' | 'addToGroup'

export interface ContactSelectOptions {
  mode?: ContactSelectMode
  /** 永久排除的 uid */
  excludeUids?: string[]
}

/**
 * 命令式打开「联系人选择」弹窗：确认得到选中用户，取消/关闭得到 null。
 */
export function useContactSelectDialog() {
  return function selectContacts(options: ContactSelectOptions = {}): Promise<User[] | null> {
    if (!document.getElementById('app')) {
      console.error('未找到 #app，无法打开联系人选择弹窗')
      return Promise.resolve(null)
    }

    let done = false
    let destroy: (() => void) | null = null
    return new Promise<User[] | null>((resolve) => {
      // 确认时组件会连发 confirm 与 update:modelValue，只结算一次
      const finish = (result: User[] | null) => {
        if (done) return
        done = true
        resolve(result)
        destroy?.()
      }

      destroy = mountAppComponent(ContactSelectDialog, {
        modelValue: true,
        mode: options.mode ?? 'addFriend',
        excludeUids: options.excludeUids ?? [],
        onConfirm: (users: User[]) => finish(users),
        'onUpdate:modelValue': (visible: boolean) => {
          if (!visible) finish(null)
        },
      })
    })
  }
}
