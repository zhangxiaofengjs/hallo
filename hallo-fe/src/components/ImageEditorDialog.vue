<template>
  <v-overlay
    v-model="visible"
    class="align-center justify-center"
    scroll-strategy="none"
    persistent
  >
    <v-sheet
      class="editor-sheet"
      :class="{ 'editor-sheet--saving': isClosing }"
      :style="sheetStyle"
    >
      <!-- 工具栏 -->
      <div class="editor-toolbar px-3 py-1">
        <div class="toolbar-main d-flex align-center flex-wrap ga-1">
          <!-- 标签组 -->
          <span class="toolbar-section">
            <span class="toolbar-label">图像编辑</span>
            <v-menu v-model="showTips" :close-on-content-click="false" offset-y>
              <template #activator="{ props }">
                <v-btn
                  icon="mdi-help-circle-outline"
                  size="x-small"
                  density="compact"
                  variant="text"
                  class="tips-btn"
                  v-bind="props"
                />
              </template>
              <v-sheet class="tips-popup pa-3" rounded="md" elevation="6">
                <!-- ============================================ -->
                <!-- ↓↓↓ 在这里写使用提示内容 ↓↓↓ -->
                <!-- ============================================ -->
                <div class="tips-content">
                  <div class="tips-title">Tips</div>
                  <div class="tips-item">
                    <kbd>1-9</kbd>
                    切换工具
                  </div>
                  <div class="tips-item">
                    <kbd>Ctrl+Z</kbd>
                    撤销
                  </div>
                  <div class="tips-item">
                    <kbd>Ctrl+Y</kbd>
                    <kbd>Ctrl+Shift+Z</kbd>
                    重做
                  </div>
                  <div class="tips-item">
                    <kbd>Ctrl+滚轮</kbd>
                    放大/缩小图片
                  </div>
                  <div class="tips-item">
                    <kbd>Ctrl+R</kbd>
                    取消放大/缩小
                  </div>
                  <div class="tips-item">
                    <kbd>Ctrl+Enter</kbd>
                    退出文字编辑
                  </div>
                  <div class="tips-item">
                    <kbd>Shift</kbd>
                    铅笔/荧光笔下按住画直线
                  </div>
                  <div class="tips-item">
                    <kbd>Backspace</kbd>
                    <kbd>Delete</kbd>
                    删除选中目标
                  </div>
                  <div class="tips-item">
                    <kbd>Esc</kbd>
                    关闭编辑器
                  </div>
                </div>
                <!-- ============================================ -->
                <!-- ↑↑↑ 提示内容结束 ↑↑↑ -->
                <!-- ============================================ -->
              </v-sheet>
            </v-menu>
            <span class="toolbar-div" />
          </span>

          <!-- 模式工具组 -->
          <span class="toolbar-section">
            <div
              class="tool-btn-wrapper"
              :class="{ 'tool-btn-wrapper--active': activeTool === 'pointer' }"
            >
              <v-btn
                icon="mdi-cursor-default"
                size="small"
                variant="text"
                @click="activeTool = 'pointer'"
                title="选择 (1)"
              />
            </div>
            <div
              class="tool-btn-wrapper"
              :class="{ 'tool-btn-wrapper--active': activeTool === 'pencil' }"
            >
              <v-btn
                icon="mdi-pencil"
                size="small"
                variant="text"
                @click="activeTool = 'pencil'"
                title="铅笔 (2)"
              />
            </div>
            <div
              class="tool-btn-wrapper"
              :class="{ 'tool-btn-wrapper--active': activeTool === 'highlighter' }"
            >
              <v-btn
                icon="mdi-marker"
                size="small"
                variant="text"
                @click="activeTool = 'highlighter'"
                title="荧光笔 (3)"
              />
            </div>
            <span class="toolbar-div" />
          </span>

          <!-- 形状工具组 -->
          <span class="toolbar-section">
            <div
              class="tool-btn-wrapper"
              :class="{ 'tool-btn-wrapper--active': activeTool === 'rectangle' }"
            >
              <v-btn
                icon="mdi-rectangle-outline"
                size="small"
                variant="text"
                @click="activeTool = 'rectangle'"
                title="矩形 (4)"
              />
            </div>
            <div
              class="tool-btn-wrapper"
              :class="{ 'tool-btn-wrapper--active': activeTool === 'circle' }"
            >
              <v-btn
                icon="mdi-circle-outline"
                size="small"
                variant="text"
                @click="activeTool = 'circle'"
                title="圆形 (5)"
              />
            </div>
            <div
              class="tool-btn-wrapper"
              :class="{ 'tool-btn-wrapper--active': activeTool === 'arrow' }"
            >
              <v-btn
                icon="mdi-arrow-top-right"
                size="small"
                variant="text"
                @click="activeTool = 'arrow'"
                title="箭头 (6)"
              />
            </div>
            <div
              class="tool-btn-wrapper"
              :class="{ 'tool-btn-wrapper--active': activeTool === 'line' }"
            >
              <v-btn
                icon="mdi-vector-line"
                size="small"
                variant="text"
                @click="activeTool = 'line'"
                title="直线 (7)"
              />
            </div>
            <div
              class="tool-btn-wrapper"
              :class="{ 'tool-btn-wrapper--active': activeTool === 'text' }"
            >
              <v-btn
                icon="mdi-format-text"
                size="small"
                variant="text"
                @click="activeTool = 'text'"
                title="文字 (8)"
              />
            </div>
            <span class="toolbar-div" />
          </span>

          <!-- 裁剪工具组 -->
          <span class="toolbar-section">
            <div
              class="tool-btn-wrapper"
              :class="{ 'tool-btn-wrapper--active': activeTool === 'crop' }"
            >
              <v-btn
                icon="mdi-crop"
                size="small"
                variant="text"
                @click="activeTool = 'crop'"
                title="裁剪 (9)"
              />
            </div>
            <span class="toolbar-div" />
          </span>

          <!-- 颜色组 -->
          <span v-if="showColorControls" class="toolbar-section">
            <div class="color-controls d-flex align-center position-relative" style="gap: 3px">
              <v-btn
                v-for="c in colorPresets"
                :key="c"
                :color="c"
                width="24"
                height="24"
                density="compact"
                variant="flat"
                class="pa-0"
                style="min-width: 24px; border: 2px solid transparent"
                :style="{
                  borderColor: brushColor === c ? '#000' : 'transparent',
                  boxShadow: c === '#FFFFFF' ? 'inset 0 0 0 1px #ccc' : 'none',
                }"
                @click="brushColor = c"
              />
              <v-menu v-model="showColorPicker" :close-on-content-click="false">
                <template #activator="{ props }">
                  <v-btn
                    icon="mdi-palette"
                    size="small"
                    density="compact"
                    variant="text"
                    v-bind="props"
                  />
                </template>
                <v-color-picker v-model="brushColor" mode="rgba" width="240" elevation="4" />
              </v-menu>
            </div>
            <span class="toolbar-div" />
          </span>

          <!-- 粗细调节组 -->
          <span v-if="showWidthSlider" class="toolbar-section">
            <div class="width-control">
              <span class="width-label">细</span>
              <v-slider
                v-model="brushWidthVal"
                :min="1"
                :max="30"
                :step="1"
                density="compact"
                hide-details
                thumb-size="12"
                class="width-slider-inline"
              />
              <span class="width-label">粗</span>
              <span class="width-value">{{ brushWidth }}</span>
            </div>
          </span>
        </div>

        <div class="toolbar-actions">
          <!-- 撤销 / 重做 -->
          <v-btn
            icon="mdi-undo"
            size="small"
            variant="text"
            :disabled="!canUndo"
            @click="doUndo"
            title="撤销 (Ctrl+Z)"
          />
          <v-btn
            icon="mdi-redo"
            size="small"
            variant="text"
            :disabled="!canRedo"
            @click="doRedo"
            title="重做 (Ctrl+Y)"
          />

          <span class="toolbar-div" />

          <!-- 保存 -->
          <v-btn
            icon="mdi-check"
            variant="text"
            color="success"
            :loading="isSaving"
            @click="doSave"
            title="完成"
          />
          <!-- 关闭 -->
          <v-btn icon="mdi-close" variant="text" @click="close" title="取消" />
        </div>
      </div>

      <!-- 画布区域 -->
      <div class="editor-canvas-wrapper">
        <canvas ref="canvasRef" class="editor-canvas" />
        <!-- 加载 / 错误遮罩 -->
        <div v-if="isLoading" class="canvas-overlay">
          <v-progress-circular indeterminate color="primary" />
        </div>
        <div v-else-if="loadError" class="canvas-overlay">
          <v-icon icon="mdi-alert-circle" size="48" class="mb-2" />
          <span>图片加载失败</span>
        </div>
      </div>
    </v-sheet>
  </v-overlay>
