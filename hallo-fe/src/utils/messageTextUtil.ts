import { MessageSegmentType } from '@/enums/messageEnum'
import type { MessageSegment, QuoteSegment, TextSegment } from '@/types/message'
import { formatMessageTime } from '@/utils/chatTimeUtil'
import {
  renderMarkdown,
  renderMarkdownToPlainText,
  renderMarkdownToPlainTextWithBreaks,
} from '@/utils/markdownRenderer'

/** 引用快照递归上限（防御异常数据造成无限递归） */
const MAX_QUOTE_DEPTH = 8

export type MediaTextMode = 'placeholder' | 'omit'

export interface SegmentTextOptions {
  /** 图片输出方式：placeholder = `[图片] 文件名`，omit = 不输出 */
  image?: MediaTextMode
  /** 文件输出方式：placeholder = `[文件] 文件名`，omit = 不输出 */
  file?: MediaTextMode
  /** markdown 是否保留换行（默认压成单行） */
  preserveLineBreaks?: boolean
  /** 链接是否附加 ` (href)` */
  linkHref?: boolean
  /** 内层引用是否输出发送者/时间头 */
  quoteHeader?: boolean
  /** 引用段是否加 `[引用] ` 前缀 */
  quoteLabel?: boolean
}

const DEFAULT_OPTIONS: Required<SegmentTextOptions> = {
  image: 'placeholder',
  file: 'placeholder',
  preserveLineBreaks: false,
  linkHref: false,
  quoteHeader: true,
  quoteLabel: false,
}

/** 引用正文的默认文本形态：保留换行、图片不输出、文件保留占位、内层引用带发送者头 */
export const QUOTE_TEXT_OPTIONS: SegmentTextOptions = {
  image: 'omit',
  file: 'placeholder',
  preserveLineBreaks: true,
  quoteHeader: true,
}

/** 归一化引用快照内容：结构化消息段数组，非数组按空处理 */
export function normalizeQuoteContent(content: unknown): MessageSegment[] {
  return Array.isArray(content) ? (content as MessageSegment[]) : []
}

export type SegmentTextInput = MessageSegment | MessageSegment[]

/**
 * 把单个消息段或消息段数组转成可读文本（前端版的 `MessageSegment.getAsText`）。
 *
 * - 传入数组时自动拼接各段
 * - 通过 options 适配不同调用方：搜索/通知/复制对媒体、换行、链接、引用头的处理不同
 */
export function getSegmentAsText(
  segOrSegments: SegmentTextInput,
  options: SegmentTextOptions = {}
): string {
  return readSegmentText(segOrSegments, { ...DEFAULT_OPTIONS, ...options }, 0)
}

/** 内部递归实现：depth 由引用嵌套层级控制，不对外暴露 */
function readSegmentText(
  segOrSegments: SegmentTextInput,
  opts: Required<SegmentTextOptions>,
  depth: number
): string {
  if (depth > MAX_QUOTE_DEPTH) return ''

  if (Array.isArray(segOrSegments)) {
    return segOrSegments.map((child) => readSegmentText(child, opts, depth)).join('')
  }
  if (!segOrSegments || typeof segOrSegments !== 'object') return ''
  const segment = segOrSegments

  switch (segment.type) {
    case MessageSegmentType.TEXT:
    case MessageSegmentType.CODE:
      return segment.content
    case MessageSegmentType.MARKDOWN:
      return opts.preserveLineBreaks
        ? renderMarkdownToPlainTextWithBreaks(segment.content)
        : renderMarkdownToPlainText(segment.content)
    case MessageSegmentType.LINK:
      return opts.linkHref && segment.href
        ? `${segment.content} (${segment.href})`
        : segment.content
    case MessageSegmentType.MENTION:
      return `@${segment.nickname || segment.userUid}`
    case MessageSegmentType.MENTION_ALL:
      return '@所有人'
    case MessageSegmentType.IMAGE:
      if (opts.image === 'omit') return ''
      return segment.fileName ? `[图片] ${segment.fileName}` : '[图片]'
    case MessageSegmentType.FILE:
      if (opts.file === 'omit') return ''
      return segment.fileName ? `[文件] ${segment.fileName}` : '[文件]'
    case MessageSegmentType.ANNOUNCEMENT:
      return segment.content ? `[公告] ${segment.content}` : '[公告]'
    case MessageSegmentType.CHECKIN:
      return segment.title ? `[签到] ${segment.title}` : '[签到]'
    case MessageSegmentType.NOTICE:
      return segment.content
    case MessageSegmentType.QUOTE: {
      const body = readSegmentText(segment.content, opts, depth + 1)
      const content = (() => {
        if (!opts.quoteHeader) return body
        const header = [
          segment.fromNickname || segment.fromUid,
          formatMessageTime(segment.timestamp),
        ]
          .filter(Boolean)
          .join(' ')
        if (!header) return body
        return body ? `${header}\n${body}` : header
      })()
      return opts.quoteLabel ? `[引用] ${content}` : content
    }
    default:
      return ''
  }
}

