<template>
  <div class="segment-block message-quote">
    <div class="message-quote-header">
      <span class="message-quote-name">
        {{ seg.fromNickname || seg.fromUid }}
      </span>
      <span v-if="quoteTime" class="message-quote-time">
        {{ quoteTime }}
      </span>
      <button
        v-if="seg.messageId"
        type="button"
        class="message-quote-jump"
        title="跳转到原消息"
        aria-label="跳转到原消息"
        @click.stop="onQuoteJump"
      >
        <v-icon icon="mdi-crosshairs-gps" size="13" />
      </button>
    </div>
    <QuoteSegmentContent class="message-quote-body" :segments="seg.content" />
  </div>
</template>

<script lang="ts" setup>
  import type { QuoteSegment } from '@/types/message'
  import { toHumanTime } from '@/utils/dateUtil'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'
  import type { SegmentViewProps } from '@/views/chat/types/messageSegmentView'
  import { computed } from 'vue'
  import QuoteSegmentContent from './QuoteSegmentContent.vue'

  const props = defineProps<SegmentViewProps<QuoteSegment>>()

  const ctx = useSessionContext()

  const quoteTime = computed(() => toHumanTime(props.seg.timestamp))

  const onQuoteJump = () => {
    if (props.seg.messageId) ctx.jumpToMessage(props.seg.messageId)
  }
</script>

<style scoped>
  .message-quote {
    border: 1px solid rgba(var(--v-theme-primary), 0.45);
    border-left-width: 3px;
    background: rgba(var(--v-theme-primary), 0.04);
    border-radius: 6px;
    padding: 6px 10px;
    max-width: 100%;
  }
  .message-quote-jump {
    flex-shrink: 0;
    width: 18px;
    height: 18px;
    margin-left: auto;
    border: none;
    border-radius: 3px;
    background: transparent;
    color: rgba(var(--v-theme-on-surface), 0.45);
    cursor: pointer;
    padding: 0;
    display: inline-flex;
    align-items: center;
    justify-content: center;
  }
  .message-quote-jump:hover {
    background: rgba(var(--v-theme-primary), 0.1);
    color: rgb(var(--v-theme-primary));
  }
  .message-quote-header {
    display: flex;
    align-items: baseline;
    gap: 8px;
    margin-bottom: 2px;
  }
  .message-quote-name {
    font-size: 12px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.78);
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  .message-quote-time {
    flex-shrink: 0;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }
</style>
