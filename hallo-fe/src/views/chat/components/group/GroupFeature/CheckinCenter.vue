<template>
  <!-- 群签到横幅 -->
  <CheckinBanner
    v-if="groupUid"
    :items="displayCheckins"
    :total-count="activeCheckins.length"
    class="flex-shrink-0"
    @view="openDetail"
    @list="showListDialog = true"
  />
  <!-- 发起签到弹窗 -->
  <CheckinCreateDialog v-model="showCreateDialog" @confirm="handleCreate" />
  <!-- 签到详情弹窗 -->
  <CheckinDetailDialog
    v-model="showDetailDialog"
    :detail="detail"
    @join="handleJoin"
    @remind="handleRemind"
    @close="handleClose"
  />
  <!-- 进行中签到列表弹窗 -->
  <CheckinListDialog
    v-model="showListDialog"
    :items="displayCheckins"
    @view="openDetail"
    @join="handleJoinById"
  />
  <!-- 签到历史弹窗 -->
  <CheckinHistoryDialog
    v-model="showHistoryDialog"
    :items="historyItems"
    :has-more="historyHasMore"
    :loading="historyLoading"
    @view="openDetail"
    @load-more="loadMoreHistory"
  />
</template>

<script lang="ts" setup>
  import { useToast } from '@/composables/useToast'
  import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
  import checkinService from '@/services/checkinService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import type { Checkin, CheckinDetail } from '@/types/checkin'
  import CheckinBanner from '@/views/chat/components/group/GroupFeature/CheckinCenter/CheckinBanner.vue'
  import CheckinCreateDialog from '@/views/chat/components/group/GroupFeature/CheckinCenter/CheckinCreateDialog.vue'
  import CheckinDetailDialog from '@/views/chat/components/group/GroupFeature/CheckinCenter/CheckinDetailDialog.vue'
  import CheckinHistoryDialog from '@/views/chat/components/group/GroupFeature/CheckinCenter/CheckinHistoryDialog.vue'
  import CheckinListDialog from '@/views/chat/components/group/GroupFeature/CheckinCenter/CheckinListDialog.vue'
  import { storeToRefs } from 'pinia'
  import { computed, ref, watch } from 'vue'

  const props = defineProps<{
    groupUid: string
  }>()

  const toast = useToast()
  const showError = toast.errorFn('群签到操作失败')
  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)

  // 弹窗状态
  const showCreateDialog = ref(false)
  const showListDialog = ref(false)
  const showHistoryDialog = ref(false)
  const showDetailDialog = ref(false)
  const detailCheckinId = ref(0)

  // 数据
  const activeCheckins = ref<Checkin[]>([])
  const historyItems = ref<Checkin[]>([])
  const historyPage = ref(1)
  const historyHasMore = ref(false)
  const historyLoading = ref(false)
  const detail = ref<CheckinDetail | null>(null)

  const HISTORY_PAGE_SIZE = 10

  // 横幅/列表显隐：与我相关（我发起 / 我未签）
  const displayCheckins = computed(() =>
    activeCheckins.value.filter((it) => it.editable || !it.joined)
  )

  // ===== 数据加载 =====

  const loadActive = async () => {
    if (!props.groupUid) return
    try {
      activeCheckins.value = await checkinService.getActiveCheckins(props.groupUid)
    } catch (error: any) {
      showError(error)
    }
  }

  const loadHistory = async (append = false) => {
    if (!props.groupUid || historyLoading.value) return
    const page = append ? historyPage.value + 1 : 1
    historyLoading.value = true
    try {
      const items = await checkinService.getCheckinHistory(props.groupUid, page, HISTORY_PAGE_SIZE)
      historyItems.value = append ? [...historyItems.value, ...items] : items
      historyPage.value = page
      historyHasMore.value = items.length === HISTORY_PAGE_SIZE
    } catch (error: any) {
      showError(error)
    } finally {
      historyLoading.value = false
    }
  }

  const loadMoreHistory = () => {
    loadHistory(true)
  }

  const loadDetail = async () => {
    if (!props.groupUid || !detailCheckinId.value) return
    try {
      detail.value = await checkinService.getCheckinDetail(props.groupUid, detailCheckinId.value)
    } catch (error: any) {
      showError(error)
    }
  }

  // 会话切换 → 重拉
  watch(
    () => props.groupUid,
    (uid) => {
      if (uid) loadActive()
    },
    { immediate: true }
  )

  // 历史弹窗打开时加载
  watch(showHistoryDialog, (val) => {
    if (val) loadHistory()
  })

  // 详情弹窗打开时加载
  watch(showDetailDialog, (val) => {
    if (val) loadDetail()
    else detail.value = null
  })

  // ===== 操作 =====

  const openDetail = (checkinId: number) => {
    if (!checkinId) return
    detailCheckinId.value = checkinId
    showDetailDialog.value = true
  }

  const openCreate = () => {
    showCreateDialog.value = true
  }

  const openHistory = () => {
    showHistoryDialog.value = true
  }

  const handleCreate = async (data: {
    title: string
    description: string
    deadline: number | null
  }) => {
    if (!props.groupUid) return
    try {
      await checkinService.createCheckin(props.groupUid, data)
      toast.success('签到已发起')
      showCreateDialog.value = false
      await loadActive()
    } catch (error: any) {
      showError(error)
    }
  }

  const handleJoin = async () => {
    if (!props.groupUid || !detailCheckinId.value) return
    try {
      await checkinService.joinCheckin(props.groupUid, detailCheckinId.value)
      toast.success('签到成功！')
      await loadDetail()
      await loadActive()
    } catch (error: any) {
      showError(error)
    }
  }

  const handleJoinById = async (checkinId: number) => {
    if (!props.groupUid) return
    try {
      await checkinService.joinCheckin(props.groupUid, checkinId)
      toast.success('签到成功！')
      await loadActive()
    } catch (error: any) {
      showError(error)
    }
  }

  const handleRemind = async () => {
    if (!props.groupUid || !detailCheckinId.value) return
    try {
      await checkinService.remindCheckin(props.groupUid, detailCheckinId.value)
      toast.success('已向未签到成员催办')
    } catch (error: any) {
      showError(error)
    }
  }

  const handleClose = async () => {
    if (!props.groupUid || !detailCheckinId.value) return
    try {
      await checkinService.closeCheckin(props.groupUid, detailCheckinId.value)
      toast.success('已结束签到')
      await loadDetail()
      await loadActive()
    } catch (error: any) {
      showError(error)
    }
  }

  // ===== WebSocket 事件 =====

  const handleEvent = (event: any) => {
    if (event.groupUid !== props.groupUid) return
    switch (event.eventType) {
      // 新签到 / 成员入退群 → 重拉进行中列表（分母可能变化）
      case UserEventTypeEnum.CHECKIN_CREATED:
      case UserEventTypeEnum.GROUP_USER_CHANGED:
        loadActive()
        break
      // 成员签到 → 就地补丁计数（自己签则重拉，因 joined/editable 标志变化）
      case UserEventTypeEnum.CHECKIN_JOINED: {
        const item = activeCheckins.value.find((it) => it.id === event.checkinId)
        if (!item) return
        if (Number(event.joinerUserId) === loginUser.value?.id) {
          loadActive()
          return
        }
        item.completedCount = Number.isFinite(Number(event.newCount))
          ? Number(event.newCount)
          : item.completedCount + 1
        if (Number.isFinite(Number(event.totalCount))) {
          item.totalCount = Number(event.totalCount)
        }
        break
      }
      // 签到结束 → 从进行中列表移除；详情弹窗正展示该条则刷新为终态
      case UserEventTypeEnum.CHECKIN_CLOSED:
        activeCheckins.value = activeCheckins.value.filter((it) => it.id !== event.checkinId)
        if (showDetailDialog.value && event.checkinId === detailCheckinId.value) {
          loadDetail()
        }
        break
    }
  }

  defineExpose({
    handleEvent,
    openDetail,
    openCreate,
    openHistory,
  })
</script>