</template>

<script lang="ts" setup>
  import { useComDialog as useConfirmDialog } from '@/composables/useComDialog'
  import { useImageEditor, type EditorTool, type EditResult } from '@/composables/useImageEditor'
  import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'

  interface Props {
    modelValue: boolean
    imageUrl: string
    fileName?: string
  }

  const props = withDefaults(defineProps<Props>(), {
    fileName: 'edited-image.png',
  })

  const emit = defineEmits<{
    'update:modelValue': [boolean]
    save: [EditResult]
  }>()

  // ---- 状态 ----
  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  const canvasRef = ref<HTMLCanvasElement>()
  const showColorPicker = ref(false)
  const showTips = ref(false)
  const isSaving = ref(false)
  const isClosing = ref(false)

  // 响应式窗口尺寸，使 sheetStyle 随浏览器缩放重新计算
  const windowWidth = ref(window.innerWidth)
  const windowHeight = ref(window.innerHeight)
  function onWindowResize() {
    windowWidth.value = window.innerWidth
    windowHeight.value = window.innerHeight
  }

  const {
    currentTool,
    canUndo,
    canRedo,
    brushColor,
    brushWidth,
    isLoading,
    loadError,
    setTool,
    undo,
    redo,
    save,
    destroy,
    init,
    imageWidth,
    imageHeight,
    resetZoom,
  } = useImageEditor(canvasRef)

  // 动态面板尺寸：适配图片，限制在视口内
  const sheetStyle = computed(() => {
    const vw = windowWidth.value
    const vh = windowHeight.value
    const padX = 32
    const padY = 64
    const w = Math.max(vw * 0.75, Math.min(imageWidth.value + padX, vw * 0.96))
    const h = Math.max(vh * 0.6, Math.min(imageHeight.value + padY, vh * 0.94))
    return { width: `${w}px`, height: `${h}px` }
  })

  // 当前工具的双向绑定
  const activeTool = computed({
    get: () => currentTool.value,
    set: (v: EditorTool) => setTool(v),
  })

  // 粗细滑块的双向绑定
  const brushWidthVal = computed({
    get: () => brushWidth.value,
    set: (v: number) => {
      brushWidth.value = Math.round(Math.max(1, Math.min(30, v)))
    },
  })

  // ---- 可见性辅助 ----
  const showColorControls = computed(() => {
    const t = currentTool.value
    return t !== 'pointer' && t !== 'crop'
  })

  const showWidthSlider = computed(() => {
    const t = currentTool.value
    return (
      t === 'pencil' ||
      t === 'highlighter' ||
      t === 'rectangle' ||
      t === 'circle' ||
      t === 'arrow' ||
      t === 'line'
    )
  })

  // ---- 颜色预设 ----
  const colorPresets = [
    '#FF0000',
    '#FF9800',
    '#FFEB3B',
    '#4CAF50',
    '#2196F3',
    '#9C27B0',
    '#000000',
    '#FFFFFF',
  ]

  // ---- 键盘快捷键 ----
  function onGlobalKeydown(e: KeyboardEvent) {
    // 在画布中编辑文本（IText）或其他输入框时不拦截
    const tag = (document.activeElement?.tagName || '').toLowerCase()
    if (tag === 'textarea' || tag === 'input') return

    if (e.key === 'Escape') {
      e.preventDefault()
      close()
      return
    }

    const mod = e.ctrlKey || e.metaKey
    // 转为小写再比较：按住 Shift 时 e.key 会是大写（如 'Z'），避免 Ctrl+Shift+Z 等组合键匹配失败
    const key = e.key.toLowerCase()
    if (mod && key === 'z' && !e.shiftKey) {
      // Ctrl+Z / Cmd+Z —— 撤销
      e.preventDefault()
      doUndo()
      return
    }
    if (mod && (key === 'y' || (key === 'z' && e.shiftKey))) {
      // Ctrl+Y / Ctrl+Shift+Z / Cmd+Shift+Z —— 重做
      e.preventDefault()
      doRedo()
      return
    }
    if (mod && key === 'r') {
      // Ctrl+R / Cmd+R —— 重置缩放/平移
      e.preventDefault()
      resetZoom()
      return
    }

    // 数字键 1-9 快速切换工具
    const toolMap: Record<string, EditorTool> = {
      '1': 'pointer',
      '2': 'pencil',
      '3': 'highlighter',
      '4': 'rectangle',
      '5': 'circle',
      '6': 'arrow',
      '7': 'line',
      '8': 'text',
      '9': 'crop',
    }
    if (!mod && toolMap[e.key]) {
      e.preventDefault()
      setTool(toolMap[e.key])
      return
    }
  }

  // ---- 生命周期 ----
  watch(
    () => props.modelValue,
    async (val) => {
      if (val) {
        isClosing.value = false
        await nextTick()
        if (canvasRef.value) {
          await init(props.imageUrl)
          setTool('pointer')
        }
        window.addEventListener('keydown', onGlobalKeydown)
      } else {
        window.removeEventListener('keydown', onGlobalKeydown)
        destroy()
      }
    },
    { immediate: true }
  )

  // ---- 操作方法 ----
  function doUndo() {
    undo()
    showColorPicker.value = false
  }

  function doRedo() {
    redo()
    showColorPicker.value = false
  }

  async function doSave() {
    isSaving.value = true
    try {
      const result = await save(props.fileName)
      emit('save', result)
      isClosing.value = true
      setTimeout(() => {
        visible.value = false
      }, 500)
    } catch {
      // 保存失败静默处理 —— 画布状态仍然可用
    } finally {
      isSaving.value = false
    }
  }

  const { showYesNo } = useConfirmDialog()
  const isConfirming = ref(false)

  /** 关闭编辑器，如有编辑先弹出确认对话框 */
  function close() {
    if (isConfirming.value) return
    if (canUndo.value) {
      isConfirming.value = true
      showYesNo({
        title: '提示',
        text: '确定放弃编辑吗？',
        onConfirm: () => {
          isConfirming.value = false
          visible.value = false
        },
        onCancel: () => {
          isConfirming.value = false
        },
      })
      return
    }
    visible.value = false
  }

  onMounted(() => {
    window.addEventListener('resize', onWindowResize)
  })

  onUnmounted(() => {
    window.removeEventListener('resize', onWindowResize)
    destroy()
  })
