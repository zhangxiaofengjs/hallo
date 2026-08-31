import { nextTick, onUnmounted, ref, watch, type Ref } from 'vue'

export interface UseDialogControllerOptions {
  /** 对话框卡片 DOM 元素（v-card 或 v-sheet），支持 Vuetify 组件实例或原生元素 */
  dialogRef: Ref<any>
  /** 拖拽手柄 DOM 元素（通常是 v-card-title），支持 Vuetify 组件实例或原生元素 */
  dragHandleRef: Ref<any>
  /** 边界留白（px），默认 16 */
  boundaryPadding?: number
  /** 是否启用 ESC 关闭，默认 true */
  closeOnEsc?: boolean
  /** ESC 关闭回调 */
  onClose?: () => void
  /** Enter 确认回调（仅当焦点不在输入框内时触发） */
  onConfirm?: () => void
  /** 确认按钮是否禁用（ref，为 true 时 Enter 不触发 onConfirm） */
  confirmDisabled?: Ref<boolean>
}

/**
 * 让对话框具备拖拽、边界约束和 ESC 关闭能力。
 *
 * 自动兼容 Vuetify 组件实例（通过 $el 获取原生 DOM）和原生 HTML 元素。
 *
 * 用法：
 * 1. 在 v-card 上通过回调 ref 获取 DOM：`:ref="(el) => dialogCardRef = el?.$el || el"`
 * 2. 在标题元素上同样处理：`:ref="(el) => titleRef = el?.$el || el"`
 * 3. 调用 useDialogController({ dialogRef: dialogCardRef, dragHandleRef: titleRef, onClose: ... })
 */
