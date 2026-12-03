import { globalToast } from '@/composables/useToast'
import { UserEventTypeEnum } from '@/enums/eventTypeEnum'
import checkinService from '@/services/checkinService'
import type { WsEvent } from '@/services/webSocketClient'
import { useLoginUserStore } from '@/stores/loginUserStore'
import type { Checkin, CheckinDetail } from '@/types/checkin'
import { defineStore, storeToRefs } from 'pinia'
import { computed, ref } from 'vue'

/** 签到领域 WS 事件载荷：字段随 eventType 变化 */
export interface CheckinWsEvent extends WsEvent {
  groupUid?: string
  checkinId?: number
  joinerUserId?: number
  newCount?: number
  totalCount?: number
}

const HISTORY_PAGE_SIZE = 10

/**
 * 群签到状态：进行中列表、历史分页、详情、WS 事件补丁。
 * 横幅组件、头部动作、消息卡片「去签到」共用这一份状态；弹窗由 checkinDialogs 命令式打开。
 */
export const useCheckinStore = defineStore('checkin', () => {
  const groupUid = ref<string | undefined>()

  // 进行中签到
  const activeCheckins = ref<Checkin[]>([])
  // 历史（分页）
  const historyItems = ref<Checkin[]>([])
  const historyPage = ref(1)
  const historyHasMore = ref(false)
  const historyLoading = ref(false)
  // 详情
  const detail = ref<CheckinDetail | null>(null)
  const detailCheckinId = ref(0)

  const { user: loginUser } = storeToRefs(useLoginUserStore())

  const showError = (error: unknown) => {
    const message = error instanceof Error ? error.message : String(error)
    globalToast.error(`群签到操作失败: ${message}`)
  }

  // 横幅/列表显隐：与我相关（我发起 / 我未签）
  const displayCheckins = computed(() =>
    activeCheckins.value.filter((it) => it.editable || !it.joined)
  )

  // 请求世代：切群/重置时自增，迟到的响应按世代丢弃
  let requestEpoch = 0

  /** 清空全部状态（离开群聊时） */
  function reset() {
    requestEpoch++
    groupUid.value = undefined
    activeCheckins.value = []
    historyItems.value = []
    historyPage.value = 1
    historyHasMore.value = false
    historyLoading.value = false
    detail.value = null
    detailCheckinId.value = 0
  }

  /** 进入/切换群聊：清空旧群数据，再加载新群的进行中签到 */
  function setGroup(uid?: string) {
    if (!uid) {
      reset()
      return
    }
    if (uid === groupUid.value) {
      loadActive()
      return
    }
    requestEpoch++
    activeCheckins.value = []
    historyItems.value = []
    historyPage.value = 1
    historyHasMore.value = false
    historyLoading.value = false
    detail.value = null
    detailCheckinId.value = 0
    groupUid.value = uid
    loadActive()
  }

  async function loadActive() {
    const uid = groupUid.value
    if (!uid) return
    const epoch = requestEpoch
    try {
      const items = await checkinService.getActiveCheckins(uid)
      if (epoch !== requestEpoch || groupUid.value !== uid) return
      activeCheckins.value = items
    } catch (error) {
      if (epoch !== requestEpoch) return
      showError(error)
    }
  }

  async function loadHistory(append = false) {
    const uid = groupUid.value
    if (!uid || historyLoading.value) return
    const epoch = requestEpoch
    const page = append ? historyPage.value + 1 : 1
    historyLoading.value = true
    try {
      const items = await checkinService.getCheckinHistory(uid, page, HISTORY_PAGE_SIZE)
      if (epoch !== requestEpoch || groupUid.value !== uid) return
      historyItems.value = append ? [...historyItems.value, ...items] : items
      historyPage.value = page
      historyHasMore.value = items.length === HISTORY_PAGE_SIZE
    } catch (error) {
      if (epoch !== requestEpoch) return
      showError(error)
    } finally {
      // 迟到的响应不能清掉新一代的加载锁
      if (epoch === requestEpoch) historyLoading.value = false
    }
  }

  async function loadDetail() {
    const uid = groupUid.value
    const id = detailCheckinId.value
    if (!uid || !id) return
    const epoch = requestEpoch
    try {
      const result = await checkinService.getCheckinDetail(uid, id)
      if (epoch !== requestEpoch || groupUid.value !== uid || detailCheckinId.value !== id) return
      detail.value = result
    } catch (error) {
      if (epoch !== requestEpoch) return
      showError(error)
    }
  }

  function openDetailById(id: number) {
    if (!id) return
    detailCheckinId.value = id
    detail.value = null
    loadDetail()
  }

  /** 详情弹窗关闭后释放详情数据 */
  function clearDetail() {
    detail.value = null
    detailCheckinId.value = 0
  }

  async function join() {
    if (!groupUid.value || !detailCheckinId.value) return
    try {
      await checkinService.joinCheckin(groupUid.value, detailCheckinId.value)
      globalToast.success('签到成功！')
      await loadDetail()
      await loadActive()
    } catch (error) {
      showError(error)
    }
  }

  async function remind() {
    if (!groupUid.value || !detailCheckinId.value) return
    try {
      await checkinService.remindCheckin(groupUid.value, detailCheckinId.value)
      globalToast.success('已向未签到成员催办')
    } catch (error) {
      showError(error)
    }
  }

  async function close() {
    if (!groupUid.value || !detailCheckinId.value) return
    try {
      await checkinService.closeCheckin(groupUid.value, detailCheckinId.value)
      globalToast.success('已结束签到')
      await loadDetail()
      await loadActive()
    } catch (error) {
      showError(error)
    }
  }

  /** WS 领域事件：只处理当前群 */
  function handleEvent(event: CheckinWsEvent) {
    if (event.groupUid !== groupUid.value) return
    switch (event.eventType) {
      // 新签到 / 成员入退群 → 重拉进行中列表（分母可能变化）
      case UserEventTypeEnum.CHECKIN_CREATED:
      case UserEventTypeEnum.GROUP_USER_CHANGED:
        loadActive()
        break
      // 成员签到 → 就地补丁计数（自己签则重拉，因 joined/editable 标志变化）
      case UserEventTypeEnum.CHECKIN_JOINED: {
        const item = activeCheckins.value.find((it) => it.id === event.checkinId)
        // 列表未同步（初次加载失败/新签到尚未到达）→ 重拉，避免计数永远不更新
        if (!item) {
          loadActive()
          return
        }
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
      // 签到结束 → 从进行中列表移除；详情正展示该条则刷新为终态
      case UserEventTypeEnum.CHECKIN_CLOSED:
        activeCheckins.value = activeCheckins.value.filter((it) => it.id !== event.checkinId)
        if (event.checkinId === detailCheckinId.value) {
          loadDetail()
        }
        break
    }
  }

  return {
    groupUid,
    activeCheckins,
    historyItems,
    historyPage,
    historyHasMore,
    historyLoading,
    detail,
    detailCheckinId,
    displayCheckins,
    reset,
    setGroup,
    loadActive,
    loadHistory,
    openDetailById,
    clearDetail,
    join,
    remind,
    close,
    handleEvent,
  }
})
