<template>
  <!-- 顶部信息行：显示发送者昵称和时间 -->
  <div class="message-time-row">
    <span class="message-name">{{ message.from.nickname }}</span>
    <span class="message-time">{{ formatMessageTime(message.timestamp, true) }}</span>
  </div>
</template>

<script setup lang="ts">
  import type { Message } from '@/types/message'
  import { formatMessageTime } from '@/utils/chatTimeUtil'

  defineProps<{
    message: Message
  }>()
</script>

<style scoped>
  /* 每条消息顶部的信息行：显示发送者昵称和时间 */
  .message-time-row {
    display: flex;
    align-items: center;
    gap: 6px;
    margin-bottom: 2px;
    font-size: 12px;
    line-height: 16px;
    white-space: nowrap;
  }
  .message-name {
    color: rgba(var(--v-theme-on-surface), 0.4);
    font-size: 12px;
    font-weight: 400;
    line-height: 16px;
  }
  .message-time {
    color: rgba(var(--v-theme-on-surface), 0.4);
    user-select: none;
  }
</style>