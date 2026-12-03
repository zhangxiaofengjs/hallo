<template>
  <div v-if="items.length > 0" class="announcement-banner">
    <div
      v-for="item in items"
      :key="item.id"
      class="announcement-banner-inner"
      @click="openAnnouncementDetailDialog(item.id)"
    >
      <div class="announcement-icon-box">
        <v-icon icon="mdi-bullhorn" size="16" />
      </div>
      <span class="announcement-text text-truncate">{{ item.content }}</span>
    </div>
    <div v-if="unreadCount > 3" class="announcement-banner-more" @click="openList">
      <span class="text-truncate">还有 {{ unreadCount - 3 }} 条未读 ></span>
    </div>
  </div>
</template>

<script lang="ts" setup>
  import {
    closeAnnouncementDialogs,
    openAnnouncementDetailDialog,
    openAnnouncementListDialog,
  } from '@/views/chat/features/announcement/announcementDialogs'
  import { useAnnouncementStore } from '@/views/chat/features/announcement/announcementStore'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'
  import { computed, onUnmounted, watch } from 'vue'

  /** 群公告横幅：特性在会话区的挂载点，同时负责进入/离开群聊时的数据加载与清理 */
  const store = useAnnouncementStore()
  const ctx = useSessionContext()

  const items = computed(() => store.displayUnreadAnnouncements)
  const unreadCount = computed(() => store.unreadCount)

  const openList = () => openAnnouncementListDialog(true)

  watch(
    () => ctx.user?.uid,
    (uid) => store.setGroup(uid),
    { immediate: true }
  )
  onUnmounted(() => {
    // 弹窗是全局实例，不在本组件树内，离开群聊时一并关闭
    closeAnnouncementDialogs()
    store.reset()
  })
</script>

<style scoped>
  .announcement-banner {
    padding: 0 12px;
    background: #fff8e1;
    border-left: 2px solid #f9a825;
    border-bottom: 1px solid rgba(249, 168, 37, 0.12);
    box-shadow: 0 1px 4px rgba(249, 168, 37, 0.06);
  }

  .announcement-banner-inner {
    display: flex;
    align-items: center;
    gap: 8px;
    margin: 0 -12px;
    padding: 6px 12px;
    min-height: 36px;
    cursor: pointer;
  }

  .announcement-banner-inner:hover {
    background: rgba(249, 168, 37, 0.08);
  }

  .announcement-banner-inner + .announcement-banner-inner {
    border-top: 1px solid rgba(249, 168, 37, 0.12);
  }

  .announcement-icon-box {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 26px;
    height: 26px;
    border-radius: 8px;
    background: rgba(249, 168, 37, 0.12);
    color: #f9a825;
    flex-shrink: 0;
  }

  .announcement-text {
    flex: 1;
    font-size: 13px;
    color: #6d4c00;
    line-height: 1.4;
    min-width: 0;
    user-select: none;
  }

  .announcement-banner-more {
    display: flex;
    align-items: center;
    gap: 4px;
    margin: 0 -12px;
    padding: 5px 12px;
    border-top: 1px solid rgba(249, 168, 37, 0.12);
    font-size: 12px;
    color: #f9a825;
    cursor: pointer;
  }

  .announcement-banner-more:hover {
    background: rgba(249, 168, 37, 0.08);
  }

  /* 黑天模式：琥珀浅底横幅改暗色 */
  .v-theme--dark .announcement-banner {
    background: rgba(249, 168, 37, 0.08);
    border-left: 2px solid #f9a825;
    border-bottom: 1px solid rgba(249, 168, 37, 0.2);
  }
  .v-theme--dark .announcement-text {
    color: #ffd54f;
  }
  .v-theme--dark .announcement-banner-more {
    color: #ffd54f;
  }
</style>
