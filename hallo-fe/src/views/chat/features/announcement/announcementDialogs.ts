import InputDialog from '@/components/InputDialog.vue'
import { mountAppComponent } from '@/utils/mountAppComponent'
import AnnouncementDetailDialog from '@/views/chat/features/announcement/AnnouncementDetailDialog.vue'
import AnnouncementListDialog from '@/views/chat/features/announcement/AnnouncementListDialog.vue'
import AnnouncementReadStatusDialog from '@/views/chat/features/announcement/AnnouncementReadStatusDialog.vue'
import { useAnnouncementStore } from '@/views/chat/features/announcement/announcementStore'

// 公告弹窗各自单例：重复打开时复用，关闭时销毁
let detailDestroy: (() => void) | null = null
let listDestroy: (() => void) | null = null
let createClose: (() => void) | null = null
let readStatusDestroy: (() => void) | null = null

/** 打开公告详情：先准备数据，再挂载弹窗；关闭时标记已读 */
export async function openAnnouncementDetailDialog(announcementId: number) {
  if (!announcementId) return
  const store = useAnnouncementStore()
  closeAnnouncementDetailDialog()
  const ok = await store.prepareSelected(announcementId)
  if (!ok) return
  detailDestroy = mountAppComponent(AnnouncementDetailDialog, {
    modelValue: true,
    'onUpdate:modelValue': (visible: boolean) => {
      if (!visible) {
        detailDestroy?.()
        detailDestroy = null
        store.closeDetail()
      }
    },
  })
}

/** 打开公告列表：unreadOnly 决定只看未读 */
export async function openAnnouncementListDialog(unreadOnly = false) {
  const store = useAnnouncementStore()
  store.setListUnreadOnly(unreadOnly)
  if (listDestroy) return
  await store.loadAll()
  if (listDestroy) return
  listDestroy = mountAppComponent(AnnouncementListDialog, {
    modelValue: true,
    onView: openAnnouncementDetailDialog,
    onCreate: openAnnouncementCreateDialog,
    onReadStatus: openAnnouncementReadStatusDialog,
    'onUpdate:modelValue': (visible: boolean) => {
      if (!visible) {
        listDestroy?.()
        listDestroy = null
        // 关闭列表后刷新横幅未读数
        store.loadUnread()
      }
    },
  })
}

/** 命令式新建公告：复用 InputDialog，确认后直接创建 */
export async function openAnnouncementCreateDialog() {
  if (createClose) return
  let destroy: (() => void) | null = null
  let done = false
  const content = await new Promise<string | null>((resolve) => {
    // 确认/取消只结算一次
    const finish = (value: string | null) => {
      if (done) return
      done = true
      resolve(value)
      destroy?.()
      destroy = null
      createClose = null
    }
    createClose = () => finish(null)
    destroy = mountAppComponent(InputDialog, {
      modelValue: true,
      title: '新建群公告',
      placeholder: '请输入公告内容...',
      rows: 10,
      confirmText: '发布',
      onConfirm: (value: string) => finish(value),
      'onUpdate:modelValue': (visible: boolean) => {
        if (!visible) finish(null)
      },
    })
  })

  const text = content?.trim()
  if (!text) return
  await useAnnouncementStore().create(text)
}

/** 打开已读状态明细 */
export function openAnnouncementReadStatusDialog(announcementId: number) {
  if (!announcementId) return
  closeAnnouncementReadStatusDialog()
  readStatusDestroy = mountAppComponent(AnnouncementReadStatusDialog, {
    modelValue: true,
    announcementId,
    'onUpdate:modelValue': (visible: boolean) => {
      if (!visible) {
        readStatusDestroy?.()
        readStatusDestroy = null
      }
    },
  })
}

/** 离开群聊时统一关闭（弹窗是全局实例，不在特性组件树内） */
export function closeAnnouncementDialogs() {
  closeAnnouncementDetailDialog()
  closeAnnouncementListDialog()
  createClose?.()
  closeAnnouncementReadStatusDialog()
}

function closeAnnouncementDetailDialog() {
  if (!detailDestroy) return
  detailDestroy()
  detailDestroy = null
  useAnnouncementStore().closeDetail()
}

function closeAnnouncementListDialog() {
  listDestroy?.()
  listDestroy = null
}

function closeAnnouncementReadStatusDialog() {
  readStatusDestroy?.()
  readStatusDestroy = null
}
