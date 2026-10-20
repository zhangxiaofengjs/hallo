<template>
  <!-- 群公告横幅 -->
  <AnnouncementBanner
    :items="displayUnreadAnnouncements"
    :total-count="unreadAnnouncements.length"
    @view="handleViewAnnouncement"
    @list="openAnnouncementListDialog(true)"
  />
  <!-- 单条公告查看对话框 -->
  <AnnouncementDetailDialog
    v-model="showAnnouncementDetailDialog"
    :item="selectedAnnouncement"
    @update="handleUpdateAnnouncement"
    @delete="handleDeleteAnnouncement"
    @pin="handleTogglePin"
  />
  <!-- 公告列表对话框 -->
  <AnnouncementListDialog
    v-model="showAnnouncementListDialog"
    :items="announcements"
    :show-unread-only="listShowUnreadOnly"
    @create-click="handleCreateClick"
    @update="handleUpdateAnnouncement"
    @delete="handleDeleteAnnouncement"
    @pin="handleTogglePin"
    @read="handleReadAnnouncement"
    @read-all="handleReadAll"
    @read-status="handleShowReadStatus"
    @view="handleViewAnnouncement"
    @close="handleCloseAnnouncementListDialog"
  />
  <!-- 新建公告弹窗 -->
  <input-dialog
    v-model="showCreateDialog"
    title="新建群公告"
    placeholder="请输入公告内容..."
    :rows="10"
    confirm-text="发布"
    :loading="creatingAnnouncement"
    @confirm="handleCreateAnnouncement"
  />
  <!-- 已读状态明细弹窗 -->
  <AnnouncementReadStatusDialog
    v-model="showReadStatusDialog"
    :group-uid="groupUid || ''"
    :announcement-id="readStatusAnnouncementId"
  />
</template>

