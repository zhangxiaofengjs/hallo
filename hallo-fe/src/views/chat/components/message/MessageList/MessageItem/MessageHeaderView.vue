<template>
  <!-- 顶部信息行：发送状态 + 发送者昵称 + 时间 -->
  <div class="message-header-row">
    <v-icon
      v-if="message.sendStatus !== undefined"
      :icon="sendStatusIcon"
      :class="{ rotating: message.sendStatus === SendStatus.SENDING }"
      :color="sendStatusColor"
      size="x-small"
    />
    <span class="message-name">{{ message.from.nickname }}</span>
    <span class="message-time">{{ toHumanTime(message.timestamp, true) }}</span>
  </div>
</template>

<script setup lang="ts">
  import { SendStatus } from '@/enums/messageEnum'
  import type { Message } from '@/types/message'
  import { toHumanTime } from '@/utils/dateUtil'
  import { computed } from 'vue'

  const props = defineProps<{
    message: Message
  }>()

  /** 发送状态图标：发送中 / 成功 / 失败 */
  const sendStatusIcon = computed(() => {
    switch (props.message.sendStatus) {
      case SendStatus.SENDING:
        return 'mdi-sync'
      case SendStatus.SEND_SUCCESS:
        return 'mdi-check-circle'
      default:
        return 'mdi-close-circle'
    }
  })

  /** 失败用红色以便一眼识别，其余状态保持中性灰 */
  const sendStatusColor = computed(() =>
    props.message.sendStatus === SendStatus.SEND_FAIL ? 'error' : 'grey-lighten-1'
  )
</script>

<style scoped>
  /* 每条消息顶部的信息行：发送状态图标、发送者昵称和时间 */
  .message-header-row {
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
  /* 发送中：同步图标旋转 */
  .rotating {
    animation: rotate 1.5s linear infinite;
  }
  @keyframes rotate {
    from {
      transform: rotate(0deg);
    }
    to {
      transform: rotate(360deg);
    }
  }
</style>
