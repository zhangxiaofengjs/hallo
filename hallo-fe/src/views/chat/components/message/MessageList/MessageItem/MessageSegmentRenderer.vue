<template>
  <div class="segment-list">
    <template v-for="(seg, si) in segments" :key="si">
      <!-- 图片（行内内容，与文字/@ 提醒流式排布在同一行；超宽时随气泡限宽自动换行，见 MessageImageBubble 的 max-width）。
           加载成功/失败都会改变图片占位高度，统一转发 imageLoaded：
           父级收到后若用户贴底则重钉底部，避免失败图占位变高导致滚动条脱离底部 -->
      <MessageImageBubble
        v-if="seg.type === MessageSegmentType.IMAGE"
        :attachment="asImage(seg)"
        @click="$emit('lightbox', asImage(seg).fileUid)"
        @loaded="$emit('imageLoaded')"
        @error="$emit('imageLoaded')"
      />
      <template v-else-if="seg.type === MessageSegmentType.TEXT">
        <component
          v-if="textSegContent(si).length > 0"
          :is="renderStyledLine(asText(seg).marks, textSegContent(si))"
        />
      </template>
      <!-- 链接（行内内容，流式排布） -->
      <!-- tabindex="-1"：禁止链接获得焦点。窗口重新聚焦时 Chrome 的焦点恢复机制会选中消息列表内的可聚焦元素并 scroll-into-view，
           导致聊天容器自动滚到底部（消息历史里含链接时必现）。鼠标点击不受影响，仅失去键盘 Tab 可达性。 -->
      <a
        v-else-if="seg.type === MessageSegmentType.LINK"
        :href="asLink(seg).href"
        target="_blank"
        rel="noopener noreferrer"
        class="message-link"
        tabindex="-1"
      >
        {{ asLink(seg).content }}
      </a>
      <!-- 文件（独占一行） -->
      <div v-else-if="seg.type === MessageSegmentType.FILE" class="segment-block">
        <MessageFileCard :attachment="asFile(seg)" />
      </div>
      <!-- 代码块（独占一行，右上角复制按钮） -->
      <div v-else-if="seg.type === MessageSegmentType.CODE" class="segment-block">
        <div class="message-code-wrap">
          <div class="message-code-header">
            <span v-if="asCode(seg).language" class="message-code-lang">
              {{ asCode(seg).language }}
            </span>
            <v-btn
              :icon="copiedIndex === si ? 'mdi-check' : 'mdi-content-copy'"
              size="x-small"
              variant="text"
              density="comfortable"
              :color="copiedIndex === si ? 'success' : undefined"
              tabindex="-1"
              class="message-code-copy"
              @click="copyCode(asCode(seg).content, si)"
            />
          </div>
          <pre class="message-code-block"><code>{{ asCode(seg).content }}</code></pre>
        </div>
      </div>
      <!-- @提醒（与文本同为行内内容，流式排布） -->
      <span
        v-else-if="seg.type === MessageSegmentType.MENTION"
        class="mention-tag"
        :class="{ 'mention-self': isMentionSelf(asMention(seg).userUid) }"
      >@{{ mentionNickname(asMention(seg)) || asMention(seg).userUid }}</span>
      <!-- @所有人（@所有人 也对自己高亮） -->
      <span v-else-if="seg.type === MessageSegmentType.MENTION_ALL" class="mention-tag mention-self">@所有人</span>
      <!-- Markdown（标题/列表/表格/代码高亮等富文本渲染） -->
      <div v-else-if="seg.type === MessageSegmentType.MARKDOWN" class="segment-block message-markdown" v-html="renderMarkdown(asMarkdown(seg).content)" />
    </template>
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
  import type {
    CodeSegment,
    FileSegment,
    ImageSegment,
    LinkSegment,
    MarkdownSegment,
    MentionSegment,
    MessageSegment,
    TextSegment,
  } from '@/types/message'
  import { storeToRefs } from 'pinia'
  import { useLoginUserStore } from '@/stores/loginUserStore'
  import MessageFileCard from '@/views/chat/components/message/MessageList/MessageItem/MessageSegmentRenderer/MessageFileCard.vue'
  import MessageImageBubble from '@/views/chat/components/message/MessageList/MessageItem/MessageSegmentRenderer/MessageImageBubble.vue'
  import { computed, h, ref } from 'vue'
  import { renderMarkdown } from '@/utils/markdownRenderer'

  /** mark → 语义标签：与编辑器 TipTap renderHTML 的输出一致，气泡复制粘贴回输入框时 ProseMirror 可还原样式 */
  const MARK_TAG: Record<string, string> = {
    bold: 'strong',
    italic: 'em',
    strike: 's',
    underline: 'u',
  }
  /** 多 mark 嵌套顺序固定 strong > em > s > u（顺序不影响语义，保持稳定即可） */
  const MARK_ORDER = ['bold', 'italic', 'strike', 'underline']

  /**
   * 把一行文本按 mark 嵌套成语义标签结构，外层包 .message-text span。
   * 加粗/删除线/下划线由浏览器对 strong/s/u 的默认样式呈现，无需 class；
   * 斜体的视觉倾斜由 .mark-italic 的字体合成（font-style: oblique）实现。
   */
  const renderStyledLine = (marks: string[] | undefined, text: string) => {
    let node: any = text
    for (let i = MARK_ORDER.length - 1; i >= 0; i--) {
      const m = MARK_ORDER[i]
      if (!marks?.includes(m)) continue
      node = h(MARK_TAG[m], m === 'italic' ? { class: 'mark-italic' } : {}, node)
    }
    return h('span', { class: 'text-body-2 message-text' }, node)
  }

  const props = defineProps<{
    segments: MessageSegment[]
    /** 群成员 uid → 昵称 映射（渲染 @ 时把历史消息的 uid 解析回昵称） */
    memberNameMap?: Record<string, string>
  }>()

  defineEmits<{
    lightbox: [fileUid: string]
    imageLoaded: []
  }>()

  // 类型守卫
  const asImage = (s: MessageSegment) => s as ImageSegment
  const asFile = (s: MessageSegment) => s as FileSegment
  const asText = (s: MessageSegment) => s as TextSegment
  const asMention = (s: MessageSegment) => s as MentionSegment
  const asCode = (s: MessageSegment) => s as CodeSegment
  const asLink = (s: MessageSegment) => s as LinkSegment
  const asMarkdown = (s: MessageSegment) => s as MarkdownSegment

  /** 独占一行的段类型（文件/代码块；图片已行内化，不再属此类），其后的文本段需清理前导空白 */
  const BLOCK_SEGMENT_TYPES = new Set([
    MessageSegmentType.FILE,
    MessageSegmentType.CODE,
  ])

  /** 文本段的有效内容：紧跟独占一行的段（文件/代码块）之后时，去掉前导空白。
      这是发送端 trimBoundaryWhitespace 的镜像：文件/代码块之后如果紧跟换行/空格的文本，
      渲染时把这段前导空白裁掉，避免块级段后出现无意义的空行/缩进。 */
  const textSegContent = (index: number) => {
    const seg = props.segments[index] as TextSegment
    const prev = props.segments[index - 1]
    const text = seg.content
    if (prev && BLOCK_SEGMENT_TYPES.has(prev.type)) {
      return text.replace(/^\s+/, '')
    }
    return text
  }

  /** 代码块复制反馈：记录最近复制的段下标，1.5s 后复位（多代码块各自独立显示勾） */
  const copiedIndex = ref(-1)
  const copyCode = (content: string, index: number) => {
    if (!content) return
    const done = () => {
      copiedIndex.value = index
      setTimeout(() => {
        if (copiedIndex.value === index) copiedIndex.value = -1
      }, 1500)
    }
    if (navigator.clipboard?.writeText) {
      navigator.clipboard
        .writeText(content)
        .then(done)
        .catch(() => {})
    } else {
      // 非安全上下文回退：隐藏 textarea + execCommand('copy')
      const textarea = document.createElement('textarea')
      textarea.value = content
      textarea.setAttribute('readonly', '')
      textarea.style.position = 'fixed'
      textarea.style.left = '-9999px'
      textarea.style.top = '-9999px'
      document.body.appendChild(textarea)
      textarea.select()
      try {
        document.execCommand('copy')
        done()
      } catch {
        /* 复制失败不打扰用户 */
      }
      textarea.remove()
    }
  }

  /** @ 段昵称：发送时填的昵称 > 群成员表解析 > 兜底 uid */
  const mentionNickname = (seg: MentionSegment) =>
    seg.nickname || props.memberNameMap?.[seg.userUid] || ''

  /** 当前登录用户：渲染 @ 时判断是否指向自己（与 @所有人 同样高亮） */
  const { user: loginUser } = storeToRefs(useLoginUserStore())
  /** @ 是否指向登录用户自己 */
  const isMentionSelf = (uid?: string) => uid === loginUser.value?.uid

  /** 最后一段是否为行内内容（文本/链接/@提醒）：是则图标紧跟行内内容；否则图标在下方右对齐。
      图片虽是行内渲染，但消息以图片结尾时仍按块处理：全宽图片后跟行内图标会因放不下挤到下一行错位，
      下方右对齐更稳；文件/代码块本就独占一行，图标同样放下方。 */
  const isLastSegmentInline = computed(() => {
    const last = props.segments[props.segments.length - 1]
    return (
      !!last &&
      (last.type === MessageSegmentType.TEXT ||
        last.type === MessageSegmentType.LINK ||
        last.type === MessageSegmentType.MENTION ||
        last.type === MessageSegmentType.MENTION_ALL)
    )
  })
