import { IME_INPUT_GUARD, quoteSegmentToNode } from '@/editor/extensions/messageQuoteExtension'
import { MessageSegmentType, MessageStatus } from '@/enums/messageEnum'
import { MAX_FILES_PER_SEND } from '@/types/file'
import type {
  FileSegment,
  ImageSegment,
  Message,
  MessageSegment,
  QuoteSegment,
} from '@/types/message'
import { formatMessageTime } from '@/utils/chatTimeUtil'
import {
  COPY_TEXT_OPTIONS,
  QUOTE_TEXT_OPTIONS,
  getSegmentAsText,
  normalizeQuoteContent,
} from '@/utils/messageTextUtil'
import { renderMarkdownToPlainText } from '@/utils/markdownRenderer'
import type { Editor } from '@tiptap/core'
import { TextSelection } from '@tiptap/pm/state'

/** 引用块内消息摘要最大字数（超出按行截断加省略号；图片/文件占位不计入） */
const QUOTE_EXCERPT_MAX_LENGTH = 100

/** 引用快照嵌套层级上限（卡片正文里的内层引用层数） */
const MAX_QUOTE_DEPTH = 2

/** 构建引用快照时的共享状态：文字预算、图片去重与数量上限 */
interface QuoteBuildContext {
  remaining: number
  truncated: boolean
  imageCount: number
  seenImages: Set<string>
}

/** 本地预览 URL（blob:/data:）不上传为消息内容，引用快照里直接跳过，避免落库后失效 */
const isLocalMediaUrl = (url: string) => url.startsWith('blob:') || url.startsWith('data:')

