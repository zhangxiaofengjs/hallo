<template>
  <v-card-title class="chat-header-bar pa-2 d-flex align-center flex-grow-0 flex-shrink-0">
    <v-icon
      :icon="isGroup ? 'mdi-account-group' : 'mdi-account'"
      color="primary"
      size="22"
      class="mr-2"
    />
    <div class="flex-grow-1 d-flex align-baseline gap-2 chat-header-title-wrap">
      <div class="chat-header-name">{{ user?.nickname }}</div>
      <div
        v-if="user?.status !== undefined"
        class="text-caption text-medium-emphasis text-left chat-header-status"
      >
        <template v-if="isGroup">
          <span
            class="chat-header-count"
            :title="`在线：${onlineCount}人 / 总人数：${totalCount}人`"
          >
            {{ onlineCount }} / {{ totalCount }}
          </span>
        </template>
      </div>
    </div>
    <div v-if="isGroup" class="d-flex chat-header-actions">
      <v-btn
        icon="mdi-account-group"
        color="primary"
        variant="text"
        title="群成员管理"
        @click="$emit('open-users')"
      />
      <v-btn
        icon="mdi-bullhorn"
        color="primary"
        variant="text"
        title="群公告"
        @click="$emit('open-announcements')"
      />
    </div>
  </v-card-title>
  <v-divider></v-divider>
</template>

<script lang="ts" setup>
  import type { User } from '@/types/user'

  defineProps<{
    user: User | undefined
    isGroup: boolean
    onlineCount: number
    totalCount: number
  }>()

  defineEmits<{
    'open-users': []
    'open-announcements': []
  }>()
</script>

<style scoped>
  /* ===== 聊天头部（单行紧凑布局）===== */
  .chat-header-bar {
    height: 50px;
  }

  .chat-header-title-wrap {
    min-width: 0;
  }

  .chat-header-name {
    font-size: 18px;
    font-weight: 600;
    line-height: 1.5;
    min-width: 0;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .chat-header-status {
    flex-shrink: 0;
    line-height: 1.2;
    white-space: nowrap;
    align-self: center;
  }

  .chat-header-count {
    display: inline-flex;
    align-items: center;
    height: 22px;
    margin-left: 4px;
    padding: 0 10px;
    border-radius: 999px;
    background: rgba(var(--v-theme-primary), 0.12);
    color: rgb(var(--v-theme-primary));
    font-size: 12px;
    font-weight: 500;
    line-height: 1;
    white-space: nowrap;
  }

  /* 黑色主题色 + 黑天模式：聊天头部 color="primary" 图标（头像图标、群成员管理、群公告）
     在黑色主色下渲染为纯黑，与深色底几乎同色不可见，统一反白 */
  html.theme-black.theme-dark .chat-header-bar .v-icon,
  html.theme-black.theme-dark .chat-header-actions .v-btn {
    color: rgba(255, 255, 255, 0.78) !important;
  }

  /* 同场景下「在线 X / 总人数 Y」胶囊：文字用主色（黑）也一并反白 */
  html.theme-black.theme-dark .chat-header-count {
    color: rgba(255, 255, 255, 0.78) !important;
    background: rgba(255, 255, 255, 0.12) !important;
  }
</style>