/** HTML 转义（复制 HTML / 关键词高亮共用） */
export const escapeHtml = (value: string): string =>
  value.replace(
    /[&<>"']/g,
    (char) =>
      ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char] as string
  )

const textSegmentToMarkdown = (segment: TextSegment) => {
  if (!segment.marks?.length) return segment.content
  if (segment.marks.includes('code')) return `\`${segment.content}\``
  let text = segment.content
  for (const [mark, marker] of [
    ['underline', '++'],
    ['strike', '~~'],
    ['italic', '*'],
    ['bold', '**'],
  ] as const) {
    if (segment.marks.includes(mark)) text = `${marker}${text}${marker}`
  }
  return text
}

/** 单段 → 复制用 markdown（纯文本/样式/图片/公告等） */
export const getSegmentAsMarkDown = (segment: MessageSegment): string => {
  switch (segment.type) {
    case MessageSegmentType.MARKDOWN:
      return segment.content
    case MessageSegmentType.QUOTE: {
      const quote = segment as QuoteSegment
      const time = formatMessageTime(quote.timestamp)
      const header = `**${quote.fromNickname || quote.fromUid}**${time ? ` ${time}` : ''}`
      const body = getSegmentAsText(quote.content, QUOTE_TEXT_OPTIONS)
      const quotedBody = body
        .split('\n')
        .map((line) => `> ${line}`)
        .join('\n')
      return `> ${header}${quotedBody ? `\n${quotedBody}` : ''}\n`
    }
    case MessageSegmentType.TEXT:
      return textSegmentToMarkdown(segment)
    case MessageSegmentType.CODE:
      return `\`\`\`${segment.language || ''}\n${segment.content}\n\`\`\``
    case MessageSegmentType.LINK:
      return `[${segment.content}](${segment.href})`
    case MessageSegmentType.MENTION:
      return `@${segment.nickname || segment.userUid}`
    case MessageSegmentType.MENTION_ALL:
      return '@所有人'
    case MessageSegmentType.IMAGE:
      return `[图片]${segment.fileName ? ` ${segment.fileName}` : ''}`
    case MessageSegmentType.FILE:
      return ''
    case MessageSegmentType.ANNOUNCEMENT:
      return `[公告]${segment.content ? ` ${segment.content}` : ''}`
    case MessageSegmentType.CHECKIN:
      return `[签到]${segment.title ? ` ${segment.title}` : ''}`
    case MessageSegmentType.NOTICE:
      return segment.content
  }
}

/** 复制文本形态：图片占位、文件跳过（走不支持文件提示）、链接带 href、引用加 `[引用]` */
export const COPY_TEXT_OPTIONS: SegmentTextOptions = {
  image: 'placeholder',
  file: 'omit',
  preserveLineBreaks: false,
  linkHref: true,
  quoteHeader: true,
  quoteLabel: true,
}