<script lang="ts" setup>
  import InputDialog from '@/components/InputDialog.vue'
  import { useToast } from '@/composables/useToast'
  import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
  import announcementService from '@/services/announcementService'
  import type { Announcement } from '@/types/announcement'
  import AnnouncementBanner from '@/views/chat/components/group/GroupFeature/AnnouncementCenter/AnnouncementBanner.vue'
  import AnnouncementDetailDialog from '@/views/chat/components/group/GroupFeature/AnnouncementCenter/AnnouncementDetailDialog.vue'
  import AnnouncementListDialog from '@/views/chat/components/group/GroupFeature/AnnouncementCenter/AnnouncementListDialog.vue'
  import AnnouncementReadStatusDialog from '@/views/chat/components/group/GroupFeature/AnnouncementCenter/AnnouncementReadStatusDialog.vue'
  import { computed, ref, watch } from 'vue'

  const props = defineProps<{
    groupUid: string | undefined
  }>()

  const toast = useToast()
  const showError = toast.errorFn('群公告操作失败')

  // ===== 公告功能逻辑（原 useAnnouncements，唯一消费者即本组件，已并入）=====

  const showAnnouncementListDialog = ref(false)
  const listShowUnreadOnly = ref(false)
  const showAnnouncementDetailDialog = ref(false)
  const selectedAnnouncement = ref<Announcement | null>(null)
  const unreadAnnouncements = ref<Announcement[]>([])
  // 横幅最多显示3条
  const displayUnreadAnnouncements = computed(() => unreadAnnouncements.value.slice(0, 3))
  const announcements = ref<Announcement[]>([])
  const showCreateDialog = ref(false)
  const creatingAnnouncement = ref(false)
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
    const uid = props.groupUid
    if (!uid) return
    try {
      unreadAnnouncements.value = await announcementService.getUnreadAnnouncements(uid)
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 加载全部公告列表
   * @returns
   */
  async function loadAllAnnouncements() {
    const uid = props.groupUid
    if (!uid) return
    try {
      announcements.value = await announcementService.getAnnouncements(uid)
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
    const uid = props.groupUid
    if (!uid) return
    const found =
      unreadAnnouncements.value.find((a) => a.id === id) ||
      announcements.value.find((a) => a.id === id)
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
    const uid = props.groupUid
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
        unreadAnnouncements.value = more
      }
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 打开群公告列表对话框
   * @param unreadOnly 是否只显示未读公告
   */
  async function openAnnouncementListDialog(unreadOnly = false) {
    listShowUnreadOnly.value = unreadOnly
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
    const uid = props.groupUid
    if (!uid) return
    try {
      await announcementService.markAllAnnouncementsAsRead(uid)
      await refreshAnnouncements()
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
    const uid = props.groupUid
    if (!uid) return
    creatingAnnouncement.value = true
    try {
      await announcementService.createAnnouncement(uid, content)
      await refreshAnnouncements()
      showCreateDialog.value = false
    } catch (error: any) {
      showError(error)
    } finally {
      creatingAnnouncement.value = false
    }
  }

  /**
   * 更新公告
   * @param id
   * @param content
   * @returns
   */
  async function handleUpdateAnnouncement(id: number, content: string) {
    const uid = props.groupUid
    if (!uid) return
    try {
      await announcementService.updateAnnouncement(uid, id, content)
      await refreshAnnouncements()
      // 如果当前详情弹窗展示的是被编辑的公告，同步刷新
      syncSelectedAnnouncement(id)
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
    const uid = props.groupUid
    if (!uid) return
    try {
      await announcementService.deleteAnnouncement(uid, id)
      await refreshAnnouncements()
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
    const uid = props.groupUid
    if (!uid) return
    try {
      await announcementService.togglePinAnnouncement(uid, id)
      await refreshAnnouncements()
      syncSelectedAnnouncement(id)
    } catch (error: any) {
      showError(error)
    }
  }

  /**
   * 重新拉取公告列表与未读横幅（CRUD 与公告事件的统一刷新入口）
   */
  async function refreshAnnouncements() {
    await loadAllAnnouncements()
    await loadUnreadAnnouncements()
  }

  /**
   * 详情弹窗正展示指定公告时，用最新列表数据同步其内容
   */
  function syncSelectedAnnouncement(id: number) {
    const refreshed = announcements.value.find((a) => a.id === id)
    if (refreshed) {
      selectedAnnouncement.value = { ...refreshed }
    }
  }

  /**
   * 处理当前群的公告 WebSocket 事件：刷新横幅/列表、同步详情弹窗、关闭被删公告详情
   */
  async function handleAnnouncementEvent(event: any) {
    switch (event.eventType) {
      case UserEventTypeEnum.ANNOUNCEMENT_CREATED:
        // 刷新横幅/列表
        refreshAnnouncements()
        break
      case UserEventTypeEnum.ANNOUNCEMENT_UPDATED:
      case UserEventTypeEnum.ANNOUNCEMENT_PINNED:
        // 先刷新横幅/列表
        await refreshAnnouncements()
        // 再将新数据同步到详情
        syncSelectedAnnouncement(event.announcementId)
        break
      case UserEventTypeEnum.ANNOUNCEMENT_DELETED:
        // 刷新横幅/列表
        refreshAnnouncements()
        // 判断当前详情弹窗展示的是不是被删除的那条公告
        if (selectedAnnouncement.value?.id === event.announcementId) {
          selectedAnnouncement.value = null
          showAnnouncementDetailDialog.value = false
        }
        break
      case UserEventTypeEnum.ANNOUNCEMENT_READ: {
        // 群成员已读某公告 → 仅更新该公告已读人数，无需整表重拉
        const target = announcements.value.find((a) => a.id === event.announcementId)
        if (target) {
          if (typeof event.readCount === 'number') target.readCount = event.readCount
          if (typeof event.userCount === 'number') target.userCount = event.userCount
        }
        break
      }
    }
  }

  // 详情弹窗关闭时 → 自动标记已读
  watch(showAnnouncementDetailDialog, (newVal) => {
    if (!newVal && selectedAnnouncement.value) {
      handleReadAnnouncement(selectedAnnouncement.value.id)
    }
  })

  // 供父级（ChatPanelView）在脚本侧驱动：切换会话加载未读横幅 / 处理公告 WebSocket 事件 /
  // 点击公告消息卡片查看详情 / 头部"群公告"按钮打开列表
  defineExpose({
    loadUnread: loadUnreadAnnouncements,
    handleEvent: handleAnnouncementEvent,
    view: handleViewAnnouncement,
    openList: openAnnouncementListDialog,
  })
</script>
