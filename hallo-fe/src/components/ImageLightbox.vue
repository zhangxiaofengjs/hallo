<template>
  <Teleport to="body">
    <v-overlay
      v-model="visible"
      class="align-center justify-center"
      scroll-strategy="none"
      persistent
    >
      <div
        class="lightbox-wrapper"
        tabindex="0"
        ref="wrapperRef"
      >
        <!-- Toolbar -->
        <div class="lightbox-toolbar">
          <span class="text-body-2 text-white text-truncate">{{ currentFileName }}</span>
          <v-spacer />
          <v-btn
            icon="mdi-rotate-left"
            variant="text"
            size="small"
            color="white"
            @click="rotateLeft"
          />
          <v-btn
            icon="mdi-rotate-right"
            variant="text"
            size="small"
            color="white"
            @click="rotateRight"
          />
          <v-divider vertical />
          <v-btn
            icon="mdi-magnify-minus"
            variant="text"
            size="small"
            color="white"
            :disabled="zoomLevel <= 0.1"
            @click="zoomOut"
          />
          <span class="text-white text-caption" style="min-width: 48px; text-align: center;">{{ zoomPercent }}</span>
          <v-btn
            icon="mdi-magnify-plus"
            variant="text"
            size="small"
            color="white"
            :disabled="zoomLevel >= 5"
            @click="zoomIn"
          />
          <v-btn
            icon="mdi-magnify"
            variant="text"
            size="small"
            color="white"
            :disabled="zoomLevel === 1"
            @click="resetZoom"
            title="适应窗口"
          />
          <v-divider vertical />
          <v-btn
            icon="mdi-download"
            variant="text"
            size="small"
            color="white"
            @click="handleDownload"
          />
          <v-divider vertical />
          <v-btn
            icon="mdi-pencil"
            variant="text"
            size="small"
            color="white"
            @click="handleEditImage"
            title="编辑图片"
          />
          <v-btn
            icon="mdi-close"
            variant="text"
            size="small"
            color="white"
            @click="close"
          />
        </div>

        <!-- Main content area -->
        <div class="lightbox-content">
          <div
            ref="containerRef"
            class="lightbox-image-container can-pan"
            :class="{'is-dragging': isDragging }"
            @wheel.prevent="handleWheel"
            @mousedown="onMouseDown"
            @mousemove="onMouseMove"
            @mouseup="onMouseUp"
            @mouseleave="onMouseUp"
            @dblclick="close"
          >
            <img
              ref="imageRef"
              :src="currentUrl"
              :alt="currentFileName"
              class="lightbox-image"
              :style="imageStyle"
              draggable="false"
              @load="onImageLoad"
              @dragstart.prevent
            />
          </div>
        </div>

        <!-- Bottom nav + counter -->
        <div class="lightbox-counter">
          <template v-if="images.length > 1">
            <v-btn
              icon="mdi-chevron-left"
              variant="text"
              size="small"
              color="white"
              :disabled="currentIndex <= 0"
              @click="prev"
            />
            <span class="text-white lightbox-counter-text">{{ currentIndex + 1 }} / {{ images.length }}</span>
            <v-btn
              icon="mdi-chevron-right"
              variant="text"
              size="small"
              color="white"
              :disabled="currentIndex >= images.length - 1"
              @click="next"
            />
          </template>
          <span v-else class="text-white">{{ currentIndex + 1 }} / {{ images.length }}</span>
        </div>
      </div>
    </v-overlay>
  </Teleport>
</template>

<script lang="ts" setup>
import { ref, computed, watch, onMounted, onUnmounted, nextTick } from 'vue'
import { type Message, type FileAttachment } from '@/types/message'
import fileService from '@/services/fileService'
import { downloadFile } from '@/utils/downloadUtil'

interface Props {
  modelValue: boolean
  images: Message[]
  initialIndex?: number
}

const props = withDefaults(defineProps<Props>(), {
  initialIndex: 0,
})

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  'edit': [message: Message]
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (val: boolean) => emit('update:modelValue', val),
})

const currentIndex = ref(0)
const rotation = ref(0)
const zoomLevel = ref(1)
const wrapperRef = ref<HTMLDivElement>()
const imageRef = ref<HTMLImageElement>()
const naturalWidth = ref(0)
const naturalHeight = ref(0)

const zoomPercent = computed(() => `${Math.round(zoomLevel.value * 100)}%`)

const onImageLoad = () => {
  if (imageRef.value) {
    naturalWidth.value = imageRef.value.naturalWidth
    naturalHeight.value = imageRef.value.naturalHeight
  }
}

const parseAttachment = (content: string): FileAttachment => {
  try {
    return JSON.parse(content) as FileAttachment
  } catch {
    return { url: '', fileName: 'unknown', fileSize: 0, mimeType: 'application/octet-stream' }
  }
}

const getAttachment = (msg: Message): FileAttachment => {
  return msg.file || parseAttachment(msg.content)
}

const currentMsg = computed(() => props.images[currentIndex.value])

const currentUrl = computed(() => {
  const msg = currentMsg.value
  if (!msg) return ''
  return fileService.getFileUrl(getAttachment(msg))
})

const currentFileName = computed(() => {
  const msg = currentMsg.value
  if (!msg) return ''
  return getAttachment(msg).fileName
})

// —— 拖拽平移（CSS transform translate，无方向限制）——
const isDragging = ref(false)
const panX = ref(0)
const panY = ref(0)
const dragStartX = ref(0)
const dragStartY = ref(0)
const panStartX = ref(0)
const panStartY = ref(0)

