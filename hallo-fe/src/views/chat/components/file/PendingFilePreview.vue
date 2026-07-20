<template>
  <div v-if="files.length > 0" class="px-3 pt-2">
    <div class="d-flex flex-wrap" style="gap: 8px">
      <div
        v-for="(pf, index) in files"
        :key="index"
        class="pending-file-chip d-flex align-center position-relative"
      >
        <!-- 图片缩略图 -->
        <v-img
          v-if="isImage(pf.file.type)"
          :src="pf.previewUrl"
          width="56"
          height="56"
          cover
          class="rounded"
        />
        <!-- 其他文件图标+名称 -->
        <div v-else class="d-flex align-center pa-2">
          <v-icon :icon="getFileIcon(pf.file.type)" size="20" color="primary" />
          <span class="text-caption ml-1 text-truncate" style="max-width: 100px">
            {{ pf.file.name }}
          </span>
          <span class="text-caption text-grey ml-1">
            {{ formatFileSize(pf.file.size) }}
          </span>
        </div>
        <v-btn
          icon="mdi-close-circle"
          density="compact"
          variant="text"
          size="x-small"
          color="grey"
          class="pending-remove-btn"
          @click="$emit('remove', index)"
        />
      </div>
    </div>
  </div>
</template>

<script lang="ts" setup>
import { isImage, getFileIcon, formatFileSize } from '@/utils/fileUtil'
import type { PendingFile } from '@/views/chat/composables/file/useFileUpload'

defineProps<{
  files: PendingFile[]
}>()

defineEmits<{
  remove: [index: number]
}>()
</script>

<style scoped>
.pending-file-chip {
  position: relative;
  border: 1px solid #ddd;
  border-radius: 8px;
  background: #fff;
}

.pending-remove-btn {
  position: absolute;
  top: -6px;
  right: -6px;
  background: #fff;
  border-radius: 50%;
}
</style>