/** 普通文本行内转义：避免原消息里的字符被当 markdown 语法 */
const escapeMarkdownInline = (text: string) =>
  text
    .replace(/([\\`*_~<>#|])/g, '\\$1')
    .replace(/\[/g, '\\[')
    .replace(/\]/g, '\\]')

/** 多行纯文本转义：逐行处理行首列表/分隔线语义 */
const escapeMarkdownText = (text: string) =>
  text
    .split('\n')
    .map((line) =>
      escapeMarkdownInline(line)
        .replace(/^([ \t]*)([-+=])/, '$1\\$2')
        .replace(/^([ \t]*\d+)\.(?=[ \t]|$)/, '$1\\.')
    )
    .join('\n')

/** markdown 链接目标转义 */
const escapeUrl = (url: string) => (url || '').replace(/\r?\n/g, '').replace(/([\\()])/g, '\\$1')

/** 旧 CODE 段 → markdown 围栏（引用快照里极少出现） */
const codeToMarkdown = (content: string, language?: string) => {
  const lang = language && /^[A-Za-z0-9_#+.-]+$/.test(language.trim()) ? language.trim() : ''
  return '```' + (lang ? ` ${lang}` : '') + `\n${content.replace(/\n+$/, '')}\n` + '```'
}

/** 非 markdown 段 → markdown 文本（引用快照用） */
function segmentToQuoteMarkdown(segment: MessageSegment): string {
  switch (segment.type) {
    case MessageSegmentType.LINK:
      return `[${escapeMarkdownInline(segment.content)}](${escapeUrl(segment.href)})`
    case MessageSegmentType.MENTION:
      return escapeMarkdownInline(`@${segment.nickname || segment.userUid}`)
    case MessageSegmentType.MENTION_ALL:
      return '@所有人'
    case MessageSegmentType.CODE:
      return codeToMarkdown(segment.content, segment.language)
    case MessageSegmentType.TEXT:
      return escapeMarkdownText(segment.content)
    case MessageSegmentType.ANNOUNCEMENT:
      return escapeMarkdownText(segment.content ? `[公告] ${segment.content}` : '[公告]')
    case MessageSegmentType.CHECKIN:
      return escapeMarkdownText(segment.title ? `[签到] ${segment.title}` : '[签到]')
    case MessageSegmentType.NOTICE:
      return escapeMarkdownText(segment.content)
    case MessageSegmentType.MARKDOWN:
      return segment.content
    default:
      return escapeMarkdownText(getSegmentAsText(segment, COPY_TEXT_OPTIONS))
  }
}

/** 行可见字数（markdown 语法不计入，空白行为 0） */
function visibleLineLength(line: string): number {
  return renderMarkdownToPlainText(line).length
}

/**
 * 按行截断 markdown 源码：保留完整行，不切断行内语法；围栏代码块作为整体保留，
 * 避免只保留一半围栏。超限时在末尾补一行 `…`。
 */
function truncateMarkdownLines(source: string, ctx: QuoteBuildContext): string {
  if (!source) return ''
  // 纯空白（如段落间空行）不占字数，原样保留
  if (!source.trim()) return ctx.truncated ? '' : source
  if (ctx.remaining <= 0) {
    if (ctx.truncated) return ''
    ctx.truncated = true
    return '…'
  }

  const lines = source.split('\n')
  const kept: string[] = []
  let index = 0
  let truncated = false

  while (index < lines.length) {
    const line = lines[index]
    const fence = /^\s{0,3}(`{3,}|~{3,})/.exec(line)
    if (fence) {
      // 围栏块整体保留（找到闭合围栏；未闭合则保留到末尾）
      let end = index + 1
      let closed = false
      while (end < lines.length) {
        if (/^\s{0,3}(`{3,}|~{3,})\s*$/.test(lines[end])) {
          closed = true
          break
        }
        end += 1
      }
      const block = lines.slice(index, closed ? end + 1 : lines.length)
      const visible = block.slice(1, closed ? -1 : undefined).join('\n').length
      if (kept.length > 0 && visible > ctx.remaining) {
        truncated = true
        break
      }
      kept.push(...block)
      ctx.remaining = Math.max(0, ctx.remaining - visible)
      index = closed ? end + 1 : lines.length
      continue
    }

    const visible = visibleLineLength(line)
    if (visible > 0 && kept.length > 0 && visible > ctx.remaining) {
      truncated = true
      break
    }
    kept.push(line)
    if (visible > 0) ctx.remaining = Math.max(0, ctx.remaining - visible)
    index += 1
  }

  let content = kept.join('\n').trimEnd()
  if (truncated) {
    ctx.truncated = true
    content = content ? `${content}\n…` : '…'
  }
  return content
}

/** 去掉快照首尾空白/空 markdown 段（行内换行保留在段内部） */
function finalizeSnapshot(segments: MessageSegment[]): MessageSegment[] {
  const cleaned = segments.filter(
    (segment) => segment.type !== MessageSegmentType.MARKDOWN || segment.content.length > 0
  )
  const first = cleaned[0]
  if (first?.type === MessageSegmentType.MARKDOWN) {
    first.content = first.content.replace(/^\s+/, '')
  }
  const last = cleaned[cleaned.length - 1]
  if (last?.type === MessageSegmentType.MARKDOWN) {
    last.content = last.content.replace(/\s+$/, '')
  }
  return cleaned.filter(
    (segment) => segment.type !== MessageSegmentType.MARKDOWN || segment.content.length > 0
  )
}

/**
 * 把消息段按原顺序转成引用快照段：文字保留 markdown（粗体/链接/代码等），按行截断；
 * 图片/文件保持独立段，内层引用递归成 QUOTE。
 */
function buildSegmentSnapshot(
  segments: MessageSegment[],
  depth: number,
  ctx: QuoteBuildContext
): MessageSegment[] {
  const out: MessageSegment[] = []

  const pushMarkdown = (content: string) => {
    if (content) out.push({ type: MessageSegmentType.MARKDOWN, content })
  }
  const pushImage = (image: ImageSegment, block: boolean) => {
    const url = image.url
    if (
      !url ||
      isLocalMediaUrl(url) ||
      ctx.seenImages.has(url) ||
      ctx.imageCount >= MAX_FILES_PER_SEND
    ) {
      return
    }
    ctx.seenImages.add(url)
    ctx.imageCount += 1
    out.push({ ...image, block })
  }
  const appendQuote = (quote: QuoteSegment) => {
    if (depth >= MAX_QUOTE_DEPTH) {
      // 超过层级上限：内层引用压平成 markdown 文字，不再产生新卡片
      const header = [quote.fromNickname || quote.fromUid, formatMessageTime(quote.timestamp)]
        .filter(Boolean)
        .join(' ')
      const body = getSegmentAsText(quote.content, QUOTE_TEXT_OPTIONS)
      pushMarkdown(truncateMarkdownLines(`[引用] ${header}${body ? `\n${body}` : ''}`, ctx))
    } else {
      const nestedContent = buildSegmentSnapshot(
        normalizeQuoteContent(quote.content),
        depth + 1,
        ctx
      )
      if (nestedContent.length > 0) {
        out.push({ ...quote, content: nestedContent })
      }
    }
  }

  for (let index = 0; index < segments.length; index++) {
    const segment = segments[index]

    if (segment.type === MessageSegmentType.IMAGE) {
      const groupBlock = Boolean(segment.block)
      pushImage(segment, groupBlock)
      // 同一图片组内后续 block=false 图片保持同行；block=true 表示下一组另起一行
      while (
        index + 1 < segments.length &&
        segments[index + 1].type === MessageSegmentType.IMAGE &&
        !(segments[index + 1] as ImageSegment).block
      ) {
        index += 1
        pushImage(segments[index] as ImageSegment, false)
      }
      continue
    }

    if (segment.type === MessageSegmentType.FILE) {
      const file = segment as FileSegment
      out.push({ ...file, block: true })
      continue
    }

    if (segment.type === MessageSegmentType.QUOTE) {
      appendQuote(segment)
      continue
    }

    if (segment.type === MessageSegmentType.MARKDOWN) {
      pushMarkdown(truncateMarkdownLines(segment.content, ctx))
      continue
    }

    pushMarkdown(truncateMarkdownLines(segmentToQuoteMarkdown(segment), ctx))
  }

  return finalizeSnapshot(out)
}

/** 生成引用段快照：原消息已撤回或无可引用内容时返回 null */
export function buildQuoteSegment(message: Message | null): QuoteSegment | null {
  if (!message || message.status === MessageStatus.RECALLED) return null
  const ctx: QuoteBuildContext = {
    remaining: QUOTE_EXCERPT_MAX_LENGTH,
    truncated: false,
    imageCount: 0,
    seenImages: new Set<string>(),
  }
  const content = buildSegmentSnapshot(message.content ?? [], 0, ctx)
  if (content.length === 0) return null
  return {
    type: MessageSegmentType.QUOTE,
    messageId: message.id > 0 ? message.id : undefined,
    fromUid: message.from.uid,
    fromNickname: message.from.nickname || message.from.uid,
    fromAvatar: message.from.avatar || undefined,
    timestamp: message.timestamp,
    content,
  }
}

/** 把消息引用卡片插到输入框最上方（已有草稿顺延到引用卡片下方），光标落到草稿末尾 */
export function insertMessageQuote(editor: Editor | null | undefined, message: Message): boolean {
  const quote = buildQuoteSegment(message)
  if (!editor || !quote) return false
  editor
    .chain()
    .focus()
    .insertContentAt(0, [quoteSegmentToNode(quote)])
    .run()
  editor.commands.focus('end')
  // 文档只有引用卡片时末尾没有可输入位置，补一个空段落承接光标
  editor.commands.createParagraphNear()
  window.setTimeout(() => {
    if (!editor.isDestroyed) armImeInputGuard(editor)
  }, 0)
  return true
}

function armImeInputGuard(editor: Editor) {
  const { selection } = editor.state
  const $from = selection.$from
  if (!selection.empty || !$from.parent.isTextblock || $from.parent.content.size > 0) return
  const index = $from.index($from.depth - 1)
  if (index === 0 || $from.node($from.depth - 1).child(index - 1).type.name !== 'messageQuote') {
    return
  }

  const position = selection.from
  const tr = editor.state.tr.insertText(IME_INPUT_GUARD, position)
  tr.setSelection(TextSelection.create(tr.doc, position))
  editor.view.dispatch(tr)

  const initialText = editor.state.doc.textContent.split(IME_INPUT_GUARD).join('')
  const dom = editor.view.dom
  let disposed = false
  let waitingCompositionEnd = false
  function stop() {
    if (disposed) return
    disposed = true
    editor.off('transaction', handleTransaction)
    editor.off('destroy', stop)
    dom.removeEventListener('compositionend', handleCompositionEnd)
  }
  function cleanupGuard() {
    if (disposed || editor.isDestroyed) return
    if (editor.view.composing) {
      if (!waitingCompositionEnd) {
        waitingCompositionEnd = true
        dom.addEventListener('compositionend', handleCompositionEnd, { once: true })
      }
      return
    }
    let guardPos = -1
    editor.state.doc.descendants((node, pos) => {
      const offset = node.isText ? (node.text?.indexOf(IME_INPUT_GUARD) ?? -1) : -1
      if (offset >= 0) {
        guardPos = pos + offset
        return false
      }
      return guardPos < 0
    })
    if (guardPos < 0) {
      stop()
      return
    }
    const currentText = editor.state.doc.textContent.split(IME_INPUT_GUARD).join('')
    if (currentText === initialText) return

    stop()
    const removeTr = editor.state.tr.delete(guardPos, guardPos + IME_INPUT_GUARD.length)
    const cursor = removeTr.mapping.map(editor.state.selection.from)
    removeTr.setSelection(TextSelection.near(removeTr.doc.resolve(cursor)))
    editor.view.dispatch(removeTr)
  }
  function handleCompositionEnd() {
    waitingCompositionEnd = false
    window.setTimeout(cleanupGuard, 20)
  }
  function handleTransaction({ transaction }: { transaction: { docChanged: boolean } }) {
    if (!transaction.docChanged) return
    queueMicrotask(cleanupGuard)
  }
  editor.on('transaction', handleTransaction)
  editor.on('destroy', stop)
}
