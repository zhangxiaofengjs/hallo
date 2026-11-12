<template>
  <div class="segment-list">
    <template v-for="(seg, si) in displaySegments" :key="si">
      <!-- 文件（独占一行） -->
      <div v-if="seg.type === MessageSegmentType.FILE" class="segment-block">
        <MessageFileCard :attachment="asFile(seg)" />
      </div>
      <!-- 图片：block=true 的图片组另起一行，组内连续图片仍同行；行内图片随文字流排布 -->
      <template v-else-if="seg.type === MessageSegmentType.IMAGE">
        <br v-if="isBlockImageStart(seg) && si > 0" />
        <img
          v-if="asImage(seg).url"
          class="message-media-image"
          :src="asImage(seg).url"
          :alt="asImage(seg).fileName || '图片'"
          @click="onImageClick(asImage(seg))"
          @load="emit('imageLoaded')"
          @error="onMarkdownImgError"
        />
        <br v-if="isBlockImageGroupEnd(si) && si < displaySegments.length - 1" />
      </template>
      <!-- 引用卡片（快照渲染，不再查询原消息；独占一行） -->
      <div v-else-if="seg.type === MessageSegmentType.QUOTE" class="segment-block message-quote">
        <div class="message-quote-header">
          <span class="message-quote-name">
            {{ asQuote(seg).fromNickname || asQuote(seg).fromUid }}
          </span>
          <span v-if="quoteTime(asQuote(seg))" class="message-quote-time">
            {{ quoteTime(asQuote(seg)) }}
          </span>
          <button
            v-if="asQuote(seg).messageId"
            type="button"
            class="message-quote-jump"
            title="跳转到原消息"
            aria-label="跳转到原消息"
            @click.stop="onQuoteJump(asQuote(seg))"
          >
            <v-icon icon="mdi-crosshairs-gps" size="13" />
          </button>
        </div>
        <MessageQuoteContent
          class="message-quote-body"
          :segments="asQuote(seg).content"
          @image-loaded="emit('imageLoaded')"
        />
      </div>
      <!-- @提醒（与文本同为行内内容，流式排布） -->
      <span
        v-else-if="seg.type === MessageSegmentType.MENTION"
        class="mention-tag"
        :class="{ 'mention-self': isMentionSelf(asMention(seg).userUid) }"
      >
        @{{ mentionNickname(asMention(seg)) || asMention(seg).userUid }}
      </span>
      <!-- @所有人（@所有人 也对自己高亮） -->
      <span
        v-else-if="seg.type === MessageSegmentType.MENTION_ALL"
        class="mention-tag mention-self"
      >
        @所有人
      </span>
      <!-- Markdown 单段文本（恰好一个 <p>，如人类消息文本流）：行内渲染，与图片/@ 流式同排。
            v-html 注入的 <img>/代码无法直接绑事件：点击/加载/失败统一在容器上做委托（.message-markdown 同理） -->
      <span
        v-else-if="seg.type === MessageSegmentType.MARKDOWN && markdownInfo(asMarkdown(seg)).inline"
        class="message-md-inline"
        v-html="markdownInfo(asMarkdown(seg)).html"
        @click="onMarkdownClick"
        @load.capture="onMarkdownMedia"
        @error.capture="onMarkdownImgError"
      />
      <!-- Markdown 富文本（多段/标题/列表/表格/代码高亮等）：独占一行的块级 -->
      <div
        v-else-if="seg.type === MessageSegmentType.MARKDOWN"
        class="segment-block message-markdown"
        v-html="markdownInfo(asMarkdown(seg)).html"
        @click="onMarkdownClick"
        @load.capture="onMarkdownMedia"
        @error.capture="onMarkdownImgError"
      />
    </template>
    <!-- AI 流式思考态：内容末尾三点动画（依次浮现） -->
    <span v-if="thinking" class="thinking-dots">
      <span class="thinking-dot"></span>
      <span class="thinking-dot"></span>
      <span class="thinking-dot"></span>
    </span>
    <!-- 发送状态图标：始终渲染在整条消息内容的末尾（行内内容后跟随 / 图片文件下方右对齐） -->
    <span
      v-if="$slots.trailing"
      class="segment-trailing"
      :class="{ 'segment-trailing-inline': isLastSegmentInline }"
    >
      <slot name="trailing" />
    </span>
  </div>
