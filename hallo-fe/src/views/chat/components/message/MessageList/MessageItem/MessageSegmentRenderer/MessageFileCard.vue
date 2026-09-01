<template>
  <div class="file-card d-flex align-center pa-2">
    <v-icon :icon="getFileIcon(attachment?.mimeType || '')" color="primary" />
    <div class="ml-2 flex-grow-1 text-left" style="min-width: 0">
      <div
        class="text-body-2 font-weight-medium text-truncate"
        style="max-width: 180px"
        :title="attachment?.fileName || '未知文件'"
      >
        {{ attachment?.fileName || '未知文件' }}
      </div>
      <div class="text-caption text-grey">
        {{ attachment?.fileSize != null ? formatFileSize(attachment.fileSize) : '文件已过期' }}
      </div>
    </div>
    <v-btn
      v-if="attachment"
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
import { formatFileSize, getFileIcon } from '@/utils/fileUtil'

  const toast = useToast()

  const props = defineProps<{
    attachment: FileSegment | null
  }>()

  const handleDownload = async () => {
    if (!props.attachment?.url) {
      toast.error('文件暂不可下载')
      return
    }
    try {
      await downloadFile(props.attachment.url, {
        fileName: props.attachment.fileName || '未知文件',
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
  /* 宽度由内容决定（fit-content），最宽不超过气泡（气泡最大 45% 面板），窄面板时随气泡收缩 */
  width: fit-content;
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
