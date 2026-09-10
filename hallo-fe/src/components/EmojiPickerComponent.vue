<template>
  <!-- 对话框模式（默认）：个性签名等场景 -->
  <v-dialog v-if="!floating" v-model="visible" max-width="380" persistent>
    <v-card :ref="setDialogCardRef">
      <v-card-title
        :ref="setTitleRef"
        class="d-flex align-center pa-3 font-weight-bold"
        style="cursor: move; user-select: none"
      >
        表情
        <v-spacer />
        <v-btn icon="mdi-close" variant="text" size="small" @click="visible = false" />
      </v-card-title>
      <v-divider />
      <v-card-text class="pa-0">
        <div class="emoji-picker-wrap">
          <emoji-picker
            ref="emojiPickerRef"
            locale="zh_CN"
            :i18n="zhCN"
            :data-source="dataSource"
            class="emoji-picker-native"
            @emoji-click="handleEmojiClick"
          />
          <div v-if="isLoading" class="emoji-loading-overlay">
            <v-progress-circular indeterminate size="26" color="primary" />
            <span>正在加载…</span>
          </div>
        </div>
      </v-card-text>
    </v-card>
  </v-dialog>

  <!-- 悬浮模式：聊天输入框左上方悬浮 -->
  <Teleport v-else to="body">
    <div v-if="visible" class="emoji-float">
      <!-- 透明遮罩：点击面板外任意处关闭 -->
      <div class="emoji-float-mask" @click="visible = false" />
      <div ref="panelRef" class="emoji-float-panel" :style="panelStyle">
        <div class="emoji-picker-wrap">
          <emoji-picker
            ref="emojiPickerRef"
            locale="zh_CN"
            :i18n="zhCN"
            :data-source="dataSource"
            class="emoji-picker-native"
            @emoji-click="handleEmojiClick"
          />
          <div v-if="isLoading" class="emoji-loading-overlay">
            <v-progress-circular indeterminate size="26" color="primary" />
            <span>正在加载…</span>
          </div>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<script setup lang="ts">
  // 触发自定义元素注册
  import 'emoji-picker-element'
  // 本地表情数据（内网离线可用）
  import { useDialogController } from '@/composables/useDialogController'
  import dataSource from 'emoji-picker-element-data/en/emojibase/data.json?url'
  import rawZhCN from 'emoji-picker-element/i18n/zh_CN'
  import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
  interface Props {
    modelValue: boolean
    /** true 时以悬浮面板显示；默认对话框 */
    floating?: boolean
    /** 悬浮模式下定位锚点（聊天输入框的 DOM 元素） */
    anchor?: HTMLElement | null
    /** 悬浮模式下定位点（视口坐标，如输入框内光标位置）；提供时面板在该点上方弹出，优先于内部光标测量 */
    position?: { x: number; y: number } | null
  }

  const props = withDefaults(defineProps<Props>(), {
    floating: false,
    anchor: null,
    position: null,
  })
  const zhCN = computed(() => ({
    ...rawZhCN,
    loadingMessage: '',
    searchLabel: props.floating ? '搜索(按住Shift可多选)' : rawZhCN.searchLabel,
  }))

  const emit = defineEmits<{
    'update:modelValue': [value: boolean]
    select: [emoji: string]
  }>()

  const visible = computed({
    get: () => props.modelValue,
    set: (val: boolean) => emit('update:modelValue', val),
  })

  // ========== 对话框拖动 / ESC 关闭 ==========
  const dialogCardRef = ref<HTMLElement | null>(null)
  const titleRef = ref<HTMLElement | null>(null)
  function setDialogCardRef(el: any) {
    dialogCardRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }
  function setTitleRef(el: any) {
    titleRef.value = el instanceof HTMLElement ? el : el?.$el || null
  }

  useDialogController({
    dialogRef: dialogCardRef,
    dragHandleRef: titleRef,
    onClose: () => {
      visible.value = false
    },
  })

  const handleEmojiClick = (event: CustomEvent) => {
    const unicode = event.detail?.unicode
    if (unicode) {
      emit('select', unicode)
      if (!shiftPressed) visible.value = false
    }
  }

  // ========== 自定义加载状态 ==========
  const emojiPickerRef = ref<HTMLElement | null>(null)
  const isLoading = ref(false)
  // 令牌防止面板快速开合时，旧的加载完成误关闭新的加载状态
  let loadToken = 0

  const beginLoading = async () => {
    const el = emojiPickerRef.value as unknown as { database?: { ready: () => Promise<void> } }
    if (!el?.database) return
    const token = ++loadToken
    isLoading.value = true
    try {
      await el.database.ready()
    } catch {
      // 加载失败：覆盖层收起，保留自带错误提示（"无法加载表情符号。"）
    } finally {
      if (token === loadToken) isLoading.value = false
    }
  }

  watch(emojiPickerRef, (el) => {
    if (el) {
      beginLoading()
    } else {
      // 面板卸载时取消未完成的加载标记，避免状态残留
      loadToken++
      isLoading.value = false
    }
  })

  // ========== 悬浮模式定位 ==========
  const panelRef = ref<HTMLElement | null>(null)
  const panelStyle = ref<Record<string, string>>({})
  const POSITION_GAP = 8

  // 测量文本光标在视口中的坐标：用隐藏镜像节点按相同字体/宽度模拟换行，
  // 在光标处放一个零宽标记，取其位置即得光标落点
  const getCaretViewportPos = (): { x: number; y: number } | null => {
    const textarea = props.anchor?.querySelector<HTMLTextAreaElement>('textarea')
    if (!textarea) return null
    const rect = textarea.getBoundingClientRect()
    const styles = window.getComputedStyle(textarea)
    const paddingLeft = parseFloat(styles.paddingLeft) || 0
    const paddingRight = parseFloat(styles.paddingRight) || 0
    const paddingTop = parseFloat(styles.paddingTop) || 0
    const borderLeft = parseFloat(styles.borderLeftWidth) || 0
    const borderRight = parseFloat(styles.borderRightWidth) || 0
    const borderTop = parseFloat(styles.borderTopWidth) || 0
    // 文本内容区宽度（决定换行是否与 textarea 一致）
    const contentWidth = Math.max(
      0,
      rect.width - borderLeft - borderRight - paddingLeft - paddingRight
    )
    if (contentWidth <= 0) return null

    const mirror = document.createElement('div')
    mirror.style.cssText = [
      'position: fixed',
      'top: 0',
      'left: 0',
      'visibility: hidden',
      'white-space: pre-wrap',
      'overflow-wrap: break-word',
      `width: ${contentWidth}px`,
      `font-family: ${styles.fontFamily}`,
      `font-size: ${styles.fontSize}`,
      `font-weight: ${styles.fontWeight}`,
      `font-style: ${styles.fontStyle}`,
      `line-height: ${styles.lineHeight}`,
      `letter-spacing: ${styles.letterSpacing}`,
      `tab-size: ${styles.tabSize}`,
    ].join('; ')
    const caret = textarea.selectionStart ?? textarea.value.length
    let text = textarea.value.substring(0, caret)
    // 光标在行首时补一个占位字符，让行首位置可测
    if (text.endsWith('\n')) text += ' '
    const textSpan = document.createElement('span')
    textSpan.textContent = text
    const marker = document.createElement('span')
    marker.textContent = '​' // 零宽占位符标记光标位置
    mirror.append(textSpan, marker)
    document.body.appendChild(mirror)
    const markerRect = marker.getBoundingClientRect()
    document.body.removeChild(mirror)
    return {
      x: rect.left + borderLeft + paddingLeft + markerRect.left,
      // 减去 scrollTop：输入框内容滚动时，光标在视口内的可见位置整体上移
      y: rect.top + borderTop + paddingTop + markerRect.top - textarea.scrollTop,
    }
  }

  const applyPosition = () => {
    if (!props.floating || !props.anchor || !panelRef.value) return
    const panelWidth = panelRef.value.offsetWidth
    const panelHeight = panelRef.value.offsetHeight
    let top: number
    let left: number
    if (props.position) {
      // 按传入定位点弹出：底部停在定位点上方、左边缘对齐定位点
      top = props.position.y - panelHeight - POSITION_GAP
      left = props.position.x
    } else {
      const caret = getCaretViewportPos()
      if (caret) {
        // 面板跟随文本光标：底部停在光标上方、左边缘对齐光标
        top = caret.y - panelHeight - POSITION_GAP
        left = caret.x
      } else {
        // 测不到光标（无输入框）时退回：悬浮在聊天框正上方、左侧对齐
        const rect = props.anchor.getBoundingClientRect()
        top = rect.top - panelHeight - POSITION_GAP
        left = rect.left
      }
    }
    // 画面缩小时把面板限制在视口内，避免跑到屏幕外消失
    top = Math.max(POSITION_GAP, Math.min(top, window.innerHeight - panelHeight - POSITION_GAP))
    left = Math.min(
      Math.max(left, POSITION_GAP),
      Math.max(POSITION_GAP, window.innerWidth - panelWidth - POSITION_GAP)
    )
    const leftPx = `${left}px`
    const topPx = `${top}px`
    // 位置没变化时不触发重渲染
    if (panelStyle.value.left !== leftPx || panelStyle.value.top !== topPx) {
      panelStyle.value = { left: leftPx, top: topPx }
    }
  }

  const positionPanel = async () => {
    if (!props.floating || !props.anchor) return
    // 首次打开时等面板挂载完成再定位
    if (!panelRef.value) await nextTick()
    applyPosition()
  }

  // 窗口缩放 / 滚动 / 光标移动时重新定位
  let rafId: number | null = null
  const reposition = () => {
    if (rafId !== null) return
    rafId = requestAnimationFrame(() => {
      rafId = null
      applyPosition()
    })
  }

  const clearReposition = () => {
    if (rafId !== null) {
      cancelAnimationFrame(rafId)
      rafId = null
    }
  }

  const close = () => {
    visible.value = false
  }

  let shiftPressed = false

  const onWindowKeydown = (event: KeyboardEvent) => {
    if (event.key === 'Shift') shiftPressed = true
    if (event.key === 'Escape') close()
  }

  const onWindowKeyup = (event: KeyboardEvent) => {
    if (event.key === 'Shift') shiftPressed = false
  }

  const onWindowBlur = () => {
    shiftPressed = false
  }

  watch(
    () => props.modelValue,
    (val) => {
      if (val) {
        window.addEventListener('keydown', onWindowKeydown)
        window.addEventListener('keyup', onWindowKeyup)
        window.addEventListener('blur', onWindowBlur)
      } else {
        shiftPressed = false
        window.removeEventListener('keydown', onWindowKeydown)
        window.removeEventListener('keyup', onWindowKeyup)
        window.removeEventListener('blur', onWindowBlur)
      }
      if (val && props.floating) {
        positionPanel()
        window.addEventListener('resize', reposition)
        window.addEventListener('scroll', reposition, true)
        // 光标移动时面板跟随（打字 / 点击定位光标）
        document.addEventListener('selectionchange', reposition)
      } else {
        clearReposition()
        window.removeEventListener('resize', reposition)
        window.removeEventListener('scroll', reposition, true)
        document.removeEventListener('selectionchange', reposition)
      }
    }
  )

  onBeforeUnmount(() => {
    clearReposition()
    window.removeEventListener('resize', reposition)
    window.removeEventListener('scroll', reposition, true)
    document.removeEventListener('selectionchange', reposition)
    window.removeEventListener('keydown', onWindowKeydown)
    window.removeEventListener('keyup', onWindowKeyup)
    window.removeEventListener('blur', onWindowBlur)
  })
