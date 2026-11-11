<template>
  <NodeViewWrapper as="span" class="inline-file-node">
    <span class="inline-file-label" contenteditable="false" :title="fileName">
      {{ fileName }}
    </span>
    <button
      type="button"
      class="inline-file-btn"
      title="删除"
      aria-label="删除文件"
      contenteditable="false"
      @mousedown.prevent="handleDelete"
    >
      ✕
    </button>
  </NodeViewWrapper>
</template>

<script setup lang="ts">
  import { NodeViewWrapper, nodeViewProps } from '@tiptap/vue-3'
  import { computed } from 'vue'

  const props = defineProps(nodeViewProps)

  const fileName = computed(() => props.node.attrs.fileName || '文件')

  function handleDelete() {
    const src = props.node.attrs.src
    if (props.deleteNode) {
      props.deleteNode()
    } else {
      const pos = props.getPos()
      if (typeof pos === 'number') {
        props.editor.view.dispatch(props.editor.state.tr.delete(pos, pos + props.node.nodeSize))
      }
    }
    if (typeof src === 'string' && src.startsWith('blob:')) {
      URL.revokeObjectURL(src)
    }
  }
</script>

<style scoped>
  .inline-file-node {
    position: relative;
    display: inline-flex;
    align-items: center;
    gap: 2px;
    max-width: 100%;
    vertical-align: bottom;
    margin: 0 2px;
    padding: 0 6px 0 8px;
    border-radius: 4px;
    background: rgba(var(--v-theme-primary), 0.1);
    color: rgb(var(--v-theme-primary));
    font-size: 15px;
    line-height: 1.5;
    cursor: default;
  }
  .inline-file-node:hover {
    background: rgba(var(--v-theme-primary), 0.18);
  }
  .inline-file-label {
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    word-break: normal;
  }
  .inline-file-btn {
    flex-shrink: 0;
    width: 16px;
    height: 16px;
    border: none;
    border-radius: 50%;
    background: transparent;
    color: rgb(var(--v-theme-primary));
    font-size: 12px;
    line-height: 16px;
    text-align: center;
    cursor: pointer;
    padding: 0;
  }
  .inline-file-btn:hover {
    background: rgba(var(--v-theme-primary), 0.2);
    color: rgb(var(--v-theme-primary));
  }
</style>
