import { globalToast } from '@/composables/useToast'
import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import announcementService from '@/services/announcementService'
import type { WsEvent } from '@/services/webSocketClient'
import type { Announcement } from '@/types/announcement'
import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

/** 公告领域 WS 事件载荷 */
export interface AnnouncementWsEvent extends WsEvent {
  announcementId?: number
  oldMessageId?: number
  readCount?: number
  userCount?: number
}

/**
 * 群公告状态：未读横幅、全部列表、当前查看的公告、列表过滤。
 * 横幅组件、头部入口、命令式弹窗、消息卡片共用这一份状态。
 */
export const useAnnouncementStore = defineStore('announcement', () => {
  const groupUid = ref<string | undefined>()

  const unreadAnnouncements = ref<Announcement[]>([])
  const announcements = ref<Announcement[]>([])
  const selectedAnnouncement = ref<Announcement | null>(null)
  // 列表弹窗：只看未读
  const listUnreadOnly = ref(false)

  // 请求世代：切群/重置时自增，迟到的响应按世代丢弃
  let requestEpoch = 0

  // 横幅最多展示 3 条未读
  const displayUnreadAnnouncements = computed(() => unreadAnnouncements.value.slice(0, 3))
  const unreadCount = computed(() => unreadAnnouncements.value.length)

  const showError = (error: unknown) => {
    const message = error instanceof Error ? error.message : String(error)
    globalToast.error(`群公告操作失败: ${message}`)
  }

  function reset() {
    requestEpoch++
    groupUid.value = undefined
    unreadAnnouncements.value = []
    announcements.value = []
    selectedAnnouncement.value = null
    listUnreadOnly.value = false
  }

  function setGroup(uid?: string) {
    if (!uid) {
      reset()
      return
    }
    requestEpoch++
    groupUid.value = uid
    unreadAnnouncements.value = []
    announcements.value = []
    selectedAnnouncement.value = null
    listUnreadOnly.value = false
    loadUnread()
  }

  async function loadUnread() {
    const uid = groupUid.value
    if (!uid) return
    const epoch = requestEpoch
    try {
      const items = await announcementService.getUnreadAnnouncements(uid)
      if (epoch !== requestEpoch || groupUid.value !== uid) return
      unreadAnnouncements.value = items
    } catch (error) {
      if (epoch !== requestEpoch) return
      showError(error)
    }
  }

  async function loadAll() {
    const uid = groupUid.value
    if (!uid) return
    const epoch = requestEpoch
    try {
      const items = await announcementService.getAnnouncements(uid)
      if (epoch !== requestEpoch || groupUid.value !== uid) return
      announcements.value = items
    } catch (error) {
      if (epoch !== requestEpoch) return
      showError(error)
    }
  }

  async function refresh() {
    await Promise.all([loadAll(), loadUnread()])
  }

  /** 打开详情前准备数据：优先在已有列表里找，找不到再拉全量 */
  async function prepareSelected(id: number): Promise<boolean> {
    const found =
      unreadAnnouncements.value.find((a) => a.id === id) ||
      announcements.value.find((a) => a.id === id)
    if (found) {
      selectedAnnouncement.value = found
      return true
    }
    await loadAll()
    const refreshed = announcements.value.find((a) => a.id === id) ?? null
    selectedAnnouncement.value = refreshed
    return !!refreshed
  }

  /** 详情关窗：清空当前公告（查看过则标记已读） */
  function closeDetail() {
    const id = selectedAnnouncement.value?.id
    if (id) markRead(id)
    selectedAnnouncement.value = null
  }

  async function markRead(id: number) {
    const uid = groupUid.value
    if (!uid) return
    try {
      await announcementService.markAnnouncementAsRead(uid, id)
      unreadAnnouncements.value = unreadAnnouncements.value.filter((a) => a.id !== id)
      announcements.value = announcements.value.map((a) => {
        if (a.id !== id || a.read === 1) return a
        return { ...a, read: 1, readCount: Math.min(a.readCount + 1, a.userCount) }
      })
      // 横幅未读数不足时补充
      if (unreadAnnouncements.value.length < 3) {
        const more = await announcementService.getUnreadAnnouncements(uid)
        if (groupUid.value === uid) unreadAnnouncements.value = more
      }
    } catch (error) {
      showError(error)
    }
  }

  async function markAllRead() {
    const uid = groupUid.value
    if (!uid) return
    try {
      await announcementService.markAllAnnouncementsAsRead(uid)
      await refresh()
    } catch (error) {
      showError(error)
    }
  }

  async function create(content: string) {
    const uid = groupUid.value
    if (!uid) return
    try {
      await announcementService.createAnnouncement(uid, content)
      await refresh()
    } catch (error) {
      showError(error)
    }
  }

  async function update(id: number, content: string) {
    const uid = groupUid.value
    if (!uid) return
    try {
      await announcementService.updateAnnouncement(uid, id, content)
      await refresh()
      syncSelected(id)
    } catch (error) {
      showError(error)
    }
  }

  async function remove(id: number) {
    const uid = groupUid.value
    if (!uid) return
    try {
      await announcementService.deleteAnnouncement(uid, id)
      await refresh()
      if (selectedAnnouncement.value?.id === id) selectedAnnouncement.value = null
    } catch (error) {
      showError(error)
    }
  }

  async function togglePin(id: number) {
    const uid = groupUid.value
    if (!uid) return
    try {
      await announcementService.togglePinAnnouncement(uid, id)
      await refresh()
      syncSelected(id)
    } catch (error) {
      showError(error)
    }
  }

  /** 详情弹窗正展示指定公告时，用最新列表数据同步其内容 */
  function syncSelected(id: number) {
    const refreshed = announcements.value.find((a) => a.id === id)
    if (refreshed) selectedAnnouncement.value = { ...refreshed }
  }

  function setListUnreadOnly(value: boolean) {
    listUnreadOnly.value = value
  }

  async function handleEvent(event: AnnouncementWsEvent) {
    switch (event.eventType) {
      case UserEventTypeEnum.ANNOUNCEMENT_CREATED:
        refresh()
        break
      case UserEventTypeEnum.ANNOUNCEMENT_UPDATED:
      case UserEventTypeEnum.ANNOUNCEMENT_PINNED:
        await refresh()
        if (event.announcementId) syncSelected(event.announcementId)
        break
      case UserEventTypeEnum.ANNOUNCEMENT_DELETED:
        refresh()
        if (selectedAnnouncement.value?.id === event.announcementId) {
          selectedAnnouncement.value = null
        }
        break
      case UserEventTypeEnum.ANNOUNCEMENT_READ: {
        const target = announcements.value.find((a) => a.id === event.announcementId)
        if (target) {
          if (typeof event.readCount === 'number') target.readCount = event.readCount
          if (typeof event.userCount === 'number') target.userCount = event.userCount
        }
        break
      }
    }
  }

  return {
    groupUid,
    unreadAnnouncements,
    announcements,
    selectedAnnouncement,
    listUnreadOnly,
    displayUnreadAnnouncements,
    unreadCount,
    reset,
    setGroup,
    loadUnread,
    loadAll,
    refresh,
    prepareSelected,
    closeDetail,
    markRead,
    markAllRead,
    create,
    update,
    remove,
    togglePin,
    setListUnreadOnly,
    handleEvent,
  }
})
