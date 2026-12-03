<template>
  <NodeViewWrapper as="div" class="message-quote-node">
    <div class="message-quote-node-header">
      <span class="message-quote-node-name">{{ fromNickname }}</span>
      <span v-if="timeText" class="message-quote-node-time">{{ timeText }}</span>
      <button
        type="button"
        class="message-quote-node-remove"
        title="移除引用"
        @mousedown.prevent="handleDelete"
      >
        ✕
      </button>
    </div>
    <div class="message-quote-node-body">
      <QuoteSegmentContent :segments="content" />
    </div>
  </NodeViewWrapper>
</template>

<script setup lang="ts">
  import { toHumanTime } from '@/utils/dateUtil'
  import { normalizeQuoteContent } from '@/utils/messageTextUtil'
  import QuoteSegmentContent from '@/views/chat/components/message/MessageList/MessageItem/MessageSegments/QuoteSegmentContent.vue'
  import { NodeViewWrapper, nodeViewProps } from '@tiptap/vue-3'
  import { computed } from 'vue'

  const props = defineProps(nodeViewProps)

  const content = computed(() => normalizeQuoteContent(props.node.attrs.content))
  const fromNickname = computed(
    () => props.node.attrs.fromNickname || props.node.attrs.fromUid || ''
  )
  const timeText = computed(() => toHumanTime(Number(props.node.attrs.timestamp) || 0))

  function handleDelete() {
    if (props.deleteNode) {
      props.deleteNode()
      return
    }
    const pos = props.getPos()
    if (typeof pos === 'number') {
      props.editor.view.dispatch(props.editor.state.tr.delete(pos, pos + props.node.nodeSize))
    }
  }
</script>

<style scoped>
  /* 输入框引用卡片：只读，展示被引用消息发送者/时间与内容快照 */
  .message-quote-node {
    position: relative;
    margin: 2px 0 6px;
    padding: 6px 10px;
    border: 1px solid rgba(var(--v-theme-primary), 0.45);
    border-left-width: 3px;
    background: rgba(var(--v-theme-primary), 0.05);
    border-radius: 4px;
    font-size: 13px;
    color: rgba(var(--v-theme-on-surface), 0.72);
    user-select: none;
  }
  .message-quote-node.ProseMirror-selectednode {
    outline: 2px solid rgba(var(--v-theme-primary), 0.5);
    outline-offset: 1px;
  }
  .message-quote-node-header {
    display: flex;
    align-items: baseline;
    gap: 8px;
    margin-bottom: 2px;
    padding-right: 20px;
  }
  .message-quote-node-name {
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    font-size: 12px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.78);
  }
  .message-quote-node-time {
    flex-shrink: 0;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }
  .message-quote-node-body {
    max-height: 200px;
    overflow: hidden;
  }
  .message-quote-node-remove {
    position: absolute;
    top: 4px;
    right: 4px;
    width: 20px;
    height: 20px;
    border: none;
    border-radius: 50%;
    background: transparent;
    color: rgba(var(--v-theme-on-surface), 0.5);
    font-size: 12px;
    line-height: 20px;
    text-align: center;
    cursor: pointer;
    padding: 0;
    opacity: 0;
    transition: opacity 0.15s ease;
  }
  .message-quote-node:hover .message-quote-node-remove {
    opacity: 1;
  }
  .message-quote-node-remove:hover {
    background: rgba(var(--v-theme-on-surface), 0.1);
    color: rgba(var(--v-theme-on-surface), 0.8);
  }
</style>
