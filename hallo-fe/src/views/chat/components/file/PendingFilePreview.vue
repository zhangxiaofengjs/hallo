<template>
  <div v-if="files.length > 0" class="px-3 pt-2">
    <div class="d-flex flex-wrap" style="gap: 8px">
      <div
        v-for="(pf, index) in files"
        :key="index"
        class="pending-file-chip d-flex align-center position-relative"
      >
        <!-- 图片缩略图 -->
        <div v-if="isImage(pf.file.type)" class="pending-image-wrapper">
          <v-img
            :src="pf.previewUrl"
            width="56"
            height="56"
            cover
            class="rounded"
          />
          <v-btn
            icon="mdi-pencil"
            density="compact"
            variant="flat"
            size="x-small"
            color="rgba(0,0,0,0.55)"
            class="pending-edit-btn"
            @click.stop="$emit('edit', index)"
            title="编辑图片"
          />
        </div>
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
  edit: [index: number]
}>()
</script>

<style scoped>
.pending-file-chip {
  position: relative;
  border: 1px solid #ddd;
  border-radius: 8px;
  background: #fff;
}

.pending-image-wrapper {
  position: relative;
}

.pending-edit-btn {
  position: absolute;
  bottom: 2px;
  right: -6px;
  border-radius: 4px;
  min-width: 20px !important;
  width: 20px !important;
  height: 20px !important;
}

/* 强制白色图标，保证缩略图上的高对比度 */
.pending-edit-btn :deep(.v-btn__content),
.pending-edit-btn :deep(.v-icon) {
  color: #fff !important;
}

.pending-edit-btn:hover {
  background: rgba(0, 0, 0, 0.85) !important;
}

.pending-remove-btn {
  position: absolute;
  top: -6px;
  right: -6px;
  background: #fff;
  border-radius: 50%;
}
</style>
