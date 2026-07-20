<template>
  <div
    class="file-card d-flex align-center pa-2"
    :class="{ 'cursor-pointer': attachment }"
    @click="handleDownload"
  >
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
        {{ attachment ? formatFileSize(attachment.fileSize) : '文件已过期' }}
      </div>
    </div>
    <v-btn
      v-if="attachment"
      icon="mdi-download"
      density="compact"
      variant="text"
      size="small"
      class="ml-3"
      @click.stop="handleDownload"
    />
  </div>
</template>

<script lang="ts" setup>
import { getFileIcon, formatFileSize } from '@/utils/fileUtil'
import fileService from '@/services/fileService'
import { downloadFile } from '@/utils/downloadUtil'
import type { FileAttachment } from '@/types/message'

const props = defineProps<{
  attachment: FileAttachment | null
}>()

const handleDownload = () => {
  if (props.attachment) {
    downloadFile(fileService.getFileUrl(props.attachment), {
      fileName: props.attachment.fileName,
    })
  }
}
</script>

<style scoped>
.file-card {
  border: 1px solid #e0e0e0;
  border-radius: 8px;
  background: #fafafa;
  min-width: 220px;
  transition: background 0.15s ease;
}

.file-card:hover {
  background: #f0f0f0;
}
</style>
