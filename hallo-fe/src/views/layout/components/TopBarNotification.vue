<template>
  <!-- 顶栏通知入口：当前仅汇总 Thread 未读；悬停展开未读 / 全部页 -->
  <v-menu
    v-if="hasAnyNotification"
    v-model="menuVisible"
    location="left"
    offset="0"
    open-on-hover
    :close-on-content-click="false"
    :close-delay="140"
    :open-delay="60"
  >
    <template v-slot:activator="{ props: menuProps }">
      <v-badge
        dot
        :model-value="hasUnreadNotification"
        color="#ff1744"
        location="top right"
        offset-x="-2"
        offset-y="2"
      >
        <v-btn
          v-bind="menuProps"
          icon="mdi-bell-outline"
          size="34"
          variant="text"
          density="comfortable"
          class="topbar-btn notification-btn"
          title="通知"
        ></v-btn>
      </v-badge>
    </template>

    <div class="notification-panel-ctx">
      <div class="notification-panel">
        <div class="notification-panel-content">
          <div
            v-for="notification in displayedNotifications"
            :key="notification.id"
            class="notification-panel-item"
            :class="{ 'notification-panel-item--actionable': notification.actionMode === 'row' }"
            @click="handleNotificationClick(notification)"
          >
            <v-icon :icon="notification.icon" size="15" class="notification-panel-item-marker" />
            <span class="notification-panel-item-text">
              {{ notification.content }}
              <button
                v-if="notification.actionMode === 'link'"
                type="button"
                class="notification-panel-item-link"
                @click="notification.action?.()"
              >
                <u>{{ notification.actionLabel }}</u>
              </button>
            </span>
          </div>
          <div v-if="showEmpty" class="notification-panel-empty">暂无通知</div>
        </div>

        <div class="notification-panel-tabs">
          <button
            type="button"
            class="notification-panel-tab"
            :class="{ 'notification-panel-tab--active': tab === 'unread' }"
            @click="tab = 'unread'"
          >
            未读
          </button>
          <button
            type="button"
            class="notification-panel-tab"
            :class="{ 'notification-panel-tab--active': tab === 'all' }"
            @click="tab = 'all'"
          >
            全部
          </button>
        </div>
      </div>
    </div>
  </v-menu>
</template>

<script setup lang="ts">
  import { useNotificationStore, type AppNotification } from '@/stores/notificationStore'
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import { computed, ref, watch } from 'vue'

  interface NotificationItem {
    /** 通知条目自带动作声明；不同类型通知可以分别使用链接、整行或将来专用交互 */
    type: string
    id: string
    icon: string
    content: string
    actionLabel?: string
    action?: () => void
    actionMode: 'link' | 'row'
  }

  const secondaryPanelStore = useSecondaryPanelStore()
  const notificationStore = useNotificationStore()
  const menuVisible = ref(false)
  const tab = ref<'unread' | 'all'>('unread')

  /** 与副面板「新回复」一致：优先激活未读 Tab，否则打开第一个未打开的关注未读消息列 */
  const handleViewUnreadThreads = () => {
    if (secondaryPanelStore.unreadTabs.length > 0) {
      secondaryPanelStore.jumpToNextUnread()
      secondaryPanelStore.setPanelFocused(true)
    } else if (secondaryPanelStore.unreadMenuItems.length > 0) {
      secondaryPanelStore.openFollowedUnread(secondaryPanelStore.unreadMenuItems[0].key)
    }
    menuVisible.value = false
  }

  const threadNotification = computed<NotificationItem | null>(() => {
    if (secondaryPanelStore.unreadMenuItems.length === 0) return null
    return {
      type: 'thread',
      id: 'thread-unread',
      icon: 'mdi-message-reply-text-outline',
      content: '有未读的消息列，',
      actionLabel: '点击查看',
      actionMode: 'link',
      action: handleViewUnreadThreads,
    }
  })

  const toNotificationItem = (notification: AppNotification): NotificationItem => ({
    type: notification.type,
    id: notification.id,
    icon: notification.icon,
    content: notification.content,
    actionMode: 'row',
    action: () => notificationStore.markRead(notification.id),
  })

  const unreadNotifications = computed(() => [
    ...(threadNotification.value ? [threadNotification.value] : []),
    ...notificationStore.unreadItems.map(toNotificationItem),
  ])
  const allNotifications = computed(() => [
    ...(threadNotification.value ? [threadNotification.value] : []),
    ...notificationStore.items.map(toNotificationItem),
  ])
  const displayedNotifications = computed(() =>
    tab.value === 'unread' ? unreadNotifications.value : allNotifications.value
  )
  const hasUnreadNotification = computed(() => unreadNotifications.value.length > 0)
  // 完全没有通知（含已读历史）时不渲染铃铛；任一条通知到达即重新挂载
  const hasAnyNotification = computed(() => allNotifications.value.length > 0)
  const showEmpty = computed(() => displayedNotifications.value.length === 0)

  /** 链接动作只由链接按钮触发；整行动作是其他类型通知可选的另一种行为 */
  const handleNotificationClick = (notification: NotificationItem) => {
    if (notification.actionMode === 'row') {
      notification.action?.()
    }
  }

  /** 每次展开默认回到「未读」，避免上一次查看「全部」影响提醒可见性 */
  watch(menuVisible, (visible) => {
    if (visible) tab.value = 'unread'
  })
