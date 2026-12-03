<template>
  <!-- v-html 注入的 <img>/代码无法直接绑事件：点击/失败统一在容器上做委托（.capture 保证 img 的 error 能被捕获） -->
  <span
    v-if="inline"
    class="message-md-inline"
    v-html="info.html"
    @click="onMarkdownClick"
    @error.capture="handleImgError"
  />
  <div
    v-else
    class="segment-block message-markdown"
    v-html="info.html"
    @click="onMarkdownClick"
    @error.capture="handleImgError"
  />
</template>

<script lang="ts" setup>
  import { openImageEditor } from '@/composables/useImageEditorDialog'
  import { useLightbox } from '@/composables/useLightbox'
  import type { MarkdownSegment } from '@/types/message'
  import { CHECKIN_LINK_PREFIX } from '@/utils/checkinUtil'
  import { writeClipboardText } from '@/utils/copyUtil'
  import { renderMarkdownInfo } from '@/utils/markdownRenderer'
  import { useSessionContext } from '@/views/chat/composables/session/sessionContext'
  import { openCheckinDetailDialog } from '@/views/chat/features/checkin/checkinDialogs'
  import type { SegmentViewProps } from '@/views/chat/types/messageSegmentView'
  import { computed } from 'vue'
  import { useSegmentMedia } from './useSegmentMedia'

  const props = defineProps<SegmentViewProps<MarkdownSegment>>()

  const ctx = useSessionContext()
  const { openLightbox } = useLightbox({
    getMessages: () => ctx.messageListRef.value?.messages ?? [],
    // 编辑结果作为待发送附件插入本面板输入区
    onEdit: (url, fileName) =>
      openImageEditor({
        imageUrl: url,
        fileName,
        onSave: (result) => ctx.chatInputRef.value?.insertInlineImage(result.file),
      }),
  })

  /** Markdown 渲染信息（renderMarkdownInfo 内部按 content 缓存解析结果） */
  const info = computed(() => renderMarkdownInfo(props.seg.content))
  const { handleImgError } = useSegmentMedia()

  /** 复制按钮「已复制」的复位定时器（v-html 注入的元素无法挂组件状态，用 WeakMap 关联） */
  const copyResetTimers = new WeakMap<HTMLElement, number>()

  /**
   * markdown 容器上的点击委托：
   * 1. 内嵌图 → 打开灯箱（阻止其外层 <a> 的默认跳转，保证与灯箱图集一致）；
   * 2. 应用内跳转链接（hallo://checkin/{id}）→ 拦截后打开签到详情弹窗（不新标签页）；
   * 3. 代码块「复制」：触发器是 v-html 注入的 span，无法直接绑事件，改在块容器上事件委托。
   * 注：文件不再在此处理 —— markdown 里的 /file/ 链接已在显示层拆成独立 FILE 段，
   *    下载交互由 FileSegmentView 自带下载按钮负责。
   */
  const onMarkdownClick = (e: MouseEvent) => {
    const root = e.currentTarget as HTMLElement
    const target = e.target as Element
    const img = target.closest?.('img') as HTMLImageElement | null
    if (img && root.contains(img)) {
      // 用 getAttribute('src') 保留源码字面值（相对路径/转义后的 ( ) 保持原样），与收集的条目 url 一致
      const key = img.getAttribute('src') || img.src
      if (key) {
        e.preventDefault()
        openLightbox(props.message, key)
      }
      return
    }
    const link = target.closest?.('a') as HTMLAnchorElement | null
    if (link && root.contains(link)) {
      const href = link.getAttribute('href') || ''
      if (href.startsWith(CHECKIN_LINK_PREFIX)) {
        e.preventDefault()
        const checkinId = Number(href.slice(CHECKIN_LINK_PREFIX.length))
        if (Number.isFinite(checkinId)) openCheckinDetailDialog(checkinId)
        return
      }
    }
    const copyBtn = target.closest?.('[data-md-copy]') as HTMLElement | null
    if (!copyBtn || !root.contains(copyBtn)) return
    const codeEl = copyBtn.closest('.markdown-code-wrap')?.querySelector('pre code')
    const content = codeEl?.textContent ?? ''
    if (!content) return
    writeClipboardText(content).then((copied) => {
      if (!copied) return
      copyBtn.textContent = '已复制'
      const prevTimer = copyResetTimers.get(copyBtn)
      if (prevTimer) window.clearTimeout(prevTimer)
      copyResetTimers.set(
        copyBtn,
        window.setTimeout(() => {
          copyBtn.textContent = '复制'
          copyResetTimers.delete(copyBtn)
        }, 1500)
      )
    })
  }
