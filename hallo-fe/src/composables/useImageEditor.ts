import {
  Canvas,
  Control,
  Ellipse,
  FabricImage,
  Group,
  IText,
  Line,
  PencilBrush,
  Point,
  Rect,
  Triangle,
  type FabricObject,
} from 'fabric'
import { computed, ref, shallowRef, watch, type Ref } from 'vue'

export type EditorTool =
  | 'pointer'
  | 'pencil'
  | 'highlighter'
  | 'rectangle'
  | 'circle'
  | 'arrow'
  | 'line'
  | 'text'
  | 'crop'

export interface EditResult {
  blob: Blob
  file: File
  previewUrl: string
}

/** 历史记录最大步数 */
const MAX_HISTORY = 50
/** 图片最大尺寸（像素） */
const MAX_DIMENSION = 2048

/** 控制点默认样式：白色实心圆 */
const CORNER_DEFAULTS = {
  cornerColor: '#ffffff',
  cornerStrokeColor: '#ffffff',
  cornerStyle: 'circle' as const,
  cornerSize: 10,
  transparentCorners: false,
}

export function useImageEditor(canvasRef: Ref<HTMLCanvasElement | undefined>) {
  // ---- 核心状态 ----
  const canvas = shallowRef<Canvas | null>(null)
  const currentTool = ref<EditorTool>('pointer')
  const brushColor = ref('#FF0000')
  const brushWidth = ref(3)
  const isLoading = ref(true)
  const loadError = ref(false)

  // ---- 历史记录 ----
  const history = shallowRef<string[]>([])
  const historyIndex = ref(-1)

  const canUndo = computed(() => historyIndex.value > 0)
  const canRedo = computed(() => historyIndex.value < history.value.length - 1)

  // ---- 图片尺寸（加载后设置） ----
  const imageWidth = ref(0)
  const imageHeight = ref(0)

  // ---- Object URL 追踪（用于清理） ----
  const objectUrls: string[] = []

  // ---- Delete 键处理器引用（用于清理） ----
  let deleteHandler: ((e: KeyboardEvent) => void) | null = null
  let skipNextModified = false

  // ---- 缩放状态 ----
  const currentZoom = ref(1)
  let wheelHandler: ((opt: any) => void) | null = null

  /** 重置缩放和平移回原点 */
  function resetZoom() {
    if (!canvas.value) return
    canvas.value.setViewportTransform([1, 0, 0, 1, 0, 0])
    currentZoom.value = 1
    canvas.value.renderAll()
  }

  // ---- 裁剪状态 ----
  let cropRect: FabricObject | null = null

  // ---- 工具相关的临时状态 ----
  let isDrawing = false
  let startX = 0
  let startY = 0
  let currentShape: FabricObject | null = null

  // ---- 历史记录辅助函数 ----

  /** 将当前画布状态推入历史记录栈 */
  function pushHistory() {
    if (!canvas.value) return
    // 丢弃当前位置之后的所有重做状态
    history.value = history.value.slice(0, historyIndex.value + 1)
    history.value.push(JSON.stringify(canvas.value.toJSON()))
    if (history.value.length > MAX_HISTORY) {
      history.value.shift()
    }
    historyIndex.value = history.value.length - 1
  }

  function undo() {
    if (!canvas.value || !canUndo.value) return
    historyIndex.value--
    const state = history.value[historyIndex.value]
    canvas.value.loadFromJSON(JSON.parse(state)).then(() => {
      const c2 = canvas.value!
      const bg = c2.getObjects()[0]
      if (bg) bg.set({ selectable: false, evented: false })

      // 重新应用 JSON 序列化往返中丢失的运行时默认属性
      for (const obj of c2.getObjects()) {
        if (obj === bg) continue
        obj.set({ ...CORNER_DEFAULTS, perPixelTargetFind: true })
      }

      // 如果当前工具不是裁剪，禁用裁剪遮罩类的对象
      if (currentTool.value !== 'crop') {
        for (const obj of c2.getObjects()) {
          if (obj === bg) continue
          const f = (obj as any).fill
          if (f === 'rgba(0,0,0,0.45)' || Array.isArray((obj as any).strokeDashArray)) {
            obj.set({ selectable: false, evented: false, hasControls: false, hasBorders: false })
          }
        }
      }
      // 同步尺寸（裁剪可能已改变它们）
      imageWidth.value = c2.width
      imageHeight.value = c2.height
      c2.renderAll()
      setTool(currentTool.value)
    })
  }

  function redo() {
    if (!canvas.value || !canRedo.value) return
    historyIndex.value++
    const state = history.value[historyIndex.value]
    canvas.value.loadFromJSON(JSON.parse(state)).then(() => {
      const c2 = canvas.value!
      const bg = c2.getObjects()[0]
      if (bg) bg.set({ selectable: false, evented: false })

      // 重新应用 JSON 序列化往返中丢失的运行时默认属性
      for (const obj of c2.getObjects()) {
        if (obj === bg) continue
        obj.set({ ...CORNER_DEFAULTS, perPixelTargetFind: true })
      }

      if (currentTool.value !== 'crop') {
        for (const obj of c2.getObjects()) {
          if (obj === bg) continue
          const f = (obj as any).fill
          if (f === 'rgba(0,0,0,0.45)' || Array.isArray((obj as any).strokeDashArray)) {
            obj.set({ selectable: false, evented: false, hasControls: false, hasBorders: false })
          }
        }
      }
      imageWidth.value = c2.width
      imageHeight.value = c2.height
      c2.renderAll()
      setTool(currentTool.value)
    })
  }

  // ---- 初始化 ----

  async function init(url: string) {
    const el = canvasRef.value
    if (!el) return

    try {
      isLoading.value = true
      loadError.value = false

      // 通过 FabricImage 单次加载，避免双重加载的 CORS/缓存问题
      const fabricImg = await FabricImage.fromURL(url, {
        crossOrigin: 'anonymous',
      })

      let w = fabricImg.width
      let h = fabricImg.height

      // 根据初始化后面板将提供的可用空间进行预估
      const vw = window.innerWidth
      const vh = window.innerHeight
      const padX = 32
      const padY = 56 + 32
      const sheetW = Math.max(vw * 0.75, Math.min(w + padX, vw * 0.96))
      const sheetH = Math.max(vh * 0.6, Math.min(h + padY, vh * 0.94))
      const availableW = sheetW - padX
      const availableH = sheetH - padY

      // 如果图片在任一维度上超过可用空间的 1.5 倍，保持原始尺寸允许滚动
      const tooWide = w > availableW * 1.5
      const tooTall = h > availableH * 1.5

      if (tooWide || tooTall) {
        // 仅限制最大尺寸，不做视口缩放
        if (w > MAX_DIMENSION || h > MAX_DIMENSION) {
          const capScale = Math.min(MAX_DIMENSION / w, MAX_DIMENSION / h)
          w = Math.round(w * capScale)
          h = Math.round(h * capScale)
        }
      } else {
        // 缩放以适应（contain 模式）—— 永不放大
        const fitScale = Math.min(availableW / w, availableH / h, 1)
        w = Math.round(w * fitScale)
        h = Math.round(h * fitScale)
      }

      imageWidth.value = w
      imageHeight.value = h

      const c = new Canvas(el, {
        width: w,
        height: h,
        backgroundColor: '#ffffff',
        selection: true,
        enableRetinaScaling: false,
      })

      canvas.value = c

      fabricImg.set({
        left: 0,
        top: 0,
        originX: 'left',
        originY: 'top',
        selectable: false,
        evented: false,
      })
      fabricImg.scaleToWidth(w)
      c.add(fabricImg)
      c.renderAll()

      // 为所有对象的旋转控制点设置手型光标
      function patchMtrCursor(obj: FabricObject) {
        if (obj.controls?.mtr) {
          obj.controls.mtr.cursorStyle = 'pointer'
        }
      }
      c.getObjects().forEach(patchMtrCursor)
      c.on('object:added', (e) => patchMtrCursor(e.target))

      // Ctrl+滚轮缩放 —— 阻止页面缩放，以光标为中心缩放画布
      wheelHandler = (opt: any) => {
        const e = opt.e as WheelEvent
        if (!e.ctrlKey && !e.metaKey) return
        if (currentTool.value === 'crop') return

        e.preventDefault()
        e.stopPropagation()

        const delta = e.deltaY > 0 ? 0.9 : 1.1
        const zoom = Math.max(0.15, Math.min(5, currentZoom.value * delta))
        const point = c.getScenePoint(e)
        c.zoomToPoint(point, zoom)
        currentZoom.value = zoom
      }
      c.on('mouse:wheel', wheelHandler)

      // 初始历史记录状态
      history.value = [JSON.stringify(c.toJSON())]
      historyIndex.value = 0

      // 全局键盘删除 —— 不受当前工具影响
      function onKeydown(e: KeyboardEvent) {
        if (e.key === 'Delete' || e.key === 'Backspace') {
          const active = c.getActiveObject()
          // 用户正在编辑文本时不删除
          if (active && !(active as any).isEditing) {
            c.remove(active)
            c.discardActiveObject()
            c.renderAll()
            pushHistory()
          }
        }
      }
      window.addEventListener('keydown', onKeydown)
      deleteHandler = onKeydown

      // 追踪用户触发的修改（移动、缩放、旋转）用于撤销/重做
      c.on('object:modified', () => {
        if (skipNextModified) {
          skipNextModified = false
          return
        }
        if (currentTool.value === 'crop') return // 裁剪自行管理历史记录
        pushHistory()
      })

      isLoading.value = false
    } catch {
      if (canvas.value) {
        canvas.value.dispose()
        canvas.value = null
      }
      loadError.value = true
      isLoading.value = false
    }
  }

  // ---- 工具系统 ----

  /** 活跃的 Fabric 事件处理器解绑函数列表 */
  let teardownEvents: (() => void)[] = []

  function removeToolEvents() {
    teardownEvents.forEach((fn) => fn())
    teardownEvents = []
  }

  /** 将十六进制颜色转为带透明通道的 rgba（荧光笔使用） */
  function colorWithAlpha(alpha: number): string {
    const hex = brushColor.value.replace('#', '')
    const r = parseInt(hex.substring(0, 2), 16)
    const g = parseInt(hex.substring(2, 4), 16)
    const b = parseInt(hex.substring(4, 6), 16)
    return `rgba(${r},${g},${b},${alpha})`
  }

  /** 选择工具 —— 支持放大后拖拽平移 */
  function setupPointer() {
    if (!canvas.value) return
    const c = canvas.value
    c.isDrawingMode = false
    c.selection = true
    c.defaultCursor = 'default'

    let isPanning = false
    let lastPos = { x: 0, y: 0 }

    function setCursor(val: string) {
      c.defaultCursor = val
      c.setCursor(val)
    }

    function onDown(o: any) {
      // 仅在放大后、空白画布上、鼠标左键时才能平移
      if (o.e.button !== 0) return
      if (o.target) return
      if (currentZoom.value <= 1) return

      isPanning = true
      lastPos = { x: o.e.clientX, y: o.e.clientY }
      c.selection = false
      setCursor('grabbing')
    }

    function onMove(o: any) {
      if (isPanning) {
        const dx = o.e.clientX - lastPos.x
        const dy = o.e.clientY - lastPos.y
        lastPos = { x: o.e.clientX, y: o.e.clientY }
        c.relativePan(new Point(dx, dy))
      } else if (!o.target) {
        // 仅在空白画布上设置光标 —— 图形上的光标交给 Fabric 处理
        setCursor(currentZoom.value > 1 ? 'grab' : 'default')
      }
    }

    function onUp() {
      if (!isPanning) return
      isPanning = false
      setCursor(currentZoom.value > 1 ? 'grab' : 'default')
      c.selection = true
    }

    c.on('mouse:down', onDown)
    c.on('mouse:move', onMove)
    c.on('mouse:up', onUp)
    teardownEvents.push(() => {
      c.off('mouse:down', onDown)
      c.off('mouse:move', onMove)
      c.off('mouse:up', onUp)
    })
  }

  /** 铅笔工具 */
  function setupPencil() {
    if (!canvas.value) return
    const c = canvas.value
    const brush = new PencilBrush(c)
    c.isDrawingMode = true
    c.selection = false
    c.freeDrawingCursor = 'default'
    c.freeDrawingBrush = brush
    brush.color = brushColor.value
    brush.width = brushWidth.value

    function onPathCreated(e: any) {
      e.path.set({ perPixelTargetFind: true, ...CORNER_DEFAULTS })
      pushHistory()
    }
    c.on('path:created', onPathCreated)
    teardownEvents.push(() => c.off('path:created', onPathCreated))

    // 绘制过程中响应画笔属性变化
    function onBrushChange() {
      brush.color = brushColor.value
      brush.width = brushWidth.value
    }
    const stopWatchColor = watch(brushColor, onBrushChange)
    const stopWatchWidth = watch(brushWidth, onBrushChange)
    teardownEvents.push(() => {
      stopWatchColor()
      stopWatchWidth()
    })
  }

  /** 荧光笔工具 */
  function setupHighlighter() {
    if (!canvas.value) return
    const c = canvas.value
    const brush = new PencilBrush(c)
    c.isDrawingMode = true
    c.selection = false
    c.freeDrawingCursor = 'default'
    c.freeDrawingBrush = brush
    brush.color = colorWithAlpha(0.35)
    brush.width = Math.max(brushWidth.value, 15)

    function onPathCreated(e: any) {
      e.path.set({ perPixelTargetFind: true, ...CORNER_DEFAULTS })
      pushHistory()
    }
    c.on('path:created', onPathCreated)
    teardownEvents.push(() => c.off('path:created', onPathCreated))

    // 绘制过程中响应画笔属性变化
    function onBrushChange() {
      brush.color = colorWithAlpha(0.35)
      brush.width = Math.max(brushWidth.value, 15)
    }
    const stopWatchColor = watch(brushColor, onBrushChange)
    const stopWatchWidth = watch(brushWidth, onBrushChange)
    teardownEvents.push(() => {
      stopWatchColor()
      stopWatchWidth()
    })
  }

  /** 矩形工具 */
  function setupRectangle() {
    if (!canvas.value) return
    const c = canvas.value
    c.isDrawingMode = false
    c.selection = false
    c.defaultCursor = 'crosshair'

    function onDown(o: any) {
      // 仅响应鼠标左键
      if (o.e.button !== 0) return
      if (o.target) return

      // 空白画布 —— 开始绘制
      c.selection = false
      isDrawing = true
      const { x, y } = o.scenePoint
      startX = x
      startY = y
      currentShape = new Rect({
        left: startX,
        top: startY,
        width: 0,
        height: 0,
        fill: 'transparent',
        stroke: brushColor.value,
        strokeWidth: brushWidth.value,
        originX: 'left',
        originY: 'top',
        selectable: false,
        evented: false,
        ...CORNER_DEFAULTS,
      })
      c.add(currentShape)
    }

    function onMove(o: any) {
      if (!isDrawing || !currentShape) return
      const { x, y } = o.scenePoint
      const w = x - startX
      const h = y - startY
      currentShape.set({
        left: x > startX ? startX : x,
        top: y > startY ? startY : y,
        width: Math.abs(w),
        height: Math.abs(h),
      })
      c.renderAll()
    }

    function onUp() {
      if (!isDrawing) return
      isDrawing = false
      // 丢弃零尺寸图形（点击未拖拽）
      const w = currentShape?.width ?? 0
      const h = currentShape?.height ?? 0
      if (w < 3 && h < 3) {
        if (currentShape) c.remove(currentShape)
        currentShape = null
        c.renderAll()
        return
      }
      currentShape?.set({
        selectable: true,
        evented: true,
        strokeUniform: true,
        perPixelTargetFind: true,
      })
      if (currentShape) {
        c.setActiveObject(currentShape)
        c.renderAll()
      }
      currentShape = null
      pushHistory()
    }

    c.on('mouse:down', onDown)
    c.on('mouse:move', onMove)
    c.on('mouse:up', onUp)
    teardownEvents.push(() => {
      c.off('mouse:down', onDown)
      c.off('mouse:move', onMove)
      c.off('mouse:up', onUp)
    })
  }

  /** 圆形工具 */
  function setupCircle() {
    if (!canvas.value) return
    const c = canvas.value
    c.isDrawingMode = false
    c.selection = false
    c.defaultCursor = 'crosshair'

    function onDown(o: any) {
      // 仅响应鼠标左键
      if (o.e.button !== 0) return
      if (o.target) return

      c.selection = false
      isDrawing = true
      const { x, y } = o.scenePoint
      startX = x
      startY = y
      currentShape = new Ellipse({
        left: startX,
        top: startY,
        rx: 0,
        ry: 0,
        fill: 'transparent',
        stroke: brushColor.value,
        strokeWidth: brushWidth.value,
        originX: 'left',
        originY: 'top',
        selectable: false,
        evented: false,
        ...CORNER_DEFAULTS,
      })
      c.add(currentShape)
    }

    function onMove(o: any) {
      if (!isDrawing || !currentShape) return
      const { x, y } = o.scenePoint
      const rx = Math.abs(x - startX) / 2
      const ry = Math.abs(y - startY) / 2
      currentShape.set({
        left: x > startX ? startX : startX - rx * 2,
        top: y > startY ? startY : startY - ry * 2,
        rx,
        ry,
      })
      c.renderAll()
    }

    function onUp() {
      if (!isDrawing) return
      isDrawing = false
      // 丢弃零尺寸图形（点击未拖拽）
      const w = currentShape?.width ?? 0
      const h = currentShape?.height ?? 0
      if (w < 3 && h < 3) {
        if (currentShape) c.remove(currentShape)
        currentShape = null
        c.renderAll()
        return
      }
      currentShape?.set({
        selectable: true,
        evented: true,
        strokeUniform: true,
        perPixelTargetFind: true,
      })
      if (currentShape) {
        c.setActiveObject(currentShape)
        c.renderAll()
      }
      currentShape = null
      pushHistory()
    }

    c.on('mouse:down', onDown)
    c.on('mouse:move', onMove)
    c.on('mouse:up', onUp)
    teardownEvents.push(() => {
      c.off('mouse:down', onDown)
      c.off('mouse:move', onMove)
      c.off('mouse:up', onUp)
    })
  }

  /** 箭头工具 */
  function setupArrow() {
    if (!canvas.value) return
    const c = canvas.value
    c.isDrawingMode = false
    c.selection = false
    c.defaultCursor = 'crosshair'

    let arrowLine: FabricObject | null = null
    let arrowHead: FabricObject | null = null

    function onDown(o: any) {
      // 仅响应鼠标左键
      if (o.e.button !== 0) return
      if (o.target) return

      const { x, y } = o.scenePoint
      isDrawing = true
      startX = x
      startY = y

      arrowLine = new Line([startX, startY, startX, startY], {
        stroke: brushColor.value,
        strokeWidth: brushWidth.value,
        selectable: false,
        evented: false,
        ...CORNER_DEFAULTS,
      })

      const headSize = Math.max(brushWidth.value * 4, 12)
      arrowHead = new Triangle({
        width: headSize,
        height: headSize * 0.7,
        fill: brushColor.value,
        left: startX,
        top: startY,
        originX: 'center',
        originY: 'center',
        selectable: false,
        evented: false,
        ...CORNER_DEFAULTS,
      })

      c.add(arrowLine)
      c.add(arrowHead)
    }

    function onMove(o: any) {
      if (!isDrawing || !arrowLine || !arrowHead) return
      const { x, y } = o.scenePoint
      const dx = x - startX
      const dy = y - startY
      const dist = Math.sqrt(dx * dx + dy * dy)
      if (dist < 3) return

      const lineAngle = Math.atan2(dy, dx) * (180 / Math.PI)
      const line = arrowLine as any
      line.set({ x2: x, y2: y })

      arrowHead.set({
        left: x,
        top: y,
        angle: lineAngle + 90,
      })

      c.renderAll()
    }

    function onUp() {
      if (!isDrawing) return
      isDrawing = false

      if (arrowLine && arrowHead) {
        const line = arrowLine as any
        const dx = (line.x2 ?? 0) - (line.x1 ?? 0)
        const dy = (line.y2 ?? 0) - (line.y1 ?? 0)
        if (Math.sqrt(dx * dx + dy * dy) < 5) {
          c.remove(arrowLine)
          c.remove(arrowHead)
        } else {
          // 移除松散对象并编组以便统一选中
          c.remove(arrowLine)
          c.remove(arrowHead)
          arrowLine.set({ selectable: true, evented: true })
          arrowHead.set({ selectable: true, evented: true })
          const group = new Group([arrowLine, arrowHead], {
            selectable: true,
            evented: true,
            perPixelTargetFind: true,
            ...CORNER_DEFAULTS,
          })
          c.add(group)
          c.setActiveObject(group)
          pushHistory()
        }
      }

      arrowLine = null
      arrowHead = null
    }

    c.on('mouse:down', onDown)
    c.on('mouse:move', onMove)
    c.on('mouse:up', onUp)
    teardownEvents.push(() => {
      c.off('mouse:down', onDown)
      c.off('mouse:move', onMove)
      c.off('mouse:up', onUp)
    })
  }

  /** 直线工具 */
  function setupLine() {
    if (!canvas.value) return
    const c = canvas.value
    c.isDrawingMode = false
    c.selection = false
    c.defaultCursor = 'crosshair'

    function onDown(o: any) {
      // 仅响应鼠标左键
      if (o.e.button !== 0) return
      if (o.target) return

      c.selection = false
      isDrawing = true
      const { x, y } = o.scenePoint
      startX = x
      startY = y
      currentShape = new Line([startX, startY, startX, startY], {
        stroke: brushColor.value,
        strokeWidth: brushWidth.value,
        selectable: false,
        evented: false,
        ...CORNER_DEFAULTS,
      })
      c.add(currentShape)
    }

    function onMove(o: any) {
      if (!isDrawing || !currentShape) return
      const { x, y } = o.scenePoint
      const line = currentShape as any
      line.set({ x2: x, y2: y })
      c.renderAll()
    }

    function onUp() {
      if (!isDrawing) return
      isDrawing = false
      // 丢弃零尺寸图形（点击未拖拽）
      const w = currentShape?.width ?? 0
      const h = currentShape?.height ?? 0
      if (w < 3 && h < 3) {
        if (currentShape) c.remove(currentShape)
        currentShape = null
        c.renderAll()
        return
      }
      currentShape?.set({
        selectable: true,
        evented: true,
        strokeUniform: true,
        perPixelTargetFind: true,
      })
      if (currentShape) {
        c.setActiveObject(currentShape)
        c.renderAll()
      }
      currentShape = null
      pushHistory()
    }

    c.on('mouse:down', onDown)
    c.on('mouse:move', onMove)
    c.on('mouse:up', onUp)
    teardownEvents.push(() => {
      c.off('mouse:down', onDown)
      c.off('mouse:move', onMove)
      c.off('mouse:up', onUp)
    })
  }

  /** 文字工具 */
  function setupText() {
    if (!canvas.value) return
    const c = canvas.value
    c.isDrawingMode = false
    c.selection = false
    c.defaultCursor = 'copy'

    const fontSize = 20
    let justExitedEditing = false

    function onDown(o: any) {
      if (o.e.button !== 0) return
      if (justExitedEditing) return
      if (o.target) return
      const { x, y } = o.scenePoint
      const text = new IText('点击编辑文字', {
        left: x,
        top: y,
        fill: brushColor.value,
        fontSize,
        fontFamily: 'Microsoft YaHei UI',
        ...CORNER_DEFAULTS,
      })
      c.add(text)
      c.setActiveObject(text)
      c.renderAll()
      pushHistory()
      text.enterEditing()
      text.selectAll()

      // Ctrl+Enter 结束编辑
      function onTextKeydown(e: KeyboardEvent) {
        if (e.key === 'Enter' && e.ctrlKey) {
          text.exitEditing()
        }
      }
      window.addEventListener('keydown', onTextKeydown)

      // 追踪编辑期间文本内容是否发生变化
      let edited = false
      text.on('changed', () => {
        edited = true
      })
      text.on('editing:exited', () => {
        window.removeEventListener('keydown', onTextKeydown)
        if (edited) {
          skipNextModified = true
          pushHistory()
        }
        justExitedEditing = true
        setTimeout(() => {
          justExitedEditing = false
        }, 0)
      })
    }

    c.on('mouse:down', onDown)
    teardownEvents.push(() => c.off('mouse:down', onDown))
  }

  /** 裁剪工具 */
  function setupCrop() {
    if (!canvas.value) return
    const c = canvas.value
    c.isDrawingMode = false
    c.selection = true
    c.defaultCursor = 'default'

    // 重置缩放/平移回原点，使裁剪框与图片对齐
    c.setViewportTransform([1, 0, 0, 1, 0, 0])
    currentZoom.value = 1
    c.renderAll()

    // 使用实际的背景图片尺寸（之前的裁剪可能使其变小）
    const bg = c.getObjects()[0]
    const w = (bg?.width ?? imageWidth.value) * (bg?.scaleX ?? 1)
    const h = (bg?.height ?? imageHeight.value) * (bg?.scaleY ?? 1)

    // 创建裁剪选区矩形 —— 初始为完整图片尺寸
    const cr = new Rect({
      left: 0,
      top: 0,
      width: w - 2,
      height: h - 2,
      fill: 'transparent',
      stroke: '#fa0000',
      strokeWidth: 2,
      strokeDashArray: [],
      _cropRect: true,
      originX: 'left',
      originY: 'top',
      selectable: true,
      evented: true,
      hasControls: true,
      hasBorders: true,
      lockRotation: true,
      lockSkewingX: true,
      lockSkewingY: true,
      cornerColor: '#ffffff',
      cornerSize: 12,
      transparentCorners: false,
    })
    cropRect = cr
    // 旋转控制点设置为不可见
    cropRect.controls.mtr = new Control({
      visible: false,
    })

    // 四个遮罩层，使裁剪框外的区域变暗
    function makeMask() {
      return new Rect({
        fill: 'rgba(0,0,0,0.45)',
        _cropMask: true,
        originX: 'left',
        originY: 'top',
        selectable: false,
        evented: true,
        hasControls: false,
        hasBorders: false,
        lockMovementX: true,
        lockMovementY: true,
        hoverCursor: 'default',
      })
    }
    const mTop = makeMask()
    const mBottom = makeMask()
    const mLeft = makeMask()
    const mRight = makeMask()
    /** 根据裁剪框位置更新四个遮罩 */
    function updateMasks() {
      const b = cr.getBoundingRect()
      mTop.set({ left: 0, top: 0, width: w, height: Math.max(0, b.top) })
      mBottom.set({
        left: 0,
        top: b.top + b.height,
        width: w,
        height: Math.max(0, h - b.top - b.height),
      })
      mLeft.set({ left: 0, top: b.top, width: Math.max(0, b.left), height: b.height })
      mRight.set({
        left: b.left + b.width,
        top: b.top,
        width: Math.max(0, w - b.left - b.width),
        height: b.height,
      })
      cr.setCoords()
      c.renderAll()
    }

    // 将裁剪框约束在图片边界内
    function constrain() {
      const b = cr.getBoundingRect()
      let changed = false
      if (b.left < 0) {
        cr.left -= b.left
        changed = true
      }
      if (b.top < 0) {
        cr.top -= b.top
        changed = true
      }
      if (b.left + b.width > w) {
        cr.left -= b.left + b.width - w
        changed = true
      }
      if (b.top + b.height > h) {
        cr.top -= b.top + b.height - h
        changed = true
      }
      if (b.width > w) {
        cr.scaleX = w / ((cr as any).width || w)
        cr.left = 0
        changed = true
      }
      if (b.height > h) {
        cr.scaleY = h / ((cr as any).height || h)
        cr.top = 0
        changed = true
      }
      if (changed) cr.setCoords()
    }

    c.add(mTop, mBottom, mLeft, mRight, cr)
    c.setActiveObject(cr)
    updateMasks()

    // 拖拽过程中仅更新遮罩（不做约束，避免拉扯感）
    function onModify() {
      updateMasks()
    }
    function onModified() {
      constrain()
      updateMasks()
    }

    cr.on('moving', onModify)
    cr.on('scaling', onModify)
    cr.on('modified', onModified)

    teardownEvents.push(() => {
      cr.off('moving', onModify)
      cr.off('scaling', onModify)
      cr.off('modified', onModified)
      c.remove(mTop, mBottom, mLeft, mRight, cr)
      cropRect = null
    })
  }

  /** 执行裁剪：将画布内容裁剪到裁剪框范围内 */
  function applyCrop(): Promise<void> {
    if (!canvas.value || !cropRect) return Promise.resolve()
    const c = canvas.value
    const bounds = cropRect.getBoundingRect()

    // 裁剪到图片范围内
    const left = Math.max(0, Math.round(bounds.left))
    const top = Math.max(0, Math.round(bounds.top))
    const w = Math.min(imageWidth.value - left, Math.round(bounds.width))
    const h = Math.min(imageHeight.value - top, Math.round(bounds.height))

    // 清理期间禁止渲染，避免视觉闪烁
    c.renderOnAddRemove = false

    // 任何提前返回之前都先清理裁剪 UI
    removeToolEvents()
    c.discardActiveObject()
    c.renderOnAddRemove = true
    c.renderAll()

    if (w < 10 || h < 10) return Promise.resolve()

    // 如果裁剪范围覆盖整张图片则跳过（初始裁剪框有 2px 容差）
    // 对比实际背景图尺寸，而非 imageWidth/imageHeight（之前的裁剪可能使其过时）
    const bgObj = c.getObjects()[0]
    const fullW = (bgObj?.width ?? w) * (bgObj?.scaleX ?? 1)
    const fullH = (bgObj?.height ?? h) * (bgObj?.scaleY ?? 1)
    if (left <= 2 && top <= 2 && w >= fullW - 2 && h >= fullH - 2) {
      return Promise.resolve()
    }

    // 保存标注对象（跳过索引 0 的背景图）
    const annotations = c.getObjects().slice(1)

    // 捕获前隐藏标注，防止被烘焙到裁剪后的图片像素中（之后会重新添加为对象）
    for (const obj of annotations) {
      obj.set({ visible: false })
    }
    c.renderAll()

    // 通过离屏 canvas 执行裁剪
    const sourceEl = c.toCanvasElement()
    const outCanvas = document.createElement('canvas')
    outCanvas.width = w
    outCanvas.height = h
    const ctx = outCanvas.getContext('2d')!
    const retinaScale = c.getRetinaScaling()
    ctx.drawImage(
      sourceEl,
      left * retinaScale,
      top * retinaScale,
      w * retinaScale,
      h * retinaScale,
      0,
      0,
      w,
      h
    )

    // 替换画布内容
    const dataUrl = outCanvas.toDataURL('image/png')
    return FabricImage.fromURL(dataUrl, { crossOrigin: 'anonymous' }).then((img) => {
      if (!canvas.value) return
      const c2 = canvas.value
      c2.clear()
      img.set({
        left: 0,
        top: 0,
        originX: 'left',
        originY: 'top',
        selectable: false,
        evented: false,
      })
      c2.add(img)

      // 平移并重新添加标注对象
      for (const obj of annotations) {
        obj.set({
          left: (obj.left ?? 0) - left,
          top: (obj.top ?? 0) - top,
          visible: true,
        })
        c2.add(obj)
      }

      c2.renderAll()
      pushHistory()
    })
  }

  /** 切换工具 */
  function setTool(tool: EditorTool) {
    // 应用裁剪并退出裁剪模式（切换到其他工具或再次点击裁剪）
    if (currentTool.value === 'crop' && cropRect) {
      if (tool !== 'crop') {
        applyCrop()
      } else {
        // 再次点击裁剪：应用裁剪并退出到选择模式
        applyCrop()
        currentTool.value = 'pointer'
        removeToolEvents()
        setupPointer()
        if (canvas.value) canvas.value.uniformScaling = true
        return
      }
    }
    currentTool.value = tool
    removeToolEvents()
    // 仅裁剪框允许非等比缩放
    if (canvas.value) {
      canvas.value.uniformScaling = tool !== 'crop'
    }
    switch (tool) {
      case 'pointer':
        setupPointer()
        break
      case 'pencil':
        setupPencil()
        break
      case 'highlighter':
        setupHighlighter()
        break
      case 'rectangle':
        setupRectangle()
        break
      case 'circle':
        setupCircle()
        break
      case 'arrow':
        setupArrow()
        break
      case 'line':
        setupLine()
        break
      case 'text':
        setupText()
        break
      case 'crop':
        setupCrop()
        break
      default:
        break
    }
  }

  // ---- 保存 / 导出 ----

  async function save(fileName: string): Promise<EditResult> {
    if (!canvas.value) {
      throw new Error('Canvas not initialized')
    }

    const c = canvas.value

    // 如果处于裁剪模式，导出前先应用裁剪
    if (currentTool.value === 'crop' && cropRect) {
      await applyCrop()
    }

    // 禁用选中视觉效果以干净导出
    c.discardActiveObject()
    c.renderAll()

    // 仅导出图片内容区域（背景对象），而非整个画布
    const bg = c.getObjects()[0]
    const imgW = Math.round((bg?.width ?? imageWidth.value) * (bg?.scaleX ?? 1))
    const imgH = Math.round((bg?.height ?? imageHeight.value) * (bg?.scaleY ?? 1))
    const imgLeft = bg?.left ?? 0
    const imgTop = bg?.top ?? 0

    const sourceEl = c.toCanvasElement()
    const retinaScale = c.getRetinaScaling()
    const outCanvas = document.createElement('canvas')
    outCanvas.width = imgW
    outCanvas.height = imgH
    const ctx = outCanvas.getContext('2d')!
    ctx.drawImage(
      sourceEl,
      imgLeft * retinaScale,
      imgTop * retinaScale,
      imgW * retinaScale,
      imgH * retinaScale,
      0,
      0,
      imgW,
      imgH
    )

    const dataUrl = outCanvas.toDataURL('image/png')

    // 将 data URL 转换为 Blob
    const resp = await fetch(dataUrl)
    const blob = await resp.blob()

    // 生成输出文件名
    const baseName = fileName.replace(/\.[^.]+$/, '')
    const outName = `${baseName}_edited.png`

    const file = new File([blob], outName, { type: 'image/png' })
    const previewUrl = URL.createObjectURL(file)
    objectUrls.push(previewUrl)

    return { blob, file, previewUrl }
  }

  // ---- 清理 ----

  function destroy() {
    removeToolEvents()
    if (deleteHandler) {
      window.removeEventListener('keydown', deleteHandler)
      deleteHandler = null
    }
    if (wheelHandler && canvas.value) {
      canvas.value.off('mouse:wheel', wheelHandler)
      wheelHandler = null
    }
    for (const url of objectUrls) {
      URL.revokeObjectURL(url)
    }
    objectUrls.length = 0
    if (canvas.value) {
      canvas.value.dispose()
      canvas.value = null
    }
    history.value = []
    historyIndex.value = -1
  }

  // ---- 公开 API ----
  return {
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
    canvas,
    imageWidth,
    imageHeight,
    currentZoom,
    resetZoom,
  }
}
