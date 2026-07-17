import { ref, watch } from 'vue'
import type { Announcement } from '@/types/announcement'
import groupService from '@/services/groupService'

interface UseGroupAnnouncementsOptions {
  groupUid: () => string | undefined
  showError: (error: any) => void
}

export function useAnnouncements(options: UseGroupAnnouncementsOptions) {
  const { groupUid, showError } = options

  const showAnnouncementListDialog = ref(false)
  const showAnnouncementDetailDialog = ref(false)
  const selectedAnnouncement = ref<Announcement | null>(null)
  const unreadAnnouncements = ref<Announcement[]>([])
  const announcements = ref<Announcement[]>([])
  const showCreateDialog = ref(false)
  const showReadStatusDialog = ref(false)
  const readStatusAnnouncementId = ref(0)

  /**
   * 打开已读状态明细弹窗
   * @param id
   */
  function handleShowReadStatus(id: number) {
    readStatusAnnouncementId.value = id
    showReadStatusDialog.value = true
  }

  /**
   * 加载未读公告列表（横幅用，最多3条）
   * @returns
   */
  async function loadUnreadAnnouncements() {
    const uid = groupUid()
    if (!uid) return
    try {
      unreadAnnouncements.value = await groupService.getUnreadAnnouncements(uid)
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 加载全部公告列表
   * @returns
   */
  async function loadAllAnnouncements() {
    const uid = groupUid()
    if (!uid) return
    try {
      announcements.value = await groupService.getAnnouncements(uid)
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 横幅点击查看公告详情
   * @param id
   * @returns
   */
  async function handleViewAnnouncement(id: number) {
    const uid = groupUid()
    if (!uid) return
    const found = unreadAnnouncements.value.find((a) => a.id === id) || announcements.value.find((a) => a.id === id)
    if (found) {
      selectedAnnouncement.value = found
    } else {
      try {
        await loadAllAnnouncements()
        selectedAnnouncement.value = announcements.value.find((a) => a.id === id) || null
      } catch (error: any) {
        showError(error)
        return
      }
    }
    showAnnouncementDetailDialog.value = true
  }

  /**
   * 标记单条公告已读
   * @param id
   * @returns
   */
  async function handleReadAnnouncement(id: number) {
    const uid = groupUid()
    if (!uid) return
    try {
      await groupService.markAnnouncementAsRead(uid, id)
      unreadAnnouncements.value = unreadAnnouncements.value.filter((a) => a.id !== id)
      announcements.value = announcements.value.map((a) => (a.id === id ? { ...a, read: 1 } : a))
      // 横幅未读数不足时补充
      if (unreadAnnouncements.value.length < 3) {
        const more = await groupService.getUnreadAnnouncements(uid)
        unreadAnnouncements.value = more
      }
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 打开群公告列表对话框
   */
  async function openAnnouncementListDialog() {
    await loadAllAnnouncements()
    showAnnouncementListDialog.value = true
  }

  /**
   * 关闭公告列表对话框 → 刷新横幅未读数
   */
  async function handleCloseAnnouncementListDialog() {
    await loadUnreadAnnouncements()
  }

  /**
   * 全部标记已读
   * @returns
   */
  async function handleReadAll() {
    const uid = groupUid()
    if (!uid) return
    try {
      await groupService.markAllAnnouncementsAsRead(uid)
      await loadAllAnnouncements()
      await loadUnreadAnnouncements()
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 点击新建按钮 → 打开创建弹窗
   */
  function handleCreateClick() {
    showCreateDialog.value = true
  }

  /**
   * 新建公告
   * @param content
   * @returns
   */
  async function handleCreateAnnouncement(content: string) {
    const uid = groupUid()
    if (!uid) return
    try {
      await groupService.createAnnouncement(uid, content)
      await loadAllAnnouncements()
      await loadUnreadAnnouncements()
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 更新公告
   * @param id
   * @param content
   * @returns
   */
  async function handleUpdateAnnouncement(id: number, content: string) {
    const uid = groupUid()
    if (!uid) return
    try {
      await groupService.updateAnnouncement(uid, id, content)
      await loadAllAnnouncements()
      await loadUnreadAnnouncements()
      // 如果当前详情弹窗展示的是被编辑的公告，同步刷新
      if (selectedAnnouncement.value?.id === id) {
        const refreshed = announcements.value.find((a) => a.id === id)
        if (refreshed) {
          selectedAnnouncement.value = { ...refreshed }
        }
      }
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 删除公告
   * @param id
   * @returns
   */
  async function handleDeleteAnnouncement(id: number) {
    const uid = groupUid()
    if (!uid) return
    try {
      await groupService.deleteAnnouncement(uid, id)
      await loadAllAnnouncements()
      await loadUnreadAnnouncements()
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 置顶/取消置顶
   * @param id
   * @returns
   */
  async function handleTogglePin(id: number) {
    const uid = groupUid()
    if (!uid) return
    try {
      await groupService.togglePinAnnouncement(uid, id)
      await loadAllAnnouncements()
      await loadUnreadAnnouncements()
      if (selectedAnnouncement.value?.id === id) {
        const refreshed = announcements.value.find((a) => a.id === id)
        if (refreshed) {
          selectedAnnouncement.value = { ...refreshed }
        }
      }
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 详情弹窗关闭时 → 自动标记已读
   */
  watch(showAnnouncementDetailDialog, (newVal) => {
    if (!newVal && selectedAnnouncement.value) {
      handleReadAnnouncement(selectedAnnouncement.value.id)
    }
  })

  return {
    showAnnouncementListDialog,
    showAnnouncementDetailDialog,
    selectedAnnouncement,
    unreadAnnouncements,
    announcements,
    showCreateDialog,
    showReadStatusDialog,
    readStatusAnnouncementId,

    handleShowReadStatus,
    loadUnreadAnnouncements,
    handleViewAnnouncement,
    handleReadAnnouncement,
    openAnnouncementListDialog,
    handleCloseAnnouncementListDialog,
    handleReadAll,
    handleCreateClick,
    handleCreateAnnouncement,
    handleUpdateAnnouncement,
    handleDeleteAnnouncement,
    handleTogglePin,
  }
}
