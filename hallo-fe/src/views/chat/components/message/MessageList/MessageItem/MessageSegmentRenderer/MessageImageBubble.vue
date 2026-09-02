<template>
  <div :class="compact ? 'image-bubble-compact' : 'image-bubble'">
    <!-- 图片加载失败（有 URL 但请求出错） -->
    <div
      v-if="attachment && hasValidUrl && imageError"
      :class="compact ? 'image-placeholder-compact rounded' : 'image-placeholder rounded'"
    >
      <v-icon icon="mdi-image-off" color="grey" :size="compact ? 32 : 48" />
    </div>
    <!-- 有有效附件和 URL（正常加载中/已加载） -->
    <template v-else-if="attachment && hasValidUrl">
      <div class="image-thumb-wrapper">
        <!-- 加载中覆盖层（绝对定位，不影响图片布局） -->
        <div
          v-if="!imageLoaded"
          :class="compact ? 'image-overlay-compact rounded' : 'image-overlay rounded'"
        >
          <v-progress-circular indeterminate color="grey" :size="compact ? 16 : 24" />
        </div>
        <!-- 图片始终在布局流中，加载时 visibility:hidden 占位 -->
        <img
          :src="attachment!.url"
          :class="compact ? 'image-thumb-compact rounded' : 'image-thumb rounded'"
          :style="{ visibility: imageLoaded ? 'visible' : 'hidden' }"
          @load="onLoad"
          @error="onError"
          @click="handleClick"
        />
      </div>
    </template>
    <!-- 已上传等待服务端回执（有 fileUid 但无 url） -->
    <div
      v-else-if="attachment?.fileUid"
      :class="compact ? 'image-placeholder-compact rounded' : 'image-placeholder rounded'"
    >
      <v-progress-circular indeterminate color="grey" :size="compact ? 16 : 24" />
    </div>
    <!-- 无附件或无有效 URL -->
    <div
      v-else
      :class="compact ? 'image-placeholder-compact rounded' : 'image-placeholder rounded'"
    >
      <v-icon icon="mdi-image-off" color="grey" :size="compact ? 20 : 32" />
    </div>
  </div>
</template>

<script lang="ts" setup>
  import type { ImageSegment } from '@/types/message'
  import { computed, onUnmounted, ref, watch } from 'vue'

  const LOAD_TIMEOUT_MS = 5000

  const props = defineProps<{
    attachment: ImageSegment | null
    compact?: boolean
  }>()

  const emit = defineEmits<{
    click: []
    loaded: []
    error: []
  }>()

  const imageLoaded = ref(false)
  const imageError = ref(false)
  let loadTimer: ReturnType<typeof setTimeout> | null = null

  const hasValidUrl = computed(() => !!props.attachment?.url)

  const clearTimer = () => {
    if (loadTimer !== null) {
      clearTimeout(loadTimer)
      loadTimer = null
    }
  }

  const startTimer = () => {
    clearTimer()
    loadTimer = setTimeout(() => {
      if (!imageLoaded.value) {
        imageError.value = true
        // 超时转失败占位同样会引起布局高度变化，通知父级重钉底部
        emit('error')
      }
    }, LOAD_TIMEOUT_MS)
  }

  const resetState = () => {
    clearTimer()
    imageLoaded.value = false
    imageError.value = false
  }

  const onLoad = () => {
    clearTimer()
    imageLoaded.value = true
    imageError.value = false
    emit('loaded')
  }

  const onError = () => {
    clearTimer()
    imageLoaded.value = false
    imageError.value = true
    // 失败切换到固定尺寸占位（200×150）会使消息块变高，通知父级重钉底部
    emit('error')
  }

  const handleClick = () => {
    if (imageLoaded.value) {
      emit('click')
    }
  }

  // url 变化时重置状态并重新计时
  watch(
    () => props.attachment?.url,
    (newUrl) => {
      if (newUrl) {
        resetState()
        startTimer()
      }
    },
    { immediate: true }
  )

  onUnmounted(() => {
    clearTimer()
  })
</script>

<style scoped>
  .image-bubble {
    display: inline-block;
    line-height: 0;
    vertical-align: bottom;
    margin: 0 2px;
  }
  .image-bubble-compact {
    display: inline-block;
    line-height: 0;
  }

  .image-thumb-wrapper {
    position: relative;
    display: inline-block;
    line-height: 0;
    /* 最小尺寸保底：图片加载前浏览器不知道尺寸，保证加载指示器可见 */
    min-width: 48px;
    min-height: 20px;
  }

  /* 覆盖层：加载中/加载失败时覆盖在图片上方 */
  .image-overlay {
    position: absolute;
    inset: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    background-color: #eeeeee;
    z-index: 1;
  }
  .image-overlay-compact {
    position: absolute;
    inset: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    background-color: #eeeeee;
    z-index: 1;
  }

  /* 单图：宽度跟随气泡（气泡最大 45% 面板，即 min(原始宽, 气泡宽)），高度封顶 260 避免过长 */
  .image-thumb {
    display: block;
    max-width: 100%;
    max-height: 160px;
    cursor: pointer;
  }
  /* 紧凑模式（网格中）：最大 140×180 */
  .image-thumb-compact {
    display: block;
    max-width: 140px;
    max-height: 180px;
    object-fit: cover;
    cursor: pointer;
  }

  /* 占位：等待服务端回执 / 无附件；窄面板时随气泡收缩，避免撑破 */
  .image-placeholder {
    width: 200px;
    max-width: 100%;
    height: 150px;
    display: flex;
    align-items: center;
    justify-content: center;
    background-color: #eeeeee;
  }
  .image-placeholder-compact {
    width: 140px;
    height: 140px;
    display: flex;
    align-items: center;
    justify-content: center;
    background-color: #eeeeee;
  }

  /* 黑天模式：加载/占位浅灰底改暗色 */
  .v-theme--dark .image-overlay,
  .v-theme--dark .image-overlay-compact,
  .v-theme--dark .image-placeholder,
  .v-theme--dark .image-placeholder-compact {
    background-color: rgba(255, 255, 255, 0.06);
  }
</style>
