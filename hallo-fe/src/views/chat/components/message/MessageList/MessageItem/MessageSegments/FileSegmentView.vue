<template>
  <div class="segment-block file-card d-flex align-center pa-2">
    <v-icon :icon="fileIcon" color="primary" />
    <div class="ml-2 flex-grow-1 text-left" style="min-width: 0">
      <div
        class="text-body-2 font-weight-medium text-truncate"
        style="max-width: 180px"
        :title="displayName"
      >
        {{ displayName }}
      </div>
    </div>
    <v-btn
      icon="mdi-download"
      density="comfortable"
      variant="text"
      size="small"
      class="ml-2 file-download-btn"
      aria-label="下载文件"
      tabindex="-1"
      @click.stop="handleDownload"
    />
  </div>
</template>

<script lang="ts" setup>
  import { useToast } from '@/composables/useToast'
  import type { FileSegment } from '@/types/message'
  import { downloadFile } from '@/utils/downloadUtil'
  import { fileIconFromName } from '@/utils/fileUtil'
  import type { SegmentViewProps } from '@/views/chat/types/messageSegmentView'
  import { computed } from 'vue'

  const props = defineProps<SegmentViewProps<FileSegment>>()

  const toast = useToast()

  const displayName = computed(() => props.seg.fileName?.trim() || '未知文件')

  /** 文件图标：文件卡仅持文件名+url（markdown 折入，无 MIME），按文件名扩展名归类，缺省通用文件图标。 */
  const fileIcon = computed(() => fileIconFromName(props.seg.fileName || props.seg.url || ''))

  const handleDownload = async () => {
    if (!props.seg.fileUid) {
      toast.error('文件暂不可下载')
      return
    }
    try {
      toast.info('文件正在下载, 请稍候...')
      await downloadFile(props.seg.fileUid, {
        fileName: displayName.value,
      })
    } catch {
      toast.error('文件已被清理或破损！')
    }
  }
</script>

<style scoped>
  .file-card {
    border: 1px solid #e0e0e0;
    border-radius: 8px;
    background: #fafafa;
    max-width: 100%;
  }

  .file-download-btn {
    /* 放大可点区域，便于点击 */
    min-width: 36px;
    min-height: 36px;
  }

  /* 黑天模式：文件卡片白底改暗色，避免白字落白底不可见 */
  .v-theme--dark .file-card {
    background: rgba(255, 255, 255, 0.06);
    border: 1px solid rgba(255, 255, 255, 0.12);
  }
</style>
