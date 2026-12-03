<template>
  <img
    v-if="seg.url"
    class="message-media-image"
    :src="seg.url"
    :alt="seg.fileName || '图片'"
    @click="onImageClick"
    @error="handleImgError"
  />
</template>

<script lang="ts" setup>
  import { openImageEditor } from '@/composables/useImageEditorDialog'
  import { useLightbox } from '@/composables/useLightbox'
  import type { ImageSegment } from '@/types/message'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'
  import type { SegmentViewProps } from '@/views/chat/types/messageSegmentView'
  import { useSegmentMedia } from './useSegmentMedia'

  const props = defineProps<SegmentViewProps<ImageSegment>>()

  const ctx = useSessionContext()
  const { openLightbox } = useLightbox({
    getMessages: () => ctx.messageListRef.value?.messages ?? [],
    // 编辑结果作为待发送附件插入本面板输入区
    onEdit: (url, fileName) =>
      openImageEditor({
        imageUrl: url,
        fileName,
        onSave: (result) => ctx.chatInputRef.value?.insertInlineImage(result.file),
      }),
  })

  const { handleImgError } = useSegmentMedia()

  const onImageClick = () => {
    if (props.seg.url) openLightbox(props.message, props.seg.url)
  }
</script>

<style scoped>
  /* 结构化 IMAGE 段：与 markdown 内嵌图同规格；连续图片由渲染计划的断行控制分组 */
  .message-media-image {
    max-width: 100%;
    max-height: 160px;
    border-radius: 6px;
    cursor: pointer;
    display: inline-block;
    vertical-align: bottom;
    margin: 0 2px;
  }
</style>