</template>

<script setup lang="ts">
  import { MessageSegmentType } from '@/enums/messageEnum'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import type {
    FileSegment,
    ImageSegment,
    MarkdownSegment,
    MentionSegment,
    MessageSegment,
    QuoteSegment,
  } from '@/types/message'
  import { formatMessageTime } from '@/utils/chatTimeUtil'
  import { CHECKIN_LINK_PREFIX } from '@/utils/checkinUtil'
  import { writeClipboardText } from '@/utils/copyUtil'
  import { renderMarkdownInfo } from '@/utils/markdownRenderer'
  import MessageFileCard from '@/views/chat/components/message/MessageList/MessageItem/MessageSegmentRenderer/MessageFileCard.vue'
  import MessageQuoteContent from '@/views/chat/components/message/MessageList/MessageItem/MessageSegmentRenderer/MessageQuoteContent.vue'
  import { storeToRefs } from 'pinia'
  import { computed } from 'vue'

  const props = defineProps<{
    segments: MessageSegment[]
    /** 群成员 uid → 昵称 映射（渲染 @ 时把历史消息的 uid 解析回昵称） */
    memberNameMap?: Record<string, string>
    /** AI 流式思考态：内容末尾追加三点动画（占位/流式期间） */
    thinking?: boolean
  }>()

  const emit = defineEmits<{
    /** imageKey：markdown 内嵌图点击时传渲染后 <img> 的 src（解码后与收集条目 url 一致） */
    lightbox: [imageKey: string]
    imageLoaded: []
    checkinDetail: [checkinId: number]
    /** 点击引用卡片 → 跳转到原消息 */
    jumpToMessage: [messageId: number]
  }>()

  // 类型守卫
  const asFile = (s: MessageSegment) => s as FileSegment
  const asImage = (s: MessageSegment) => s as ImageSegment
  const asMention = (s: MessageSegment) => s as MentionSegment
  const asMarkdown = (s: MessageSegment) => s as MarkdownSegment
  const asQuote = (s: MessageSegment) => s as QuoteSegment
  const quoteTime = (seg: QuoteSegment) => formatMessageTime(seg.timestamp)

  /** 点击引用头部跳转图标 → 跳转到原消息 */
  const onQuoteJump = (quote: QuoteSegment) => {
    if (quote.messageId) emit('jumpToMessage', quote.messageId)
  }
  /** Markdown 段渲染信息（renderMarkdownInfo 内部按 content 缓存解析结果） */
  const markdownInfo = (seg: MarkdownSegment) => renderMarkdownInfo(seg.content)
  const displaySegments = computed(() => props.segments)

  /** 图片组是否另起一行（组首 block=true；组内后续图片 block=false 保持同行） */
  const imageGroupStart = (index: number) => {
    if ((displaySegments.value[index] as ImageSegment).block) return index
    let start = index
    while (start > 0 && displaySegments.value[start - 1].type === MessageSegmentType.IMAGE) {
      start -= 1
      if ((displaySegments.value[start] as ImageSegment).block) break
    }
    return start
  }
  const isBlockImageStart = (seg: MessageSegment) =>
    seg.type === MessageSegmentType.IMAGE && Boolean((seg as ImageSegment).block)
  const isBlockImageGroup = (index: number) =>
    Boolean((displaySegments.value[imageGroupStart(index)] as ImageSegment).block)
  const isBlockImageGroupEnd = (index: number) => {
    const seg = displaySegments.value[index]
    if (seg.type !== MessageSegmentType.IMAGE) return false
    const next = displaySegments.value[index + 1]
    if (next?.type === MessageSegmentType.IMAGE) return false
    return isBlockImageGroup(index)
  }

  /** 点击图片：交给父级打开灯箱（useLightbox 会收集结构化 IMAGE 段） */
  const onImageClick = (image: ImageSegment) => {
    if (image.url) emit('lightbox', image.url)
  }

  /** markdown 内嵌图加载成功：高度变化时转发 imageLoaded 供父级重钉底部 */
  const onMarkdownMedia = () => {
    emit('imageLoaded')
  }

  /**
   * markdown 内嵌图加载失败（有 URL 但请求出错）：把 <img> 换成固定尺寸破图占位
   * （原生破图图标/alt 排版易错位，占位与 MessageImageBubble 失败态同规格）。
   */
  const onMarkdownImgError = (e: Event) => {
    const target = e.target as HTMLElement | null
    if (!target || target.tagName !== 'IMG') return
    const img = target as HTMLImageElement
    if (img.dataset.broken !== '1') {
      img.dataset.broken = '1'
      const holder = document.createElement('span')
      holder.className = 'message-md-broken-image'
      holder.textContent = img.getAttribute('alt')?.trim() || '图片已失效'
      img.replaceWith(holder)
    }
    emit('imageLoaded')
  }

  /**
   * markdown 容器上的点击委托：
   * 1. 内嵌图 → 打开灯箱（阻止其外层 <a> 的默认跳转，保证与灯箱图集一致）；
   * 2. 应用内跳转链接（hallo://checkin/{id}）→ 拦截后打开签到详情弹窗（不新标签页）；
   * 3. 代码块「复制」：触发器是 v-html 注入的 span，无法直接绑事件，改在块容器上事件委托。
   * 注：文件不再在此处理 —— markdown 里的 /file/ 链接已在显示层拆成独立 FILE 段，
   *    下载交互由 MessageFileCard 自带下载按钮负责。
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
        emit('lightbox', key)
      }
      return
    }
    const link = target.closest?.('a') as HTMLAnchorElement | null
    if (link && root.contains(link)) {
      const href = link.getAttribute('href') || ''
      if (href.startsWith(CHECKIN_LINK_PREFIX)) {
        e.preventDefault()
        const checkinId = Number(href.slice(CHECKIN_LINK_PREFIX.length))
        if (Number.isFinite(checkinId)) emit('checkinDetail', checkinId)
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
      const slot = 'mdCopyTimer'
      if ((copyBtn as any)[slot]) window.clearTimeout((copyBtn as any)[slot])
      ;(copyBtn as any)[slot] = window.setTimeout(() => {
        copyBtn.textContent = '复制'
        ;(copyBtn as any)[slot] = null
      }, 1500)
    })
  }

  /** @ 段昵称：发送时填的昵称 > 群成员表解析 > 兜底 uid */
  const mentionNickname = (seg: MentionSegment) =>
    seg.nickname || props.memberNameMap?.[seg.userUid] || ''

  /** 当前登录用户：渲染 @ 时判断是否指向自己（与 @所有人 同样高亮） */
  const { user: loginUser } = storeToRefs(useLoginUserStore())
  /** @ 是否指向登录用户自己 */
  const isMentionSelf = (uid?: string) => uid === loginUser.value?.uid

  /** 最后一段是否为行内内容（@提醒/单段 markdown 文本）：是则图标紧跟行内内容；否则图标在下方右对齐。
      文件对象段独占一行，图标放下方。 */
  const isLastSegmentInline = computed(() => {
    const last = displaySegments.value[displaySegments.value.length - 1]
    if (!last) return false
    if (last.type === MessageSegmentType.MENTION || last.type === MessageSegmentType.MENTION_ALL) {
      return true
    }
    if (last.type === MessageSegmentType.IMAGE) {
      return !isBlockImageGroup(displaySegments.value.length - 1)
    }
    // Markdown 段：单段文本视为行内（图标紧跟文本）；块级富文本落到下方右对齐
    if (last.type === MessageSegmentType.MARKDOWN) {
      return markdownInfo(asMarkdown(last)).inline
    }
    return false
  })
