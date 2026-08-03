<template>
  <div class="image-bubble">
    <!-- 有有效附件和 URL -->
    <template v-if="attachment && hasValidUrl">
      <div class="image-thumb-wrapper">
        <!-- 加载中占位 -->
        <div v-if="!imageLoaded && !imageError" class="image-placeholder rounded">
          <v-progress-circular indeterminate color="grey" size="24" />
        </div>
        <!-- 加载失败占位 -->
        <div v-else-if="imageError" class="image-placeholder rounded">
          <v-icon icon="mdi-image-off" color="grey" size="32" />
        </div>
        <!-- 图片（始终渲染以触发 load/error，加载完成后可见） -->
        <img
          :src="fileService.getFileUrl(attachment)"
          :class="imageLoaded ? 'image-thumb rounded cursor-pointer' : 'image-thumb-loading'"
          @load="onLoad"
          @error="onError"
          @click="handleClick"
        />
      </div>
    </template>
    <!-- 无附件或无有效 URL -->
    <div v-else class="image-placeholder rounded">
      <v-icon icon="mdi-image-off" color="grey" size="32" />
    </div>
  </div>
</template>

<script lang="ts" setup>
import { computed, ref } from 'vue'
import fileService from '@/services/fileService'
import type { FileAttachment } from '@/types/message'

const props = defineProps<{
  attachment: FileAttachment | null
}>()

const emit = defineEmits<{
  click: []
}>()

const imageLoaded = ref(false)
const imageError = ref(false)

const hasValidUrl = computed(() => {
  if (!props.attachment) return false
  const url = fileService.getFileUrl(props.attachment)
  return !!url
})

const onLoad = () => {
  imageLoaded.value = true
  imageError.value = false
}

const onError = () => {
  imageLoaded.value = false
  imageError.value = true
}

const handleClick = () => {
  if (imageLoaded.value) {
    emit('click')
  }
}
</script>

<style scoped>
.image-bubble {
  display: inline-block;
}

.image-thumb-wrapper {
  position: relative;
  display: inline-block;
  line-height: 0;
}

/* 占位：加载中 / 加载失败 */
.image-placeholder {
  width: 240px;
  height: 180px;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: #eeeeee;
}

/* 加载完成后显示图片，尺寸自适应（最大 240×320） */
.image-thumb {
  display: block;
  max-width: 240px;
  max-height: 320px;
}

/* 加载中图片隐藏但保留在 DOM 中以触发 load/error */
.image-thumb-loading {
  position: absolute;
  top: 0;
  left: 0;
  visibility: hidden;
  max-width: 240px;
  max-height: 320px;
}
</style>
