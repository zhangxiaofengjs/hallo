<template>
  <NodeViewWrapper as="span" class="inline-image-node">
    <img
      class="inline-image-thumb"
      :src="props.node.attrs.src"
      :alt="props.node.attrs.fileName || ''"
      draggable="true"
    />
    <span class="inline-image-actions" contenteditable="false">
      <button
        type="button"
        class="inline-image-btn"
        title="编辑图片"
        @mousedown.prevent="handleEdit"
      >
        ✎
      </button>
      <button type="button" class="inline-image-btn" title="删除" @mousedown.prevent="handleDelete">
        ✕
      </button>
    </span>
  </NodeViewWrapper>
</template>

<script setup lang="ts">
  import type { InlineImageStorage } from '@/editor/extensions/inlineImageExtension'
  import { NodeViewWrapper, nodeViewProps } from '@tiptap/vue-3'

  const props = defineProps(nodeViewProps)

  function handleEdit() {
    ;(props.editor.storage as InlineImageStorage).onEdit?.({
      tempId: props.node.attrs.tempId,
      src: props.node.attrs.src,
      fileName: props.node.attrs.fileName || 'image.png',
      mimeType: props.node.attrs.mimeType || '',
    })
  }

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
    // 节点已删除，本地预览 URL 不再被引用，回收
    if (typeof src === 'string' && src.startsWith('blob:')) {
      URL.revokeObjectURL(src)
    }
  }
</script>

<style scoped>
  /* 行内图片：嵌在文字流中，与文字底部对齐，hover 显示编辑/删除按钮 */
  .inline-image-node {
    position: relative;
    display: inline-block;
    /* 图片底边与文字底边对齐 */
    vertical-align: bottom;
    line-height: 0;
    margin: 0 2px;
    padding: 0 2px;
  }
  .inline-image-thumb {
    /* block 消除行内图片的基线间隙，节点高度精确等于图片 */
    display: block;
    max-width: 100px;
    max-height: 100px;
    min-width: 100px;
    min-height: 50px;
  }
  .inline-image-actions {
    position: absolute;
    top: 4px;
    right: 4px;
    display: flex;
    gap: 4px;
    opacity: 0;
    transition: opacity 0.15s ease;
  }
  .inline-image-node:hover .inline-image-actions {
    opacity: 1;
  }
  .inline-image-btn {
    width: 22px;
    height: 22px;
    border: none;
    border-radius: 50%;
    background: rgba(0, 0, 0, 0.55);
    color: #fff;
    font-size: 12px;
    line-height: 22px;
    text-align: center;
    cursor: pointer;
    padding: 0;
  }
  .inline-image-btn:hover {
    background: rgba(0, 0, 0, 0.8);
  }
</style>