</script>

<style scoped>
  .segment-list {
    /* 块级流式布局：文本/@ 提醒/图片（行内元素）自然排布在同一行，超宽自动换行；文件等对象段由 .segment-block 独占一行 */
    display: block;
  }
  /* 文件等对象段：独占一行，垂直间距由 margin 提供（相邻块 margin 折叠，效果与原来 gap 一致） */
  .segment-block {
    display: block;
    margin: 4px 0;
  }
  .segment-block:first-child {
    margin-top: 0;
  }
  .segment-block:last-child {
    margin-bottom: 0;
  }
  .segment-trailing {
    display: block;
    text-align: right;
  }
  .segment-trailing-inline {
    display: inline;
  }
  /* AI 流式思考态：内容末尾三点动画（依次浮现） */
  .thinking-dots {
    display: inline-flex;
    gap: 3px;
    margin-left: 4px;
    vertical-align: middle;
  }
  .thinking-dot {
    width: 5px;
    height: 5px;
    border-radius: 50%;
    background: rgba(var(--v-theme-on-surface), 0.55);
    animation: thinkingDot 1.2s infinite ease-in-out;
  }
  .thinking-dot:nth-child(2) {
    animation-delay: 0.2s;
  }
  .thinking-dot:nth-child(3) {
    animation-delay: 0.4s;
  }
  @keyframes thinkingDot {
    0%,
    80%,
    100% {
      opacity: 0.25;
      transform: translateY(0);
    }
    40% {
      opacity: 1;
      transform: translateY(-3px);
    }
  }
  /* @提醒：与输入框中的 @ 节点同款高亮（原 MentionTag 组件，唯一消费者即本组件，已内联） */
  .mention-tag {
    color: rgb(var(--v-theme-primary));
    background: rgba(var(--v-theme-primary), 0.1);
    padding: 0 2px;
    border-radius: 2px;
  }
  .mention-self {
    background: #fff3e0;
    color: #e65100;
  }
  /* 黑天模式：@自己/所有人的橙底高亮改用暗色透明底 + 亮橙字 */
  .v-theme--dark .mention-self {
    background: rgba(230, 81, 0, 0.22);
    color: #ffb74d;
  }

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
  /* 结构化 IMAGE 段：与 markdown 内嵌图同规格；连续图片由 block 分组控制换行 */
  .message-media-image {
    max-width: 100%;
    max-height: 160px;
    border-radius: 6px;
    cursor: pointer;
    display: inline-block;
    vertical-align: bottom;
    margin: 0 2px;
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

  /* ── 引用卡片 ─────────────────────────────────────── */
  .message-quote {
    border-left: 3px solid rgba(var(--v-theme-primary), 0.45);
    background: rgba(var(--v-theme-primary), 0.04);
    border-radius: 6px;
    padding: 6px 10px;
    max-width: 100%;
  }
  .message-quote-jump {
    flex-shrink: 0;
    width: 18px;
    height: 18px;
    margin-left: auto;
    border: none;
    border-radius: 3px;
    background: transparent;
    color: rgba(var(--v-theme-on-surface), 0.45);
    cursor: pointer;
    padding: 0;
    display: inline-flex;
    align-items: center;
    justify-content: center;
  }
  .message-quote-jump:hover {
    background: rgba(var(--v-theme-primary), 0.1);
    color: rgb(var(--v-theme-primary));
  }
  .message-quote-header {
    display: flex;
    align-items: baseline;
    gap: 8px;
    margin-bottom: 2px;
  }
  .message-quote-name {
    font-size: 12px;
    font-weight: 600;
    color: rgba(var(--v-theme-on-surface), 0.78);
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  .message-quote-time {
    flex-shrink: 0;
    font-size: 12px;
    color: rgba(var(--v-theme-on-surface), 0.45);
  }
</style>

<style>
  /* markdown 破图占位（onMarkdownImgError 运行时创建的元素不带 scoped data 属性，放全局样式） */
  .message-md-broken-image {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    box-sizing: border-box;
    min-width: 120px;
    min-height: 90px;
    max-width: 100%;
    padding: 6px 10px;
    border-radius: 6px;
    background: rgba(0, 0, 0, 0.05);
    color: rgba(0, 0, 0, 0.38);
    font-size: 12px;
    text-align: center;
    /* 与原图一致：文字与占位同排时底边对齐，避免换成占位后垂直位置跳变 */
    vertical-align: bottom;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .v-theme--dark .message-md-broken-image {
    background: rgba(255, 255, 255, 0.06);
    color: rgba(255, 255, 255, 0.4);
  }
</style>