</script>

<style scoped>
  .editor-sheet {
    display: flex;
    flex-direction: column;
    border-radius: 8px;
    overflow: hidden;
    transition:
      transform 0.3s ease-out,
      opacity 0.3s ease-out;
    position: relative;
    z-index: 10;
  }

  .editor-canvas-wrapper {
    flex: 1;
    min-height: 0;
    background: #e0e0e0;
    display: flex;
    align-items: safe center;
    justify-content: safe center;
    overflow: auto;
    padding: 16px;
    position: relative;
  }

  .editor-canvas {
    display: block;
    box-shadow: 0 2px 8px rgba(0, 0, 0, 0.15);
  }

  .canvas-overlay {
    position: absolute;
    inset: 0;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    background: rgba(224, 224, 224, 0.85);
    color: rgba(0, 0, 0, 0.6);
  }

  .color-controls {
    flex-shrink: 0;
    height: 32px;
  }

  .width-control {
    display: flex;
    align-items: center;
    gap: 4px;
    flex-shrink: 0;
    height: 32px;
  }

  .width-label {
    font-size: 12px;
    color: rgba(0, 0, 0, 0.55);
    user-select: none;
    flex-shrink: 0;
  }

  /* 内联滑块 */
  .width-slider-inline {
    width: 80px;
    flex-shrink: 0;
  }

  /* 滑块数值提示 */
  .width-value {
    font-size: 12px;
    color: rgba(0, 0, 0, 0.55);
    min-width: 18px;
    text-align: center;
    user-select: none;
    flex-shrink: 0;
  }

  .toolbar-label {
    font-size: 14px;
    color: rgba(0, 0, 0, 0.6);
    font-weight: 500;
    white-space: nowrap;
    user-select: none;
  }

  /* 工具按钮包装器 —— macOS Dock 风格选中高亮 */
  .tool-btn-wrapper {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    border-radius: 8px;
    padding: 1px;
    border: 1.5px solid transparent;
    transition:
      background-color 0.15s ease,
      border-color 0.15s ease;
  }

  .tool-btn-wrapper:hover {
    background-color: rgba(0, 0, 0, 0.06);
  }

  .tool-btn-wrapper--active {
    background-color: rgba(var(--v-theme-primary), 0.08);
    border-color: rgb(var(--v-theme-primary));
  }

  .tool-btn-wrapper--active:hover {
    background-color: rgba(var(--v-theme-primary), 0.14);
  }

  /* 抑制 Vuetify 按钮默认的圆形 hover 效果 */
  .tool-btn-wrapper :deep(.v-btn__overlay) {
    opacity: 0 !important;
  }

  /* 抑制 Vuetify 按钮的圆形 ripple 按下效果 */
  .tool-btn-wrapper :deep(.v-ripple__container) {
    display: none !important;
  }

  /* 去除按钮 focus 残留的圆圈（伪元素 + outline + box-shadow 全部清除） */
  .tool-btn-wrapper :deep(.v-btn) {
    outline: none !important;
  }
  .tool-btn-wrapper :deep(.v-btn:focus-visible) {
    outline: none !important;
    box-shadow: none !important;
  }
  .tool-btn-wrapper :deep(.v-btn:focus-visible::after) {
    display: none !important;
  }
  .tool-btn-wrapper :deep(.v-btn:focus) {
    box-shadow: none !important;
  }

  /* 完成保存时的动画 */
  .editor-sheet--saving {
    transform: scale(0.1) translateX(-80vw) translateY(90vh);
    opacity: 0;
  }

  /* 工具栏 —— 主工具区 + 操作按钮区，操作按钮不参与换行 */
  .editor-toolbar {
    display: flex;
    align-items: flex-start;
    flex-shrink: 0;
    background: #f5f5f5;
    gap: 8px;
  }

  /* 主工具区 —— 允许内部换行 */
  .toolbar-main {
    flex: 1 1 auto;
    min-width: 0;
  }

  /* 操作按钮区 —— 不换行，始终在右侧 */
  .toolbar-actions {
    display: flex;
    align-items: center;
    gap: 4px;
    flex-shrink: 0;
  }

  /* 工具组 —— 将其与后面的分隔线绑定，作为整体参与换行 */
  .toolbar-section {
    display: inline-flex;
    align-items: center;
    flex-wrap: nowrap;
    flex-shrink: 0;
    gap: 4px;
  }
  .toolbar-div {
    display: inline-block;
    width: 1px;
    height: 16px;
    background: rgba(0, 0, 0, 0.18);
    flex-shrink: 0;
    align-self: center;
    margin: 0 4px;
  }

  /* 使用提示按钮 */
  .tips-btn {
    opacity: 0.55;
  }
  .tips-btn:hover {
    opacity: 1;
  }

  /* 使用提示弹窗 */
  .tips-popup {
    max-width: 260px;
    font-size: 13px;
    line-height: 1.6;
  }

  .tips-title {
    font-weight: 600;
    margin-bottom: 6px;
    color: rgba(0, 0, 0, 0.75);
  }

  .tips-item {
    color: rgba(0, 0, 0, 0.6);
    margin-bottom: 2px;
  }

  .tips-item kbd {
    display: inline-block;
    padding: 0 4px;
    font-size: 11px;
    font-family: inherit;
    background: #eee;
    border: 1px solid #ccc;
    border-radius: 3px;
    min-width: 18px;
    text-align: center;
  }
</style>