const onMouseDown = (e: MouseEvent) => {
  isDragging.value = true
  dragStartX.value = e.clientX
  dragStartY.value = e.clientY
  panStartX.value = panX.value
  panStartY.value = panY.value
  e.preventDefault()
}

const onMouseMove = (e: MouseEvent) => {
  if (!isDragging.value) return
  panX.value = panStartX.value + (e.clientX - dragStartX.value)
  panY.value = panStartY.value + (e.clientY - dragStartY.value)
}

const onMouseUp = () => {
  isDragging.value = false
}

const resetPan = () => {
  panX.value = 0
  panY.value = 0
}

// —— 缩放 & 平移样式 ——
const imageStyle = computed(() => {
  const style: Record<string, string> = {}

  // 旋转 + 平移通过 CSS transform
  const transforms: string[] = []
  if (rotation.value !== 0) {
    transforms.push(`rotate(${rotation.value}deg)`)
  }
  if (panX.value !== 0 || panY.value !== 0) {
    transforms.push(`translate(${panX.value}px, ${panY.value}px)`)
  }
  if (transforms.length > 0) {
    style.transform = transforms.join(' ')
  }

  if (naturalWidth.value > 0 && zoomLevel.value !== 1) {
    // 按原始尺寸 × 缩放比 渲染真实像素
    style.width = `${Math.round(naturalWidth.value * zoomLevel.value)}px`
    style.height = 'auto'
    if (zoomLevel.value > 1) {
      // 放大时需要解除容器约束让图片溢出
      style.maxWidth = 'none'
      style.maxHeight = 'none'
    }
  }
  return style
})

const close = () => {
  visible.value = false
}

const prev = () => {
  if (currentIndex.value > 0) {
    currentIndex.value--
    rotation.value = 0
    zoomLevel.value = 1
    resetPan()
  }
}

const next = () => {
  if (currentIndex.value < props.images.length - 1) {
    currentIndex.value++
    rotation.value = 0
    zoomLevel.value = 1
    resetPan()
  }
}

const rotateLeft = () => {
  rotation.value -= 90
}

const rotateRight = () => {
  rotation.value += 90
}

const zoomIn = () => {
  if (zoomLevel.value < 5) {
    zoomLevel.value = Math.min(5, Math.round((zoomLevel.value + 0.5) * 100) / 100)
  }
}

const zoomOut = () => {
  if (zoomLevel.value > 0.1) {
    zoomLevel.value = Math.max(0.1, Math.round((zoomLevel.value - 0.5) * 100) / 100)
  }
}

const resetZoom = () => {
  zoomLevel.value = 1
  resetPan()
}


const handleEditImage = () => {
  const msg = currentMsg.value
  if (!msg) return
  emit('edit', msg)
}

const handleDownload = () => {
  const msg = currentMsg.value
  if (!msg) return
  const attachment = getAttachment(msg)
  downloadFile(fileService.getFileUrl(attachment), { fileName: attachment.fileName })
}

const handleWheel = (event: WheelEvent) => {
  if (event.deltaY < 0) {
    zoomIn()
  } else {
    zoomOut()
  }
}

const handleKeydown = (event: KeyboardEvent) => {
  if (!visible.value) return

  switch (event.key) {
    case 'Escape':
      close()
      break
    case 'ArrowLeft':
      prev()
      break
    case 'ArrowRight':
      next()
      break
  }
}

watch(
  () => props.modelValue,
  (val) => {
    if (val) {
      currentIndex.value = props.initialIndex
      rotation.value = 0
      zoomLevel.value = 1
      resetPan()
      nextTick(() => {
        wrapperRef.value?.focus()
      })
    }
  }
)

// 切图时重置 + 重新读取尺寸
watch(currentIndex, () => {
  resetPan()
  naturalWidth.value = 0
  naturalHeight.value = 0
})

onMounted(() => {
  window.addEventListener('keydown', handleKeydown)
})

onUnmounted(() => {
  window.removeEventListener('keydown', handleKeydown)
})
</script>

<style scoped>
.lightbox-wrapper {
  display: flex;
  flex-direction: column;
  width: 100vw;
  height: 100vh;
  outline: none;
}

.lightbox-toolbar {
  display: flex;
  align-items: center;
  padding: 8px 16px;
  background: rgba(0, 0, 0, 0.4);
  flex-shrink: 0;
  gap: 6px;
}

.lightbox-toolbar .text-body-2 {
  max-width: 300px;
}

.lightbox-content {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: 1;
  min-height: 0;
  padding: 0 16px;
}

.lightbox-image-container {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: 1;
  min-height: 0;
  height: 100%;
  overflow: hidden;
  cursor: grab;
}

.lightbox-image-container.is-dragging {
  cursor: grabbing;
}

.lightbox-image {
  /* margin:auto 居中：图片小于容器时居中，大于容器时 margin 变为 0 可自由滚动 */
  margin: auto;
  max-width: 100%;
  max-height: 100%;
  object-fit: contain;
  border-radius: 4px;
  user-select: none;
  flex-shrink: 0;
}

.lightbox-counter {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  padding: 8px 16px;
  background: rgba(0, 0, 0, 0.4);
  flex-shrink: 0;
  font-size: 14px;
  user-select: none;
}

.lightbox-counter-text {
  min-width: 48px;
  text-align: center;
}
</style>
