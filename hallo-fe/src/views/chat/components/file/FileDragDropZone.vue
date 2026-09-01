<template>
  <div
    class="h-100 position-relative file-drag-drop-zone"
    @dragover="handleDragOver"
    @dragleave="handleDragLeave"
    @drop="handleDrop"
  >
    <!-- 拖入文件时全面板遮罩提示（pointer-events: none 不拦截拖放） -->
    <div v-if="isDragover" class="drag-overlay d-flex flex-column justify-center align-center">
      <v-icon icon="mdi-cloud-upload" size="64" class="mb-3" />
      <div class="text-h5 font-weight-bold mb-1">释放以发送文件</div>
      <div class="text-body-1">支持图片、文档、压缩包等任意文件</div>
    </div>
    <slot />
  </div>
</template>

<script lang="ts" setup>
  import { useToast } from '@/composables/useToast'
  import { ref } from 'vue'

  const emit = defineEmits<{
    /** 文件拖入并松开时触发（已过滤文件夹），由面板侧 addPendingFiles 加入对应会话的待发送列表 */
    'drop-files': [files: File[]]
  }>()

  const toast = useToast()

  const isDragover = ref(false)

  const handleDragOver = (event: DragEvent) => {
    event.preventDefault()
    event.stopPropagation()
    if (event.dataTransfer) {
      event.dataTransfer.dropEffect = 'copy'
    }
    isDragover.value = true
  }

  const handleDragLeave = (event: DragEvent) => {
    event.preventDefault()
    event.stopPropagation()
    const target = event.currentTarget as HTMLElement | null
    const related = event.relatedTarget as Node | null
    // 仅在真正离开容器时才关闭，避免子元素触发 dragleave 误关
    if (!target || !related || !target.contains(related)) {
      isDragover.value = false
    }
  }

  const handleDrop = (event: DragEvent) => {
    event.preventDefault()
    event.stopPropagation()
    isDragover.value = false

    const items = event.dataTransfer?.items
    if (!items || items.length === 0) return

    // 检查是否包含文件夹，文件夹不允许拖入发送
    for (let i = 0; i < items.length; i++) {
      const item = items[i]
      if (item.kind === 'file') {
        // webkitGetAsEntry 可区分文件和文件夹（Chrome/Edge/Safari）
        const entry = item.webkitGetAsEntry?.()
        if (entry && entry.isDirectory) {
          toast.info('不支持发送文件夹，请选择文件')
          return
        }
        // 降级处理（Firefox 等不支持 webkitGetAsEntry）：文件夹的 getAsFile 返回 null
        if (!entry && !item.getAsFile()) {
          toast.info('不支持发送文件夹，请选择文件')
          return
        }
      }
    }

    const files = event.dataTransfer?.files
    if (!files || files.length === 0) return
    emit('drop-files', Array.from(files))
  }
</script>

<style scoped>
  .drag-overlay {
    position: absolute;
    top: 0;
    left: 0;
    right: 0;
    bottom: 0;
    background: rgba(0, 0, 0, 0.35);
    z-index: 20;
    border: 3px dashed rgba(255, 255, 255, 0.5);
    border-radius: 0;
    pointer-events: none;
    backdrop-filter: blur(1px);
    color: #fff;
    letter-spacing: 0.5px;
  }
</style>
