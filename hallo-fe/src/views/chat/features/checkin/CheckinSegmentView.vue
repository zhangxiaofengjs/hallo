<template>
  <div ref="rootRef" class="checkin-card">
    <!-- 标题区 -->
    <div class="checkin-header">
      <span class="checkin-title-text">
        <v-icon icon="mdi-clipboard-text-outline" size="18" class="mr-1 checkin-title-icon" />
        <span class="checkin-title">{{ seg?.title || '群签到' }}</span>
      </span>
      <v-spacer class="checkin-header-spacer" />
      <v-chip v-if="active" size="x-small" color="primary" variant="tonal">进行中</v-chip>
      <v-chip v-else size="x-small" color="grey" variant="tonal">已结束</v-chip>
    </div>
    <!-- 正文区 -->
    <div v-if="seg?.description || deadlineText" class="checkin-body">
      <!-- 说明 -->
      <div v-if="seg?.description" class="checkin-desc">
        {{ seg.description }}
      </div>
      <!-- 截止时间行 -->
      <div v-if="deadlineText" class="checkin-deadline">
        <v-icon icon="mdi-clock-outline" size="16" class="mr-1" />
        <span>{{ deadlineText }} 截止</span>
      </div>
    </div>

    <!-- 进行中：动作行 -->
    <template v-if="active">
      <div v-if="detailLoaded" class="checkin-action-row">
        <span v-if="!joined" class="checkin-join-link" @click="openDetail">去签到</span>
        <span v-if="joined" class="checkin-joined-text">已签到</span>
        <ConfirmPopover
          v-if="editable"
          title="催办"
          message="确定要催办未签到的成员吗？"
          @confirm="handleRemind"
        >
          <template v-slot:activator>
            <span class="checkin-remind-link" :class="{ 'checkin-action-link--disabled': busy }">
              催办
            </span>
          </template>
        </ConfirmPopover>
        <ConfirmPopover
          v-if="editable"
          title="结束签到"
          message="确定要结束本次签到吗？结束后成员将无法再签到。"
          @confirm="handleClose"
        >
          <template v-slot:activator>
            <span class="checkin-close-link" :class="{ 'checkin-action-link--disabled': busy }">
              结束签到
            </span>
          </template>
        </ConfirmPopover>
      </div>
    </template>
  </div>
</template>

<script lang="ts" setup>
  import ConfirmPopover from '@/components/ConfirmPopover.vue'
  import { useToast } from '@/composables/useToast'
  import checkinService from '@/services/checkinService'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import type { CheckinSegment } from '@/types/message'
  import { formatDeadlineText } from '@/utils/checkinUtil'
  import { openCheckinDetailDialog } from '@/views/chat/features/checkin/checkinDialogs'
  import type { SegmentViewProps } from '@/views/chat/types/messageSegmentView'
  import { storeToRefs } from 'pinia'
  import { computed, onBeforeUnmount, onMounted, ref, toRef } from 'vue'

  const props = defineProps<SegmentViewProps<CheckinSegment>>()

  const toast = useToast()
  const showError = toast.errorFn('群签到操作失败')

  const loginUserStore = useLoginUserStore()
  const { user: loginUser } = storeToRefs(loginUserStore)

  /** 卡片唯一渲染源（字段由详情拉取/WS 事件就地刷新） */
  const seg = toRef(props, 'seg')
  const active = computed(() => seg.value?.status === 0)
  const deadlineText = computed(() => formatDeadlineText(seg.value?.deadline))

  const groupUid = computed(() => props.message.to.uid)

  // 动作按钮状态：joined 由签到段 signedUsers 推导（详情拉取/WS 签到事件就地刷新，本人签到后立即变「已签到」）；editable 懒拉详情取得
  const joined = computed(() => {
    const uid = loginUser.value?.uid
    if (!uid) return false
    return (seg.value?.signedUsers ?? []).some((u) => u.uid === uid)
  })
  const editable = ref(false)
  const detailLoaded = ref(false)
  const busy = ref(false)
  const refreshing = ref(false)

  const openDetail = () => {
    const id = seg.value?.checkinId
    if (id) openCheckinDetailDialog(id)
  }

  /** 懒拉详情：校准计数/终态快照 + 取得 joined/editable（动作按钮状态） */
  const refreshDetail = async () => {
    const id = seg.value?.checkinId
    const uid = groupUid.value
    if (!id || !uid || refreshing.value) return
    refreshing.value = true
    try {
      const detail = await checkinService.getCheckinDetail(uid, id)
      if (!seg.value) return
      seg.value.completedCount = detail.completedCount
      seg.value.totalCount = detail.totalCount
      seg.value.signedUsers = detail.signedUsers
      if (detail.status === 1) {
        // 服务端已结束（本地快照落后，如跨端/重启后）：写回终态
        seg.value.status = 1
      }
      editable.value = detail.editable
      detailLoaded.value = true
    } catch (error: any) {
      showError(error)
    } finally {
      refreshing.value = false
    }
  }

  const handleRemind = async () => {
    const id = seg.value?.checkinId
    const uid = groupUid.value
    if (!id || !uid || busy.value) return
    busy.value = true
    try {
      await checkinService.remindCheckin(uid, id)
      toast.success('已向未签到成员催办')
    } catch (error: any) {
      showError(error)
    } finally {
      busy.value = false
    }
  }

  const handleClose = async () => {
    const id = seg.value?.checkinId
    const uid = groupUid.value
    if (!id || !uid || busy.value) return
    busy.value = true
    try {
      await checkinService.closeCheckin(uid, id)
      // 终态由 CHECKIN_CLOSED 事件按 messageId 就地刷新（此处等待事件即可）
    } catch (error: any) {
      showError(error)
    } finally {
      busy.value = false
    }
  }

  // 卡片可见时（IntersectionObserver）懒拉一次详情：
  // 进行中 → 校准计数 + 动作按钮状态；已结束 → 补已签成员头像（快照里没有）
  const rootRef = ref<HTMLElement | null>(null)
  let observer: IntersectionObserver | null = null
  onMounted(() => {
    observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) {
          observer?.disconnect()
          observer = null
          refreshDetail()
        }
      },
      { rootMargin: '40px' }
    )
    if (rootRef.value) observer.observe(rootRef.value)
  })
  onBeforeUnmount(() => {
    observer?.disconnect()
    observer = null
  })
