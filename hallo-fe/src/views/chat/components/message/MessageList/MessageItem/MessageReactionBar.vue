<template>
  <!-- 表情反应徽标行-->
  <div v-if="(message.reactions ?? []).length > 0" class="reaction-badges">
    <v-tooltip
      v-for="r in message.reactions"
      :key="r.reaction"
      :text="reactionTooltip(r)"
      :max-width="320"
      :open-delay="300"
      location="top"
    >
      <template #activator="{ props }">
        <span
          v-bind="props"
          class="reaction-badge"
          :class="{ 'reaction-badge--mine': r.mine }"
          @click="toggleReaction(message, r.reaction)"
        >
          {{ r.reaction }}
          <span class="reaction-badge-count">{{ r.count }}</span>
        </span>
      </template>
    </v-tooltip>
  </div>
</template>

<script lang="ts" setup>
  import type { Message, MessageReaction } from '@/types/message'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'

  defineProps<{
    message: Message
  }>()

  /** 切换表情反应：动作与滚动修正都在会话侧，组件只负责触发 */
  const ctx = useSessionContext()
  const toggleReaction = (message: Message, reaction: string) =>
    ctx.reactionRef.toggle(message, reaction)

  const reactionTooltip = (reaction: MessageReaction) => {
    const names = reaction.userNames ?? []
    return names.length ? names.join('、') : `共 ${reaction.count} 人`
  }
</script>

<style scoped>
  .reaction-badges {
    display: flex;
    flex-wrap: wrap;
    gap: 4px;
    margin-top: 4px;
    max-width: 100%;
  }
  .reaction-badge {
    display: inline-flex;
    align-items: center;
    gap: 3px;
    padding: 1px 8px;
    border: 1px solid rgba(var(--v-theme-on-surface), 0.18);
    border-radius: 999px;
    font-size: 12px;
    line-height: 18px;
    color: rgba(var(--v-theme-on-surface), 0.7);
    background-color: rgb(var(--v-theme-surface));
    cursor: pointer;
    user-select: none;
    transition:
      background-color 0.12s ease,
      border-color 0.12s ease;
  }
  .reaction-badge:hover {
    background-color: rgba(var(--v-theme-on-surface), 0.06);
  }
  .reaction-badge--mine {
    color: rgb(var(--v-theme-primary));
    border-color: rgba(var(--v-theme-primary), 0.45);
    background-color: rgba(var(--v-theme-primary), 0.1);
  }
  .reaction-badge--mine:hover {
    background-color: rgba(var(--v-theme-primary), 0.16);
  }
  .reaction-badge-count {
    font-weight: 600;
  }
</style>