</script>

<style lang="less" scoped>
  // 通知按钮走顶栏主色；红点与 favicon 未读点同色
  .notification-btn {
    margin-right: 2px;
    color: rgb(var(--v-theme-primary)) !important;

    &:hover {
      opacity: 0.85;
    }
  }

  // 鲜艳模式（关闭混色）：纯主题色底，图标反色保证可见
  html.theme-vivid:not(.theme-dark) .notification-btn {
    color: rgb(var(--theme-vivid-on-surface)) !important;
  }

  // 透明悬停桥：从小窗右缘延伸到铃铛区，慢速移动时不会经过视觉空隙
  .notification-panel-ctx {
    position: relative;
    width: min(300px, calc(100vw - 20px));
    font-family: var(--font-family);

    &::before {
      content: '';
      position: absolute;
      top: 8px;
      bottom: 8px;
      left: 100%;
      width: 12px;
    }
  }

  .notification-panel {
    display: flex;
    flex-direction: column;
    width: 100%;
    min-height: 108px;
    background: rgb(var(--v-theme-surface));
    border: 1px solid rgba(var(--v-theme-on-surface), 0.1);
    border-radius: 8px;
    box-shadow: 0 4px 16px rgba(0, 0, 0, 0.14);
    overflow: hidden;
  }

  .notification-panel-content {
    flex: 1 1 auto;
    min-height: 0;
    overflow-y: auto;
  }

  .notification-panel-item {
    display: flex;
    align-items: center;
    gap: 8px;
    width: 100%;
    min-height: 44px;
    padding: 9px 12px;
    background: transparent;
    font-size: 13px;
    line-height: 1.45;
    text-align: left;
    color: rgba(var(--v-theme-on-surface), 0.85);
  }

  .notification-panel-item--actionable {
    cursor: pointer;
    transition: background-color 0.15s;

    &:hover {
      background: rgba(var(--v-theme-on-surface), 0.08);
    }
  }

  .notification-panel-item-marker {
    flex-shrink: 0;
    color: rgb(var(--v-theme-primary));
  }

  .notification-panel-item-text {
    flex: 1 1 auto;
    min-width: 0;
  }

  .notification-panel-item-link {
    border: none;
    padding: 0;
    background: transparent;
    font: inherit;
    line-height: inherit;
    color: inherit;
    cursor: pointer;

    u {
      color: rgb(var(--v-theme-primary));
      text-underline-offset: 2px;
    }
  }

  .notification-panel-empty {
    display: flex;
    align-items: center;
    justify-content: center;
    min-height: 62px;
    padding: 12px;
    font-size: 12px;
    line-height: 1.45;
    font-family: inherit;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }

  .notification-panel-tabs {
    display: flex;
    flex-shrink: 0;
    gap: 4px;
    padding: 6px;
    border-top: 1px solid rgba(var(--v-theme-on-surface), 0.08);
    background: rgba(var(--v-theme-on-surface), 0.04);
  }

  .notification-panel-tab {
    flex: 1 1 0;
    min-width: 0;
    height: 28px;
    border: none;
    border-radius: 6px;
    background: transparent;
    font-size: 12px;
    font-family: inherit;
    line-height: 1;
    color: rgba(var(--v-theme-on-surface), 0.6);
    cursor: pointer;
    transition:
      background-color 0.15s,
      color 0.15s;

    &:hover {
      color: rgb(var(--v-theme-primary));
    }

    &--active {
      background: rgba(var(--v-theme-primary), 0.1);
      color: rgb(var(--v-theme-primary));
      font-weight: 600;
    }
  }
</style>
