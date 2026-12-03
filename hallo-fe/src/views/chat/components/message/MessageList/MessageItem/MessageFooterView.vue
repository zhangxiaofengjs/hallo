<template>
  <!-- 气泡下方的信息区：签到计数 / thread 回复数 / 表情徽标，有任一内容才渲染 -->
  <div v-if="hasContent" class="message-meta-row">
    <CheckinCountRow v-if="showThreadInfo" :message="message" />
    <MessageThreadInfoBar
      v-if="showThreadInfo && (message.replyCount ?? 0) > 0"
      :message="message"
    />
    <MessageReactionBar :message="message" />
  </div>
</template>

<script lang="ts" setup>
  import type { Message } from '@/types/message'
  import { getCheckinSegment } from '@/utils/checkinUtil'
  import CheckinCountRow from '@/views/chat/components/message/MessageList/MessageItem/CheckinCountRow.vue'
  import MessageReactionBar from '@/views/chat/components/message/MessageList/MessageItem/MessageReactionBar.vue'
  import MessageThreadInfoBar from '@/views/chat/components/message/MessageList/MessageItem/MessageThreadInfoBar.vue'
  import type { SessionMode } from '@/views/chat/types/session'
  import { computed } from 'vue'

  const props = withDefaults(
    defineProps<{
      /** 消息本体：各子项自行判断是否渲染（签到消息 / 有回复 / 有表情） */
      message: Message
      /** 所在面板：thread（消息列）不渲染签到计数行与回复数行 */
      mode?: SessionMode
    }>(),
    {
      mode: 'main',
    }
  )

  /** 主聊天面板才渲染签到计数行与回复数行 */
  const showThreadInfo = computed(() => props.mode === 'main')

  /** 是否有底部信息可渲染：签到计数 / 回复数 / 表情反应，避免空行占位 */
  const hasContent = computed(
    () =>
      (showThreadInfo.value &&
        ((props.message.replyCount ?? 0) > 0 || !!getCheckinSegment(props.message))) ||
      (props.message.reactions ?? []).length > 0
  )
</script>

<style scoped>
  /* 底部信息行：签到计数 + thread 回复信息 + 点赞徽标同行显示（thread 在前），
     跟随 message-col 的左右对齐；间距由 child 自带 margin-top 提供 */
  .message-meta-row {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 6px;
  }
</style>
