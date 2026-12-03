import { mountAppComponent } from '@/utils/mountAppComponent'
import { useCheckinStore } from '@/views/chat/features/checkin/checkinStore'
import CheckinDetailDialog from '@/views/chat/features/checkin/CheckinDetailDialog.vue'
import CheckinHistoryDialog from '@/views/chat/features/checkin/CheckinHistoryDialog.vue'
import CheckinListDialog from '@/views/chat/features/checkin/CheckinListDialog.vue'

// 三个签到弹窗各自单例：重复打开时复用，关闭时销毁
let historyDestroy: (() => void) | null = null
let listDestroy: (() => void) | null = null
let detailDestroy: (() => void) | null = null

/** 打开签到历史（打开时拉第一页） */
export function openCheckinHistoryDialog() {
  if (historyDestroy) return
  useCheckinStore().loadHistory()
  historyDestroy = mountAppComponent(CheckinHistoryDialog, {
    modelValue: true,
    onView: openCheckinDetailDialog,
    'onUpdate:modelValue': (visible: boolean) => {
      if (!visible) closeHistory()
    },
  })
}

/** 打开进行中签到列表 */
export function openCheckinListDialog() {
  if (listDestroy) return
  listDestroy = mountAppComponent(CheckinListDialog, {
    modelValue: true,
    onView: openCheckinDetailDialog,
    'onUpdate:modelValue': (visible: boolean) => {
      if (!visible) closeList()
    },
  })
}

/** 打开签到详情（可重复调用；旧实例先关闭） */
export function openCheckinDetailDialog(checkinId: number) {
  if (!checkinId) return
  closeCheckinDetailDialog()
  useCheckinStore().openDetailById(checkinId)
  detailDestroy = mountAppComponent(CheckinDetailDialog, {
    modelValue: true,
    'onUpdate:modelValue': (visible: boolean) => {
      if (!visible) closeCheckinDetailDialog()
    },
  })
}

/** 离开群聊时统一关闭（弹窗是全局实例，不在特性组件树内） */
export function closeCheckinDialogs() {
  closeHistory()
  closeList()
  closeCheckinDetailDialog()
}

function closeHistory() {
  historyDestroy?.()
  historyDestroy = null
}

function closeList() {
  listDestroy?.()
  listDestroy = null
}

function closeCheckinDetailDialog() {
  detailDestroy?.()
  detailDestroy = null
  useCheckinStore().clearDetail()
}