</script>

<style scoped>
  /* 自定义加载覆盖层的定位容器 */
  .emoji-picker-wrap {
    position: relative;
  }
  .emoji-loading-overlay {
    position: absolute;
    inset: 0;
    z-index: 1;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 10px;
    background: rgba(255, 255, 255, 0.9);
    border-radius: 12px;
    color: #909399;
    font-size: 13px;
  }

  /* 黑天模式：加载遮罩白底改暗色 */
  .v-theme--dark .emoji-loading-overlay {
    background: rgba(30, 30, 30, 0.9);
    color: rgba(255, 255, 255, 0.55);
  }

  .emoji-picker-native {
    --emoji-size: 1.4rem;
    --num-columns: 8;
    /* 搜索框聚焦时的描边 */
    --outline-color: #1565c0;
    /* 悬停 / 点选表情时的深蓝背景 */
    --button-hover-background: #1565c0;
    --button-active-background: #1565c0;
    width: 100%;
    height: 380px;
    /* 画面过矮时压缩高度，表情网格内部自动出现滚动条 */
    max-height: calc(100vh - 18px);
  }

  /* 悬浮模式 */
  .emoji-float {
    position: fixed;
    inset: 0;
    z-index: 1000;
  }
  .emoji-float-mask {
    position: absolute;
    inset: 0;
  }
  .emoji-float-panel {
    position: absolute;
    width: 380px;
    /* 画面缩小时限制在视口内，内部滚动条兜底，不消失 */
    max-width: calc(100vw - 16px);
    max-height: calc(100vh - 16px);
    border-radius: 12px;
    overflow: hidden;
    border: 1px solid #e0e0e0;
  }
  /* 悬浮面板内：去掉 emoji-picker 自身的方形边框，避免与面板圆角边框重叠 */
  .emoji-float-panel .emoji-picker-native {
    --border-size: 0px;
  }
</style>
