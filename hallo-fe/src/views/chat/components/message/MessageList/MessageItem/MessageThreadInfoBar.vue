<template>
  <!-- 回复数/未读提示行：跟随父级 message-col 的左右对齐；点击打开消息列 Tab（挂载即渲染，由父级 v-if 控制） -->
  <div
    class="thread-count-row"
    @click="openThread"
  >
    <div class="thread-count-avatars">
      <v-avatar
        v-for="(p, i) in (message.threadParticipants ?? []).slice(0, 3)"
        :key="p.uid"
        :color="toolService.getAvatarColor(p.uid)"
        :text="p.nickname?.substring(0, 1) || ''"
        :image="resolveAvatarUrl(p.avatar)"
        size="20"
        class="thread-count-avatar"
        :style="{ marginLeft: i > 0 ? '-8px' : '0' }"
      />
    </div>
    <!-- 有未读（关注者视角，服务端计算）→ 红点 + 「有新回复」；否则显示回复数 -->
    <template v-if="message.threadUnread">
      <span class="thread-unread-dot"></span>
      <span class="thread-count-text thread-unread-text">有新回复</span>
    </template>
    <span v-else class="thread-count-text">{{ message.replyCount }} 条回复</span>
  </div>
</template>

<script lang="ts" setup>
  import { useSecondaryPanelStore } from '@/stores/secondaryPanelStore'
  import type { Message } from '@/types/message'
  import { resolveAvatarUrl } from '@/utils/avatarUtil'
  import toolService from '@/utils/toolUtil'

  const props = defineProps<{
    message: Message
  }>()

  const secondaryPanelStore = useSecondaryPanelStore()

  // 点击「n 条回复 / 有新回复」行打开消息列 Tab（广播回复的 threadId 指向根消息列），
  // 激活后聚焦副面板输入框（pendingFocusInput 由对应 ThreadPanelView 消费）
  const openThread = () => {
    secondaryPanelStore.openThread(props.message, { focus: true })
  }
</script>

<style scoped>
  .thread-count-row {
    display: flex;
    align-items: center;
    gap: 6px;
    margin-top: 4px;
    padding: 2px 8px 2px 0;
    border-radius: 10px;
    cursor: pointer;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.6);
    width: fit-content;
  }
  .thread-count-row:hover {
    background: rgba(var(--v-theme-on-surface), 0.06);
    color: rgb(var(--v-theme-primary));
  }
  .thread-count-avatars {
    display: flex;
    align-items: center;
    padding-left: 8px;
  }
  .thread-count-avatar {
    border: 1px solid rgb(var(--v-theme-surface));
  }
  .thread-count-text {
    white-space: nowrap;
  }
  /* 「有新回复」未读提示：红点 + error 色文字（与 Tab 未读色带同色系）*/
  .thread-unread-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: rgb(var(--v-theme-error));
    flex-shrink: 0;
  }
  .thread-unread-text {
    color: rgb(var(--v-theme-error));
    font-weight: 500;
  }
</style>