export function useDialogController(options: UseDialogControllerOptions) {
  const { dialogRef, dragHandleRef, boundaryPadding = 16, closeOnEsc = true, onClose, onConfirm, confirmDisabled } = options

  const position = ref({ x: 0, y: 0 })

  // ---------- 内部状态 ----------
  let neutralRect: DOMRect | null = null
  let isDragging = false
  let startPointer = { x: 0, y: 0 }
  let startPosition = { x: 0, y: 0 }

  // ---------- DOM 解析 ----------

  /** 解析 ref 值到原生 DOM 元素（兼容 Vuetify 组件实例的 $el） */
  function resolveDialogEl(): HTMLElement | null {
    return resolveEl(dialogRef.value)
  }

  function resolveHandleEl(): HTMLElement | null {
    return resolveEl(dragHandleRef.value)
  }

  function resolveEl(value: any): HTMLElement | null {
    if (!value) return null
    if (value instanceof HTMLElement) return value
    // Vuetify 3 组件实例 → 取 $el
    if (value.$el instanceof HTMLElement) return value.$el
    return null
  }

  // ---------- 工具函数 ----------

  /** 通过临时移除 transform 获取卡片居中时的自然位置 */
  function captureNeutralRect() {
    const el = resolveDialogEl()
    if (!el) return
    const prevTransition = el.style.transition
    const prevTransform = el.style.transform
    el.style.transition = 'none'
    el.style.transform = ''
    neutralRect = el.getBoundingClientRect()
    el.style.transform = prevTransform
    el.style.transition = prevTransition
  }

  function applyTransform(x: number, y: number) {
    const el = resolveDialogEl()
    if (!el) return
    const rx = Math.round(x)
    const ry = Math.round(y)
    el.style.transform = `translate(${rx}px, ${ry}px)`
    position.value = { x: rx, y: ry }
  }

  /** 约束位置，保证卡片至少 boundaryPadding px 留在视口内（基于元素中性位置，兼容居中对话框与角落定位元素） */
  function clampPosition(x: number, y: number): { x: number; y: number } {
    if (!neutralRect) return { x, y }
    const pad = boundaryPadding
    const minX = pad - neutralRect.left
    const maxX = window.innerWidth - pad - neutralRect.width - neutralRect.left
    const minY = pad - neutralRect.top
    const maxY = window.innerHeight - pad - neutralRect.height - neutralRect.top
    // 元素比视口大时 min > max，退化为不移动（保持中性位置）
    const cx = minX > maxX ? 0 : Math.max(minX, Math.min(maxX, x))
    const cy = minY > maxY ? 0 : Math.max(minY, Math.min(maxY, y))
    return { x: cx, y: cy }
  }

  // ---------- 指针事件 ----------

  function onPointerDown(e: PointerEvent) {
    const target = e.target as HTMLElement | null
    // 不拦截交互元素上的点击（如关闭按钮）
    if (target?.closest?.('button, a, input, select, textarea, [role="button"], .v-btn, .v-icon')) {
      return
    }
    const el = resolveDialogEl()
    if (!el) return

    e.preventDefault()
    isDragging = true
    startPointer = { x: e.clientX, y: e.clientY }
    startPosition = { ...position.value }
    captureNeutralRect()
    el.style.transition = 'none'
  }

  function onPointerMove(e: PointerEvent) {
    if (!isDragging) return
    const newPos = clampPosition(
      startPosition.x + e.clientX - startPointer.x,
      startPosition.y + e.clientY - startPointer.y,
    )
    applyTransform(newPos.x, newPos.y)
  }

  function onPointerUp(_e: PointerEvent) {
    if (!isDragging) return
    isDragging = false
    const el = resolveDialogEl()
    if (el) {
      el.style.transition = ''
    }
  }

  // ---------- 位置重置 ----------

  function resetPosition() {
    captureNeutralRect()
    applyTransform(0, 0)
  }

  // ---------- 键盘事件 ----------

  /** 判断当前对话框是否为最顶层（解决多层对话框 ESC 只关最上层） */
  function isTopmostDialog(): boolean {
    const el = resolveDialogEl()
    if (!el?.isConnected) return false

    // 找到包裹当前卡片的 v-overlay（Vuetify 3 的 z-index 设在这个元素上）
    const ourOverlay = el.closest('.v-overlay') as HTMLElement | null
    if (!ourOverlay) return true // 找不到保守放行

    const ourZ = parseInt(window.getComputedStyle(ourOverlay).zIndex) || 0

    // 检查是否有其他 visible 对话框 overlay 的 z-index 更高
    // （排除 v-tooltip / v-menu 等非对话框 overlay——它们的 z-index 会比对话框高）
    const overlays = document.querySelectorAll<HTMLElement>('.v-overlay')
    for (const overlay of overlays) {
      if (overlay === ourOverlay) continue
      if (window.getComputedStyle(overlay).display === 'none') continue
      // 只认包裹 dialog 卡片的 overlay
      if (!overlay.querySelector('.v-card')) continue
      const z = parseInt(window.getComputedStyle(overlay).zIndex) || 0
      if (z > ourZ) return false
    }

    return true
  }

  /** 焦点是否在文本输入类元素内（checkbox/radio 等非文本输入不算，不拦截 ESC） */
  function isFocusInInput(): boolean {
    const activeEl = document.activeElement
    const activeTag = activeEl?.tagName?.toLowerCase()
    const activeIsContentEditable = activeEl?.getAttribute?.('contenteditable') === 'true'
    if (activeTag === 'textarea' || activeTag === 'select' || activeIsContentEditable) return true
    if (activeTag !== 'input') return false
    // checkbox/radio/按钮等非文本输入不视为"在输入框内"，避免选中后 ESC 无法关闭对话框
    const type = (activeEl?.getAttribute?.('type') || 'text').toLowerCase()
    return !['checkbox', 'radio', 'button', 'submit', 'reset', 'range', 'color', 'file', 'image', 'hidden'].includes(type)
  }

  /** 焦点元素是否具有原生 Enter 动作（按钮/链接/文本输入等应保留给浏览器；checkbox/radio 的原生 Enter 无动作，Enter 应触发确认） */
  function hasNativeEnterAction(): boolean {
    const el = document.activeElement
    if (!el) return false
    const tag = el.tagName?.toLowerCase()
    if (tag === 'body' || tag === 'html') return false
    if (tag === 'input') {
      const type = (el.getAttribute('type') || '').toLowerCase()
      // checkbox/radio 只认 Space 切换，Enter 无效 → 不保留，走下方 Enter→确认
      if (type === 'checkbox' || type === 'radio') return false
      return true
    }
    if (tag === 'select' || tag === 'textarea' || tag === 'button' || tag === 'a') return true
    if (el.getAttribute?.('contenteditable') === 'true') return true
    // 焦点落在可交互元素内部（如按钮里的图标/文字）时同样交给浏览器
    if (el.closest?.('button, a, input, select, textarea, [contenteditable="true"], [role="button"]')) return true
    return false
  }

  function onKeyDown(e: KeyboardEvent) {
    const el = resolveDialogEl()
    if (!el?.isConnected) return

    if (e.key === 'Escape') {
      if (!closeOnEsc || !onClose) return

      // 不是最顶层 → 让位给顶层对话框处理，不拦截
      if (!isTopmostDialog()) return

      // 顶层 + 焦点在输入框内 → 阻止 Vuetify 关闭，同时自己也不关
      if (isFocusInInput()) {
        e.stopImmediatePropagation()
        return
      }

      // 顶层 + 不在输入框 → 自己关，阻止 Vuetify 重复关闭
      e.stopImmediatePropagation()
      onClose()
      return
    }

    if (e.key === 'Enter' && onConfirm) {
      if (confirmDisabled?.value) return
      // 焦点元素有原生 Enter 动作（按钮/链接/文本输入）→ 不劫持，交给浏览器（避免"取消按钮 + Enter 变成确认"）
      // checkbox/radio 的原生 Enter 无效 → 落到下方，Enter 触发确认
      if (hasNativeEnterAction()) return
      e.preventDefault()
      onConfirm()
    }
  }

  // ---------- 窗口缩放 ----------

  let resizePending = false

  /** 窗口大小变化后重新约束位置，防止对话框跑到视口外 */
  function onWindowResize() {
    if (resizePending || isDragging) return
    const el = resolveDialogEl()
    if (!el?.isConnected) return
    resizePending = true
    requestAnimationFrame(() => {
      resizePending = false
      captureNeutralRect()
      const clamped = clampPosition(position.value.x, position.value.y)
      applyTransform(clamped.x, clamped.y)
    })
  }

  // ---------- 生命周期 ----------

  // 监听 handle 元素可用性，自动挂载/卸载 pointerdown
  watch(
    dragHandleRef,
    (_newVal, _oldVal) => {
      const oldHandle = resolveEl(_oldVal)
      const newHandle = resolveEl(_newVal)

      if (oldHandle) {
        oldHandle.style.cursor = ''
        oldHandle.removeEventListener('pointerdown', onPointerDown)
      }
      if (newHandle) {
        newHandle.style.cursor = 'move'
        newHandle.addEventListener('pointerdown', onPointerDown)
        // 对话框打开时重置居中
        nextTick(() => resetPosition())
      } else {
        isDragging = false
      }
    },
  )

  // document 级监听（拖拽过程中和 ESC 始终就绪）
  document.addEventListener('pointermove', onPointerMove)
  document.addEventListener('pointerup', onPointerUp)
  document.addEventListener('pointercancel', onPointerUp)

  // 捕获阶段——抢在 Vuetify 组件自身的 ESC 处理之前
  document.addEventListener('keydown', onKeyDown, true)

  window.addEventListener('resize', onWindowResize)

  onUnmounted(() => {
    document.removeEventListener('pointermove', onPointerMove)
    document.removeEventListener('pointerup', onPointerUp)
    document.removeEventListener('pointercancel', onPointerUp)
    document.removeEventListener('keydown', onKeyDown, true)
    window.removeEventListener('resize', onWindowResize)

    const handle = resolveHandleEl()
    if (handle) {
      handle.style.cursor = ''
      handle.removeEventListener('pointerdown', onPointerDown)
    }
  })

  return {
    /** 当前 translate 偏移（{ x, y }） */
    position,
    /** 重置到视口居中 */
    resetPosition,
  }
}