/** 单段 → 复制用 HTML */
export const getSegmentAsHtml = (segment: MessageSegment): string => {
  switch (segment.type) {
    case MessageSegmentType.MARKDOWN:
      return renderMarkdown(segment.content)
    case MessageSegmentType.QUOTE: {
      const quote = segment as QuoteSegment
      const header = escapeHtml(
        [quote.fromNickname || quote.fromUid, formatMessageTime(quote.timestamp)]
          .filter(Boolean)
          .join(' ')
      )
      const body = escapeHtml(getSegmentAsText(quote.content, QUOTE_TEXT_OPTIONS)).replace(
        /\n/g,
        '<br>'
      )
      return `<blockquote><p>${header}</p><p>${body}</p></blockquote>`
    }
    case MessageSegmentType.TEXT:
    case MessageSegmentType.CODE:
    case MessageSegmentType.LINK:
      return renderMarkdown(getSegmentAsMarkDown(segment))
    case MessageSegmentType.MENTION:
      return `<span>@${escapeHtml(segment.nickname || segment.userUid)}</span>`
    case MessageSegmentType.MENTION_ALL:
      return '<span>@所有人</span>'
    case MessageSegmentType.IMAGE:
      return segment.url
        ? `<img src="${escapeHtml(segment.url)}" alt="${escapeHtml(segment.fileName || '图片')}">`
        : `<p>${escapeHtml(getSegmentAsText(segment, COPY_TEXT_OPTIONS))}</p>`
    case MessageSegmentType.FILE:
      return ''
    case MessageSegmentType.ANNOUNCEMENT:
    case MessageSegmentType.CHECKIN:
    case MessageSegmentType.NOTICE:
      return `<p>${escapeHtml(getSegmentAsText(segment, COPY_TEXT_OPTIONS))}</p>`
  }
}

/** 后端搜索文本的段分隔符（US），展示时还原成换行 */
const PART_SEPARATOR_RE = new RegExp(String.fromCharCode(0x1f), 'g')

/** 搜索摘要文本形态：单行、媒体保留占位、链接只取文字 */
const SEARCH_TEXT_OPTIONS: SegmentTextOptions = {
  image: 'placeholder',
  file: 'placeholder',
  preserveLineBreaks: false,
  linkHref: false,
  quoteHeader: true,
}

/**
 * 搜索摘要文本：优先使用后端 canonicalSearchText，否则把消息段拍平成单行摘要。
 * - text/code/link → content
 * - mention → @昵称；mention-all → @所有人
 * - image/file → [图片]/[文件] + 文件名
 * - announcement → [公告] + 内容
 */
export function getSearchSummaryText(
  segments: MessageSegment[] | undefined,
  canonicalSearchText?: string
): string {
  if (canonicalSearchText) {
    return canonicalSearchText.replace(PART_SEPARATOR_RE, '\n')
  }
  if (!segments) return ''
  return segments
    .map((segment) => {
      const text = getSegmentAsText(segment, SEARCH_TEXT_OPTIONS)
      if (segment.type !== MessageSegmentType.QUOTE) return text
      return text ? `[引用] ${text}` : '[引用]'
    })
    .filter((t) => t.length > 0)
    .join(' ')
}

// —— 搜索结果摘要关键词高亮（XSS 安全：先 HTML 转义，再对转义后的关键词做不区分大小写替换）——

/**
 * 把纯文本中的关键词包成 <mark>（返回 HTML 片段，供 v-html 渲染）。
 * 先对整段文本转义，再对转义后的关键词做不区分大小写替换，避免注入。
 */
export function highlightKeyword(text: string, keyword: string): string {
  const escaped = escapeHtml(text)
  const trimmed = keyword.trim()
  if (!trimmed) return escaped
  const pattern = escapeHtml(trimmed).replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  const re = new RegExp(pattern, 'gi')
  return escaped.replace(re, (m) => `<mark>${m}</mark>`)
}