</script>

<style scoped>
  .segment-list {
    /* 块级流式布局：文本/@ 提醒/图片（行内元素）自然排布在同一行，超宽自动换行；文件/代码块由 .segment-block 独占一行 */
    display: block;
  }
  /* 文件/代码块段：独占一行，垂直间距由 margin 提供（相邻块 margin 折叠，效果与原来 gap 一致） */
  .segment-block {
    display: block;
    margin: 8px 0;
  }
  .segment-block:first-child {
    margin-top: 0;
  }
  .segment-block:last-child {
    margin-bottom: 0;
  }
  .message-text {
    /* 气泡内字体统一 15px：text-body-2 带 !important 的 14px，需用 !important 覆盖 */
    font-size: 15px !important;
    white-space: pre-wrap;
    word-break: break-word;
  }
  /* 斜体：CJK 字体无斜体字形，用 font-style: oblique + 字体合成强制倾斜（替代原 transform: skewX——
   后者需要 inline-block 盒模型，会让段边界换行失效；oblique 是普通行内元素，无此问题）。
   font-synthesis-style: oblique-only = 显式允许合成 oblique（font-style: italic 不触发合成） */
  .mark-italic {
    font-style: italic !important;
    font-synthesis: style;
  }
  /* 代码块：圆角容器 + 顶栏（语言/复制按钮）+ 等宽正文，保留空白、超长横向滚动 */
  .message-code-wrap {
    background: rgba(var(--v-theme-on-surface), 0.06);
    border: 1px solid rgba(var(--v-theme-on-surface), 0.1);
    border-radius: 6px;
    overflow: hidden;
  }
  .message-code-header {
    display: flex;
    align-items: center;
    padding: 2px 4px 2px 12px;
    background: rgba(var(--v-theme-on-surface), 0.05);
    border-bottom: 1px solid rgba(var(--v-theme-on-surface), 0.06);
  }
  .message-code-lang {
    font-family: 'Cascadia Code', Consolas, 'Courier New', monospace;
    font-size: 11px;
    color: rgba(var(--v-theme-on-surface), 0.45);
    text-transform: lowercase;
  }
  .message-code-copy {
    /* 无语言标签时按钮也要靠右：用 margin-left:auto 而非 space-between */
    margin-left: auto;
    opacity: 0.6;
  }
  .message-code-copy:hover {
    opacity: 1;
  }
  .message-code-block {
    margin: 0;
    background: transparent;
    padding: 8px 12px;
    font-family: 'Cascadia Code', Consolas, 'Courier New', monospace;
    font-size: 13px;
    line-height: 1.5;
    white-space: pre;
    overflow-x: auto;
    max-height: 550px;
    word-break: normal;
  }
  .segment-trailing {
    display: block;
    text-align: right;
  }
  .segment-trailing-inline {
    display: inline;
  }
  .message-link {
    color: rgb(var(--v-theme-primary));
    text-decoration: none;
    cursor: pointer;
    font-size: 15px;
    word-break: break-word;
  }
  .message-link:hover {
    text-decoration: underline;
    filter: brightness(0.85);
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
  .message-markdown :deep(h1) { font-size: 20px; margin: 12px 0 6px; }
  .message-markdown :deep(h2) { font-size: 18px; margin: 10px 0 5px; }
  .message-markdown :deep(h3) { font-size: 16px; margin: 8px 0 4px; }
  .message-markdown :deep(h4),
  .message-markdown :deep(h5),
  .message-markdown :deep(h6) { font-size: 15px; margin: 6px 0 3px; }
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
  .message-markdown :deep(.message-code-block),
  .message-markdown :deep(pre.markdown-code-block) {
    margin: 8px 0;
    background: rgba(var(--v-theme-on-surface), 0.06);
    border: 1px solid rgba(var(--v-theme-on-surface), 0.1);
    border-radius: 6px;
    padding: 8px 12px;
    font-family: 'Cascadia Code', Consolas, 'Courier New', monospace;
    font-size: 13px;
    line-height: 1.5;
    white-space: pre;
    overflow-x: auto;
    max-height: 550px;
    word-break: normal;
  }
  .message-markdown :deep(.message-code-block code),
  .message-markdown :deep(pre.markdown-code-block code) {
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
  .message-markdown :deep(table) {
    border-collapse: collapse;
    margin: 8px 0;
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