</script>

<style scoped>
  .checkin-header {
    display: flex;
    align-items: center;
    min-height: 22px;
  }

  .checkin-title-text {
    display: inline-flex;
    align-items: center;
    min-width: 0;
  }

  .checkin-title-icon {
    color: rgb(var(--v-theme-primary));
    flex-shrink: 0;
  }

  .checkin-title {
    font-size: 15px;
    font-weight: 500;
    line-height: 1.4;
    word-break: break-word;
  }

  .checkin-header-spacer {
    min-width: 15px;
  }

  .checkin-body {
    margin-top: 4px;
  }

  .checkin-desc {
    font-size: 14px;
    color: rgba(var(--v-theme-on-surface), 0.72);
    line-height: 1.5;
    white-space: pre-wrap;
    word-break: break-word;
  }

  .checkin-deadline {
    display: inline-flex;
    align-items: center;
    margin-top: 4px;
    font-size: 14px;
    color: rgba(var(--v-theme-on-surface), 0.55);
  }

  .checkin-action-row {
    display: flex;
    justify-content: center;
    align-items: center;
    gap: 8px;
    margin-top: 8px;
    padding-top: 8px;
    border-top: 1px solid rgba(var(--v-theme-on-surface), 0.12);
  }

  .checkin-join-link,
  .checkin-remind-link,
  .checkin-close-link {
    font-size: 14px;
    font-weight: 500;
    padding: 2px 6px;
    border-radius: 4px;
    cursor: pointer;
    user-select: none;
    line-height: normal;
  }

  .checkin-join-link {
    color: rgb(var(--v-theme-primary));
  }

  .checkin-join-link:hover {
    background: rgba(var(--v-theme-primary), 0.12);
  }

  .checkin-remind-link {
    color: rgb(var(--v-theme-warning));
  }

  .checkin-remind-link:hover {
    background: rgba(var(--v-theme-warning), 0.12);
  }

  .checkin-close-link {
    color: rgb(var(--v-theme-error));
  }

  .checkin-close-link:hover {
    background: rgba(var(--v-theme-error), 0.12);
  }

  .checkin-action-link--disabled {
    opacity: 0.5;
    cursor: not-allowed;
    background: none;
  }

  .checkin-joined-text {
    font-size: 14px;
    font-weight: 500;
    color: rgb(var(--v-theme-success));
    user-select: none;
    padding: 2px 6px;
    line-height: normal;
  }
</style>
