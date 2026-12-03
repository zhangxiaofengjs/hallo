<template>
  <div v-if="items.length > 0" class="checkin-banner">
    <div
      v-for="item in displayItems"
      :key="item.id"
      class="checkin-banner-row"
      @click="openCheckinDetailDialog(item.id)"
    >
      <div class="checkin-banner-icon">
        <v-icon icon="mdi-clipboard-text-outline" size="16" />
      </div>
      <span class="checkin-banner-title text-truncate" :title="item.title">{{ item.title }}</span>
      <span class="checkin-banner-count">
        {{ item.completedCount }}/{{ item.totalCount }} 已签到
      </span>
      <span v-if="item.deadline" class="checkin-banner-deadline">
        <v-icon
          icon="mdi-clock-outline"
          size="12"
          class="mr-1"
          style="transform: translateY(1px)"
        />
        {{ formatDeadlineText(item.deadline) }} 截止
      </span>
      <span
        v-if="item.editable"
        class="checkin-banner-owner text-no-wrap"
        @click.stop="openCheckinDetailDialog(item.id)"
      >
        我发起的
      </span>
      <v-btn
        v-else
        size="x-small"
        color="primary"
        variant="flat"
        rounded
        class="checkin-banner-join"
        @click.stop="openCheckinDetailDialog(item.id)"
      >
        去签到
      </v-btn>
    </div>
    <div v-if="overflowCount > 0" class="checkin-banner-more" @click="openCheckinListDialog()">
      <span class="text-truncate">还有 {{ overflowCount }} 条待处理 ></span>
    </div>
  </div>
</template>

<script lang="ts" setup>
  import { formatDeadlineText } from '@/utils/checkinUtil'
  import {
    closeCheckinDialogs,
    openCheckinDetailDialog,
    openCheckinListDialog,
  } from '@/views/chat/features/checkin/checkinDialogs'
  import { useCheckinStore } from '@/views/chat/features/checkin/checkinStore'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'
  import { computed, onUnmounted, watch } from 'vue'

  /** 群签到横幅：特性在会话区的挂载点，同时负责进入/离开群聊时的数据加载与清理 */
  const store = useCheckinStore()
  const ctx = useSessionContext()

  const items = computed(() => store.displayCheckins)

  watch(
    () => ctx.user?.uid,
    (uid) => store.setGroup(uid),
    { immediate: true }
  )
  onUnmounted(() => {
    // 弹窗是全局实例，不在本组件树内，离开群聊时一并关闭
    closeCheckinDialogs()
    store.reset()
  })

  // 横幅最多显示 3 条，超出部分通过「还有 N 条待处理」入口进列表弹窗
  const displayItems = computed(() => items.value.slice(0, 3))
  const overflowCount = computed(() => Math.max(0, items.value.length - 3))
</script>

<style scoped>
  .checkin-banner {
    padding: 0 12px;
    background: #e8f5e9;
    border-left: 2px solid #43a047;
    border-bottom: 1px solid rgba(67, 160, 71, 0.16);
    box-shadow: 0 1px 4px rgba(67, 160, 71, 0.06);
  }

  .checkin-banner-row {
    display: flex;
    align-items: center;
    gap: 8px;
    margin: 0 -12px;
    padding: 6px 12px;
    min-height: 38px;
    cursor: pointer;
  }

  .checkin-banner-row:hover {
    background: rgba(67, 160, 71, 0.08);
  }

  .checkin-banner-row + .checkin-banner-row {
    border-top: 1px solid rgba(67, 160, 71, 0.12);
  }

  .checkin-banner-icon {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 26px;
    height: 26px;
    border-radius: 8px;
    background: rgba(67, 160, 71, 0.14);
    color: #2e7d32;
    flex-shrink: 0;
  }

  .checkin-banner-title {
    font-size: 13px;
    font-weight: 500;
    color: rgba(var(--v-theme-on-surface), 0.85);
    line-height: 1.4;
    min-width: 0;
    user-select: none;
  }

  .checkin-banner-count {
    flex-shrink: 0;
    font-size: 12px;
    color: #2e7d32;
    font-weight: 600;
    white-space: nowrap;
  }

  .checkin-banner-deadline {
    flex-shrink: 0;
    display: inline-flex;
    align-items: center;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.55);
    white-space: nowrap;
  }

  .checkin-banner-owner {
    flex-shrink: 0;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.45);
    white-space: nowrap;
    user-select: none;
  }

  .checkin-banner-join {
    flex-shrink: 0;
    min-width: 0;
  }

  .checkin-banner-more {
    display: flex;
    align-items: center;
    gap: 4px;
    margin: 0 -12px;
    padding: 5px 12px;
    border-top: 1px solid rgba(67, 160, 71, 0.12);
    font-size: 12px;
    color: #2e7d32;
    cursor: pointer;
  }

  .checkin-banner-more:hover {
    background: rgba(67, 160, 71, 0.08);
  }

  .v-theme--dark .checkin-banner {
    background: rgba(67, 160, 71, 0.1);
    border-left: 2px solid #66bb6a;
    border-bottom: 1px solid rgba(102, 187, 106, 0.2);
  }
  .v-theme--dark .checkin-banner-icon {
    background: rgba(102, 187, 106, 0.16);
    color: #81c784;
  }
  .v-theme--dark .checkin-banner-count {
    color: #a5d6a7;
  }
  .v-theme--dark .checkin-banner-more {
    color: #81c784;
  }
</style>
