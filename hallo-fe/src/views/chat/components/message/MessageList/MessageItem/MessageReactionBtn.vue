<template>
  <div
    class="reaction-btn"
    :class="{ 'reaction-btn--hidden': !show }"
    @mouseenter="open"
    @click="open"
  >
    <v-icon icon="mdi-emoticon-outline" size="small" />
  </div>
</template>

<script lang="ts" setup>
  import type { Message } from '@/types/message'

  const props = defineProps<{
    /** 是否显示（悬停态） */
    show: boolean
    /** 要对哪条消息加表情 */
    message: Message
  }>()

  const emit = defineEmits<{
    /** 以按钮自身为锚点，请列表打开共享表情选择器 */
    open: [message: Message, anchorEl: HTMLElement]
  }>()

  const open = (event: MouseEvent) => {
    emit('open', props.message, event.currentTarget as HTMLElement)
  }
</script>

<style scoped>
  .reaction-btn {
    display: flex;
    align-items: center;
    justify-content: center;
    flex-shrink: 0;
    color: rgba(var(--v-theme-on-surface), 0.5);
    cursor: pointer;
    transition: opacity 0.15s ease;
  }
  .reaction-btn:hover {
    color: rgba(var(--v-theme-on-surface), 0.8);
  }
  .reaction-btn--hidden {
    opacity: 0;
    visibility: hidden;
  }
</style>