</script>

<style scoped>
  /* ── Markdown 单段文本（行内模式） */
  .message-md-inline {
    font-size: 14px !important;
    white-space: normal;
    word-break: break-word;
    vertical-align: baseline;
  }
  .message-md-inline :deep(code:not(pre code)) {
    background: rgba(var(--v-theme-on-surface), 0.06);
    border: 1px solid rgba(var(--v-theme-on-surface), 0.08);
    border-radius: 3px;
    padding: 1px 4px;
    font-family: 'Cascadia Code', Consolas, 'Courier New', monospace;
    font-size: 0.92em;
  }
  .message-md-inline :deep(a) {
    color: rgb(var(--v-theme-primary));
    text-decoration: none;
    word-break: break-all;
  }
  .message-md-inline :deep(a:hover) {
    text-decoration: underline;
  }
  /* 斜体：CJK 字体无斜体字形，依赖 font-synthesis 字体合成倾斜（与旧 .mark-italic 方案一致） */
  .message-md-inline :deep(em),
  .message-markdown :deep(em) {
    font-style: italic;
    font-synthesis: style;
  }
  /* markdown 内嵌行内图：随气泡限宽、高封顶、圆角可点。
     点击由容器事件委托到灯箱（见 onMarkdownClick）。同时覆盖行内单段与块级富文本里的图。
     vertical-align: bottom：文字与图同排时，图的底边与文字行底边齐平
     （与输入框编辑器的行内图 .inline-image-node 一致，见 InlineImageNodeView.vue）；不用 middle，
     否则同行文字会浮在图高中央。 */
  .message-md-inline :deep(img),
  .message-markdown :deep(img) {
    max-width: 100%;
    max-height: 160px;
    border-radius: 6px;
    cursor: pointer;
    display: inline-block;
    vertical-align: bottom;
  }

  /* ── Markdown 渲染样式 ─────────────────────────────── */
  .message-markdown :deep(> :first-child) {
    margin-top: 0;
  }
  .message-markdown :deep(> :last-child) {
    margin-bottom: 0;
  }
  .message-markdown :deep(p) {
    margin: 6px 0;
    font-size: 15px !important;
    line-height: 1.6;
    word-break: break-word;
  }
  .message-markdown :deep(h1),
  .message-markdown :deep(h2),
  .message-markdown :deep(h3),
  .message-markdown :deep(h4),
  .message-markdown :deep(h5),
  .message-markdown :deep(h6) {
    font-weight: 600;
    line-height: 1.4;
    word-break: break-word;
  }
  .message-markdown :deep(h1) {
    font-size: 20px;
    margin: 12px 0 6px;
  }
  .message-markdown :deep(h2) {
    font-size: 18px;
    margin: 10px 0 5px;
  }
  .message-markdown :deep(h3) {
    font-size: 16px;
    margin: 8px 0 4px;
  }
  .message-markdown :deep(h4) {
    font-size: 15px;
    margin: 6px 0 3px;
  }
  .message-markdown :deep(h5) {
    font-size: 14px;
    margin: 5px 0 2px;
  }
  .message-markdown :deep(h6) {
    font-size: 13px;
    margin: 4px 0 2px;
  }
  .message-markdown :deep(ul),
  .message-markdown :deep(ol) {
    padding-left: 1.5em;
    margin: 6px 0;
  }
  .message-markdown :deep(li) {
    margin: 2px 0;
    line-height: 1.5;
  }
  .message-markdown :deep(blockquote) {
    margin: 6px 0;
    padding: 6px 12px;
    border-left: 3px solid rgba(var(--v-theme-primary), 0.45);
    background: rgba(var(--v-theme-primary), 0.04);
    color: rgba(var(--v-theme-on-surface), 0.72);
  }
  .message-markdown :deep(blockquote p) {
    margin: 2px 0;
  }
  /* 围栏代码块（markdown 渲染端产出，人类/AI 同构）：圆角容器 + 顶栏（语言/复制）+ 等宽正文 */
  .message-markdown :deep(.markdown-code-wrap) {
    margin: 6px 0;
    background: rgba(var(--v-theme-on-surface), 0.06);
    border: 1px solid rgba(var(--v-theme-on-surface), 0.1);
    border-radius: 6px;
    overflow: hidden;
  }
  .message-markdown :deep(.markdown-code-header) {
    display: flex;
    align-items: center;
    padding: 2px 6px 2px 12px;
    background: rgba(var(--v-theme-on-surface), 0.05);
    border-bottom: 1px solid rgba(var(--v-theme-on-surface), 0.06);
  }
  .message-markdown :deep(.markdown-code-lang) {
    font-family: 'Cascadia Code', Consolas, 'Courier New', monospace;
    font-size: 11px;
    color: rgba(var(--v-theme-on-surface), 0.45);
    text-transform: lowercase;
  }
  .message-markdown :deep(.markdown-code-copy) {
    /* 无语言标签时复制按钮也靠右：margin-left:auto 而非 space-between */
    margin-left: auto;
    font-family: inherit;
    font-size: 11px;
    color: rgba(var(--v-theme-on-surface), 0.55);
    padding: 2px 8px;
    border-radius: 4px;
    cursor: pointer;
    user-select: none;
  }
  .message-markdown :deep(.markdown-code-copy:hover) {
    background: rgba(var(--v-theme-on-surface), 0.08);
    color: rgba(var(--v-theme-on-surface), 0.85);
  }
  .message-markdown :deep(.markdown-code-block) {
    margin: 0;
    padding: 8px 12px;
    background: transparent;
    font-family: 'Cascadia Code', Consolas, 'Courier New', monospace;
    font-size: 13px;
    line-height: 1.5;
    white-space: pre;
    overflow-x: auto;
    max-height: 550px;
    word-break: normal;
  }
  .message-markdown :deep(.markdown-code-block code) {
    background: none;
    padding: 0;
  }
  /* highlight.js 代码高亮背景微调：与整体气泡背景融合 */
  .message-markdown :deep(.hljs) {
    background: transparent;
    padding: 0;
    overflow: visible;
  }
  .message-markdown :deep(code:not(pre code)) {
    background: rgba(var(--v-theme-on-surface), 0.06);
    border: 1px solid rgba(var(--v-theme-on-surface), 0.08);
    border-radius: 3px;
    padding: 1px 4px;
    font-family: 'Cascadia Code', Consolas, 'Courier New', monospace;
    font-size: 0.92em;
  }
  .message-markdown :deep(.markdown-table-wrap) {
    max-width: 100%;
    margin: 8px 0;
    overflow-x: auto;
  }
  .message-markdown :deep(table) {
    border-collapse: collapse;
    margin: 0;
    font-size: 14px;
    white-space: nowrap;
    word-break: normal;
  }
  .message-markdown :deep(th),
  .message-markdown :deep(td) {
    border: 1px solid rgba(var(--v-theme-on-surface), 0.15);
    padding: 6px 10px;
    text-align: left;
  }
  .message-markdown :deep(th) {
    background: rgba(var(--v-theme-on-surface), 0.06);
    font-weight: 600;
  }
  .message-markdown :deep(hr) {
    border: none;
    border-top: 1px solid rgba(var(--v-theme-on-surface), 0.12);
    margin: 10px 0;
  }
  .message-markdown :deep(a) {
    color: rgb(var(--v-theme-primary));
    text-decoration: none;
  }
  .message-markdown :deep(a:hover) {
    text-decoration: underline;
  }
</style>
